package com.example.ui.components

import com.example.playback.TransportScrubMode
import com.example.playback.TransportScrubState
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin

/**
 * Physically inspired cassette transport simulation modeling:
 * - Constant linear tape speed across the capstan (angular speed omega ~ 1 / spoolRadius)
 * - Asymmetric spool inertia (fuller oxide spool accelerates and coasts slower than empty spool)
 * - Magnetic/felt brake drag when pausing or releasing FF/REW
 * - Damped tape tension spring (ribbon bow + subtle hub recoil settle on start, stop, and reversals)
 */
data class CassetteReelPhysicsState(
    val leftAngleDeg: Float = 0f,
    val rightAngleDeg: Float = 0f,
    val leftAngularVelocityDegPerSec: Float = 0f,
    val rightAngularVelocityDegPerSec: Float = 0f,
    val linearTapeSpeed: Float = 0f,
    /** Pure damped spring ribbon deflection: + bows downward (slack), - pulls taut upward. */
    val ribbonDeflection: Float = 0f,
    val ribbonDeflectionVel: Float = 0f,
    /** Combined visual bow (spring deflection + subtle moving-tape flutter shimmer). */
    val visualRibbonBow: Float = 0f,
    /** Subtle mechanical brake/clutch recoil offset in degrees applied on start/stop/reversal. */
    val tensionRecoilDeg: Float = 0f,
    val tensionRecoilVel: Float = 0f,
    val flutterPhase: Float = 0f,
    val prevTargetLinearSpeed: Float = 0f
) {
    val isMovingOrSettling: Boolean
        get() = abs(leftAngularVelocityDegPerSec) > 0.6f ||
            abs(rightAngularVelocityDegPerSec) > 0.6f ||
            abs(linearTapeSpeed) > 0.01f ||
            abs(ribbonDeflection) > 0.008f ||
            abs(ribbonDeflectionVel) > 0.05f ||
            abs(tensionRecoilDeg) > 0.05f ||
            abs(tensionRecoilVel) > 0.25f
}

private const val NOMINAL_REEL_SPEED_DEG_PER_SEC = 92f
private const val MIN_SPOOL_RATIO = 0.24f
private const val MAX_SPOOL_RATIO = 0.45f
private const val NOMINAL_SPOOL_RATIO = (MIN_SPOOL_RATIO + MAX_SPOOL_RATIO) * 0.5f

internal fun computeTargetLinearTapeSpeed(
    isPlaying: Boolean,
    scrub: TransportScrubState
): Float = when (scrub.mode) {
    TransportScrubMode.FAST_FORWARD -> 7.8f * scrub.speedMultiplier.coerceIn(0.8f, 1.85f)
    TransportScrubMode.REWIND -> -7.8f * scrub.speedMultiplier.coerceIn(0.8f, 1.85f)
    TransportScrubMode.SCRUB -> {
        if (scrub.direction == 0) 0f
        else scrub.direction * (2.2f + 5.8f * scrub.speedMultiplier.coerceIn(0.3f, 1.6f))
    }
    TransportScrubMode.NONE -> if (isPlaying) 1.0f else 0f
}

internal fun stepCassetteReelPhysics(
    current: CassetteReelPhysicsState,
    dtSecondsRaw: Float,
    progress: Float,
    isPlaying: Boolean,
    scrub: TransportScrubState
): CassetteReelPhysicsState {
    val dt = dtSecondsRaw.coerceIn(0.001f, 0.05f)
    val clampedProgress = progress.coerceIn(0f, 1f)

    // 1. Differential spool geometry: left shrinks as right fills
    val leftR = MIN_SPOOL_RATIO + (MAX_SPOOL_RATIO - MIN_SPOOL_RATIO) * (1f - clampedProgress)
    val rightR = MIN_SPOOL_RATIO + (MAX_SPOOL_RATIO - MIN_SPOOL_RATIO) * clampedProgress

    // Rotational inertia scales roughly with wound oxide mass (r^2 normalized around nominal)
    val leftInertia = ((leftR * leftR) / (NOMINAL_SPOOL_RATIO * NOMINAL_SPOOL_RATIO)).coerceIn(0.55f, 1.75f)
    val rightInertia = ((rightR * rightR) / (NOMINAL_SPOOL_RATIO * NOMINAL_SPOOL_RATIO)).coerceIn(0.55f, 1.75f)

    // 2. Target capstan linear speed & impulse detection
    val targetLinear = computeTargetLinearTapeSpeed(isPlaying, scrub)
    val deltaTarget = targetLinear - current.prevTargetLinearSpeed

    var ribbonDefl = current.ribbonDeflection
    var ribbonVel = current.ribbonDeflectionVel
    var recoilDeg = current.tensionRecoilDeg
    var recoilVel = current.tensionRecoilVel

    val isReversing = (targetLinear * current.linearTapeSpeed < -0.5f)
    val isHardStop = targetLinear == 0f && abs(current.linearTapeSpeed) > 0.2f && abs(deltaTarget) > 0.35f
    val isEngaging = abs(deltaTarget) > 0.45f && abs(targetLinear) > abs(current.prevTargetLinearSpeed)

    if (isReversing) {
        // Sudden reversal briefly throws tape slack before snapping taut in opposite direction
        val impulse = (deltaTarget * 1.15f).coerceIn(-12f, 12f)
        ribbonVel += abs(impulse) * 0.65f
        recoilVel += -sign(current.linearTapeSpeed) * 58f
    } else if (isHardStop) {
        // Felt brake catches hubs: downward slack bow + tiny reverse tension snap
        val brakeEnergy = abs(current.linearTapeSpeed).coerceIn(0.4f, 8.5f)
        ribbonVel += 2.8f + brakeEnergy * 0.72f
        recoilVel += -sign(current.linearTapeSpeed) * (20f + brakeEnergy * 6.5f)
    } else if (isEngaging) {
        // Capstan pinch roller / high-torque motor pulls ribbon sharply taut upward
        val pullEnergy = abs(deltaTarget).coerceIn(0.5f, 9.0f)
        ribbonVel -= 2.1f + pullEnergy * 0.58f
        recoilVel += sign(targetLinear) * (14f + pullEnergy * 3.8f)
    }

    // 3. Capstan linear speed ramp with drag resistance on stop/reversal
    val linearResponse = when {
        isReversing -> 9.0f
        scrub.isActive && scrub.mode == TransportScrubMode.SCRUB -> 11.0f
        scrub.isActive -> 6.8f
        isPlaying -> 5.2f
        else -> 3.3f // authentic felt-clutch coasting slowdown on pause
    }
    var nextLinear = current.linearTapeSpeed +
        (targetLinear - current.linearTapeSpeed) * (1f - exp(-linearResponse * dt))

    // Felt brake pad Coulomb friction brings coasting tape cleanly to zero
    if (targetLinear == 0f) {
        val brakeDecel = 0.75f * dt
        nextLinear = when {
            abs(nextLinear) <= brakeDecel -> 0f
            nextLinear > 0f -> nextLinear - brakeDecel
            else -> nextLinear + brakeDecel
        }
    }

    // 4. Individual spool target angular speeds (omega = v / r)
    val leftTargetOmega = nextLinear * NOMINAL_REEL_SPEED_DEG_PER_SEC * (NOMINAL_SPOOL_RATIO / leftR)
    val rightTargetOmega = nextLinear * NOMINAL_REEL_SPEED_DEG_PER_SEC * (NOMINAL_SPOOL_RATIO / rightR)

    val baseSpoolResponse = when {
        scrub.mode == TransportScrubMode.SCRUB -> 12.5f
        scrub.isActive -> 8.5f
        isPlaying -> 6.4f
        else -> 4.1f
    }

    // Full spool responds more heavily than empty spool
    val leftAlpha = 1f - exp(-(baseSpoolResponse / leftInertia) * dt)
    val rightAlpha = 1f - exp(-(baseSpoolResponse / rightInertia) * dt)

    var leftOmega = current.leftAngularVelocityDegPerSec +
        (leftTargetOmega - current.leftAngularVelocityDegPerSec) * leftAlpha
    var rightOmega = current.rightAngularVelocityDegPerSec +
        (rightTargetOmega - current.rightAngularVelocityDegPerSec) * rightAlpha

    if (targetLinear == 0f) {
        // Slight asymmetric Coulomb pad friction
        val leftPadDrag = (18f / leftInertia) * dt
        val rightPadDrag = (18f / rightInertia) * dt
        leftOmega = applyFriction(leftOmega, leftPadDrag)
        rightOmega = applyFriction(rightOmega, rightPadDrag)
    }

    // 5. Damped tape ribbon tension oscillator (bows slightly on slack, snaps taut on pull)
    val speedNorm = (abs(nextLinear) / 8f).coerceIn(0f, 1.3f)
    val nextFlutterPhase = (current.flutterPhase + dt * (10f + speedNorm * 28f)) % 628.3185f
    val equilibriumRibbon = when {
        abs(nextLinear) > 1.5f -> -0.18f * speedNorm // high-speed transport pulls taut
        abs(nextLinear) > 0.2f -> -0.05f
        else -> 0f
    }
    val ribbonAccel = -145f * (ribbonDefl - equilibriumRibbon) - 13.5f * ribbonVel
    ribbonVel += ribbonAccel * dt
    ribbonDefl = (ribbonDefl + ribbonVel * dt).coerceIn(-1.0f, 1.0f)

    // Tiny micro-flutter while ribbon moves across heads
    val flutterBow = if (abs(nextLinear) > 0.4f) {
        sin(nextFlutterPhase) * (0.04f + 0.06f * speedNorm)
    } else {
        0f
    }
    val visualDefl = (ribbonDefl + flutterBow).coerceIn(-1.0f, 1.0f)

    // 6. Subtle hub recoil spring (authentic slack snapback when brakes engage)
    val recoilAccel = -190f * recoilDeg - 15.5f * recoilVel
    recoilVel += recoilAccel * dt
    recoilDeg = (recoilDeg + recoilVel * dt).coerceIn(-5.5f, 5.5f)

    val prevLeftEffective = current.leftAngleDeg
    val prevRightEffective = current.rightAngleDeg
    val nextLeftAngle = (prevLeftEffective - leftOmega * dt + 3600f) % 360f
    val nextRightAngle = (prevRightEffective - rightOmega * dt + 3600f) % 360f

    // Cleanly snap tiny residuals to rest when paused
    val shouldRest = targetLinear == 0f &&
        abs(nextLinear) < 0.01f &&
        abs(leftOmega) < 0.6f &&
        abs(rightOmega) < 0.6f &&
        abs(ribbonDefl) < 0.008f &&
        abs(ribbonVel) < 0.05f &&
        abs(recoilDeg) < 0.05f &&
        abs(recoilVel) < 0.25f

    return if (shouldRest) {
        CassetteReelPhysicsState(
            leftAngleDeg = nextLeftAngle,
            rightAngleDeg = nextRightAngle,
            leftAngularVelocityDegPerSec = 0f,
            rightAngularVelocityDegPerSec = 0f,
            linearTapeSpeed = 0f,
            ribbonDeflection = 0f,
            ribbonDeflectionVel = 0f,
            visualRibbonBow = 0f,
            tensionRecoilDeg = 0f,
            tensionRecoilVel = 0f,
            flutterPhase = nextFlutterPhase,
            prevTargetLinearSpeed = 0f
        )
    } else {
        CassetteReelPhysicsState(
            leftAngleDeg = nextLeftAngle,
            rightAngleDeg = nextRightAngle,
            leftAngularVelocityDegPerSec = leftOmega,
            rightAngularVelocityDegPerSec = rightOmega,
            linearTapeSpeed = nextLinear,
            ribbonDeflection = ribbonDefl,
            ribbonDeflectionVel = ribbonVel,
            visualRibbonBow = visualDefl,
            tensionRecoilDeg = recoilDeg,
            tensionRecoilVel = recoilVel,
            flutterPhase = nextFlutterPhase,
            prevTargetLinearSpeed = targetLinear
        )
    }
}

private fun applyFriction(omega: Float, drag: Float): Float = when {
    abs(omega) <= drag -> 0f
    omega > 0f -> omega - drag
    else -> omega + drag
}
