package io.github.numanpaf885.zeroframe.core.media

import android.content.Context
import android.os.Environment
import java.io.File

/** Roots of every mounted shared-storage volume (internal storage and SD cards). */
object Volumes {
    fun roots(context: Context): List<File> =
        context.getExternalFilesDirs(null).filterNotNull().mapNotNull { dir ->
            dir.absolutePath.substringBefore("/Android/", "").takeIf { it.isNotEmpty() }?.let(::File)
        }.ifEmpty { listOf(Environment.getExternalStorageDirectory()) }.distinct()
}
