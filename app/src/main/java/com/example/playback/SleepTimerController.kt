package com.example.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SleepTimerController(
    private val scope: CoroutineScope,
    private val onStateChanged: (SleepTimerState) -> Unit,
    private val onTimerExpiredFadeOut: () -> Unit
) {
    private var countdownJob: Job? = null

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    val currentOption: SleepTimerOption
        get() = _state.value.option

    fun setTimer(option: SleepTimerOption) {
        countdownJob?.cancel()
        countdownJob = null

        val minutes = option.durationMinutes
        if (option == SleepTimerOption.OFF) {
            publish(SleepTimerState())
            return
        }

        if (minutes == null) {
            // End of current tape mode: triggers cleanly at the end of the active cassette
            publish(SleepTimerState(option = SleepTimerOption.END_OF_TAPE, remainingMs = 0L))
            return
        }

        val initialMs = minutes * 60_000L
        publish(SleepTimerState(option = option, remainingMs = initialMs))
        countdownJob = scope.launch {
            var remaining = initialMs
            while (isActive && remaining > 0L) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                if (remaining > 0L) {
                    publish(SleepTimerState(option = option, remainingMs = remaining))
                }
            }
            if (isActive && remaining <= 0L) {
                publish(SleepTimerState())
                onTimerExpiredFadeOut()
            }
        }
    }

    fun consumeEndOfTape(): Boolean {
        if (_state.value.option != SleepTimerOption.END_OF_TAPE) return false
        publish(SleepTimerState())
        return true
    }

    fun cancel() {
        countdownJob?.cancel()
        countdownJob = null
        publish(SleepTimerState())
    }

    private fun publish(next: SleepTimerState) {
        _state.value = next
        onStateChanged(next)
    }
}
