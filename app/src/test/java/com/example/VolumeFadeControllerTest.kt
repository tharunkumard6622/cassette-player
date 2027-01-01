package com.example

import com.example.data.FadeCurve
import com.example.playback.VolumeFadeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VolumeFadeControllerTest {

    private lateinit var scope: CoroutineScope
    private lateinit var controller: VolumeFadeController

    @Before
    fun setup() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        controller = VolumeFadeController(scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun evaluateCurve_clampsEndpointsAndPreservesCurveCharacteristics() {
        FadeCurve.entries.forEach { curve ->
            assertEquals(0f, controller.evaluateCurve(-0.5f, curve), 0.0001f)
            assertEquals(0f, controller.evaluateCurve(0f, curve), 0.0001f)
            assertEquals(1f, controller.evaluateCurve(1f, curve), 0.0001f)
            assertEquals(1f, controller.evaluateCurve(1.5f, curve), 0.0001f)
        }

        assertEquals(0.5f, controller.evaluateCurve(0.5f, FadeCurve.LINEAR), 0.0001f)
        assertEquals(0.5f, controller.evaluateCurve(0.5f, FadeCurve.SMOOTH), 0.0001f)
        assertTrue(
            "Tape warm curve should attenuate more steeply at midpoint",
            controller.evaluateCurve(0.5f, FadeCurve.TAPE_WARM) < 0.5f
        )
    }

    @Test
    fun computeBoundaryFade_returnsNullForShortTracksAndOutsideFadeWindow() {
        // Duration invalid or shorter than 2 * fadeDuration
        assertNull(controller.computeBoundaryFade(500L, 0L, 2.0f, FadeCurve.SMOOTH))
        assertNull(controller.computeBoundaryFade(1_500L, 3_000L, 2.0f, FadeCurve.SMOOTH))
        assertNull(controller.computeBoundaryFade(3_000L, 4_000L, 2.0f, FadeCurve.SMOOTH))

        // Before entering the final 2_000ms boundary fade window
        assertNull(controller.computeBoundaryFade(17_500L, 20_000L, 2.0f, FadeCurve.LINEAR))

        // At exact track end (remaining == 0)
        assertNull(controller.computeBoundaryFade(20_000L, 20_000L, 2.0f, FadeCurve.LINEAR))
    }

    @Test
    fun computeBoundaryFade_scalesGainWithoutCrossfadeAdvanceInStandardMode() {
        val earlyDecision = controller.computeBoundaryFade(
            positionMs = 18_500L,
            durationMs = 20_000L,
            fadeDurationSec = 2.0f,
            curve = FadeCurve.LINEAR,
            crossfadeEnabled = false
        )
        assertNotNull(earlyDecision)
        assertEquals(0.75f, earlyDecision!!.gain, 0.001f)
        assertFalse(earlyDecision.shouldTriggerCrossfadeAdvance)

        val lateDecision = controller.computeBoundaryFade(
            positionMs = 19_800L,
            durationMs = 20_000L,
            fadeDurationSec = 2.0f,
            curve = FadeCurve.LINEAR,
            crossfadeEnabled = false
        )
        assertNotNull(lateDecision)
        assertEquals(0.10f, lateDecision!!.gain, 0.001f)
        assertFalse(lateDecision.shouldTriggerCrossfadeAdvance)
    }

    @Test
    fun computeBoundaryFade_crossfadeModeUsesEqualPowerFloorAndTriggersEarlyHandoff() {
        val midFade = controller.computeBoundaryFade(
            positionMs = 18_500L,
            durationMs = 20_000L,
            fadeDurationSec = 3.0f,
            curve = FadeCurve.SMOOTH,
            crossfadeEnabled = true
        )
        assertNotNull(midFade)
        assertTrue(midFade!!.gain > 0.5f)
        assertFalse(midFade.shouldTriggerCrossfadeAdvance)

        // With 3s fade -> handoff window is min(3000/3, 420) = 420ms
        val handoffPoint = controller.computeBoundaryFade(
            positionMs = 19_650L,
            durationMs = 20_000L,
            fadeDurationSec = 3.0f,
            curve = FadeCurve.SMOOTH,
            crossfadeEnabled = true
        )
        assertNotNull(handoffPoint)
        assertTrue(handoffPoint!!.shouldTriggerCrossfadeAdvance)
        assertTrue(handoffPoint.gain >= 0.18f)
    }
}
