package io.github.numanpaf885.zeroframe.vault

import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * Crash-safe replacement of a small file: write `<name>.tmp`, fsync it, rename it over the target,
 * then fsync the directory. A crash leaves either the old or the new file, never a mix; a stray
 * `.tmp` from an interrupted write is discarded by [recover].
 */
object AtomicFiles {
    fun write(target: File, data: ByteArray) {
        val tmp = tmpOf(target)
        FileOutputStream(tmp).use { out ->
            out.write(data)
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("rename failed: $tmp -> $target")
        }
        syncDirectory(target.parentFile)
    }

    /** Call before reading [target]: drops a half-written temporary file. */
    fun recover(target: File) {
        tmpOf(target).delete()
    }

    fun tmpOf(target: File) = File(target.parentFile, target.name + ".tmp")

    private fun syncDirectory(dir: File?) {
        if (dir == null) return
        // Makes the rename itself durable (java.nio.file needs API 26). Best effort: not every file
        // system allows opening a directory, and the renamed file's own data is already synced.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) } }
        }
    }
}
