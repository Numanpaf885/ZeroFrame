package io.github.numanpaf885.zeroframe

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File

/** Creates and removes test-only images in Pictures/ZeroFrameTest. Never touches other files. */
object TestMedia {
    const val FOLDER = "ZeroFrameTest"

    data class Created(val uri: Uri, val id: Long, val bytes: ByteArray)

    fun jpeg(width: Int = 320, height: Int = 240, color: Int = Color.rgb(200, 60, 40)): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        // A diagonal so the image isn't uniform (useful for perceptual-hash tests).
        for (i in 0 until minOf(width, height)) bitmap.setPixel(i, i, Color.WHITE)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    fun createImage(context: Context, name: String, bytes: ByteArray = jpeg()): Created {
        val resolver = context.contentResolver
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            resolver.openOutputStream(uri)!!.use { it.write(bytes) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), FOLDER).apply { mkdirs() }
            val file = File(dir, name).apply { writeBytes(bytes) }
            val values = ContentValues().apply {
                @Suppress("DEPRECATION")
                put(MediaStore.MediaColumns.DATA, file.absolutePath)
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.SIZE, bytes.size.toLong())
            }
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        }
        return Created(uri, ContentUris.parseId(uri), bytes)
    }

    /** Removes leftovers of earlier test runs (only our own test folder). */
    fun cleanUp(context: Context) {
        val resolver = context.contentResolver
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("%$FOLDER%")
        } else {
            @Suppress("DEPRECATION")
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/$FOLDER/%")
        }
        runCatching { resolver.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, selection.first, selection.second) }
        @Suppress("DEPRECATION")
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), FOLDER).takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q }
            ?.deleteRecursively()
    }
}
