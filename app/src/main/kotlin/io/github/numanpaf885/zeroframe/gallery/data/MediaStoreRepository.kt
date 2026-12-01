package io.github.numanpaf885.zeroframe.gallery.data

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Normal (non-deep) delete result. */
sealed interface DeleteOutcome {
    /** The system must confirm; launch [intentSender], then call delete again with [remaining] if accepted. */
    data class NeedsConsent(
        val intentSender: IntentSender,
        val remaining: List<Uri>,
        val trashed: Boolean,
        val deletedSoFar: Int = 0,
        val failedSoFar: Int = 0,
    ) : DeleteOutcome
    data class Done(val deleted: Int, val failed: Int) : DeleteOutcome
}

/**
 * Reads images and videos from MediaStore on every storage volume ("external" is the union of all
 * external volumes on API 29+, and covers mounted SD cards on older releases too).
 */
@Singleton
class MediaStoreRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver: ContentResolver = context.contentResolver

    /** Paged images + videos, optionally limited to one album. Placeholders let the viewer jump to any index. */
    fun pager(bucketId: Long?, newestFirst: Boolean, initialIndex: Int = 0): Pair<Flow<PagingData<GalleryItem>>, () -> Unit> {
        val factory = InvalidatingPagingSourceFactory { MediaPagingSource(this, bucketId, newestFirst) }
        val flow = Pager(
            config = PagingConfig(pageSize = PAGE, initialLoadSize = PAGE, enablePlaceholders = true, jumpThreshold = PAGE * 3),
            initialKey = initialIndex / PAGE,
            pagingSourceFactory = factory,
        ).flow
        return flow to { factory.invalidate() }
    }

    /** Emits whenever any media on the device changes. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(FILES_URI, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    suspend fun albums(): List<Album> = withContext(Dispatchers.IO) {
        val byBucket = LinkedHashMap<Long, Pair<GalleryItem, Int>>()
        query(bucketId = null, newestFirst = true, limit = null, offset = 0).forEach { item ->
            val key = item.bucketId ?: return@forEach
            val previous = byBucket[key]
            byBucket[key] = (previous?.first ?: item) to ((previous?.second ?: 0) + 1)
        }
        byBucket.map { (id, v) -> Album(id, v.first.bucketName ?: "?", v.second, v.first) }
    }

    fun count(bucketId: Long?): Int {
        val (selection, args) = selection(bucketId)
        return resolver.query(FILES_URI, arrayOf(FileColumns._ID), selection, args, null)?.use { it.count } ?: 0
    }

    /**
     * [trashed] (API 30+): `false` = normal items only, `true` = only items in the system trash,
     * `null` = both. Below API 30 there is no MediaStore trash and the flag is ignored.
     */
    fun query(bucketId: Long?, newestFirst: Boolean, limit: Int?, offset: Int, trashed: Boolean? = false): List<GalleryItem> {
        val (selection, args) = selection(bucketId)
        val dir = if (newestFirst) "DESC" else "ASC"
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bundle = Bundle().apply {
                when (trashed) {
                    true -> putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                    null -> putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                    false -> Unit
                }
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${FileColumns.DATE_ADDED} $dir, ${FileColumns._ID} $dir")
                if (limit != null) {
                    putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                    putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
                }
            }
            resolver.query(FILES_URI, projection, bundle, null)
        } else {
            val page = if (limit != null) " LIMIT $limit OFFSET $offset" else ""
            resolver.query(FILES_URI, projection, selection, args, "${FileColumns.DATE_ADDED} $dir, ${FileColumns._ID} $dir$page")
        }
        return cursor?.use { c -> buildList { while (c.moveToNext()) add(read(c)) } } ?: emptyList()
    }

    /** Looks up one item by id, including items in the system trash (API 30+). */
    fun item(id: Long): GalleryItem? {
        val selection = "${FileColumns._ID} = ?"
        val args = arrayOf(id.toString())
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            resolver.query(
                FILES_URI,
                projection,
                Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
                },
                null,
            )
        } else {
            resolver.query(FILES_URI, projection, selection, args, null)
        }
        return cursor?.use { c -> if (c.moveToFirst()) read(c) else null }
    }

    /**
     * Normal delete. API 30+: moves to the system trash (the system asks the user).
     * API 29: deletes, asking for consent per item when another app owns it.
     * API 24–28: deletes directly (WRITE_EXTERNAL_STORAGE).
     */
    suspend fun delete(uris: List<Uri>): DeleteOutcome = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext DeleteOutcome.Done(0, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = MediaStore.createTrashRequest(resolver, uris, true)
            return@withContext DeleteOutcome.NeedsConsent(request.intentSender, emptyList(), trashed = true)
        }
        var deleted = 0
        var failed = 0
        uris.forEachIndexed { index, uri ->
            try {
                if (resolver.delete(uri, null, null) > 0) deleted++ else failed++
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    return@withContext DeleteOutcome.NeedsConsent(
                        e.userAction.actionIntent.intentSender,
                        uris.subList(index, uris.size).toList(),
                        trashed = false,
                        deletedSoFar = deleted,
                        failedSoFar = failed,
                    )
                }
                failed++
            }
        }
        DeleteOutcome.Done(deleted, failed)
    }

    private fun selection(bucketId: Long?): Pair<String, Array<String>> {
        val types = "(${FileColumns.MEDIA_TYPE} = ${FileColumns.MEDIA_TYPE_IMAGE} OR " +
            "${FileColumns.MEDIA_TYPE} = ${FileColumns.MEDIA_TYPE_VIDEO})"
        return if (bucketId == null) types to emptyArray() else "$types AND $BUCKET_ID = ?" to arrayOf(bucketId.toString())
    }

    private fun read(c: Cursor): GalleryItem {
        val id = c.getLong(0)
        val isVideo = c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO
        val base = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return GalleryItem(
            id = id,
            uri = ContentUris.withAppendedId(base, id),
            isVideo = isVideo,
            displayName = c.getString(2) ?: "",
            mimeType = c.getString(3),
            size = c.getLong(4),
            dateAddedSec = c.getLong(5),
            dateModifiedSec = c.getLong(6),
            width = c.getInt(7),
            height = c.getInt(8),
            durationMs = c.getLong(9),
            bucketId = if (c.isNull(10)) null else c.getLong(10),
            bucketName = c.getString(11),
            path = c.getString(12),
            relativePath = if (c.columnCount > 13) c.getString(13) else null,
            volumeName = if (c.columnCount > 14) c.getString(14) else null,
        )
    }

    companion object {
        const val PAGE = 90
        val FILES_URI: Uri = MediaStore.Files.getContentUri("external")

        // Literal names: these columns exist in the files table on every supported release.
        private const val BUCKET_ID = "bucket_id"
        private val projection: Array<String> = buildList {
            add(FileColumns._ID)
            add(FileColumns.MEDIA_TYPE)
            add(FileColumns.DISPLAY_NAME)
            add(FileColumns.MIME_TYPE)
            add(FileColumns.SIZE)
            add(FileColumns.DATE_ADDED)
            add(FileColumns.DATE_MODIFIED)
            add(FileColumns.WIDTH)
            add(FileColumns.HEIGHT)
            add("duration")
            add(BUCKET_ID)
            add("bucket_display_name")
            add("_data")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(FileColumns.RELATIVE_PATH)
                add(FileColumns.VOLUME_NAME)
            }
        }.toTypedArray()
    }
}

/** Page index keys over a fixed page size; reports item counts so placeholders and jumps work. */
private class MediaPagingSource(
    private val repo: MediaStoreRepository,
    private val bucketId: Long?,
    private val newestFirst: Boolean,
) : PagingSource<Int, GalleryItem>() {
    override val jumpingSupported = true

    // One COUNT per refresh (a new source is created on every invalidation), not one per page.
    private val total by lazy { repo.count(bucketId) }

    override fun getRefreshKey(state: PagingState<Int, GalleryItem>): Int? =
        state.anchorPosition?.let { it / MediaStoreRepository.PAGE }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, GalleryItem> = withContext(Dispatchers.IO) {
        try {
            val lastPage = if (total == 0) 0 else (total - 1) / MediaStoreRepository.PAGE
            val page = (params.key ?: 0).coerceIn(0, lastPage)
            val offset = page * MediaStoreRepository.PAGE
            val items = repo.query(bucketId, newestFirst, MediaStoreRepository.PAGE, offset)
            LoadResult.Page(
                data = items,
                prevKey = if (page == 0) null else page - 1,
                nextKey = if (page >= lastPage) null else page + 1,
                itemsBefore = offset,
                itemsAfter = (total - offset - items.size).coerceAtLeast(0),
            )
        } catch (e: SecurityException) {
            LoadResult.Error(e)
        }
    }
}
