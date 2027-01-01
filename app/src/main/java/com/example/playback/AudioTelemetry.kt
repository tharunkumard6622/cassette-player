package com.example.playback

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class AudioTelemetry(
    val rmsNormalized: Float = 0f,
    val peakNormalized: Float = 0f,
    val levelDb: Float = -60f,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val fxEnergy: Float = 0f
)

object AudioTelemetryBus {
    private val _telemetry = MutableStateFlow(AudioTelemetry())
    val telemetry: StateFlow<AudioTelemetry> = _telemetry.asStateFlow()
    val hasSubscribers: Boolean get() = _telemetry.subscriptionCount.value > 0

    @Volatile
    var isUiVisible: Boolean = true
        private set

    val shouldAnalyze: Boolean
        get() = isUiVisible && hasSubscribers

    fun setUiVisible(visible: Boolean) {
        isUiVisible = visible
        if (!visible) {
            reset()
        }
    }

    fun publish(telemetry: AudioTelemetry) {
        _telemetry.value = telemetry
    }

    fun reset() {
        _telemetry.value = AudioTelemetry()
    }
}
