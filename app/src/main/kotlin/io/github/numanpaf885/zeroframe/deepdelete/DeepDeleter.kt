package io.github.numanpaf885.zeroframe.deepdelete

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.numanpaf885.zeroframe.core.crypto.RandomStream
import io.github.numanpaf885.zeroframe.core.db.HashDao
import io.github.numanpaf885.zeroframe.core.media.Volumes
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/** Why the overwrite step was skipped (the file was still deleted normally). */
enum class SkipReason { NoWriteAccess, WriteDenied, Failed }

/** What actually happened to one item. `null` means "not applicable / couldn't be checked". */
data class DeepDeleteReport(
    val name: String,
    val overwritten: Boolean,
    val overwriteSkipped: SkipReason?,
    val renamed: Boolean?,
    val deleted: Boolean,
    val rowGone: Boolean,
    val fileGone: Boolean?,
    val thumbnailsRemoved: Int,
    /** True for a JPEG carved from a larger file: overwritten in place, the container file is kept. */
    val embedded: Boolean = false,
)

/** Handed to the test hook after the random overwrite is on disk, before truncation. */
class OverwriteCheckpoint(val name: String, val readBack: () -> ByteArray)

/**
 * Deep delete, per item: overwrite the whole file once with CSPRNG data and force it to disk,
 * truncate to 0, rename to a random name (path access only), delete the file, its MediaStore row and
 * its thumbnails, then verify. Without write access it falls back to a normal delete and says so.
 *
 * Path access = "All files access" (API 30+) or legacy storage with WRITE_EXTERNAL_STORAGE (API ≤ 29).
 * Otherwise the file is written through its content URI, asking the user for consent where Android
 * requires it ([requestConsent] shows a system dialog and returns whether the user agreed).
 */
@Singleton
class DeepDeleter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MediaStoreRepository,
    private val hashes: HashDao,
) {
    private val resolver: ContentResolver = context.contentResolver

    /** Test-only: called once per file with its on-disk bytes right after the overwrite. */
    @Volatile
    var testHook: ((OverwriteCheckpoint) -> Unit)? = null

    private enum class Mode { Path, Uri, None }

    private class Work(val item: GalleryItem) {
        var mode = Mode.None
        var file: File? = null
        var overwritten = false
        var skip: SkipReason? = null
        var renamed: Boolean? = null
        var deleted = false
        var thumbFiles: List<File> = emptyList()
    }

    suspend fun deepDelete(
        items: List<GalleryItem>,
        requestConsent: suspend (IntentSender) -> Boolean,
        preferPath: Boolean = true,
        onProgress: (done: Int) -> Unit = {},
    ): List<DeepDeleteReport> = withContext(Dispatchers.IO) {
        // Thumbnail copies are recorded before anything is touched: overwriting the original can make
        // Android drop its own cached thumbnail by itself, and that copy still counts as removed.
        val work = items.map { Work(it).apply { thumbFiles = thumbnailFiles(it).filter(File::exists) } }

        // 1. Overwrite. Items whose URI needs the user's consent are batched (one dialog on API 30+).
        val needsConsent = mutableListOf<Work>()
        for (w in work) {
            val file = if (preferPath) writableFile(w.item) else null
            if (file != null) {
                w.mode = Mode.Path
                w.file = file
                w.overwritten = runCatching { overwriteFile(w.item.displayName, file) }.isSuccess
                if (!w.overwritten) w.skip = SkipReason.Failed
            } else {
                w.mode = Mode.Uri
                val r = tryOverwriteUri(w.item)
                when {
                    r == null -> w.overwritten = true
                    // The API check must come first: the class doesn't exist below API 29.
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && r is RecoverableSecurityException ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            needsConsent += w
                        } else if (requestConsent(r.userAction.actionIntent.intentSender)) {
                            w.overwritten = tryOverwriteUri(w.item) == null
                            if (!w.overwritten) w.skip = SkipReason.Failed
                        } else {
                            w.skip = SkipReason.WriteDenied
                        }
                    r is SecurityException -> w.skip = SkipReason.NoWriteAccess
                    else -> w.skip = SkipReason.Failed
                }
            }
        }
        if (needsConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val granted = requestConsent(MediaStore.createWriteRequest(resolver, needsConsent.map { it.item.uri }).intentSender)
            for (w in needsConsent) {
                if (!granted) {
                    w.skip = SkipReason.WriteDenied
                } else {
                    w.overwritten = tryOverwriteUri(w.item) == null
                    if (!w.overwritten) w.skip = SkipReason.Failed
                }
            }
        }

        // 2. Thumbnails first (while their rows still point at them), then the file and its row.
        val needsDelete = mutableListOf<Work>()
        work.forEachIndexed { index, w ->
            // MediaProvider writes its cache asynchronously: also count copies that appeared since the start.
            w.thumbFiles = (w.thumbFiles + removeThumbnails(w.item)).distinct()
            if (w.mode == Mode.Path && w.file != null) {
                val target = renameRandom(w.file!!)
                w.renamed = target != w.file
                w.deleted = target.delete() || !target.exists()
                runCatching { resolver.delete(w.item.uri, null, null) }
            } else {
                try {
                    w.deleted = resolver.delete(w.item.uri, null, null) > 0
                } catch (e: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        needsDelete += w
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException &&
                        requestConsent(e.userAction.actionIntent.intentSender)
                    ) {
                        w.deleted = runCatching { resolver.delete(w.item.uri, null, null) > 0 }.getOrDefault(false)
                    }
                }
            }
            onProgress(index + 1)
        }
        if (needsDelete.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val granted = requestConsent(MediaStore.createDeleteRequest(resolver, needsDelete.map { it.item.uri }).intentSender)
            needsDelete.forEach { it.deleted = granted }
        }

        // 3. Verify and forget cached hashes of deleted items.
        work.map { w ->
            val rowGone = repo.item(w.item.id) == null
            if (rowGone) runCatching { hashes.forget(w.item.uri.toString()) }
            DeepDeleteReport(
                name = w.item.displayName,
                overwritten = w.overwritten,
                overwriteSkipped = if (w.overwritten) null else (w.skip ?: SkipReason.Failed),
                renamed = w.renamed,
                deleted = w.deleted && rowGone,
                rowGone = rowGone,
                fileGone = fileGone(w),
                // Copies that existed before and are gone now (ours, or Android's own cache cleanup).
                thumbnailsRemoved = w.thumbFiles.count { !it.exists() },
            )
        }
    }

    /** Deep delete of a file MediaStore doesn't index (needs path access). */
    suspend fun deepDeleteFile(path: String): DeepDeleteReport = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.canWrite()) {
            return@withContext DeepDeleteReport(file.name, false, SkipReason.NoWriteAccess, null, false, true, !file.exists(), 0)
        }
        val overwritten = runCatching { overwriteFile(file.name, file) }.isSuccess
        val target = renameRandom(file)
        val deleted = target.delete() || !target.exists()
        DeepDeleteReport(
            name = file.name,
            overwritten = overwritten,
            overwriteSkipped = if (overwritten) null else SkipReason.Failed,
            renamed = target != file,
            deleted = deleted,
            rowGone = true,
            fileGone = !file.exists() && !target.exists(),
            thumbnailsRemoved = 0,
        )
    }

    /** Overwrites [length] bytes at [offset] inside [path] (a carved JPEG) and forces them to disk. */
    suspend fun overwriteEmbedded(path: String, offset: Long, length: Long, name: String): DeepDeleteReport =
        withContext(Dispatchers.IO) {
            val file = File(path)
            val ok = file.canWrite() && runCatching {
                RandomAccessFile(file, "rw").use { raf ->
                    require(offset + length <= raf.length())
                    overwrite(raf.channel, length, offset)
                    testHook?.invoke(OverwriteCheckpoint(name) { ByteArray(length.toInt()).also { raf.seek(offset); raf.readFully(it) } })
                }
            }.isSuccess
            DeepDeleteReport(
                name = name,
                overwritten = ok,
                overwriteSkipped = if (ok) null else if (file.canWrite()) SkipReason.Failed else SkipReason.NoWriteAccess,
                renamed = null,
                deleted = ok,
                rowGone = true,
                fileGone = null,
                thumbnailsRemoved = 0,
                embedded = true,
            )
        }

    /** The item's file if we may write it by path. */
    private fun writableFile(item: GalleryItem): File? {
        val path = item.path ?: return null
        val file = File(path)
        return file.takeIf { it.isFile && it.canWrite() }
    }

    private fun overwriteFile(name: String, file: File) {
        RandomAccessFile(file, "rw").use { raf ->
            val channel = raf.channel
            overwrite(channel, channel.size())
            testHook?.invoke(OverwriteCheckpoint(name) { file.readBytes() })
            channel.truncate(0)
            channel.force(true)
        }
    }

    /** Returns null on success, or the exception that stopped the write. */
    private fun tryOverwriteUri(item: GalleryItem): Exception? = try {
        val pfd = resolver.openFileDescriptor(item.uri, "rw") ?: throw FileNotFoundException(item.uri.toString())
        ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { stream ->
            val channel = stream.channel
            overwrite(channel, maxOf(channel.size(), item.size))
            testHook?.invoke(OverwriteCheckpoint(item.displayName) { readUri(item.uri) })
            channel.truncate(0)
            channel.force(true)
        }
        null
    } catch (e: Exception) {
        e
    }

    /** Writes [length] CSPRNG bytes from [start] in 1 MiB chunks, then forces them to disk. */
    private fun overwrite(channel: FileChannel, length: Long, start: Long = 0) {
        val random = RandomStream()
        val chunk = ByteArray(CHUNK)
        var position = start
        val end = start + length
        while (position < end) {
            val n = minOf(CHUNK.toLong(), end - position).toInt()
            random.fill(chunk, n)
            val buffer = ByteBuffer.wrap(chunk, 0, n)
            while (buffer.hasRemaining()) position += channel.write(buffer, position)
        }
        channel.force(true)
    }

    private fun readUri(uri: Uri): ByteArray = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)

    private fun renameRandom(file: File): File {
        val ext = file.extension.let { if (it.isEmpty()) "" else ".$it" }
        val name = ByteArray(12).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val target = File(file.parentFile, name + ext)
        return if (file.renameTo(target)) target else file
    }

    /**
     * Thumbnail copies: MediaStore thumbnail rows (API ≤ 29 expose them) and the matching files in
     * `.thumbnails` folders (MediaProvider keeps `<id>.jpg` there). Each file found is overwritten
     * like the original when writable, then deleted. Returns the copies that existed at this point.
     */
    private fun removeThumbnails(item: GalleryItem): List<File> {
        val existing = thumbnailFiles(item).filter { it.exists() }
        for (file in existing) {
            if (file.canWrite()) runCatching { RandomAccessFile(file, "rw").use { overwrite(it.channel, it.length()); it.channel.truncate(0) } }
            file.delete()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            val (uri, column) = legacyThumbTable(item)
            runCatching { resolver.delete(uri, "$column = ?", arrayOf(item.id.toString())) }
        }
        return existing
    }

    /** All places a thumbnail of [item] may live. Internal for tests. */
    fun thumbnailFiles(item: GalleryItem): List<File> = buildList {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            val (uri, column) = legacyThumbTable(item)
            runCatching {
                resolver.query(uri, arrayOf("_data"), "$column = ?", arrayOf(item.id.toString()), null)?.use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { add(File(it)) }
                }
            }
        }
        val dirs = listOf(
            if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES,
            Environment.DIRECTORY_DCIM,
        )
        for (root in Volumes.roots(context)) for (dir in dirs) add(File(root, "$dir/.thumbnails/${item.id}.jpg"))
    }.distinct()

    private fun legacyThumbTable(item: GalleryItem): Pair<Uri, String> =
        if (item.isVideo) {
            MediaStore.Video.Thumbnails.EXTERNAL_CONTENT_URI to MediaStore.Video.Thumbnails.VIDEO_ID
        } else {
            MediaStore.Images.Thumbnails.EXTERNAL_CONTENT_URI to MediaStore.Images.Thumbnails.IMAGE_ID
        }

    private fun fileGone(w: Work): Boolean? = when (w.mode) {
        Mode.Path -> w.file?.let { !it.exists() }
        else -> try {
            resolver.openFileDescriptor(w.item.uri, "r")?.close()
            false
        } catch (e: FileNotFoundException) {
            true
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val CHUNK = 1 shl 20
    }
}
