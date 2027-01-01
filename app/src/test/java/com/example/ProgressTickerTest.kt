package com.example

import com.example.playback.SleepTimerController
import com.example.playback.SleepTimerOption
import com.example.playback.SleepTimerState
import com.example.playback.computeEndOfTapeFadeMs
import com.example.playback.computeProgressTickDelayMs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressTickerTest {

    @Test
    fun computeProgressTickDelayMs_uses500msIdleAnd65msWhenActive() {
        assertEquals(
            500L,
            computeProgressTickDelayMs(
                fadeEnabled = false,
                endOfTapeArmed = false,
                progressSubscriberCount = 0
            )
        )
        assertEquals(
            65L,
            computeProgressTickDelayMs(
                fadeEnabled = true,
                endOfTapeArmed = false,
                progressSubscriberCount = 0
            )
        )
        assertEquals(
            65L,
            computeProgressTickDelayMs(
                fadeEnabled = false,
                endOfTapeArmed = true,
                progressSubscriberCount = 0
            )
        )
        assertEquals(
            65L,
            computeProgressTickDelayMs(
                fadeEnabled = false,
                endOfTapeArmed = false,
                progressSubscriberCount = 1
            )
        )
    }

    @Test
    fun computeEndOfTapeFadeMs_respectsDefaultAndClampsConfiguredDuration() {
        assertEquals(900L, computeEndOfTapeFadeMs(fadeEnabled = false, fadeDurationSec = 3.0f))
        assertEquals(700L, computeEndOfTapeFadeMs(fadeEnabled = true, fadeDurationSec = 0.2f))
        assertEquals(2500L, computeEndOfTapeFadeMs(fadeEnabled = true, fadeDurationSec = 2.5f))
        assertEquals(4500L, computeEndOfTapeFadeMs(fadeEnabled = true, fadeDurationSec = 8.0f))
    }

    @Test
    fun sleepTimerController_countdownExpiresAndTriggersFadeOutCallback() = runTest {
        var latestState = SleepTimerState()
        var expiredCount = 0
        val timer = SleepTimerController(
            scope = backgroundScope,
            onStateChanged = { latestState = it },
            onTimerExpiredFadeOut = { expiredCount++ }
        )

        timer.setTimer(SleepTimerOption.MIN_15)
        assertEquals(SleepTimerOption.MIN_15, latestState.option)
        assertEquals(15 * 60_000L, latestState.remainingMs)
        assertTrue(latestState.isActive)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(14 * 60_000L, latestState.remainingMs)
        assertEquals(0, expiredCount)

        // Finish the remaining 14 minutes
        advanceTimeBy(14 * 60_000L)
        runCurrent()
        assertEquals(1, expiredCount)
        assertEquals(SleepTimerOption.OFF, latestState.option)
        assertFalse(latestState.isActive)
    }

    @Test
    fun sleepTimerController_endOfTapeConsumesOnceAndResets() = runTest {
        var latestState = SleepTimerState()
        val timer = SleepTimerController(
            scope = backgroundScope,
            onStateChanged = { latestState = it },
            onTimerExpiredFadeOut = {}
        )

        timer.setTimer(SleepTimerOption.END_OF_TAPE)
        assertEquals(SleepTimerOption.END_OF_TAPE, latestState.option)
        assertTrue(latestState.isActive)

        assertTrue(timer.consumeEndOfTape())
        assertEquals(SleepTimerOption.OFF, latestState.option)
        assertFalse(latestState.isActive)
        assertFalse(timer.consumeEndOfTape())
    }
}
