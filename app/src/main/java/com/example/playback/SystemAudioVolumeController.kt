package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

@Immutable
data class SystemAudioVolumeState(
    val volumeFraction: Float = 1.0f,
    val isMuted: Boolean = false,
    val currentIndex: Int = 15,
    val minIndex: Int = 0,
    val maxIndex: Int = 15
)

/**
 * Bridges the rotary deck volume knob directly to Android's system media audio stream
 * ([AudioManager.STREAM_MUSIC]), supporting both dial adjustments and hardware volume key sync.
 */
class SystemAudioVolumeController(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastNonZeroIndex: Int = readDefaultRestoreIndex()

    private val _state = MutableStateFlow(readSystemState())
    val state: StateFlow<SystemAudioVolumeState> = _state.asStateFlow()

    private var isObserving = false

    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refresh()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == ACTION_VOLUME_CHANGED || action == ACTION_STREAM_MUTE_CHANGED) {
                val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                if (streamType == AudioManager.STREAM_MUSIC) {
                    refresh()
                }
            }
        }
    }

    fun startObserving() {
        if (isObserving) return
        isObserving = true
        runCatching {
            appContext.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                settingsObserver
            )
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(ACTION_VOLUME_CHANGED)
                addAction(ACTION_STREAM_MUTE_CHANGED)
            }
            ContextCompat.registerReceiver(
                appContext,
                volumeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
        refresh()
    }

    fun stopObserving() {
        if (!isObserving) return
        isObserving = false
        runCatching { appContext.contentResolver.unregisterContentObserver(settingsObserver) }
        runCatching { appContext.unregisterReceiver(volumeReceiver) }
    }

    fun refresh() {
        _state.value = readSystemState()
    }

    fun setVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val minIdx = getMinVolumeIndex()
        val maxIdx = getMaxVolumeIndex(minIdx)
        val targetIdx = (minIdx + clamped * (maxIdx - minIdx)).roundToInt().coerceIn(minIdx, maxIdx)

        val currentIdx = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minIdx, maxIdx)
        val currentlyMuted = isStreamMuted()

        if (targetIdx > minIdx) {
            if (currentlyMuted) {
                runCatching {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_UNMUTE,
                        0
                    )
                }
            }
            lastNonZeroIndex = targetIdx
        }

        if (targetIdx != currentIdx || (targetIdx > minIdx && currentlyMuted)) {
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
            }
        }

        _state.value = readSystemState()
    }

    fun toggleMute() {
        val minIdx = getMinVolumeIndex()
        val maxIdx = getMaxVolumeIndex(minIdx)
        val currentIdx = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minIdx, maxIdx)
        val currentlyMuted = isStreamMuted() || currentIdx <= minIdx

        if (currentlyMuted) {
            if (isStreamMuted()) {
                runCatching {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_UNMUTE,
                        0
                    )
                }
            }
            val afterUnmuteIdx = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minIdx, maxIdx)
            if (afterUnmuteIdx <= minIdx) {
                val restoreIdx = lastNonZeroIndex.coerceIn(
                    (minIdx + 1).coerceAtMost(maxIdx),
                    maxIdx
                )
                runCatching {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, restoreIdx, 0)
                }
            }
        } else {
            lastNonZeroIndex = currentIdx
            runCatching {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE,
                    0
                )
            }
            if (!isStreamMuted() && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) > minIdx) {
                runCatching {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, minIdx, 0)
                }
            }
        }

        _state.value = readSystemState()
    }

    private fun readSystemState(): SystemAudioVolumeState {
        val minIdx = getMinVolumeIndex()
        val maxIdx = getMaxVolumeIndex(minIdx)
        val currentIdx = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minIdx, maxIdx)
        val muted = isStreamMuted() || currentIdx <= minIdx
        if (!muted && currentIdx > minIdx) {
            lastNonZeroIndex = currentIdx
        }
        val span = (maxIdx - minIdx).coerceAtLeast(1)
        val fraction = ((currentIdx - minIdx).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return SystemAudioVolumeState(
            volumeFraction = if (muted) 0f else fraction,
            isMuted = muted,
            currentIndex = currentIdx,
            minIndex = minIdx,
            maxIndex = maxIdx
        )
    }

    private fun readDefaultRestoreIndex(): Int {
        val minIdx = getMinVolumeIndex()
        val maxIdx = getMaxVolumeIndex(minIdx)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minIdx, maxIdx)
        return if (cur > minIdx) cur else ((minIdx + maxIdx) * 0.4f).roundToInt().coerceIn(minIdx + 1, maxIdx)
    }

    private fun getMinVolumeIndex(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        } else {
            0
        }

    private fun getMaxVolumeIndex(minIdx: Int): Int =
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(minIdx + 1)

    private fun isStreamMuted(): Boolean =
        runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)

    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val ACTION_STREAM_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
