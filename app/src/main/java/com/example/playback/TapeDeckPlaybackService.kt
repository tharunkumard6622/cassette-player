package com.example.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.R
import com.example.TapeDeckApplication
import com.example.widget.TapeDeckWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class TapeDeckPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var widgetProgressJob: Job? = null
    private var artworkJob: Job? = null
    private var lastArtworkAttemptKey: String? = null
    private var lastCountedMediaId: String? = null

    private fun recordCurrentTrackPlayIfNeeded(mediaItem: MediaItem?) {
        val mediaId = mediaItem?.mediaId ?: return
        val trackId = mediaId.toLongOrNull() ?: return
        if (mediaId == lastCountedMediaId) return
        lastCountedMediaId = mediaId
        val app = application as? TapeDeckApplication ?: return
        serviceScope.launch(Dispatchers.IO) {
            app.repository.recordTrackPlay(trackId)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                AudioTelemetryBus.reset()
                TapeMotorBus.reset()
                stopWidgetProgressTicker()
            } else {
                recordCurrentTrackPlayIfNeeded(player.currentMediaItem)
                startWidgetProgressTicker()
            }
            TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED ||
                mediaItem?.mediaId != lastCountedMediaId
            ) {
                lastCountedMediaId = null
            }
            ensureActiveArtworkAsync(mediaItem)
            if (player.isPlaying) {
                recordCurrentTrackPlayIfNeeded(mediaItem)
            }
            TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            if (mediaMetadata.artworkData == null) {
                ensureActiveArtworkAsync(player.currentMediaItem)
            }
            TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
        }
    }

    private fun startWidgetProgressTicker() {
        if (widgetProgressJob?.isActive == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        widgetProgressJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                val screenInteractive = powerManager?.isInteractive != false
                if (screenInteractive && TapeDeckWidgetUpdater.hasLargeWidgets(this@TapeDeckPlaybackService)) {
                    TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
                }
                delay(2500L)
            }
        }
    }

    private fun stopWidgetProgressTicker() {
        widgetProgressJob?.cancel()
        widgetProgressJob = null
    }

    private fun ensureActiveArtworkAsync(mediaItem: MediaItem?) {
        val item = mediaItem ?: return
        val existingArtwork = item.mediaMetadata.artworkData
        if (existingArtwork != null && existingArtwork.isNotEmpty()) {
            artworkJob?.cancel()
            artworkJob = null
            return
        }
        val mediaId = item.mediaId
        val uriString = item.localConfiguration?.uri?.toString() ?: return
        val colorHex = item.mediaMetadata.extras?.getLong(
            TapeDeckWidgetUpdater.EXTRA_CASSETTE_COLOR_HEX,
            DEFAULT_CASSETTE_COLOR_HEX
        ) ?: DEFAULT_CASSETTE_COLOR_HEX
        val attemptKey = "$mediaId|$colorHex"
        if (attemptKey == lastArtworkAttemptKey && artworkJob?.isActive == true) {
            return
        }
        lastArtworkAttemptKey = attemptKey

        // Zero-I/O cache hit patch dispatched after listener callback completes
        CassetteArtworkCache.getCachedNotificationArtwork(uriString, colorHex)?.let { cached ->
            artworkJob?.cancel()
            artworkJob = serviceScope.launch {
                patchActiveItemArtwork(mediaId, colorHex, cached)
            }
            return
        }

        artworkJob?.cancel()
        artworkJob = serviceScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                CassetteArtworkCache.getOrResolveNotificationArtwork(
                    context = this@TapeDeckPlaybackService,
                    uriString = uriString,
                    cassetteColorHex = colorHex
                )
            }
            patchActiveItemArtwork(mediaId, colorHex, resolved)
        }
    }

    private fun patchActiveItemArtwork(mediaId: String, expectedColorHex: Long, artwork: ByteArray) {
        if (artwork.isEmpty()) return
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx == C.INDEX_UNSET || currentIdx >= player.mediaItemCount) return
        val currentItem = player.getMediaItemAt(currentIdx)
        if (currentItem.mediaId != mediaId) return
        val currentColor = currentItem.mediaMetadata.extras?.getLong(
            TapeDeckWidgetUpdater.EXTRA_CASSETTE_COLOR_HEX,
            DEFAULT_CASSETTE_COLOR_HEX
        ) ?: DEFAULT_CASSETTE_COLOR_HEX
        if (currentColor != expectedColorHex) return
        val currentArt = currentItem.mediaMetadata.artworkData
        if (currentArt != null && currentArt.isNotEmpty()) return

        val updatedMetadata = currentItem.mediaMetadata.buildUpon()
            .setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
        val updatedItem = currentItem.buildUpon()
            .setMediaMetadata(updatedMetadata)
            .build()
        player.replaceMediaItem(currentIdx, updatedItem)
    }

    override fun onCreate() {
        super.onCreate()

        val spectrumProcessor = AudioSpectrumProcessor()
        val motorProcessor = TapeMotorAudioProcessor()
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(motorProcessor, TeeAudioProcessor(spectrumProcessor)))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                LOCAL_MIN_BUFFER_MS,
                LOCAL_MAX_BUFFER_MS,
                LOCAL_BUFFER_FOR_PLAYBACK_MS,
                LOCAL_BUFFER_AFTER_REBUFFER_MS
            )
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(playerListener)

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == TapeDeckWidgetUpdater.ACTION_PLAY_PAUSE ||
            action == TapeDeckWidgetUpdater.ACTION_NEXT ||
            action == TapeDeckWidgetUpdater.ACTION_PREV
        ) {
            promoteForWidgetCommandIfNeeded()
            handleWidgetAction(action, startId)
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun handleWidgetAction(action: String, startId: Int) {
        if (player.mediaItemCount == 0) {
            serviceScope.launch {
                val app = application as TapeDeckApplication
                val savedTracks = withContext(Dispatchers.IO) {
                    app.repository.getQueueTracksSnapshot()
                }
                if (savedTracks.isEmpty()) {
                    TapeDeckWidgetUpdater.updateEmpty(this@TapeDeckPlaybackService)
                    ServiceCompat.stopForeground(
                        this@TapeDeckPlaybackService,
                        ServiceCompat.STOP_FOREGROUND_REMOVE
                    )
                    stopSelf(startId)
                    return@launch
                }
                val items = savedTracks.mapIndexed { idx, track ->
                    val extras = Bundle().apply {
                        putLong(
                            TapeDeckWidgetUpdater.EXTRA_CASSETTE_COLOR_HEX,
                            track.cassetteColorHex
                        )
                    }
                    val metadataBuilder = MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setExtras(extras)
                    if (idx == 0) {
                        CassetteArtworkCache.getCachedNotificationArtwork(
                            uriString = track.uriString,
                            cassetteColorHex = track.cassetteColorHex
                        )?.let { cached ->
                            metadataBuilder.setArtworkData(cached, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                        }
                    }
                    MediaItem.Builder()
                        .setMediaId(track.id.toString())
                        .setUri(Uri.parse(track.uriString))
                        .setMediaMetadata(metadataBuilder.build())
                        .build()
                }
                player.setMediaItems(items, 0, 0L)
                player.prepare()
                executeWidgetCommand(action)
                ensureActiveArtworkAsync(player.currentMediaItem)
                TapeDeckWidgetUpdater.updateFromPlayer(this@TapeDeckPlaybackService, player)
            }
            return
        }
        executeWidgetCommand(action)
        TapeDeckWidgetUpdater.updateFromPlayer(this, player)
    }

    private fun executeWidgetCommand(action: String) {
        when (action) {
            TapeDeckWidgetUpdater.ACTION_PLAY_PAUSE -> {
                if (player.isPlaying) {
                    player.pause()
                } else {
                    if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                        player.prepare()
                    }
                    player.play()
                }
            }
            TapeDeckWidgetUpdater.ACTION_NEXT -> {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.play()
                } else if (player.mediaItemCount > 0) {
                    player.seekToDefaultPosition(0)
                    player.play()
                }
            }
            TapeDeckWidgetUpdater.ACTION_PREV -> {
                if (player.currentPosition > 3500L) {
                    player.seekTo(0L)
                } else if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem()
                    player.play()
                } else {
                    player.seekTo(0L)
                }
            }
        }
    }

    private fun promoteForWidgetCommandIfNeeded() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(WIDGET_CHANNEL_ID) == null
        ) {
            manager.createNotificationChannel(
                NotificationChannel(
                    WIDGET_CHANNEL_ID,
                    getString(R.string.app_name),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val title = player.currentMediaItem?.mediaMetadata?.title?.toString()
            ?: getString(R.string.app_name)
        val notification = NotificationCompat.Builder(this, WIDGET_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setOngoing(false)
            .setSilent(true)
            .build()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, MEDIA_NOTIFICATION_ID, notification, fgsType)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        artworkJob?.cancel()
        artworkJob = null
        stopWidgetProgressTicker()
        serviceScope.cancel()
        AudioTelemetryBus.reset()
        TapeMotorBus.reset()
        CassetteArtworkCache.clear()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private companion object {
        const val WIDGET_CHANNEL_ID = "default_channel_id"
        const val MEDIA_NOTIFICATION_ID = 1001
        const val DEFAULT_CASSETTE_COLOR_HEX = 0xFFD98A2BL
        const val LOCAL_MIN_BUFFER_MS = 1_500
        const val LOCAL_MAX_BUFFER_MS = 15_000
        const val LOCAL_BUFFER_FOR_PLAYBACK_MS = 200
        const val LOCAL_BUFFER_AFTER_REBUFFER_MS = 400
    }
}
