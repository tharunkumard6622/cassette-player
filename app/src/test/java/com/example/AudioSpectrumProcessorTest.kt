package com.example

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.example.playback.AudioSpectrumProcessor
import com.example.playback.AudioTelemetryBus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class AudioSpectrumProcessorTest {

    private lateinit var processor: AudioSpectrumProcessor

    @Before
    fun setup() {
        processor = AudioSpectrumProcessor()
        AudioTelemetryBus.reset()
    }

    @Test
    fun bassTone_excitesBassEnergyAboveFxEnergy() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            AudioTelemetryBus.telemetry.collect {}
        }
        processor.flush(sampleRateHz = 22050, channelCount = 1, encoding = C.ENCODING_PCM_16BIT)
        val buffer = generateSinePcm16(freqHz = 80.0, sampleRate = 22050, frames = 1024, amplitude = 0.8)
        processor.handleBuffer(buffer)

        val telemetry = AudioTelemetryBus.telemetry.value
        assertTrue("Expected positive RMS level", telemetry.rmsNormalized > 0.3f)
        assertTrue("Expected bass > fx for 80Hz tone", telemetry.bassEnergy > telemetry.fxEnergy)
    }

    @Test
    fun highFxTone_excitesFxEnergyAboveBassEnergy() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            AudioTelemetryBus.telemetry.collect {}
        }
        processor.flush(sampleRateHz = 22050, channelCount = 1, encoding = C.ENCODING_PCM_16BIT)
        val buffer = generateSinePcm16(freqHz = 6000.0, sampleRate = 22050, frames = 1024, amplitude = 0.8)
        processor.handleBuffer(buffer)

        val telemetry = AudioTelemetryBus.telemetry.value
        assertTrue("Expected positive RMS level", telemetry.rmsNormalized > 0.3f)
        assertTrue("Expected fx > bass for 6kHz tone", telemetry.fxEnergy > telemetry.bassEnergy)
    }

    private fun generateSinePcm16(
        freqHz: Double,
        sampleRate: Int,
        frames: Int,
        amplitude: Double
    ): ByteBuffer {
        val bb = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude * 32767.0).toInt()
            bb.putShort(sample.coerceIn(-32767, 32767).toShort())
        }
        bb.flip()
        return bb
    }
}
