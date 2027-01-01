package com.example

import com.example.playback.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackProgressTest {

    @Test
    fun fraction_handlesZeroMidAndOverflowDurationsSafely() {
        assertEquals(0f, PlaybackProgress(500L, 0L).fraction, 0.001f)
        assertEquals(0f, PlaybackProgress(-100L, 10_000L).fraction, 0.001f)
        assertEquals(0.5f, PlaybackProgress(5_000L, 10_000L).fraction, 0.001f)
        assertEquals(1f, PlaybackProgress(12_000L, 10_000L).fraction, 0.001f)
    }
}
