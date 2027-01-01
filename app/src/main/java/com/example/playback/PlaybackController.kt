package com.example.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.DeckSettings
import com.example.data.TapeRepository
import com.example.data.db.TrackEntity
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal fun computeProgressTickDelayMs(
    fadeEnabled: Boolean,
    endOfTapeArmed: Boolean,
    progressSubscriberCount: Int
): Long {
    val needsFastTick = fadeEnabled || endOfTapeArmed || progressSubscriberCount > 0
    return if (needsFastTick) 65L else 500L
}

internal fun computeEndOfTapeFadeMs(
    fadeEnabled: Boolean,
    fadeDurationSec: Float
): Long = if (fadeEnabled) {
    (fadeDurationSec * 1000f).toLong().coerceIn(700L, 4500L)
} else {
    900L
}

class PlaybackController(
    private val context: Context,
    private val repository: TapeRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateStore = PlaybackStateStore()
    private val fadeController = VolumeFadeController(scope)
    private val transportSfx = CassetteTransportSfx(context)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var playerListener: Player.Listener? = null
    private var progressJob: Job? = null
    private var lastCrossfadeAdvancedMediaId: String? = null
    private var lastActiveMediaId: String? = null

    @Volatile
    private var settings: DeckSettings = DeckSettings()

    private val sleepTimerController = SleepTimerController(
        scope = scope,
        onStateChanged = { timerState ->
            stateStore.updateState { it.copy(sleepTimer = timerState) }
        },
        onTimerExpiredFadeOut = {
            fadeOutForSleepTimer()
        }
    )

    private val queueController = QueueController(
        context = context,
        repository = repository,
        scope = scope,
        stateStore = stateStore,
        fadeController = fadeController,
        getController = { mediaController },
        getSettings = { settings },
        onStopTicker = ::stopProgressTicker,
        runWithCrossfade = { ctrl, minFadeOutMs, maxFadeOutMs, onDirect, onAfterFadeOut ->
            runWithOptionalCrossfade(
                ctrl = ctrl,
                minFadeOutMs = minFadeOutMs,
                maxFadeOutMs = maxFadeOutMs,
                onDirect = onDirect,
                onAfterFadeOut = onAfterFadeOut
            )
        }
    )

    val state: StateFlow<PlaybackUiState> = stateStore.state
    val progress: StateFlow<PlaybackProgress> = stateStore.progress
    val errorEvents: SharedFlow<String> = stateStore.errorEvents

    fun updateSettings(newSettings: DeckSettings) {
        settings = newSettings
        transportSfx.setMuted(newSettings.isMuted)
        fadeController.masterVolume = 1f
        if (!fadeController.isManualFadeRunning) {
            mediaController?.volume = 1f
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerController.setTimer(option)
    }

    private fun fadeOutForSleepTimer() {
        val ctrl = mediaController ?: return
        if (!ctrl.isPlaying) {
            ctrl.pause()
            return
        }
        val fadeOutMs = if (settings.fadeEnabled) {
            (settings.fadeDurationSec * 1000f).toLong().coerceIn(800L, 6000L)
        } else {
            1200L
        }
        fadeController.startFadeOutPause(ctrl, fadeOutMs, settings.fadeCurve)
    }

    fun setLiveVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        settings = settings.copy(
            playbackVolume = clamped,
            isMuted = if (clamped > 0.01f) false else settings.isMuted
        )
        fadeController.masterVolume = 1f
        if (!fadeController.isManualFadeRunning) {
            mediaController?.volume = 1f
        }
    }

    fun setLiveMuted(muted: Boolean) {
        settings = settings.copy(isMuted = muted)
        transportSfx.setMuted(muted)
        fadeController.masterVolume = 1f
        if (!fadeController.isManualFadeRunning) {
            mediaController?.volume = 1f
        }
    }

    fun clearError() = stateStore.clearError()

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, TapeDeckPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val controller = future.get()
                mediaController = controller
                attachListener(controller)
                scope.launch {
                    syncInitialQueueIfEmpty(controller)
                }
            } catch (_: Exception) {
                controllerFuture = null
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private suspend fun syncInitialQueueIfEmpty(controller: MediaController) {
        controller.volume = fadeController.masterVolume
        if (controller.mediaItemCount == 0) {
            val savedQueue = repository.getQueueTracksSnapshot()
            if (savedQueue.isNotEmpty()) {
                queueController.loadQueueInternal(savedQueue, startIndex = 0, playImmediately = false)
            }
        } else {
            stateStore.syncStateFromPlayer(controller)
            if (controller.isPlaying) startProgressTicker()
        }
    }

    private fun attachListener(controller: MediaController) {
        playerListener?.let { controller.removeListener(it) }

        if (controller.repeatMode == Player.REPEAT_MODE_OFF && stateStore.currentState.repeatMode == RepeatModeState.ALL) {
            controller.repeatMode = Player.REPEAT_MODE_ALL
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                stateStore.updateState { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    startProgressTicker()
                } else {
                    stopProgressTicker()
                    stateStore.updateProgressFromPlayer(controller)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val newId = mediaItem?.mediaId
                val isSameItemMetadataPatch =
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                        newId != null &&
                        newId == lastActiveMediaId
                lastActiveMediaId = newId
                if (isSameItemMetadataPatch) {
                    return
                }
                lastCrossfadeAdvancedMediaId = null
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    sleepTimerController.consumeEndOfTape()
                ) {
                    fadeController.cancel(controller)
                    controller.pause()
                    controller.seekTo(0L)
                    stateStore.syncStateFromPlayer(controller)
                    return
                }
                stateStore.syncStateFromPlayer(controller)
                if (settings.fadeEnabled && controller.playWhenReady && !fadeController.isManualFadeRunning) {
                    val fadeInMs = (settings.fadeDurationSec * 1000f).toLong().coerceIn(300L, 6000L)
                    val startGain = if (settings.crossfadeEnabled) 0.18f else 0f
                    fadeController.startFadeIn(controller, fadeInMs, settings.fadeCurve, startGain = startGain)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    sleepTimerController.consumeEndOfTape()
                }
                stateStore.syncStateFromPlayer(controller)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                stateStore.updateState { it.copy(repeatMode = repeatMode.toRepeatState()) }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                stateStore.updateState { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onPlayerError(error: PlaybackException) {
                fadeController.cancel(controller)
                stopProgressTicker()
                val label = stateStore.currentState.currentTrack?.title ?: "audio tape"
                val message = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
                        "Cannot access \"$label\" — file moved or permission expired"
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                        "Unsupported audio format for \"$label\""
                    else ->
                        "Playback error on \"$label\" — skipped"
                }
                stateStore.emitError(message)

                if (controller.hasNextMediaItem() && stateStore.currentState.queue.size > 1) {
                    controller.seekToNextMediaItem()
                    controller.prepare()
                }
            }
        }
        playerListener = listener
        controller.addListener(listener)
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController ?: break
                if (!ctrl.isPlaying) break
                val pos = ctrl.currentPosition.coerceAtLeast(0L)
                val dur = stateStore.resolveDurationMs(ctrl)
                val endOfTapeArmed = sleepTimerController.currentOption == SleepTimerOption.END_OF_TAPE

                if (endOfTapeArmed && dur > 0L && !fadeController.isManualFadeRunning) {
                    val endFadeMs = computeEndOfTapeFadeMs(settings.fadeEnabled, settings.fadeDurationSec)
                    val remaining = dur - pos
                    if (dur > endFadeMs && remaining in 1L..endFadeMs) {
                        sleepTimerController.consumeEndOfTape()
                        fadeController.startFadeOutPause(ctrl, endFadeMs, settings.fadeCurve)
                    }
                } else if (settings.fadeEnabled) {
                    val crossfadeActive = settings.crossfadeEnabled &&
                        (stateStore.currentState.repeatMode != RepeatModeState.ONE) &&
                        (ctrl.hasNextMediaItem() || (stateStore.currentState.repeatMode == RepeatModeState.ALL && ctrl.mediaItemCount > 1))
                    val shouldAdvance = fadeController.applyBoundaryFade(
                        ctrl = ctrl,
                        positionMs = pos,
                        durationMs = dur,
                        fadeDurationSec = settings.fadeDurationSec,
                        curve = settings.fadeCurve,
                        crossfadeEnabled = crossfadeActive
                    )
                    val activeMediaId = ctrl.currentMediaItem?.mediaId
                    if (shouldAdvance && activeMediaId != null && activeMediaId != lastCrossfadeAdvancedMediaId) {
                        lastCrossfadeAdvancedMediaId = activeMediaId
                        if (ctrl.hasNextMediaItem()) {
                            ctrl.seekToNextMediaItem()
                            ctrl.playWhenReady = true
                        } else if (stateStore.currentState.repeatMode == RepeatModeState.ALL && ctrl.mediaItemCount > 1) {
                            ctrl.seekToDefaultPosition(0)
                            ctrl.playWhenReady = true
                        }
                    }
                }

                stateStore.updateProgress(positionMs = pos, durationMs = dur)
                delay(
                    computeProgressTickDelayMs(
                        fadeEnabled = settings.fadeEnabled,
                        endOfTapeArmed = endOfTapeArmed,
                        progressSubscriberCount = stateStore.progressSubscriberCount
                    )
                )
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    fun updateTrackCache(tracks: List<TrackEntity>) = stateStore.updateTrackCache(tracks)

    fun playSingleFromList(track: TrackEntity, contextTracks: List<TrackEntity>) =
        queueController.playSingleFromList(track, contextTracks)

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) =
        queueController.playQueue(tracks, startIndex)

    fun jumpToQueueTrack(track: TrackEntity) = queueController.jumpToQueueTrack(track)
    fun enqueueNext(track: TrackEntity) = queueController.enqueueNext(track)
    fun addToQueue(track: TrackEntity) = queueController.addToQueue(track)
    fun removeFromQueue(index: Int) = queueController.removeFromQueue(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = queueController.moveQueueItem(fromIndex, toIndex)
    fun moveUpcomingTrack(fromUpcomingIndex: Int, toUpcomingIndex: Int) =
        queueController.moveUpcomingTrack(fromUpcomingIndex, toUpcomingIndex)
    fun moveUpcomingTrackUp(upcomingIndex: Int) = queueController.moveUpcomingTrackUp(upcomingIndex)
    fun moveUpcomingTrackDown(upcomingIndex: Int) = queueController.moveUpcomingTrackDown(upcomingIndex)
    fun removeUpcomingTrackAt(upcomingIndex: Int) = queueController.removeUpcomingTrackAt(upcomingIndex)
    fun moveQueueItemToNext(index: Int) = queueController.moveQueueItemToNext(index)
    fun shuffleUpcomingQueue() = queueController.shuffleUpcomingQueue()
    fun clearUpcomingQueue() = queueController.clearUpcomingQueue()
    fun removeTrackById(trackId: Long) = queueController.removeTrackById(trackId)
    fun refreshTrackMetadataInPlayer(updatedTrack: TrackEntity) =
        queueController.refreshTrackMetadataInPlayer(updatedTrack)

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        clearError()
        if (ctrl.isPlaying) {
            val stopMs = if (settings.fadeEnabled && settings.fadeOnPlayPause) {
                (settings.fadeDurationSec * 280f).toLong().coerceIn(420L, 760L)
            } else {
                440L
            }
            fadeController.startTapeStopPause(
                ctrl = ctrl,
                durationMs = stopMs,
                curve = settings.fadeCurve,
                onStopStart = { dur ->
                    transportSfx.playTapeStopEffect(durationMs = dur, latchVolume = 0f)
                },
                onLatchClick = {
                    transportSfx.playStopLatch(clickVolume = 0.46f)
                }
            )
        } else {
            if (ctrl.playbackState == Player.STATE_IDLE && stateStore.currentState.queue.isNotEmpty()) {
                transportSfx.playTapeStartEngage(volume = 0.36f)
                scope.launch {
                    queueController.loadQueueInternal(
                        tracks = stateStore.currentState.queue,
                        startIndex = stateStore.currentState.currentIndex.coerceAtLeast(0),
                        playImmediately = true
                    )
                }
            } else {
                val startMs = if (settings.fadeEnabled && settings.fadeOnPlayPause) {
                    (settings.fadeDurationSec * 220f).toLong().coerceIn(260L, 520L)
                } else {
                    260L
                }
                fadeController.startTapeMotorStart(
                    ctrl = ctrl,
                    durationMs = startMs,
                    curve = settings.fadeCurve,
                    onEngageClick = {
                        transportSfx.playTapeStartEngage(volume = 0.38f)
                    }
                )
            }
        }
    }

    private fun runWithOptionalCrossfade(
        ctrl: MediaController?,
        minFadeOutMs: Long = 150L,
        maxFadeOutMs: Long = 400L,
        onDirect: () -> Unit,
        onAfterFadeOut: () -> Unit = onDirect
    ) {
        if (ctrl != null && settings.fadeEnabled && ctrl.isPlaying) {
            val fadeMs = (settings.fadeDurationSec * 1000f).toLong()
            val isCrossfade = settings.crossfadeEnabled
            fadeController.runFadeOutThenAction(
                ctrl = ctrl,
                fadeOutMs = (fadeMs / 3L).coerceIn(minFadeOutMs, maxFadeOutMs),
                fadeInMs = fadeMs.coerceIn(300L, 4000L),
                curve = settings.fadeCurve,
                crossfadeBlendFloor = if (isCrossfade) 0.16f else 0f,
                action = onAfterFadeOut
            )
        } else {
            onDirect()
        }
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        clearError()
        val doNext = {
            if (ctrl.hasNextMediaItem()) {
                ctrl.seekToNextMediaItem()
                ctrl.playWhenReady = true
            } else if (stateStore.currentState.queue.isNotEmpty()) {
                ctrl.seekToDefaultPosition(0)
                ctrl.playWhenReady = true
            }
        }
        runWithOptionalCrossfade(
            ctrl = ctrl,
            onDirect = {
                ctrl.volume = fadeController.masterVolume
                doNext()
            },
            onAfterFadeOut = doNext
        )
    }

    fun skipPrevious(forcePrevious: Boolean = false) {
        val ctrl = mediaController ?: return
        clearError()
        if (!forcePrevious && ctrl.currentPosition > 3500L) {
            ctrl.seekTo(0L)
            stateStore.updatePositionOnly(0L)
            return
        }
        val doPrev = {
            if (ctrl.hasPreviousMediaItem()) {
                ctrl.seekToPreviousMediaItem()
                ctrl.playWhenReady = true
            } else if (forcePrevious && stateStore.currentState.queue.size > 1) {
                ctrl.seekToDefaultPosition(stateStore.currentState.queue.lastIndex)
                ctrl.playWhenReady = true
            } else {
                ctrl.seekTo(0L)
            }
        }
        runWithOptionalCrossfade(
            ctrl = ctrl,
            onDirect = {
                ctrl.volume = fadeController.masterVolume
                doPrev()
            },
            onAfterFadeOut = doPrev
        )
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(target)
        stateStore.updatePositionOnly(target)
    }

    fun seekBy(deltaMs: Long) {
        val ctrl = mediaController ?: return
        val dur = ctrl.duration.takeIf { it > 0 } ?: stateStore.currentProgress.durationMs
        val target = (ctrl.currentPosition + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
        ctrl.seekTo(target)
        stateStore.updatePositionOnly(target)
    }

    fun cycleRepeatMode() {
        val next = when (stateStore.currentState.repeatMode) {
            RepeatModeState.OFF -> RepeatModeState.ALL
            RepeatModeState.ALL -> RepeatModeState.ONE
            RepeatModeState.ONE -> RepeatModeState.OFF
        }
        mediaController?.repeatMode = next.toPlayerRepeatMode()
        stateStore.updateState { it.copy(repeatMode = next) }
    }

    fun toggleShuffle() {
        val next = !stateStore.currentState.shuffleEnabled
        mediaController?.shuffleModeEnabled = next
        stateStore.updateState { it.copy(shuffleEnabled = next) }
    }

    fun disconnect() {
        queueController.cancelPendingJobs()
        sleepTimerController.cancel()
        fadeController.cancel(mediaController)
        TapeMotorBus.reset()
        transportSfx.release()
        stopProgressTicker()
        playerListener?.let { listener -> mediaController?.removeListener(listener) }
        playerListener = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
