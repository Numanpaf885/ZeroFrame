package io.github.numanpaf885.zeroframe.wipe

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface WipeStatus {
    data object Idle : WipeStatus
    data class Running(val volumeLabel: String, val written: Long, val target: Long) : WipeStatus
    data class Finished(val written: Long, val reason: StopReason) : WipeStatus
}

enum class StopReason { Done, Cancelled, LowStorage, TimeLimit, Failed }

/** Shared between the foreground service and the UI (same process). */
object WipeState {
    private val _status = MutableStateFlow<WipeStatus>(WipeStatus.Idle)
    val status: StateFlow<WipeStatus> = _status.asStateFlow()

    fun set(status: WipeStatus) {
        _status.value = status
    }
}
