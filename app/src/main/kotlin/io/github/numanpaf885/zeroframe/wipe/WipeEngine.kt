package io.github.numanpaf885.zeroframe.wipe

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import io.github.numanpaf885.zeroframe.core.crypto.RandomStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** A volume the wipe can fill: internal storage or an SD card, using the app's own folder on it. */
data class WipeVolume(val id: String, val label: String, val fillDir: File, val removable: Boolean) {
    fun stats(): VolumeStats {
        val dir = fillDir.takeIf { it.exists() } ?: fillDir.parentFile ?: fillDir
        val fs = StatFs(dir.path)
        return VolumeStats(total = fs.totalBytes, free = fs.availableBytes)
    }
}

/**
 * Fills free space with CSPRNG data in large chunked files (fsynced) until only the safety margin is
 * left, then deletes the fill files. Fill files only ever live in the app's own `wipe` folders, and
 * they are deleted on success, cancel and failure alike.
 */
class WipeEngine(private val context: Context) {

    fun volumes(): List<WipeVolume> = buildList {
        add(WipeVolume("internal", internalLabel(), File(context.filesDir, DIR), removable = false))
        val sm = context.getSystemService(StorageManager::class.java)
        context.getExternalFilesDirs(null).drop(1).filterNotNull().forEachIndexed { i, dir ->
            if (Environment.getExternalStorageState(dir) != Environment.MEDIA_MOUNTED) return@forEachIndexed
            val label = runCatching { sm.getStorageVolume(dir)?.getDescription(context) }.getOrNull() ?: "SD ${i + 1}"
            add(WipeVolume("sd$i", label, File(dir, DIR), removable = true))
        }
    }

    /**
     * Runs one wipe. [cap] limits the bytes written (tests). [shouldStop] is polled between chunks
     * (low storage, Android 15 time limit). Returns the bytes written before cleanup.
     */
    suspend fun run(
        volume: WipeVolume,
        cap: Long? = null,
        shouldStop: () -> Boolean = { false },
        onProgress: (written: Long, target: Long) -> Unit = { _, _ -> },
    ): Long = withContext(Dispatchers.IO) {
        val dir = volume.fillDir.apply { mkdirs() }
        var written = 0L
        try {
            val target = WipeMath.bytesToFill(volume.stats(), 0, cap)
            val random = RandomStream()
            val chunk = ByteArray(CHUNK)
            var index = 0
            outer@ while (true) {
                ensureActive()
                if (shouldStop() || WipeMath.bytesToFill(volume.stats(), written, cap) <= 0) break
                FileOutputStream(File(dir, "fill_${index++}.bin")).use { out ->
                    var inFile = 0L
                    while (inFile < FILE_SIZE) {
                        ensureActive()
                        val allowed = WipeMath.bytesToFill(volume.stats(), written, cap)
                        if (allowed <= 0 || shouldStop()) break
                        val n = minOf(CHUNK.toLong(), allowed, FILE_SIZE - inFile).toInt()
                        random.fill(chunk, n)
                        out.write(chunk, 0, n)
                        inFile += n
                        written += n
                        onProgress(written, target)
                    }
                    out.flush()
                    out.fd.sync()
                }
            }
            written
        } finally {
            cleanup(dir)
        }
    }

    /** Deletes leftover fill files on every volume (e.g. after a crash). */
    fun cleanupAll() = volumes().forEach { cleanup(it.fillDir) }

    private fun cleanup(dir: File) {
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
    }

    private fun internalLabel(): String = context.getString(io.github.numanpaf885.zeroframe.R.string.wipe_internal)

    companion object {
        const val DIR = "wipe"
        private const val CHUNK = 4 shl 20 // 4 MiB writes
        private const val FILE_SIZE = 512L shl 20 // 512 MiB per fill file
    }
}
