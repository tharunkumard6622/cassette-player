package com.example.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.R

/**
 * Current interactive transport state shared between the scrubber/keys and the
 * cassette visual reel animation.
 */
enum class TransportScrubMode {
    NONE,
    SCRUB,
    REWIND,
    FAST_FORWARD
}

data class TransportScrubState(
    val mode: TransportScrubMode = TransportScrubMode.NONE,
    /** -1 for rewind/backward scrub, +1 for fast-forward/forward scrub, 0 when idle/paused drag. */
    val direction: Int = 0,
    /** Relative reel motor speed multiplier (e.g. 0.8f slow drag .. 1.9f high-speed FF/REW). */
    val speedMultiplier: Float = 1f,
    /** Live preview fraction [0..1] while dragging the scrubber so wound tape spools track in real time. */
    val previewFraction: Float? = null
) {
    val isActive: Boolean get() = mode != TransportScrubMode.NONE
}

/**
 * Computes a realistic SoundPool playback rate for the looping cassette motor whir.
 * Android SoundPool guarantees playback rates within [0.5f, 2.0f].
 */
fun computeCassetteWhirRate(speedMultiplier: Float, isRewind: Boolean): Float {
    val base = if (isRewind) 0.90f else 1.0f
    return (base * speedMultiplier).coerceIn(0.50f, 1.95f)
}

/**
 * Low-latency mechanical cassette sound effects player backed by [SoundPool].
 * Features:
 * - Mechanical engage clunk and stop latch
 * - Speed-tracking motor whir loop during rewind, fast-forward, and scrubbing
 * - Smooth motor slowdown coast-down ramp when releasing rewind/FF or stopping
 */
class CassetteTransportSfx(context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val soundPool: SoundPool
    private val engageId: Int
    private val stopId: Int
    private val whirId: Int

    private val loadedIds = mutableSetOf<Int>()
    private var activeWhirStreamId: Int = 0
    private var currentWhirRate: Float = 1.0f
    private var currentWhirVolume: Float = 0.0f
    private var isMuted: Boolean = false
    private var pendingWhirStart: Pair<Float, Float>? = null
    private var coastDownRunnable: Runnable? = null

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(attrs)
            .build()

        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds.add(sampleId)
                val pending = pendingWhirStart
                if (sampleId == whirId && pending != null && !isMuted && activeWhirStreamId == 0) {
                    pendingWhirStart = null
                    currentWhirRate = pending.first
                    currentWhirVolume = pending.second
                    activeWhirStreamId = soundPool.play(
                        whirId,
                        pending.second,
                        pending.second,
                        1,
                        -1,
                        pending.first
                    )
                }
            }
        }

        val appContext = context.applicationContext
        engageId = soundPool.load(appContext, R.raw.sfx_cassette_engage, 1)
        stopId = soundPool.load(appContext, R.raw.sfx_cassette_stop, 1)
        whirId = soundPool.load(appContext, R.raw.sfx_cassette_whir_loop, 1)
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        if (muted) {
            cancelCoastDown()
            pendingWhirStart = null
            stopWhirOnly()
        }
    }

    fun startEngageAndWhir(rate: Float = 1.25f, whirVolume: Float = 0.34f, clickVolume: Float = 0.42f) {
        if (isMuted) return
        cancelCoastDown()
        val safeRate = rate.coerceIn(0.50f, 1.95f)
        val safeWhirVol = whirVolume.coerceIn(0f, 0.72f)
        val safeClickVol = clickVolume.coerceIn(0f, 0.80f)

        if (engageId in loadedIds) {
            soundPool.play(engageId, safeClickVol, safeClickVol, 2, 0, 1.0f)
        }

        currentWhirRate = safeRate
        currentWhirVolume = safeWhirVol
        if (activeWhirStreamId != 0) {
            soundPool.setRate(activeWhirStreamId, safeRate)
            soundPool.setVolume(activeWhirStreamId, safeWhirVol, safeWhirVol)
            return
        }

        if (whirId in loadedIds) {
            activeWhirStreamId = soundPool.play(whirId, safeWhirVol, safeWhirVol, 1, -1, safeRate)
        } else {
            pendingWhirStart = safeRate to safeWhirVol
        }
    }

    fun updateWhir(rate: Float, volume: Float) {
        if (isMuted) return
        cancelCoastDown()
        val safeRate = rate.coerceIn(0.50f, 1.95f)
        val safeVol = volume.coerceIn(0f, 0.72f)
        currentWhirRate = safeRate
        currentWhirVolume = safeVol
        val streamId = activeWhirStreamId
        if (streamId != 0) {
            soundPool.setRate(streamId, safeRate)
            soundPool.setVolume(streamId, safeVol, safeVol)
        } else if (whirId in loadedIds && safeVol > 0.02f) {
            activeWhirStreamId = soundPool.play(whirId, safeVol, safeVol, 1, -1, safeRate)
        }
    }

    /**
     * Smoothly winds the motor whir loop downward in pitch and volume like a real
     * cassette flywheel braking, then triggers the mechanical stop latch clunk.
     */
    fun stopWithLatch(clickVolume: Float = 0.40f, coastDownMs: Long = 220L) {
        pendingWhirStart = null
        cancelCoastDown()

        val streamId = activeWhirStreamId
        if (isMuted) {
            stopWhirOnly()
            return
        }

        if (streamId == 0 || coastDownMs <= 40L) {
            stopWhirOnly()
            playStopLatch(clickVolume)
            return
        }

        val startRate = currentWhirRate.coerceIn(0.55f, 1.95f)
        val startVol = currentWhirVolume.coerceIn(0.05f, 0.72f)
        val endRate = 0.50f
        val steps = (coastDownMs / 18L).toInt().coerceIn(6, 18)
        val stepDelayMs = (coastDownMs / steps).coerceAtLeast(12L)
        var step = 0

        val runnable = object : Runnable {
            override fun run() {
                if (activeWhirStreamId != streamId || isMuted) {
                    coastDownRunnable = null
                    return
                }
                step++
                val t = (step.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
                // Exponential deceleration feel for flywheel coast-down
                val rateNow = startRate + (endRate - startRate) * (t * t)
                val volNow = startVol * (1f - t) * (1f - t * 0.35f)
                soundPool.setRate(streamId, rateNow.coerceIn(0.50f, 1.95f))
                soundPool.setVolume(streamId, volNow.coerceIn(0f, 1f), volNow.coerceIn(0f, 1f))
                currentWhirRate = rateNow
                currentWhirVolume = volNow

                if (step < steps) {
                    mainHandler.postDelayed(this, stepDelayMs)
                } else {
                    coastDownRunnable = null
                    stopWhirOnly()
                    playStopLatch(clickVolume)
                }
            }
        }
        coastDownRunnable = runnable
        mainHandler.postDelayed(runnable, stepDelayMs)
    }

    /**
     * Plays a brief motor wind-down hum paired with the stop latch click when pausing playback.
     */
    fun playTapeStopEffect(durationMs: Long = 320L, latchVolume: Float = 0.44f) {
        if (isMuted) return
        cancelCoastDown()
        val safeDur = durationMs.coerceIn(180L, 650L)
        if (whirId in loadedIds && activeWhirStreamId == 0) {
            currentWhirRate = 1.02f
            currentWhirVolume = 0.16f
            activeWhirStreamId = soundPool.play(whirId, 0.16f, 0.16f, 1, -1, 1.02f)
            stopWithLatch(clickVolume = latchVolume, coastDownMs = safeDur)
        } else {
            stopWithLatch(clickVolume = latchVolume, coastDownMs = safeDur)
        }
    }

    fun playTapeStartEngage(volume: Float = 0.36f) {
        if (isMuted || engageId !in loadedIds) return
        val safeVol = volume.coerceIn(0f, 0.75f)
        soundPool.play(engageId, safeVol, safeVol, 2, 0, 0.96f)
    }

    fun playStopLatch(clickVolume: Float = 0.40f) {
        if (isMuted || clickVolume <= 0f || stopId !in loadedIds) return
        val safeClick = clickVolume.coerceIn(0f, 0.80f)
        soundPool.play(stopId, safeClick, safeClick, 2, 0, 1.0f)
    }

    fun playQuickSkipClick(isRewind: Boolean = false) {
        if (isMuted) return
        val rate = if (isRewind) 0.92f else 1.08f
        if (engageId in loadedIds) {
            soundPool.play(engageId, 0.34f, 0.34f, 2, 0, rate)
        }
    }

    /**
     * Crisp double mechanical click mimicking ejecting, flipping a cassette shell over,
     * and snapping it back onto the deck spindles.
     */
    fun playTapeFlipClack(toSideB: Boolean) {
        if (isMuted) return
        if (stopId in loadedIds) {
            soundPool.play(stopId, 0.38f, 0.38f, 2, 0, if (toSideB) 0.96f else 1.05f)
        }
        mainHandler.postDelayed({
            if (!isMuted && engageId in loadedIds) {
                soundPool.play(engageId, 0.42f, 0.42f, 2, 0, if (toSideB) 1.06f else 0.95f)
            }
        }, 145L)
    }

    private fun cancelCoastDown() {
        coastDownRunnable?.let { mainHandler.removeCallbacks(it) }
        coastDownRunnable = null
    }

    private fun stopWhirOnly() {
        val streamId = activeWhirStreamId
        if (streamId != 0) {
            soundPool.stop(streamId)
            activeWhirStreamId = 0
            currentWhirVolume = 0f
        }
    }

    fun release() {
        cancelCoastDown()
        pendingWhirStart = null
        stopWhirOnly()
        soundPool.release()
    }
}

@Composable
fun rememberCassetteTransportSfx(isMuted: Boolean): CassetteTransportSfx {
    val context = LocalContext.current
    val sfx = remember(context) { CassetteTransportSfx(context) }
    sfx.setMuted(isMuted)
    DisposableEffect(sfx) {
        onDispose {
            sfx.release()
        }
    }
    return sfx
}
