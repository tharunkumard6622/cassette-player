package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Lock-free control bus driving real-time cassette tape motor DSP filtering inside
 * [TapeMotorAudioProcessor]. Uses primitive @Volatile fields so the audio render thread
 * reads live cutoff, resonance, and hiss parameters with zero allocations.
 */
object TapeMotorBus {
    @Volatile
    var lowPassCutoffHz: Float = OPEN_CUTOFF_HZ
        private set

    @Volatile
    var highPassCutoffHz: Float = 20f
        private set

    @Volatile
    var filterMix: Float = 0f
        private set

    @Volatile
    var resonanceQ: Float = 0.78f
        private set

    @Volatile
    var hissLevel: Float = 0f
        private set

    @Volatile
    var drive: Float = 1.0f
        private set

    val isBypassed: Boolean
        get() = filterMix <= 0.002f && hissLevel <= 0.0005f

    const val OPEN_CUTOFF_HZ = 18500f

    fun update(
        lowPassCutoffHz: Float,
        highPassCutoffHz: Float = 20f,
        filterMix: Float,
        resonanceQ: Float = 0.85f,
        hissLevel: Float = 0f,
        drive: Float = 1.0f
    ) {
        this.lowPassCutoffHz = lowPassCutoffHz.coerceIn(180f, OPEN_CUTOFF_HZ)
        this.highPassCutoffHz = highPassCutoffHz.coerceIn(20f, 650f)
        this.filterMix = filterMix.coerceIn(0f, 1f)
        this.resonanceQ = resonanceQ.coerceIn(0.65f, 1.85f)
        this.hissLevel = hissLevel.coerceIn(0f, 0.06f)
        this.drive = drive.coerceIn(1.0f, 1.75f)
    }

    /**
     * Shapes audio while holding rewind or fast-forward: mid-focused warm tape head
     * resonance with speed-dependent oxide hiss.
     */
    fun applyTransportSeekFilter(
        active: Boolean,
        isRewind: Boolean,
        speedMultiplier: Float
    ) {
        if (!active) {
            reset()
            return
        }
        val normSpeed = ((speedMultiplier - 0.5f) / 1.4f).coerceIn(0f, 1f)
        val lpHz = if (isRewind) {
            1650f + normSpeed * 1050f
        } else {
            2100f + normSpeed * 1350f
        }
        val hpHz = if (isRewind) 230f + normSpeed * 90f else 180f + normSpeed * 70f
        update(
            lowPassCutoffHz = lpHz,
            highPassCutoffHz = hpHz,
            filterMix = 0.78f + normSpeed * 0.16f,
            resonanceQ = 1.08f,
            hissLevel = 0.012f + normSpeed * 0.014f,
            drive = 1.18f + normSpeed * 0.14f
        )
    }

    fun reset() {
        lowPassCutoffHz = OPEN_CUTOFF_HZ
        highPassCutoffHz = 20f
        filterMix = 0f
        resonanceQ = 0.78f
        hissLevel = 0f
        drive = 1.0f
    }
}

/**
 * Real-time ExoPlayer [AudioProcessor] modeling analog cassette tape head physics:
 * - Zero-cost pass-through during normal listening ([TapeMotorBus.isBypassed])
 * - Per-channel 2-pole resonant biquad low-pass filter sweeping down as tape speed falls
 * - 1-pole high-pass head contour during rewind / fast-forward chatter
 * - Subtle soft analog saturation and warm filtered oxide hiss when motor filtering engages
 */
@UnstableApi
class TapeMotorAudioProcessor : BaseAudioProcessor() {

    private companion object {
        const val MAX_CHANNELS = 8
    }

    // Biquad low-pass filter state per channel
    private val lpX1 = FloatArray(MAX_CHANNELS)
    private val lpX2 = FloatArray(MAX_CHANNELS)
    private val lpY1 = FloatArray(MAX_CHANNELS)
    private val lpY2 = FloatArray(MAX_CHANNELS)

    // 1-pole high-pass filter state per channel (rewind / FF head contour)
    private val hpPrevX = FloatArray(MAX_CHANNELS)
    private val hpPrevY = FloatArray(MAX_CHANNELS)

    // Biquad coefficients
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var hpAlpha = 0f

    private var lastSampleRate = -1
    private var lastLpHz = -1f
    private var lastHpHz = -1f
    private var lastQ = -1f

    // Fast deterministic noise state for warm oxide hiss
    private var rngState: Int = 0x5A3C9E17
    private var hissSmooth: Float = 0f
    private var smoothedMix: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> {
                if (inputAudioFormat.channelCount in 1..MAX_CHANNELS) {
                    inputAudioFormat
                } else {
                    AudioProcessor.AudioFormat.NOT_SET
                }
            }
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val targetMix = TapeMotorBus.filterMix
        val targetHiss = TapeMotorBus.hissLevel

        // Pristine zero-math pass-through when bypassed and ramp has settled
        if (TapeMotorBus.isBypassed && smoothedMix <= 0.001f) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val chCount = inputAudioFormat.channelCount.coerceIn(1, MAX_CHANNELS)
        ensureCoefficients(sr, TapeMotorBus.lowPassCutoffHz, TapeMotorBus.highPassCutoffHz, TapeMotorBus.resonanceQ)

        val drive = TapeMotorBus.drive
        val useDrive = drive > 1.02f
        val mixStep = if (targetMix > smoothedMix) 0.0065f else 0.0055f

        val out = replaceOutputBuffer(remaining).order(ByteOrder.LITTLE_ENDIAN)
        val src = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameCount = remaining / (2 * chCount)
                for (f in 0 until frameCount) {
                    smoothedMix = moveToward(smoothedMix, targetMix, mixStep)
                    val hissSample = nextWarmHiss(targetHiss)
                    val dryMix = 1f - smoothedMix
                    val wetMix = smoothedMix

                    for (ch in 0 until chCount) {
                        val raw = src.short.toInt() / 32768f
                        val wet = processSample(ch, raw, drive, useDrive, hissSample)
                        val mixed = (raw * dryMix + wet * wetMix).coerceIn(-1f, 1f)
                        val pcm = (mixed * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        out.putShort(pcm.toShort())
                    }
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameCount = remaining / (4 * chCount)
                for (f in 0 until frameCount) {
                    smoothedMix = moveToward(smoothedMix, targetMix, mixStep)
                    val hissSample = nextWarmHiss(targetHiss)
                    val dryMix = 1f - smoothedMix
                    val wetMix = smoothedMix

                    for (ch in 0 until chCount) {
                        val raw = src.float
                        val wet = processSample(ch, raw, drive, useDrive, hissSample)
                        out.putFloat((raw * dryMix + wet * wetMix).coerceIn(-1f, 1f))
                    }
                }
            }
            else -> {
                out.put(src)
            }
        }
        src.position(src.limit())
        out.flip()
    }

    private fun processSample(
        ch: Int,
        input: Float,
        drive: Float,
        useDrive: Boolean,
        hiss: Float
    ): Float {
        // 1. Optional subtle analog saturation simulating stressed magnetic oxide
        val saturated = if (useDrive) {
            (tanh((input * drive).toDouble()) / tanh(drive.toDouble())).toFloat()
        } else {
            input
        }

        // 2. Cascaded 1-pole high-pass contour (active during rewind / FF chatter)
        val hpOut = if (hpAlpha > 0.001f) {
            val y = hpAlpha * (hpPrevY[ch] + saturated - hpPrevX[ch])
            hpPrevX[ch] = saturated
            hpPrevY[ch] = y
            y
        } else {
            saturated
        }

        // 3. 2-pole resonant low-pass filter tracking falling tape head speed
        val x0 = hpOut
        val y0 = b0 * x0 + b1 * lpX1[ch] + b2 * lpX2[ch] - a1 * lpY1[ch] - a2 * lpY2[ch]
        lpX2[ch] = lpX1[ch]
        lpX1[ch] = x0
        lpY2[ch] = lpY1[ch]
        lpY1[ch] = y0

        return y0 + hiss
    }

    private fun nextWarmHiss(level: Float): Float {
        if (level <= 0.0005f) return 0f
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        val white = ((x and 0xFFFF) / 32768f) - 1f
        // Gentle 1-pole low-pass shaping gives warm ferric-oxide hiss rather than harsh static
        hissSmooth += (white - hissSmooth) * 0.28f
        return hissSmooth * level
    }

    private fun ensureCoefficients(sampleRate: Int, lpHzRaw: Float, hpHzRaw: Float, q: Float) {
        val nyquist = sampleRate * 0.45f
        val lpHz = lpHzRaw.coerceIn(140f, nyquist)
        val hpHz = hpHzRaw.coerceIn(20f, (nyquist * 0.5f).coerceAtLeast(25f))

        val lpChanged = lastLpHz < 0f || abs(lpHz - lastLpHz) > lastLpHz * 0.015f
        val hpChanged = lastHpHz < 0f || abs(hpHz - lastHpHz) > 4f
        val qChanged = lastQ < 0f || abs(q - lastQ) > 0.03f
        if (sampleRate == lastSampleRate && !lpChanged && !hpChanged && !qChanged) return

        lastSampleRate = sampleRate
        lastLpHz = lpHz
        lastHpHz = hpHz
        lastQ = q

        val omega = (2.0 * PI * lpHz / sampleRate).toFloat()
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2f * q)
        val invA0 = 1f / (1f + alpha)

        b0 = ((1f - cosW) * 0.5f) * invA0
        b1 = (1f - cosW) * invA0
        b2 = ((1f - cosW) * 0.5f) * invA0
        a1 = (-2f * cosW) * invA0
        a2 = (1f - alpha) * invA0

        hpAlpha = if (hpHz > 30f) {
            val rc = 1f / (2f * PI.toFloat() * hpHz)
            val dt = 1f / sampleRate
            rc / (rc + dt)
        } else {
            0f
        }
    }

    private fun moveToward(current: Float, target: Float, step: Float): Float = when {
        abs(target - current) <= step -> target
        target > current -> current + step
        else -> current - step
    }

    override fun onFlush() {
        clearFilterState()
    }

    override fun onReset() {
        clearFilterState()
        smoothedMix = 0f
        lastSampleRate = -1
        lastLpHz = -1f
        lastHpHz = -1f
        lastQ = -1f
    }

    private fun clearFilterState() {
        lpX1.fill(0f)
        lpX2.fill(0f)
        lpY1.fill(0f)
        lpY2.fill(0f)
        hpPrevX.fill(0f)
        hpPrevY.fill(0f)
        hissSmooth = 0f
    }
}
