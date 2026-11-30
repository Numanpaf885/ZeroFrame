package io.github.numanpaf885.zeroframe.scanner

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.numanpaf885.zeroframe.core.media.PerceptualHash
import io.github.numanpaf885.zeroframe.core.media.Volumes
import io.github.numanpaf885.zeroframe.core.permissions.MediaAccess
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.deepdelete.SimilarFinder
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

data class ScanProgress(val scanned: Int, val found: Int, val phase: ScanPhase)

enum class ScanPhase { MediaStore, Files, Orphans }

/**
 * Looks where a no-root recovery app can look. Quick scan: MediaStore (including the system trash on
 * API 30+). Full scan: additionally walks every readable directory on every volume, identifying media
 * by magic bytes and carving JPEGs out of other files. Reads are streamed; nothing large is loaded
 * into memory. Cancel by cancelling the calling coroutine.
 */
@Singleton
class ScanEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MediaStoreRepository,
    private val hasher: SimilarFinder,
) {
    fun canFullScan(): Boolean = StorageAccess.hasFileAccess(context) ||
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && StorageAccess.mediaAccess(context) != MediaAccess.None)

    suspend fun scan(full: Boolean, onProgress: (ScanProgress) -> Unit): List<Finding> = withContext(Dispatchers.IO) {
        val findings = ConcurrentHashMap<String, Finding>()
        val scanned = AtomicInteger()
        fun report(phase: ScanPhase) = onProgress(ScanProgress(scanned.get(), findings.size, phase))

        // 1. MediaStore: everything it indexes, including trashed items on API 30+.
        report(ScanPhase.MediaStore)
        val indexed = runCatching { repo.query(null, true, null, 0, trashed = null) }.getOrDefault(emptyList())
        val byPath = HashMap<String, GalleryItem>()
        for (item in indexed) {
            coroutineContext.ensureActive()
            scanned.incrementAndGet()
            item.path?.let { byPath[it] = item }
            val trashed = isTrashed(item)
            val category = if (trashed) FindingCategory.Trash else item.path?.let { classifyPath(rootOf(it), it, null) }
            if (category != null) findings[item.uri.toString()] = mediaFinding(item, category, trashed)
        }
        report(ScanPhase.MediaStore)
        if (!full) return@withContext findings.values.sortedBy { it.category }

        // 2. Walk the volumes: producer lists files, bounded workers sniff and carve them.
        val roots = Volumes.roots(context)
        val skip = ownDirectories()
        val carvedDigests = ConcurrentHashMap.newKeySet<String>()
        val nomediaCache = ConcurrentHashMap<String, Boolean>()
        coroutineScope {
            val files = Channel<Pair<File, File>>(capacity = 256)
            launch {
                for (root in roots) walk(root, skip) { files.send(root to it) }
                files.close()
            }
            repeat(WORKERS) {
                launch {
                    for ((root, file) in files) {
                        ensureActive()
                        scanned.incrementAndGet()
                        if (byPath.containsKey(file.path) || findings.containsKey(file.path)) continue
                        inspect(root, file, nomediaCache, carvedDigests) { findings[it.key] = it }
                        if (scanned.get() % 64 == 0) report(ScanPhase.Files)
                    }
                }
            }
        }
        report(ScanPhase.Files)

        // 3. Orphans: thumbnails and carved images that match no photo in the gallery.
        report(ScanPhase.Orphans)
        val candidates = findings.values.filter { it.category == FindingCategory.Thumbnails || it.category == FindingCategory.Embedded }
        if (candidates.isNotEmpty()) {
            val gallery = hasher.galleryHashes()
            val gate = Semaphore(WORKERS)
            coroutineScope {
                for (f in candidates) launch {
                    gate.withPermit {
                        val hash = hasher.hashStream { open(f.source) } ?: return@withPermit
                        if (gallery.none { PerceptualHash.isSimilar(it, hash) }) findings[f.key] = f.copy(category = FindingCategory.Orphans)
                    }
                }
            }
        }
        report(ScanPhase.Orphans)
        findings.values.sortedWith(compareBy<Finding> { it.category }.thenByDescending { it.dateMs })
    }

    private suspend fun inspect(
        root: File,
        file: File,
        nomediaCache: MutableMap<String, Boolean>,
        carvedDigests: MutableSet<String>,
        emit: (Finding) -> Unit,
    ) {
        val length = file.length()
        if (length < 12) return
        val header = ByteArray(MagicBytes.HEADER_SIZE)
        val n = runCatching { FileInputStream(file).use { it.read(header) } }.getOrDefault(-1)
        if (n <= 0) return
        val kind = MagicBytes.detect(header, n)
        if (kind != null) {
            val category = classifyPath(root, file.path, kind) ?: if (hasNomedia(file.parentFile, root, nomediaCache)) FindingCategory.Hidden else null
            if (category != null) emit(plainFinding(file, category, kind))
            return
        }
        if (length > CARVE_MAX || file.extension.lowercase() in NOT_CARVED) return
        runCatching {
            FileInputStream(file).buffered().use { input ->
                JpegCarver().carve(input) { c ->
                    if (carvedDigests.add(c.sha256)) {
                        emit(
                            Finding(
                                key = "${file.path}#${c.offset}",
                                category = FindingCategory.Embedded,
                                source = FindingSource.Embedded(file.path, c.offset, c.length),
                                name = "${file.name} @ ${c.offset} (${c.width}×${c.height})",
                                location = file.parent.orEmpty(),
                                size = c.length,
                                dateMs = file.lastModified(),
                                mime = MediaKind.Jpeg.mime,
                            ),
                        )
                    }
                }
            }
        }
        coroutineContext.ensureActive()
    }

    /** Category by location and name, or null for ordinary visible media. */
    internal fun classifyPath(root: File?, path: String, kind: MediaKind?): FindingCategory? {
        val relative = root?.let { path.removePrefix(it.path) } ?: path
        val segments = relative.split('/').filter { it.isNotEmpty() }
        val folders = segments.dropLast(1).map { it.lowercase() }
        val name = segments.lastOrNull() ?: return null
        return when {
            name.startsWith(".trashed-") || folders.any { it.contains("trash") || it.contains("recycle") } -> FindingCategory.Trash
            folders.any { it.contains("thumb") || it == "cache" || it == ".cache" || it.endsWith("cache") } -> FindingCategory.Thumbnails
            kind != null && MagicBytes.isDisguised(name, kind) -> FindingCategory.Disguised
            name.startsWith(".") || folders.any { it.startsWith(".") } -> FindingCategory.Hidden
            folders.any { f -> CHAT_APPS.any { f.startsWith(it) } } ||
                (folders.size >= 2 && folders[0] == "android" && (folders[1] == "media" || folders[1] == "data")) -> FindingCategory.AppMedia
            else -> null
        }
    }

    private fun hasNomedia(dir: File?, root: File, cache: MutableMap<String, Boolean>): Boolean {
        if (dir == null || dir.path.length < root.path.length) return false
        return cache.getOrPut(dir.path) { File(dir, ".nomedia").exists() || hasNomedia(dir.parentFile, root, cache) }
    }

    private suspend fun walk(root: File, skip: Set<String>, onFile: suspend (File) -> Unit) {
        val stack = ArrayDeque<File>().apply { add(root) }
        val seen = HashSet<String>()
        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val dir = stack.removeLast()
            val canonical = runCatching { dir.canonicalPath }.getOrNull() ?: continue
            if (!seen.add(canonical) || skip.any { canonical.startsWith(it) }) continue
            val children = dir.listFiles() ?: continue // unreadable (e.g. Android/data on API 30+)
            for (child in children) if (child.isDirectory) stack.add(child) else if (child.isFile) onFile(child)
        }
    }

    /** The app's own folders on every volume: never scanned. */
    private fun ownDirectories(): Set<String> = buildSet {
        (context.getExternalFilesDirs(null) + context.getExternalCacheDirs() + context.externalMediaDirs).filterNotNull().forEach { dir ->
            runCatching { add(dir.parentFile!!.canonicalPath) }
        }
        add(context.filesDir.parentFile!!.canonicalPath)
    }

    private fun rootOf(path: String): File? = Volumes.roots(context).firstOrNull { path.startsWith(it.path + "/") }

    private fun isTrashed(item: GalleryItem) = item.displayName.startsWith(".trashed-") || item.path?.substringAfterLast('/')?.startsWith(".trashed-") == true

    private fun mediaFinding(item: GalleryItem, category: FindingCategory, trashed: Boolean) = Finding(
        key = item.uri.toString(),
        category = category,
        source = FindingSource.Media(item, trashed),
        name = item.displayName,
        location = item.path?.substringBeforeLast('/') ?: item.relativePath.orEmpty(),
        size = item.size,
        dateMs = item.dateModifiedSec * 1000,
        mime = item.mimeType ?: "",
    )

    private fun plainFinding(file: File, category: FindingCategory, kind: MediaKind) = Finding(
        key = file.path,
        category = category,
        source = FindingSource.Plain(file.path),
        name = file.name,
        location = file.parent.orEmpty(),
        size = file.length(),
        dateMs = file.lastModified(),
        mime = kind.mime,
    )

    fun open(source: FindingSource): InputStream? = when (source) {
        is FindingSource.Media -> context.contentResolver.openInputStream(source.item.uri)
        is FindingSource.Plain -> FileInputStream(source.path)
        is FindingSource.Embedded -> RangeInputStream(File(source.path), source.offset, source.length)
    }

    private companion object {
        const val WORKERS = 4
        const val CARVE_MAX = 256L shl 20
        val CHAT_APPS = listOf("whatsapp", "telegram", "signal", "viber", "messenger", "instagram", "snapchat", "wechat", "discord", "threema", "skype", "facebook", "tiktok")
        /** Formats where a carved JPEG is part of a document or archive, not a leftover photo. */
        val NOT_CARVED = setOf("apk", "zip", "jar", "pdf", "epub", "docx", "xlsx", "pptx", "odt", "mp3", "flac", "ogg", "opus", "m4a", "wav", "aac", "mkv", "webm", "avi")
    }
}

/** Reads [length] bytes of [file] starting at [offset]. */
class RangeInputStream(file: File, offset: Long, length: Long) : InputStream() {
    private val raf = java.io.RandomAccessFile(file, "r").apply { seek(offset) }
    private var left = length

    override fun read(): Int = if (left <= 0) -1 else raf.read().also { if (it >= 0) left-- }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (left <= 0) return -1
        val n = raf.read(b, off, minOf(len.toLong(), left).toInt())
        if (n > 0) left -= n
        return n
    }

    override fun close() = raf.close()
}
