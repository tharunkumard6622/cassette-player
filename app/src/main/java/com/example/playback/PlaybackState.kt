package com.example.playback

import androidx.compose.runtime.Immutable
import com.example.data.db.TrackEntity

enum class RepeatModeState {
    OFF,
    ALL,
    ONE
}

enum class SleepTimerOption(val label: String, val durationMinutes: Int?) {
    OFF("Off", null),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60),
    END_OF_TAPE("End of tape", null)
}

@Immutable
data class SleepTimerState(
    val option: SleepTimerOption = SleepTimerOption.OFF,
    val remainingMs: Long = 0L
) {
    val isActive: Boolean
        get() = option != SleepTimerOption.OFF
}

@Immutable
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
) {
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Immutable
data class PlaybackUiState(
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val repeatMode: RepeatModeState = RepeatModeState.ALL,
    val shuffleEnabled: Boolean = false,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val errorMessage: String? = null
) {
    val currentTrack: TrackEntity?
        get() = queue.getOrNull(currentIndex)

    val upcomingTracks: List<TrackEntity>
        get() {
            if (queue.isEmpty() || currentIndex < 0) return emptyList()
            val after = queue.drop(currentIndex + 1)
            return if (repeatMode == RepeatModeState.ALL && queue.size > 1) {
                after + queue.take(currentIndex)
            } else {
                after
            }
        }

    fun upcomingToQueueIndices(): List<Int> {
        if (queue.isEmpty() || currentIndex < 0) return emptyList()
        val afterIndices = (currentIndex + 1 until queue.size).toList()
        return if (repeatMode == RepeatModeState.ALL && queue.size > 1) {
            afterIndices + (0 until currentIndex).toList()
        } else {
            afterIndices
        }
    }
}
