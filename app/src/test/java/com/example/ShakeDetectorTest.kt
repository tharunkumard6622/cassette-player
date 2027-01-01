package com.example

import android.hardware.SensorManager
import com.example.playback.ShakeAction
import com.example.playback.ShakeDetector
import com.example.playback.ShakeGestureTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeDetectorTest {

    @Test
    fun computeGForce_atRest_isApproximatelyOneG() {
        val g = ShakeDetector.computeGForce(0f, SensorManager.GRAVITY_EARTH, 0f)
        assertTrue("Expected ~1.0g at rest, got $g", g in 0.95f..1.05f)
    }

    @Test
    fun sensitivitySlider_mapsMonotonicallyToResponsiveThresholds() {
        val firm = ShakeDetector.sensitivityToLinearThresholdG(0.1f)
        val defaultThreshold = ShakeDetector.sensitivityToLinearThresholdG(0.65f)
        val light = ShakeDetector.sensitivityToLinearThresholdG(1.0f)

        assertTrue("Firm threshold should exceed default", firm > defaultThreshold)
        assertTrue("Default threshold should exceed light flick", defaultThreshold > light)
        assertTrue("Highest sensitivity should respond to <= 0.6g", light <= 0.60f)
    }

    @Test
    fun singleShake_afterWindowExpires_triggersSingleNext_andIgnoresRebound() {
        val tracker = ShakeGestureTracker()
        val threshold = ShakeDetector.sensitivityToLinearThresholdG(0.65f)
        val impulse = 1.5f * SensorManager.GRAVITY_EARTH

        // Initial shake starts pending window
        assertNull(tracker.onLinearAcceleration(impulse, 0f, 0f, threshold, timestampMs = 1000L))
        // Natural rebound at +110ms (< 220ms min gap) should NOT count as a double shake
        assertNull(tracker.onLinearAcceleration(-impulse, 0f, 0f, threshold, timestampMs = 1110L))
        // Before window closes (+500ms) -> still pending
        assertNull(tracker.evaluatePendingTimeout(timestampMs = 1500L))
        // After double-shake window expires (+650ms) -> fires SINGLE_NEXT
        assertEquals(ShakeAction.SINGLE_NEXT, tracker.evaluatePendingTimeout(timestampMs = 1650L))
    }

    @Test
    fun doubleShake_withinWindow_triggersDoublePreviousImmediately() {
        val tracker = ShakeGestureTracker()
        val threshold = ShakeDetector.sensitivityToLinearThresholdG(0.65f)
        val impulse = 1.6f * SensorManager.GRAVITY_EARTH

        // First shake at 2000ms
        assertNull(tracker.onLinearAcceleration(impulse, 0f, 0f, threshold, timestampMs = 2000L))
        // Second shake at 2340ms (within 220ms..620ms) -> immediately DOUBLE_PREVIOUS
        assertEquals(
            ShakeAction.DOUBLE_PREVIOUS,
            tracker.onLinearAcceleration(0f, impulse, 0f, threshold, timestampMs = 2340L)
        )
        // Pending timeout should now be cleared
        assertNull(tracker.evaluatePendingTimeout(timestampMs = 3000L))
        // Cooldown suppresses immediate extra impulse at 2600ms
        assertNull(tracker.onLinearAcceleration(impulse, 0f, 0f, threshold, timestampMs = 2600L))
    }

    @Test
    fun belowThresholdMotion_doesNotTriggerShake() {
        val tracker = ShakeGestureTracker()
        val threshold = ShakeDetector.sensitivityToLinearThresholdG(0.65f)
        val microJitter = 0.4f * SensorManager.GRAVITY_EARTH

        assertNull(tracker.onLinearAcceleration(microJitter, 0f, 0f, threshold, timestampMs = 5000L))
        assertNull(tracker.evaluatePendingTimeout(timestampMs = 6000L))
    }
}
