package io.github.numanpaf885.zeroframe.scanner

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.numanpaf885.zeroframe.core.db.IgnoredDao
import io.github.numanpaf885.zeroframe.core.db.IgnoredFinding
import io.github.numanpaf885.zeroframe.deepdelete.DeepDeleteReport
import io.github.numanpaf885.zeroframe.deepdelete.DeepDeleter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ScanUi {
    data object Idle : ScanUi
    data class Scanning(val full: Boolean, val progress: ScanProgress) : ScanUi
    data class Results(val full: Boolean, val findings: List<Finding>) : ScanUi
    data object Working : ScanUi
    data class Report(val reports: List<DeepDeleteReport>) : ScanUi
}

sealed interface ScanEvent {
    data class Recovered(val copied: Int, val restored: Int, val failed: Int) : ScanEvent
    data class Ignored(val count: Int) : ScanEvent
}

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val engine: ScanEngine,
    private val recoverer: Recoverer,
    private val deleter: DeepDeleter,
    private val ignoredDao: IgnoredDao,
) : ViewModel() {
    private val _ui = MutableStateFlow<ScanUi>(ScanUi.Idle)
    val ui: StateFlow<ScanUi> = _ui.asStateFlow()

    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    private val _consent = MutableStateFlow<IntentSender?>(null)
    val consent: StateFlow<IntentSender?> = _consent.asStateFlow()
    private var consentResult: CompletableDeferred<Boolean>? = null

    private val _events = Channel<ScanEvent>(Channel.BUFFERED)
    val events: Flow<ScanEvent> = _events.receiveAsFlow()

    private var job: Job? = null
    private var lastFull = false

    fun canFullScan() = engine.canFullScan()

    fun scan(full: Boolean) {
        job?.cancel()
        lastFull = full
        _selection.value = emptySet()
        _ui.value = ScanUi.Scanning(full, ScanProgress(0, 0, ScanPhase.MediaStore))
        job = viewModelScope.launch {
            val ignored = runCatching { ignoredDao.all().toSet() }.getOrDefault(emptySet())
            val findings = engine.scan(full) { p -> _ui.value = ScanUi.Scanning(full, p) }
            _ui.value = ScanUi.Results(full, findings.filter { it.key !in ignored })
        }
    }

    fun cancel() {
        job?.cancel()
        _ui.value = ScanUi.Idle
    }

    fun backToIdle() {
        _selection.value = emptySet()
        _ui.value = ScanUi.Idle
    }

    fun toggle(key: String) = _selection.update { if (key in it) it - key else it + key }

    fun toggleAll(keys: List<String>) = _selection.update { sel ->
        if (keys.all { it in sel }) sel - keys.toSet() else sel + keys
    }

    private fun selected(): List<Finding> {
        val results = _ui.value as? ScanUi.Results ?: return emptyList()
        return results.findings.filter { it.key in _selection.value }
    }

    fun selectedFindings(): List<Finding> = selected()

    fun recover() {
        val chosen = selected()
        if (chosen.isEmpty()) return
        viewModelScope.launch {
            var restored = 0
            recoverer.untrashRequest(chosen)?.let { sender ->
                if (askConsent(sender)) restored = chosen.count { (it.source as? FindingSource.Media)?.trashed == true }
            }
            val toCopy = chosen.filter { (it.source as? FindingSource.Media)?.trashed != true }
            var copied = 0
            var failed = 0
            for (f in toCopy) if (recoverer.copy(f)) copied++ else failed++
            _selection.value = emptySet()
            _events.trySend(ScanEvent.Recovered(copied, restored, failed))
        }
    }

    fun ignore() {
        val chosen = selected()
        if (chosen.isEmpty()) return
        viewModelScope.launch {
            ignoredDao.add(chosen.map { IgnoredFinding(it.key) })
            val keys = chosen.map { it.key }.toSet()
            _ui.update { if (it is ScanUi.Results) it.copy(findings = it.findings.filter { f -> f.key !in keys }) else it }
            _selection.value = emptySet()
            _events.trySend(ScanEvent.Ignored(chosen.size))
        }
    }

    fun deepDelete() {
        val chosen = selected()
        if (chosen.isEmpty()) return
        _ui.value = ScanUi.Working
        viewModelScope.launch {
            val media = chosen.mapNotNull { (it.source as? FindingSource.Media)?.item }
            val reports = buildList {
                if (media.isNotEmpty()) addAll(deleter.deepDelete(media, requestConsent = ::askConsent))
                for (f in chosen) when (val s = f.source) {
                    is FindingSource.Plain -> add(deleter.deepDeleteFile(s.path))
                    is FindingSource.Embedded -> add(deleter.overwriteEmbedded(s.path, s.offset, s.length, f.name))
                    is FindingSource.Media -> Unit
                }
            }
            _selection.value = emptySet()
            _ui.value = ScanUi.Report(reports)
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

    fun rescan() = scan(lastFull)
}
