package io.github.numanpaf885.zeroframe.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class VaultEvent { Unavailable, Destroyed, Saved, CaptureFailed }

@HiltViewModel
class VaultViewModel @Inject constructor(val vault: Vault) : ViewModel() {
    val unlocked: StateFlow<Boolean> = vault.unlocked
    val entries: StateFlow<List<VaultEntry>> = vault.entries

    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    private val _events = Channel<VaultEvent>(Channel.BUFFERED)
    val events: Flow<VaultEvent> = _events.receiveAsFlow()

    fun onAuthenticated() {
        viewModelScope.launch {
            runCatching { vault.unlock() }.onFailure { _events.trySend(VaultEvent.Unavailable) }
        }
    }

    fun lock() {
        _selection.value = emptySet()
        vault.lock()
    }

    fun toggle(id: String) = _selection.update { if (id in it) it - id else it + id }
    fun clearSelection() { _selection.value = emptySet() }

    fun deleteSelected() {
        val chosen = entries.value.filter { it.id in _selection.value }
        _selection.value = emptySet()
        viewModelScope.launch { vault.delete(chosen) }
    }

    fun destroy() {
        viewModelScope.launch {
            vault.destroy()
            vault.lock()
            _events.trySend(VaultEvent.Destroyed)
        }
    }

    fun saveCapture(jpeg: ByteArray) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val name = "IMG_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date(now)) + ".jpg"
            runCatching { vault.addBytes(jpeg, name, "image/jpeg", now) }
                .onSuccess { _events.trySend(VaultEvent.Saved) }
                .onFailure { _events.trySend(VaultEvent.CaptureFailed) }
        }
    }

    fun captureFailed() {
        _events.trySend(VaultEvent.CaptureFailed)
    }
}
