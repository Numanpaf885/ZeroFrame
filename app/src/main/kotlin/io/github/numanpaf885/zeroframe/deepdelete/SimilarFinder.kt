package io.github.numanpaf885.zeroframe.deepdelete

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.numanpaf885.zeroframe.core.db.HashDao
import io.github.numanpaf885.zeroframe.core.db.HashEntry
import io.github.numanpaf885.zeroframe.core.media.PerceptualHash
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds visually similar copies (resized, recompressed, re-shared) of photos with a 64-bit dHash.
 * Hashes are cached in Room, keyed by (uri, size, date modified).
 */
@Singleton
class SimilarFinder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MediaStoreRepository,
    private val dao: HashDao,
) {
    suspend fun findSimilar(
        targets: List<GalleryItem>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<GalleryItem> = withContext(Dispatchers.IO) {
        val targetHashes = targets.filter { !it.isVideo }.mapNotNull { hashOf(it) }
        if (targetHashes.isEmpty()) return@withContext emptyList()
        val targetIds = targets.map { it.id }.toSet()
        val candidates = repo.query(bucketId = null, newestFirst = true, limit = null, offset = 0)
            .filter { !it.isVideo && it.id !in targetIds }
        val done = AtomicInteger()
        val gate = Semaphore(PARALLELISM)
        coroutineScope {
            candidates.map { item ->
                async {
                    gate.withPermit {
                        val hash = hashOf(item)
                        onProgress(done.incrementAndGet(), candidates.size)
                        item.takeIf { hash != null && targetHashes.any { PerceptualHash.isSimilar(it, hash) } }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    suspend fun hashOf(item: GalleryItem): Long? {
        val key = item.uri.toString()
        dao.get(key, item.size, item.dateModifiedSec)?.let { return it }
        val resolver = context.contentResolver
        val hash = hashStream { resolver.openInputStream(item.uri) } ?: return null
        dao.put(HashEntry(key, item.size, item.dateModifiedSec, hash))
        return hash
    }

    /** Hashes of every photo currently in the gallery (cached after the first run). */
    suspend fun galleryHashes(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): List<Long> = withContext(Dispatchers.IO) {
        val photos = repo.query(bucketId = null, newestFirst = true, limit = null, offset = 0).filter { !it.isVideo }
        val done = AtomicInteger()
        val gate = Semaphore(PARALLELISM)
        coroutineScope {
            photos.map { item ->
                async { gate.withPermit { hashOf(item).also { onProgress(done.incrementAndGet(), photos.size) } } }
            }.awaitAll().filterNotNull()
        }
    }

    /**
     * Decodes a small bitmap from [open] (in memory only) and hashes it. Deliberately not
     * ContentResolver.loadThumbnail(): that would make Android write a new thumbnail copy.
     */
    fun hashStream(open: () -> InputStream?): Long? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MIN_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val rotation = runCatching { open()?.use { rotationDegrees(ExifInterface(it)) } }.getOrNull() ?: 0
        if (rotation != 0) {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation.toFloat()) }, false)
            if (rotated !== bitmap) bitmap.recycle()
            bitmap = rotated
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        PerceptualHash.dHash(pixels, bitmap.width, bitmap.height).also { bitmap.recycle() }
    }.getOrNull()

    private fun rotationDegrees(exif: ExifInterface): Int =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
            else -> 0
        }

    internal companion object {
        const val PARALLELISM = 4
        const val MIN_SIDE = 64
    }
}
