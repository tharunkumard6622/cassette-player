package com.example.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.example.data.DeckSettings
import com.example.data.TapeRepository
import com.example.data.db.TrackEntity
import com.example.widget.TapeDeckWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val TAP_FADE_START_GAIN = 0.25f

internal fun computeTapFadeInMs(fadeDurationSec: Float): Long =
    (fadeDurationSec * 250f).toLong().coerceIn(180L, 420L)

internal class QueueController(
    private val context: Context,
    private val repository: TapeRepository,
    private val scope: CoroutineScope,
    private val stateStore: PlaybackStateStore,
    private val fadeController: VolumeFadeController,
    private val getController: () -> MediaController?,
    private val getSettings: () -> DeckSettings,
    private val onStopTicker: () -> Unit,
    private val runWithCrossfade: (
        ctrl: MediaController?,
        minFadeOutMs: Long,
        maxFadeOutMs: Long,
        onDirect: () -> Unit,
        onAfterFadeOut: () -> Unit
    ) -> Unit
) {
    private var saveQueueJob: Job? = null

    fun cancelPendingJobs() {
        saveQueueJob?.cancel()
        saveQueueJob = null
    }

    suspend fun loadQueueInternal(
        tracks: List<TrackEntity>,
        startIndex: Int,
        playImmediately: Boolean,
        preserveVolume: Boolean = false
    ) {
        val safeIdx = if (tracks.isEmpty()) 0 else startIndex.coerceIn(0, tracks.lastIndex)
        val preparedItems = buildLightweightMediaItems(tracks, activeIndex = safeIdx)
        applyPreparedQueue(
            tracks = tracks,
            mediaItems = preparedItems,
            startIndex = safeIdx,
            playImmediately = playImmediately,
            preserveVolume = preserveVolume,
            snappyTapFade = false
        )
    }

    fun playSingleFromList(track: TrackEntity, contextTracks: List<TrackEntity>) {
        val list = if (contextTracks.any { it.id == track.id }) contextTracks else listOf(track) + contextTracks
        val startIdx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playQueue(list, startIdx)
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        stateStore.clearError()
        val ctrl = getController()
        val idx = startIndex.coerceIn(0, tracks.lastIndex)

        if (ctrl != null && isSameQueue(ctrl, tracks)) {
            seekWithinLoadedQueue(ctrl, tracks, idx)
            return
        }

        val mediaItems = buildLightweightMediaItems(tracks, activeIndex = idx)
        applyPreparedQueue(
            tracks = tracks,
            mediaItems = mediaItems,
            startIndex = idx,
            playImmediately = true,
            preserveVolume = false,
            snappyTapFade = true
        )
        scheduleSaveQueue(tracks)
    }

    private fun isSameQueue(ctrl: MediaController, tracks: List<TrackEntity>): Boolean {
        val currentQueue = stateStore.currentState.queue
        if (currentQueue.size != tracks.size || ctrl.mediaItemCount != tracks.size) return false
        for (i in tracks.indices) {
            if (currentQueue[i].id != tracks[i].id) return false
        }
        return true
    }

    private fun seekWithinLoadedQueue(
        ctrl: MediaController,
        tracks: List<TrackEntity>,
        targetIndex: Int
    ) {
        val settings = getSettings()
        val targetTrack = tracks[targetIndex]
        val targetDur = targetTrack.durationMs
        val master = fadeController.masterVolume

        if (settings.fadeEnabled) {
            ctrl.volume = master * TAP_FADE_START_GAIN
        } else {
            ctrl.volume = master
        }
        ctrl.seekToDefaultPosition(targetIndex)
        if (ctrl.playbackState == Player.STATE_IDLE) {
            ctrl.prepare()
        }
        ctrl.playWhenReady = true

        if (settings.fadeEnabled) {
            fadeController.startFadeIn(
                ctrl = ctrl,
                durationMs = computeTapFadeInMs(settings.fadeDurationSec),
                curve = settings.fadeCurve,
                startGain = TAP_FADE_START_GAIN
            )
        }

        stateStore.updateState {
            it.copy(
                currentIndex = targetIndex,
                durationMs = targetDur,
                errorMessage = null
            )
        }
        stateStore.updateProgress(positionMs = 0L, durationMs = targetDur)
        updateWidgetForTrackAsync(targetTrack, isPlaying = true, durationMs = targetDur)
    }

    private fun applyPreparedQueue(
        tracks: List<TrackEntity>,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        playImmediately: Boolean,
        preserveVolume: Boolean = false,
        snappyTapFade: Boolean = false
    ) {
        stateStore.putTracks(tracks)
        val ctrl = getController()
        val settings = getSettings()
        val firstTrack = tracks.getOrNull(startIndex)
        val firstDur = firstTrack?.durationMs ?: 0L

        // Start playback BEFORE secondary UI/widget/DB work so audio spins up immediately.
        if (ctrl != null) {
            val useFadeIn = playImmediately && !preserveVolume && settings.fadeEnabled
            val startGain = if (snappyTapFade) TAP_FADE_START_GAIN else 0f
            if (!preserveVolume) {
                ctrl.volume = if (useFadeIn) fadeController.masterVolume * startGain else fadeController.masterVolume
            }
            ctrl.setMediaItems(mediaItems, startIndex, 0L)
            ctrl.prepare()
            ctrl.playWhenReady = playImmediately
            if (useFadeIn) {
                val fadeInMs = if (snappyTapFade) {
                    computeTapFadeInMs(settings.fadeDurationSec)
                } else {
                    (settings.fadeDurationSec * 1000f).toLong().coerceIn(300L, 4000L)
                }
                fadeController.startFadeIn(
                    ctrl = ctrl,
                    durationMs = fadeInMs,
                    curve = settings.fadeCurve,
                    startGain = startGain
                )
            }
        }

        stateStore.updateState {
            it.copy(
                queue = tracks,
                currentIndex = startIndex,
                durationMs = firstDur,
                errorMessage = null
            )
        }
        stateStore.updateProgress(positionMs = 0L, durationMs = firstDur)
        if (firstTrack != null) {
            updateWidgetForTrackAsync(firstTrack, isPlaying = playImmediately, durationMs = firstDur)
        } else {
            scope.launch(Dispatchers.IO) {
                TapeDeckWidgetUpdater.updateEmpty(context)
            }
        }
    }

    private fun updateWidgetForTrackAsync(
        track: TrackEntity,
        isPlaying: Boolean,
        durationMs: Long
    ) {
        scope.launch(Dispatchers.IO) {
            TapeDeckWidgetUpdater.updateFromTrack(
                context = context,
                title = track.title,
                artist = track.artist,
                cassetteColorHex = track.cassetteColorHex,
                isPlaying = isPlaying,
                positionMs = 0L,
                durationMs = durationMs
            )
        }
    }

    private fun scheduleSaveQueue(tracks: List<TrackEntity>) {
        val ids = tracks.map { it.id }
        saveQueueJob?.cancel()
        saveQueueJob = scope.launch(Dispatchers.IO) {
            repository.saveQueue(ids)
        }
    }

    fun jumpToQueueTrack(track: TrackEntity) {
        stateStore.clearError()
        val targetIndex = stateStore.currentState.queue.indexOfFirst { it.id == track.id }
        val ctrl = getController() ?: return
        if (targetIndex < 0) return
        val settings = getSettings()
        if (settings.fadeEnabled) {
            ctrl.volume = fadeController.masterVolume * TAP_FADE_START_GAIN
        } else {
            ctrl.volume = fadeController.masterVolume
        }
        ctrl.seekToDefaultPosition(targetIndex)
        if (ctrl.playbackState == Player.STATE_IDLE) {
            ctrl.prepare()
        }
        ctrl.playWhenReady = true
        if (settings.fadeEnabled) {
            fadeController.startFadeIn(
                ctrl = ctrl,
                durationMs = computeTapFadeInMs(settings.fadeDurationSec),
                curve = settings.fadeCurve,
                startGain = TAP_FADE_START_GAIN
            )
        }
    }

    fun enqueueNext(track: TrackEntity) = insertTrackIntoQueue(track, insertAtCurrentNext = true)

    fun addToQueue(track: TrackEntity) = insertTrackIntoQueue(track, insertAtCurrentNext = false)

    private fun insertTrackIntoQueue(track: TrackEntity, insertAtCurrentNext: Boolean) {
        stateStore.putTrack(track)
        val snapshot = stateStore.currentState
        val currentQueue = snapshot.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val insertIdx = if (insertAtCurrentNext) {
            (snapshot.currentIndex + 1).coerceIn(0, currentQueue.size)
        } else {
            currentQueue.size
        }
        currentQueue.add(insertIdx, track)
        stateStore.updateState { it.copy(queue = currentQueue) }
        val item = track.toMediaItem(artworkBytes = null)
        if (insertAtCurrentNext) {
            getController()?.addMediaItem(insertIdx, item)
        } else {
            getController()?.addMediaItem(item)
        }
        scheduleSaveQueue(currentQueue)
    }

    fun removeFromQueue(index: Int) {
        val snapshot = stateStore.currentState
        val currentQueue = snapshot.queue.toMutableList()
        if (index !in currentQueue.indices) return
        val activeIdx = snapshot.currentIndex
        val ctrl = getController()

        currentQueue.removeAt(index)
        if (ctrl != null && index < ctrl.mediaItemCount) {
            ctrl.removeMediaItem(index)
        }

        if (currentQueue.isEmpty()) {
            onStopTicker()
            ctrl?.stop()
            ctrl?.clearMediaItems()
            stateStore.updateState {
                it.copy(
                    queue = emptyList(),
                    currentIndex = -1,
                    durationMs = 0L,
                    isPlaying = false
                )
            }
            stateStore.resetProgress()
            scheduleSaveQueue(emptyList())
            return
        }

        val newActiveIdx = when {
            index < activeIdx -> activeIdx - 1
            index == activeIdx -> activeIdx.coerceAtMost(currentQueue.lastIndex)
            else -> activeIdx
        }.coerceIn(0, currentQueue.lastIndex)
        val nextTrack = currentQueue.getOrNull(newActiveIdx)
        val nextDur = nextTrack?.durationMs ?: snapshot.durationMs
        stateStore.updateState {
            it.copy(
                queue = currentQueue,
                currentIndex = newActiveIdx,
                durationMs = nextDur
            )
        }
        scheduleSaveQueue(currentQueue)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val snapshot = stateStore.currentState
        val currentQueue = snapshot.queue.toMutableList()
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices || fromIndex == toIndex) return
        val item = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, item)
        getController()?.moveMediaItem(fromIndex, toIndex)

        val activeIdx = snapshot.currentIndex
        val newActiveIdx = when {
            activeIdx == fromIndex -> toIndex
            fromIndex < activeIdx && toIndex >= activeIdx -> activeIdx - 1
            fromIndex > activeIdx && toIndex <= activeIdx -> activeIdx + 1
            else -> activeIdx
        }
        stateStore.updateState { it.copy(queue = currentQueue, currentIndex = newActiveIdx) }
        scheduleSaveQueue(currentQueue)
    }

    fun moveUpcomingTrack(fromUpcomingIndex: Int, toUpcomingIndex: Int) {
        val currentState = stateStore.currentState
        val activeTrack = currentState.currentTrack ?: return
        val upcoming = currentState.upcomingTracks.toMutableList()
        if (fromUpcomingIndex !in upcoming.indices || toUpcomingIndex !in upcoming.indices || fromUpcomingIndex == toUpcomingIndex) {
            return
        }

        val indices = currentState.upcomingToQueueIndices()
        val afterCount = (currentState.queue.size - 1 - currentState.currentIndex).coerceAtLeast(0)
        val bothInAfterSegment = fromUpcomingIndex < afterCount && toUpcomingIndex < afterCount
        val bothInWrappedSegment = fromUpcomingIndex >= afterCount && toUpcomingIndex >= afterCount

        if ((bothInAfterSegment || bothInWrappedSegment) &&
            fromUpcomingIndex in indices.indices && toUpcomingIndex in indices.indices
        ) {
            moveQueueItem(indices[fromUpcomingIndex], indices[toUpcomingIndex])
            return
        }

        val moved = upcoming.removeAt(fromUpcomingIndex)
        upcoming.add(toUpcomingIndex, moved)
        replaceUpcomingPreservingCurrent(activeTrack, currentState.currentIndex, upcoming)
    }

    fun moveUpcomingTrackUp(upcomingIndex: Int) {
        if (upcomingIndex <= 0) return
        moveUpcomingTrack(upcomingIndex, upcomingIndex - 1)
    }

    fun moveUpcomingTrackDown(upcomingIndex: Int) {
        val lastIdx = stateStore.currentState.upcomingTracks.lastIndex
        if (upcomingIndex !in 0 until lastIdx) return
        moveUpcomingTrack(upcomingIndex, upcomingIndex + 1)
    }

    fun removeUpcomingTrackAt(upcomingIndex: Int) {
        val queueIdx = stateStore.currentState.upcomingToQueueIndices().getOrNull(upcomingIndex) ?: return
        removeFromQueue(queueIdx)
    }

    fun moveQueueItemToNext(index: Int) {
        val currentState = stateStore.currentState
        val activeIdx = currentState.currentIndex
        if (index !in currentState.queue.indices || index == activeIdx) return
        val targetIdx = if (index < activeIdx) activeIdx else (activeIdx + 1).coerceAtMost(currentState.queue.lastIndex)
        moveQueueItem(index, targetIdx)
    }

    fun shuffleUpcomingQueue() {
        val currentState = stateStore.currentState
        val activeTrack = currentState.currentTrack ?: return
        val upcoming = currentState.upcomingTracks
        if (upcoming.size < 2) return
        replaceUpcomingPreservingCurrent(activeTrack, currentState.currentIndex, upcoming.shuffled())
    }

    private fun trimSurroundingMediaItems(ctrl: MediaController, keepIndex: Int) {
        if (keepIndex < 0) return
        if (keepIndex + 1 < ctrl.mediaItemCount) {
            ctrl.removeMediaItems(keepIndex + 1, ctrl.mediaItemCount)
        }
        if (keepIndex > 0) {
            ctrl.removeMediaItems(0, keepIndex)
        }
    }

    private fun replaceUpcomingPreservingCurrent(
        activeTrack: TrackEntity,
        activeIdx: Int,
        newUpcoming: List<TrackEntity>
    ) {
        val reordered = listOf(activeTrack) + newUpcoming
        val ctrl = getController()
        stateStore.updateState { it.copy(queue = reordered, currentIndex = 0) }
        if (ctrl != null) {
            val items = newUpcoming.map { it.toMediaItem(artworkBytes = null) }
            trimSurroundingMediaItems(ctrl, activeIdx)
            ctrl.addMediaItems(items)
        }
        scheduleSaveQueue(reordered)
    }

    fun clearUpcomingQueue() {
        val current = stateStore.currentState.currentTrack ?: return
        val currentIdx = stateStore.currentState.currentIndex
        getController()?.let { trimSurroundingMediaItems(it, currentIdx) }
        stateStore.updateState { it.copy(queue = listOf(current), currentIndex = 0) }
        scheduleSaveQueue(listOf(current))
    }

    fun removeTrackById(trackId: Long) {
        val snapshot = stateStore.currentState
        val currentQueue = snapshot.queue.toMutableList()
        if (currentQueue.none { it.id == trackId }) return

        val ctrl = getController()
        var activeIdx = snapshot.currentIndex
        for (i in currentQueue.indices.reversed()) {
            if (currentQueue[i].id == trackId) {
                currentQueue.removeAt(i)
                if (ctrl != null && i < ctrl.mediaItemCount) {
                    ctrl.removeMediaItem(i)
                }
                if (i < activeIdx) {
                    activeIdx--
                } else if (i == activeIdx) {
                    activeIdx = activeIdx.coerceAtMost(currentQueue.lastIndex)
                }
            }
        }

        val normalizedIdx = if (currentQueue.isEmpty()) -1 else activeIdx.coerceIn(0, currentQueue.lastIndex)
        val nextTrack = currentQueue.getOrNull(normalizedIdx)
        val nextDur = nextTrack?.durationMs ?: 0L
        stateStore.updateState {
            it.copy(
                queue = currentQueue,
                currentIndex = normalizedIdx,
                durationMs = nextDur,
                isPlaying = if (currentQueue.isEmpty()) false else it.isPlaying
            )
        }
        if (currentQueue.isEmpty()) {
            onStopTicker()
            stateStore.resetProgress()
            scope.launch(Dispatchers.IO) {
                TapeDeckWidgetUpdater.updateEmpty(context)
            }
            ctrl?.stop()
            ctrl?.clearMediaItems()
        }
        scheduleSaveQueue(currentQueue)
    }

    fun refreshTrackMetadataInPlayer(updatedTrack: TrackEntity) {
        stateStore.putTrack(updatedTrack)
        val isCurrentTrack = stateStore.currentState.currentTrack?.id == updatedTrack.id
        stateStore.updateState { prev ->
            prev.copy(queue = prev.queue.map { if (it.id == updatedTrack.id) updatedTrack else it })
        }
        if (isCurrentTrack) {
            val prog = stateStore.currentProgress
            scope.launch(Dispatchers.IO) {
                TapeDeckWidgetUpdater.updateFromTrack(
                    context = context,
                    title = updatedTrack.title,
                    artist = updatedTrack.artist,
                    cassetteColorHex = updatedTrack.cassetteColorHex,
                    isPlaying = stateStore.currentState.isPlaying,
                    positionMs = prog.positionMs,
                    durationMs = prog.durationMs.takeIf { it > 0L } ?: updatedTrack.durationMs
                )
            }
        }
        val ctrl = getController() ?: return
        val currentIdx = ctrl.currentMediaItemIndex
        val replacement = updatedTrack.toMediaItem(
            artworkBytes = CassetteArtworkCache.getCachedNotificationArtwork(
                uriString = updatedTrack.uriString,
                cassetteColorHex = updatedTrack.cassetteColorHex
            )
        )
        for (i in 0 until ctrl.mediaItemCount) {
            if (ctrl.getMediaItemAt(i).mediaId == updatedTrack.id.toString()) {
                ctrl.replaceMediaItem(i, if (i == currentIdx) replacement else updatedTrack.toMediaItem(null))
            }
        }
    }

    private fun buildLightweightMediaItems(
        tracks: List<TrackEntity>,
        activeIndex: Int
    ): List<MediaItem> = tracks.mapIndexed { idx, track ->
        val cachedArt = if (idx == activeIndex) {
            CassetteArtworkCache.getCachedNotificationArtwork(
                uriString = track.uriString,
                cassetteColorHex = track.cassetteColorHex
            )
        } else {
            null
        }
        track.toMediaItem(artworkBytes = cachedArt)
    }

    private fun TrackEntity.toMediaItem(artworkBytes: ByteArray?): MediaItem {
        val extras = Bundle().apply {
            putLong(TapeDeckWidgetUpdater.EXTRA_CASSETTE_COLOR_HEX, cassetteColorHex)
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setExtras(extras)
        if (artworkBytes != null && artworkBytes.isNotEmpty()) {
            metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(uriString))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}
