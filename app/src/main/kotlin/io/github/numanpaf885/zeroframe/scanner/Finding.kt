package io.github.numanpaf885.zeroframe.scanner

import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem

enum class FindingCategory { Trash, Thumbnails, Hidden, AppMedia, Disguised, Embedded, Orphans }

/** Where a finding's bytes live. */
sealed interface FindingSource {
    /** A MediaStore row (possibly in the system trash). */
    data class Media(val item: GalleryItem, val trashed: Boolean) : FindingSource

    /** A file MediaStore doesn't index (hidden folders, caches, disguised files…). */
    data class Plain(val path: String) : FindingSource

    /** A JPEG carved out of [length] bytes at [offset] inside the file at [path]. */
    data class Embedded(val path: String, val offset: Long, val length: Long) : FindingSource
}

data class Finding(
    /** Stable identity, also used to remember "Ignore". */
    val key: String,
    val category: FindingCategory,
    val source: FindingSource,
    val name: String,
    val location: String,
    val size: Long,
    val dateMs: Long,
    val mime: String,
) {
    /** Thumbnails and carved images are usually small: recovering them gives a low-resolution copy. */
    val lowResolution: Boolean
        get() = category == FindingCategory.Thumbnails || category == FindingCategory.Embedded || category == FindingCategory.Orphans
}
