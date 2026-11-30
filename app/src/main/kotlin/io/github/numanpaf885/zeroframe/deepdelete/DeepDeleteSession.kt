package io.github.numanpaf885.zeroframe.deepdelete

import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import javax.inject.Inject
import javax.inject.Singleton

/** Hands the user's selection from the gallery (or scanner, vault import) to the deep delete screen. */
@Singleton
class DeepDeleteSession @Inject constructor() {
    @Volatile
    var items: List<GalleryItem> = emptyList()
}
