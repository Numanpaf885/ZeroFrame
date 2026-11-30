package io.github.numanpaf885.zeroframe.scanner

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recover: items in the MediaStore trash are restored (API 30+, the system asks). Everything else is
 * copied into Pictures/ZeroFrame/Recovered via MediaStore; the original is left untouched.
 */
@Singleton
class Recoverer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: ScanEngine,
) {
    fun untrashRequest(findings: List<Finding>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = findings.mapNotNull { (it.source as? FindingSource.Media)?.takeIf { m -> m.trashed }?.item?.uri }
        if (uris.isEmpty()) return null
        return MediaStore.createTrashRequest(context.contentResolver, uris, false).intentSender
    }

    /** Copies one finding; returns true when the copy was written completely. */
    suspend fun copy(finding: Finding): Boolean = withContext(Dispatchers.IO) {
        val mime = finding.mime.ifEmpty { MediaKind.Jpeg.mime }
        val ext = MediaKind.entries.firstOrNull { it.mime == mime }?.defaultExtension ?: "jpg"
        val base = finding.name.substringBeforeLast('.').removePrefix(".")
            .map { if (it.isLetterOrDigit() || it in "-_") it else '_' }.joinToString("").take(60).ifBlank { "recovered" }
        val name = "${base}_recovered.$ext"
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) copyQ(finding, name, mime) else copyLegacy(finding, name, mime)
        }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun copyQ(finding: Finding, name: String, mime: String): Boolean {
        val resolver = context.contentResolver
        val collection = if (mime.startsWith("video/")) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return false
        val ok = runCatching {
            resolver.openOutputStream(uri)!!.use { out -> engine.open(finding.source)!!.use { it.copyTo(out) } }
        }.isSuccess
        if (!ok) {
            resolver.delete(uri, null, null)
            return false
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return true
    }

    private fun copyLegacy(finding: Finding, name: String, mime: String): Boolean {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), FOLDER).apply { mkdirs() }
        var target = File(dir, name)
        var i = 1
        while (target.exists()) target = File(dir, name.substringBeforeLast('.') + "_${i++}." + name.substringAfterLast('.'))
        val ok = runCatching { target.outputStream().use { out -> engine.open(finding.source)!!.use { it.copyTo(out) } } }.isSuccess
        if (!ok) {
            target.delete()
            return false
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mime), null)
        return true
    }

    companion object {
        const val FOLDER = "ZeroFrame/Recovered"
    }
}
