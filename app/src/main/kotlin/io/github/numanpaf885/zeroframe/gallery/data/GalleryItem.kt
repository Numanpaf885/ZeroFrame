package io.github.numanpaf885.zeroframe.gallery.data

import android.net.Uri
import androidx.compose.runtime.Immutable

/** One image or video row from MediaStore. Immutable, so Compose can skip unchanged thumbnails. */
@Immutable
data class GalleryItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val displayName: String,
    val mimeType: String?,
    val size: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val bucketId: Long?,
    val bucketName: String?,
    /** Absolute path (MediaStore `_data`); may be null or unreadable on API 29+. */
    val path: String?,
    /** API 29+ only. */
    val relativePath: String?,
    /** API 29+ only, e.g. "external_primary" or an SD card id. */
    val volumeName: String?,
)

@Immutable
data class Album(val bucketId: Long, val name: String, val count: Int, val cover: GalleryItem)
