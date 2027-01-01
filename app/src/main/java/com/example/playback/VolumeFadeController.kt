package com.example.playback

import androidx.media3.common.PlaybackParameters
import androidx.media3.session.MediaController
import com.example.data.FadeCurve
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class BoundaryFadeDecision(
    val gain: Float,
    val shouldTriggerCrossfadeAdvance: Boolean
)

class VolumeFadeController(
    private val scope: CoroutineScope
) {
    private var fadeJob: Job? = null

    @Volatile
    var isManualFadeRunning: Boolean = false
        private set

    @Volatile
    var masterVolume: Float = 1f

    fun cancel(resetVolumeOnController: MediaController? = null) {
        fadeJob?.cancel()
        fadeJob = null
        isManualFadeRunning = false
        TapeMotorBus.reset()
        if (resetVolumeOnController != null) {
            resetVolumeOnController.playbackParameters = PlaybackParameters.DEFAULT
            resetVolumeOnController.volume = masterVolume.coerceIn(0f, 1f)
        }
    }

    /**
     * Realistic mechanical cassette tape start: pinch roller engages with a click and
     * capstan accelerates playback speed, pitch, and low-pass cutoff cleanly up to 1.0x.
     */
    fun startTapeMotorStart(
        ctrl: MediaController,
        durationMs: Long,
        curve: FadeCurve,
        onEngageClick: () -> Unit = {}
    ) {
        fadeJob?.cancel()
        isManualFadeRunning = true
        fadeJob = scope.launch {
            try {
                val safeDur = durationMs.coerceIn(220L, 1200L)
                val target = masterVolume.coerceIn(0f, 1f)
                val startSpeed = 0.44f
                val stepMs = 20L
                val steps = (safeDur / stepMs).toInt().coerceIn(8, 60)

                onEngageClick()
                ctrl.playbackParameters = PlaybackParameters(startSpeed, startSpeed)
                ctrl.volume = target * 0.28f
                TapeMotorBus.update(
                    lowPassCutoffHz = 950f,
                    highPassCutoffHz = 20f,
                    filterMix = 0.72f,
                    resonanceQ = 0.96f,
                    hissLevel = 0.012f,
                    drive = 1.12f
                )
                ctrl.play()

                for (i in 1..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    // Capstan accelerates briskly into steady speed
                    val motorProgress = 1f - (1f - t).pow(2.1f)
                    val speedNow = (startSpeed + (1f - startSpeed) * motorProgress).coerceIn(0.42f, 1f)
                    val cutoffHz = 950f * (TapeMotorBus.OPEN_CUTOFF_HZ / 950f).pow(motorProgress)
                    val mixNow = (1f - motorProgress).coerceIn(0f, 1f)
                    val hissNow = 0.012f * (1f - motorProgress)
                    val gain = (0.28f + 0.72f * evaluateCurve(t, curve)).coerceIn(0f, 1f)

                    ctrl.playbackParameters = PlaybackParameters(speedNow, speedNow)
                    ctrl.volume = target * gain
                    TapeMotorBus.update(
                        lowPassCutoffHz = cutoffHz,
                        highPassCutoffHz = 20f,
                        filterMix = mixNow * 0.75f,
                        resonanceQ = 0.80f + 0.16f * mixNow,
                        hissLevel = hissNow,
                        drive = 1.0f + 0.12f * mixNow
                    )
                    delay(safeDur / steps)
                }
            } finally {
                TapeMotorBus.reset()
                ctrl.playbackParameters = PlaybackParameters.DEFAULT
                ctrl.volume = masterVolume.coerceIn(0f, 1f)
                isManualFadeRunning = false
            }
        }
    }

    /**
     * Realistic mechanical cassette tape stop: flywheel decelerates pitch and tempo together,
     * resonant low-pass filter sweeps smoothly down to simulate head high-frequency loss,
     * oxide hiss swells subtly, and the mechanical stop latch clicks cleanly at arrest.
     */
    fun startTapeStopPause(
        ctrl: MediaController,
        durationMs: Long,
        curve: FadeCurve,
        onStopStart: (Long) -> Unit = {},
        onLatchClick: () -> Unit = {}
    ) {
        fadeJob?.cancel()
        isManualFadeRunning = true
        fadeJob = scope.launch {
            var latchFired = false
            try {
                val safeDur = durationMs.coerceIn(320L, 1100L)
                val startVol = ctrl.volume.coerceIn(0f, 1f)
                val stepMs = 20L
                val steps = (safeDur / stepMs).toInt().coerceIn(12, 55)
                val minSpeed = 0.15f
                val maxCutoff = TapeMotorBus.OPEN_CUTOFF_HZ
                val minCutoff = 260f

                onStopStart(safeDur)

                for (i in 1..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    // Heavy flywheel inertia curve: gentle initial drop then steeper brake arrest
                    val decelCurve = t.pow(1.42f)
                    val speedNow = (1f - decelCurve * (1f - minSpeed)).coerceIn(minSpeed, 1f)
                    val cutoffHz = maxCutoff * (minCutoff / maxCutoff).pow(decelCurve)
                    val filterMix = (decelCurve * 1.15f).coerceIn(0f, 1f)
                    val hissNow = 0.004f + 0.020f * sinBell(t)
                    val qNow = 0.80f + 0.36f * sinBell(t)
                    val driveNow = 1.0f + 0.18f * decelCurve

                    // Preserve full body while winding down, tapering smoothly on the tail to avoid pops
                    val volTail = if (t < 0.42f) {
                        1f - t * 0.12f
                    } else {
                        val tailT = (1f - (t - 0.42f) / 0.58f).coerceIn(0f, 1f)
                        0.95f * evaluateCurve(tailT, curve)
                    }

                    ctrl.playbackParameters = PlaybackParameters(speedNow, speedNow)
                    ctrl.volume = startVol * volTail
                    TapeMotorBus.update(
                        lowPassCutoffHz = cutoffHz,
                        highPassCutoffHz = 20f + 95f * decelCurve,
                        filterMix = filterMix,
                        resonanceQ = qNow,
                        hissLevel = hissNow,
                        drive = driveNow
                    )

                    if (!latchFired && t >= 0.88f) {
                        latchFired = true
                        onLatchClick()
                    }
                    delay(safeDur / steps)
                }

                if (!latchFired) {
                    onLatchClick()
                }
                ctrl.pause()
            } finally {
                TapeMotorBus.reset()
                ctrl.playbackParameters = PlaybackParameters.DEFAULT
                ctrl.volume = masterVolume.coerceIn(0f, 1f)
                isManualFadeRunning = false
            }
        }
    }

    private fun sinBell(t: Float): Float = kotlin.math.sin(PI * t.coerceIn(0f, 1f)).toFloat()

    fun startFadeIn(
        ctrl: MediaController,
        durationMs: Long,
        curve: FadeCurve,
        startGain: Float = 0f
    ) {
        fadeJob?.cancel()
        isManualFadeRunning = true
        fadeJob = scope.launch {
            try {
                TapeMotorBus.reset()
                ctrl.playbackParameters = PlaybackParameters.DEFAULT
                val safeStart = startGain.coerceIn(0f, 1f)
                val target = masterVolume.coerceIn(0f, 1f)
                val steps = (durationMs / 40L).toInt().coerceIn(6, 100)
                ctrl.volume = target * safeStart
                for (i in 1..steps) {
                    val t = i.toFloat() / steps
                    val shaped = safeStart + (1f - safeStart) * evaluateCurve(t, curve)
                    ctrl.volume = target * shaped
                    delay(durationMs / steps)
                }
                ctrl.volume = target
            } finally {
                isManualFadeRunning = false
            }
        }
    }

    fun startFadeOutPause(ctrl: MediaController, fadeOutMs: Long, curve: FadeCurve) {
        fadeJob?.cancel()
        isManualFadeRunning = true
        fadeJob = scope.launch {
            try {
                val steps = (fadeOutMs / 35L).toInt().coerceIn(5, 36)
                val startVol = ctrl.volume.coerceIn(0f, 1f)
                for (i in 1..steps) {
                    val t = 1f - (i.toFloat() / steps)
                    ctrl.volume = startVol * evaluateCurve(t, curve)
                    delay(fadeOutMs / steps)
                }
                ctrl.pause()
                ctrl.volume = masterVolume.coerceIn(0f, 1f)
            } finally {
                TapeMotorBus.reset()
                ctrl.playbackParameters = PlaybackParameters.DEFAULT
                isManualFadeRunning = false
            }
        }
    }

    fun runFadeOutThenAction(
        ctrl: MediaController,
        fadeOutMs: Long,
        fadeInMs: Long,
        curve: FadeCurve,
        crossfadeBlendFloor: Float = 0f,
        action: () -> Unit
    ) {
        fadeJob?.cancel()
        isManualFadeRunning = true
        fadeJob = scope.launch {
            try {
                TapeMotorBus.reset()
                ctrl.playbackParameters = PlaybackParameters.DEFAULT
                val floor = crossfadeBlendFloor.coerceIn(0f, 0.5f)
                val startVol = ctrl.volume.coerceIn(0f, 1f)
                val outSteps = (fadeOutMs / 35L).toInt().coerceIn(4, 30)
                for (i in 1..outSteps) {
                    val t = 1f - (i.toFloat() / outSteps)
                    val shaped = floor + (1f - floor) * evaluateCurve(t, curve)
                    ctrl.volume = startVol * shaped
                    delay(fadeOutMs / outSteps)
                }
                ctrl.volume = masterVolume.coerceIn(0f, 1f) * floor
                action()
                val inSteps = (fadeInMs / 40L).toInt().coerceIn(6, 90)
                for (i in 1..inSteps) {
                    val t = i.toFloat() / inSteps
                    val target = masterVolume.coerceIn(0f, 1f)
                    val shaped = floor + (1f - floor) * evaluateCurve(t, curve)
                    ctrl.volume = target * shaped
                    delay(fadeInMs / inSteps)
                }
                ctrl.volume = masterVolume.coerceIn(0f, 1f)
            } finally {
                TapeMotorBus.reset()
                ctrl.playbackParameters = PlaybackParameters.DEFAULT
                isManualFadeRunning = false
            }
        }
    }

    /**
     * Evaluates boundary fade gain and optional early crossfade handoff.
     * Returns true when [crossfadeEnabled] reaches the seamless early handoff window.
     */
    fun applyBoundaryFade(
        ctrl: MediaController,
        positionMs: Long,
        durationMs: Long,
        fadeDurationSec: Float,
        curve: FadeCurve,
        crossfadeEnabled: Boolean = false
    ): Boolean {
        if (isManualFadeRunning || durationMs <= 0L) return false
        val decision = computeBoundaryFade(
            positionMs = positionMs,
            durationMs = durationMs,
            fadeDurationSec = fadeDurationSec,
            curve = curve,
            crossfadeEnabled = crossfadeEnabled
        ) ?: return false

        val target = masterVolume.coerceIn(0f, 1f)
        ctrl.volume = target * decision.gain
        return decision.shouldTriggerCrossfadeAdvance
    }

    fun computeBoundaryFade(
        positionMs: Long,
        durationMs: Long,
        fadeDurationSec: Float,
        curve: FadeCurve,
        crossfadeEnabled: Boolean = false
    ): BoundaryFadeDecision? {
        if (durationMs <= 0L || fadeDurationSec <= 0f) return null
        val fadeMs = (fadeDurationSec * 1000f).toLong().coerceAtLeast(100L)
        if (durationMs <= fadeMs * 2L) return null
        val remaining = durationMs - positionMs
        if (remaining !in 1L..fadeMs) return null

        val t = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
        if (!crossfadeEnabled) {
            return BoundaryFadeDecision(
                gain = evaluateCurve(t, curve),
                shouldTriggerCrossfadeAdvance = false
            )
        }

        // Crossfade mode: keep equal-power energy through the tail and hand off seamlessly
        val equalPower = sqrt(evaluateCurve(t, curve)).coerceIn(0.18f, 1f)
        val handoffWindowMs = min(fadeMs / 3L, 420L).coerceAtLeast(180L)
        return BoundaryFadeDecision(
            gain = equalPower,
            shouldTriggerCrossfadeAdvance = remaining <= handoffWindowMs
        )
    }

    fun evaluateCurve(t: Float, curve: FadeCurve): Float {
        val clamped = t.coerceIn(0f, 1f)
        return when (curve) {
            FadeCurve.SMOOTH -> (0.5f * (1f - cos(PI * clamped))).toFloat()
            FadeCurve.LINEAR -> clamped
            FadeCurve.TAPE_WARM -> clamped.pow(1.65f)
        }
    }
}
