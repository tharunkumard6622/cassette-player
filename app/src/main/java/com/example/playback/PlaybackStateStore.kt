package com.example.playback

import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.example.data.db.TrackEntity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class PlaybackStateStore {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private val _errorEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val errorEvents: SharedFlow<String> = _errorEvents.asSharedFlow()

    @Volatile
    private var trackLookup: Map<String, TrackEntity> = emptyMap()

    val currentState: PlaybackUiState
        get() = _state.value

    val currentProgress: PlaybackProgress
        get() = _progress.value

    val progressSubscriberCount: Int
        get() = _progress.subscriptionCount.value

    fun updateState(transform: (PlaybackUiState) -> PlaybackUiState) {
        _state.update(transform)
    }

    fun updateProgress(positionMs: Long, durationMs: Long) {
        _progress.value = PlaybackProgress(positionMs = positionMs, durationMs = durationMs)
    }

    fun resetProgress() {
        _progress.value = PlaybackProgress()
    }

    fun updatePositionOnly(positionMs: Long) {
        _progress.update { it.copy(positionMs = positionMs) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun emitError(message: String) {
        _state.update { it.copy(isPlaying = false, errorMessage = message) }
        _errorEvents.tryEmit(message)
    }

    fun updateTrackCache(tracks: List<TrackEntity>) {
        trackLookup = tracks.associateBy { it.id.toString() }
        _state.update { prev ->
            val refreshedQueue = prev.queue.map { old -> trackLookup[old.id.toString()] ?: old }
            prev.copy(queue = refreshedQueue)
        }
    }

    fun putTracks(tracks: List<TrackEntity>) {
        trackLookup = trackLookup + tracks.associateBy { it.id.toString() }
    }

    fun putTrack(track: TrackEntity) {
        trackLookup = trackLookup + (track.id.toString() to track)
    }

    fun resolveDurationMs(
        controller: MediaController,
        fallbackTrack: TrackEntity? = _state.value.currentTrack
    ): Long = controller.duration.takeIf { it > 0 } ?: fallbackTrack?.durationMs ?: 0L

    fun updateProgressFromPlayer(controller: MediaController) {
        _progress.value = PlaybackProgress(
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = resolveDurationMs(controller)
        )
    }

    fun syncStateFromPlayer(controller: MediaController) {
        val currentIdx = controller.currentMediaItemIndex
        val items = (0 until controller.mediaItemCount).mapNotNull { i ->
            val id = controller.getMediaItemAt(i).mediaId
            trackLookup[id]
        }
        val dur = resolveDurationMs(controller, items.getOrNull(currentIdx))
        val pos = controller.currentPosition.coerceAtLeast(0L)

        _state.update { prev ->
            prev.copy(
                queue = if (items.isNotEmpty()) items else prev.queue,
                currentIndex = if (items.isNotEmpty()) currentIdx else prev.currentIndex,
                isPlaying = controller.isPlaying,
                durationMs = dur,
                repeatMode = controller.repeatMode.toRepeatState(),
                shuffleEnabled = controller.shuffleModeEnabled
            )
        }
        _progress.value = PlaybackProgress(positionMs = pos, durationMs = dur)
    }
}

internal fun Int.toRepeatState(): RepeatModeState = when (this) {
    Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
    Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
    else -> RepeatModeState.OFF
}

internal fun RepeatModeState.toPlayerRepeatMode(): Int = when (this) {
    RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
    RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
    RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
}
