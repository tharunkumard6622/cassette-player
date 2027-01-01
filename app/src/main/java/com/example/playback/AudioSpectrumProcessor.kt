package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class AudioSpectrumProcessor : TeeAudioProcessor.AudioBufferSink {

    companion object {
        private const val FFT_SIZE = 256
        private const val NUM_BANDS = 16
        private val TWIDDLE_COS = FloatArray(9) { stage ->
            val len = 1 shl (stage + 1)
            cos(-2.0 * PI / len).toFloat()
        }
        private val TWIDDLE_SIN = FloatArray(9) { stage ->
            val len = 1 shl (stage + 1)
            sin(-2.0 * PI / len).toFloat()
        }
        private val FREQ_BOOST = FloatArray(NUM_BANDS) { b ->
            1f + (b.toFloat() / NUM_BANDS) * 1.45f
        }
        private val LOG_NORM_DENOM = ln(1f + 16f)
    }

    private var sampleRateHz: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    private val ringBuffer = FloatArray(FFT_SIZE)
    private var writePos = 0
    private var samplesAccumulated = 0

    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)

    private var cachedBandSampleRate = -1
    private val bandBinStarts = IntArray(NUM_BANDS)
    private val bandBinEnds = IntArray(NUM_BANDS)

    private var smoothedRms = 0f
    private var smoothedPeak = 0f
    private val smoothedBands = FloatArray(NUM_BANDS)
    private var lastPublishTimeNs = 0L

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceAtLeast(1)
        this.encoding = encoding
        ringBuffer.fill(0f)
        writePos = 0
        samplesAccumulated = 0
        smoothedRms = 0f
        smoothedPeak = 0f
        smoothedBands.fill(0f)
        ensureBandCache()
        AudioTelemetryBus.reset()
    }

    private fun ensureBandCache() {
        if (cachedBandSampleRate == sampleRateHz) return
        cachedBandSampleRate = sampleRateHz
        val nyquistBins = FFT_SIZE / 2
        val binHz = sampleRateHz.toFloat() / FFT_SIZE
        val minFreq = 35f
        val maxFreq = min(sampleRateHz / 2f, 10500f).coerceAtLeast(1000f)
        val logRatio = ln(maxFreq / minFreq)

        for (b in 0 until NUM_BANDS) {
            val fStart = minFreq * kotlin.math.exp((b.toFloat() / NUM_BANDS) * logRatio)
            val fEnd = minFreq * kotlin.math.exp(((b + 1).toFloat() / NUM_BANDS) * logRatio)
            val binStart = (fStart / binHz).toInt().coerceIn(1, nyquistBins - 1)
            val binEnd = max(binStart, (fEnd / binHz).toInt().coerceIn(1, nyquistBins - 1))
            bandBinStarts[b] = binStart
            bandBinEnds[b] = binEnd
        }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!AudioTelemetryBus.shouldAnalyze) return
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val remaining = dup.remaining()
        if (remaining <= 0) return

        var sumSquares = 0.0
        var frameCount = 0
        val chCount = channelCount

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val bytesPerFrame = 2 * chCount
                val totalFrames = remaining / bytesPerFrame
                val ringStartFrame = (totalFrames - FFT_SIZE).coerceAtLeast(0)
                val invChannels = 1f / (32768f * chCount)
                for (f in 0 until totalFrames) {
                    var sum = 0
                    for (ch in 0 until chCount) {
                        sum += dup.short.toInt()
                    }
                    val mono = sum * invChannels
                    sumSquares += (mono * mono).toDouble()
                    frameCount++
                    if (f >= ringStartFrame) {
                        ringBuffer[writePos] = mono
                        writePos = (writePos + 1) and (FFT_SIZE - 1)
                        samplesAccumulated++
                    }
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val bytesPerFrame = 4 * chCount
                val totalFrames = remaining / bytesPerFrame
                val ringStartFrame = (totalFrames - FFT_SIZE).coerceAtLeast(0)
                val invChannels = 1f / chCount
                for (f in 0 until totalFrames) {
                    var sum = 0f
                    for (ch in 0 until chCount) {
                        sum += dup.float
                    }
                    val clamped = (sum * invChannels).coerceIn(-1f, 1f)
                    sumSquares += (clamped * clamped).toDouble()
                    frameCount++
                    if (f >= ringStartFrame) {
                        ringBuffer[writePos] = clamped
                        writePos = (writePos + 1) and (FFT_SIZE - 1)
                        samplesAccumulated++
                    }
                }
            }
            else -> return
        }

        if (frameCount == 0) return

        val nowNs = System.nanoTime()
        // Throttle UI state updates to ~45 Hz
        if (nowNs - lastPublishTimeNs < 22_000_000L && samplesAccumulated < FFT_SIZE) return
        lastPublishTimeNs = nowNs

        val instantRms = sqrt(sumSquares / frameCount).toFloat().coerceIn(0f, 1f)
        val db = if (instantRms > 1e-4f) (20f * log10(instantRms)).coerceIn(-54f, 0f) else -54f
        val normFromDb = ((db + 54f) / 54f).coerceIn(0f, 1f)
        val displayRms = (normFromDb * 0.72f + instantRms * 0.65f).coerceIn(0f, 1f)

        smoothedRms = if (displayRms > smoothedRms) {
            smoothedRms + (displayRms - smoothedRms) * 0.58f
        } else {
            smoothedRms + (displayRms - smoothedRms) * 0.22f
        }

        smoothedPeak = if (smoothedRms >= smoothedPeak) {
            smoothedRms
        } else {
            (smoothedPeak - 0.018f).coerceAtLeast(smoothedRms)
        }

        computeSpectrumBands()

        var bassSum = 0f
        for (i in 0..3) bassSum += smoothedBands[i]
        var midSum = 0f
        for (i in 4..9) midSum += smoothedBands[i]
        var fxSum = 0f
        for (i in 10..15) fxSum += smoothedBands[i]

        AudioTelemetryBus.publish(
            AudioTelemetry(
                rmsNormalized = smoothedRms,
                peakNormalized = smoothedPeak,
                levelDb = db,
                bassEnergy = (bassSum * 0.25f).coerceIn(0f, 1f),
                midEnergy = (midSum / 6f).coerceIn(0f, 1f),
                fxEnergy = (fxSum / 6f).coerceIn(0f, 1f)
            )
        )
    }

    private fun computeSpectrumBands() {
        ensureBandCache()
        for (i in 0 until FFT_SIZE) {
            val idx = (writePos + i) and (FFT_SIZE - 1)
            real[i] = ringBuffer[idx] * hannWindow[i]
            imag[i] = 0f
        }
        fftInPlace(real, imag)

        val invHalfFft = 1f / (FFT_SIZE / 2f)
        for (b in 0 until NUM_BANDS) {
            val binStart = bandBinStarts[b]
            val binEnd = bandBinEnds[b]

            var maxMagSq = 0f
            for (k in binStart..binEnd) {
                val rk = real[k]
                val ik = imag[k]
                val magSq = rk * rk + ik * ik
                if (magSq > maxMagSq) maxMagSq = magSq
            }
            val maxMag = sqrt(maxMagSq) * invHalfFft

            // Perceptual weighting & log compression so bass and high-frequency FX both shine
            val scaled = (ln(1f + maxMag * 28f * FREQ_BOOST[b]) / LOG_NORM_DENOM).coerceIn(0f, 1f)

            smoothedBands[b] = if (scaled > smoothedBands[b]) {
                smoothedBands[b] + (scaled - smoothedBands[b]) * 0.62f
            } else {
                smoothedBands[b] + (scaled - smoothedBands[b]) * 0.24f
            }
        }
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        var stage = 0
        while (len <= n) {
            val wlenRe = TWIDDLE_COS[stage]
            val wlenIm = TWIDDLE_SIN[stage]
            val halfLen = len shr 1
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until halfLen) {
                    val idx1 = i + k
                    val idx2 = idx1 + halfLen
                    val uRe = re[idx1]
                    val uIm = im[idx1]
                    val vRe = re[idx2] * wRe - im[idx2] * wIm
                    val vIm = re[idx2] * wIm + im[idx2] * wRe
                    re[idx1] = uRe + vRe
                    im[idx1] = uIm + vIm
                    re[idx2] = uRe - vRe
                    im[idx2] = uIm - vIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
            stage++
        }
    }
}
