package io.github.numanpaf885.zeroframe.deepdelete

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DeepDeleteUi {
    data class FindingSimilar(val done: Int, val total: Int) : DeepDeleteUi
    data class Review(val targets: List<GalleryItem>, val similar: List<GalleryItem>) : DeepDeleteUi
    data class Running(val done: Int, val total: Int) : DeepDeleteUi
    data class Finished(val reports: List<DeepDeleteReport>) : DeepDeleteUi
}

@HiltViewModel
class DeepDeleteViewModel @Inject constructor(
    session: DeepDeleteSession,
    private val finder: SimilarFinder,
    private val deleter: DeepDeleter,
) : ViewModel() {
    private val targets = session.items.also { session.items = emptyList() }

    private val _ui = MutableStateFlow<DeepDeleteUi>(DeepDeleteUi.FindingSimilar(0, 0))
    val ui: StateFlow<DeepDeleteUi> = _ui.asStateFlow()

    /** Similar copies the user chose to include. Nothing is included unless the user picks it. */
    private val _chosen = MutableStateFlow<Set<Long>>(emptySet())
    val chosen: StateFlow<Set<Long>> = _chosen.asStateFlow()

    private val _consent = MutableStateFlow<IntentSender?>(null)
    val consent: StateFlow<IntentSender?> = _consent.asStateFlow()
    private var consentResult: CompletableDeferred<Boolean>? = null

    init {
        viewModelScope.launch {
            val similar = runCatching {
                finder.findSimilar(targets) { done, total -> _ui.value = DeepDeleteUi.FindingSimilar(done, total) }
            }.getOrDefault(emptyList())
            _ui.value = DeepDeleteUi.Review(targets, similar)
        }
    }

    fun toggle(item: GalleryItem) = _chosen.update { if (item.id in it) it - item.id else it + item.id }

    fun selectedCount(): Int = targets.size + _chosen.value.size

    fun start() {
        val review = _ui.value as? DeepDeleteUi.Review ?: return
        val all = review.targets + review.similar.filter { it.id in _chosen.value }
        _ui.value = DeepDeleteUi.Running(0, all.size)
        viewModelScope.launch {
            val reports = deleter.deepDelete(all, requestConsent = ::askConsent) { done ->
                _ui.value = DeepDeleteUi.Running(done, all.size)
            }
            _ui.value = DeepDeleteUi.Finished(reports)
        }
    }

    private suspend fun askConsent(sender: IntentSender): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        consentResult = deferred
        _consent.value = sender
        return deferred.await()
    }

    fun onConsentResult(granted: Boolean) {
        _consent.value = null
        consentResult?.complete(granted)
        consentResult = null
    }
}
