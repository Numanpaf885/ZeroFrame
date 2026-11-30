package io.github.numanpaf885.zeroframe.gallery

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.numanpaf885.zeroframe.core.permissions.MediaAccess
import io.github.numanpaf885.zeroframe.deepdelete.DeepDeleteSession
import io.github.numanpaf885.zeroframe.vault.Vault
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.gallery.data.Album
import io.github.numanpaf885.zeroframe.gallery.data.DeleteOutcome
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface GalleryEvent {
    data class Deleted(val count: Int, val failed: Int) : GalleryEvent
    data class Trashed(val count: Int) : GalleryEvent
    data class Imported(val count: Int, val failed: Int) : GalleryEvent
}

/** Backs the photo grid, album grids and the full-screen viewer (nav args: bucket, newest, index). */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class GalleryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MediaStoreRepository,
    private val deepDeleteSession: DeepDeleteSession,
    private val vault: Vault,
    savedState: SavedStateHandle,
) : ViewModel() {
    val bucketId: Long? = savedState.get<String>(ARG_BUCKET)?.toLongOrNull()
    val initialIndex: Int = savedState.get<String>(ARG_INDEX)?.toIntOrNull() ?: 0

    private val _newestFirst = MutableStateFlow(savedState.get<String>(ARG_NEWEST)?.toBooleanStrictOrNull() ?: true)
    val newestFirst: StateFlow<Boolean> = _newestFirst.asStateFlow()

    private val _access = MutableStateFlow(StorageAccess.mediaAccess(context))
    val access: StateFlow<MediaAccess> = _access.asStateFlow()

    private var invalidate: () -> Unit = {}
    val items: Flow<PagingData<GalleryItem>> = _newestFirst.flatMapLatest { newest ->
        val (flow, inv) = repo.pager(bucketId, newest, initialIndex)
        invalidate = inv
        flow
    }.cachedIn(viewModelScope)

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    private val _selection = MutableStateFlow<Map<Long, GalleryItem>>(emptyMap())
    val selection: StateFlow<Map<Long, GalleryItem>> = _selection.asStateFlow()

    /** A system consent dialog the UI must launch (trash request, or API 29 per-item consent). */
    private val _consent = MutableStateFlow<DeleteOutcome.NeedsConsent?>(null)
    val consent: StateFlow<DeleteOutcome.NeedsConsent?> = _consent.asStateFlow()
    private var pendingCount = 0
    private var deletedSoFar = 0
    private var failedSoFar = 0

    private val _events = Channel<GalleryEvent>(Channel.BUFFERED)
    val events: Flow<GalleryEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch { repo.changes().debounce(400).collect { reload() } }
        reload()
    }

    /** Re-reads permission state (e.g. on resume) and the media list. */
    fun reload() {
        _access.value = StorageAccess.mediaAccess(context)
        invalidate()
        if (bucketId == null) viewModelScope.launch { _albums.value = runCatching { repo.albums() }.getOrDefault(emptyList()) }
    }

    fun toggleSort() = _newestFirst.update { !it }

    fun toggleSelection(item: GalleryItem) = _selection.update { if (item.id in it) it - item.id else it + (item.id to item) }
    fun clearSelection() { _selection.value = emptyMap() }

    fun delete(items: List<GalleryItem>) {
        pendingCount = items.size
        deletedSoFar = 0
        failedSoFar = 0
        viewModelScope.launch { handle(repo.delete(items.map { it.uri })) }
    }

    private val _importing = MutableStateFlow<Pair<Int, Int>?>(null)
    /** (done, total) while items are being encrypted into the vault. */
    val importing: StateFlow<Pair<Int, Int>?> = _importing.asStateFlow()

    /** Encrypts [items] into the vault, then offers the originals (and similar copies) for deep delete. */
    fun importToVault(items: List<GalleryItem>) {
        viewModelScope.launch {
            val imported = mutableListOf<GalleryItem>()
            items.forEachIndexed { i, item ->
                _importing.value = i to items.size
                runCatching {
                    vault.addFrom(item.uri, item.displayName, item.mimeType ?: "application/octet-stream", item.dateModifiedSec * 1000)
                }.onSuccess { imported += item }
            }
            _importing.value = null
            if (imported.isNotEmpty()) prepareDeepDelete(imported) else clearSelection()
            _events.trySend(GalleryEvent.Imported(imported.size, items.size - imported.size))
        }
    }

    /** Hands [items] to the deep delete screen. */
    fun prepareDeepDelete(items: List<GalleryItem>) {
        deepDeleteSession.items = items
        clearSelection()
    }

    fun onConsentResult(accepted: Boolean) {
        val request = _consent.value ?: return
        _consent.value = null
        when {
            !accepted -> if (!request.trashed) {
                // Declined on API 29: the declined item and the ones after it stay untouched.
                _events.trySend(GalleryEvent.Deleted(deletedSoFar, failedSoFar + request.remaining.size))
                clearSelection()
            }
            request.trashed -> { _events.trySend(GalleryEvent.Trashed(pendingCount)); clearSelection() }
            else -> viewModelScope.launch { handle(repo.delete(request.remaining)) }
        }
    }

    private fun handle(outcome: DeleteOutcome) {
        when (outcome) {
            is DeleteOutcome.NeedsConsent -> {
                deletedSoFar += outcome.deletedSoFar
                failedSoFar += outcome.failedSoFar
                _consent.value = outcome
            }
            is DeleteOutcome.Done -> {
                _events.trySend(GalleryEvent.Deleted(deletedSoFar + outcome.deleted, failedSoFar + outcome.failed))
                clearSelection()
            }
        }
    }

    companion object {
        const val ARG_BUCKET = "bucket"
        const val ARG_INDEX = "index"
        const val ARG_NEWEST = "newest"
    }
}
