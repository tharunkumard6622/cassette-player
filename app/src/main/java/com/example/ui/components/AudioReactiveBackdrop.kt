package com.example.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import com.example.playback.AudioTelemetryBus
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.deckPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

private const val BACKDROP_SPEED_MULTIPLIER = 1.5f
private const val BACKDROP_BRIGHTNESS_BOOST = 0.05f

/**
 * Draw-phase reactive wave state driven by real ExoPlayer PCM telemetry
 * (loudness, soft bass beat swells, mid/treble texture) scaled by the user's
 * current audio volume. Read strictly inside `drawBehind` so audio updates
 * never trigger screen recompositions or backdrop blur stalls.
 */
@Stable
class AudioGlowState {
    var energy by mutableFloatStateOf(0f)
        internal set
    var beatPulse by mutableFloatStateOf(0f)
        internal set
    var midGlow by mutableFloatStateOf(0f)
        internal set
    var trebleGlow by mutableFloatStateOf(0f)
        internal set
    var volumeLevel by mutableFloatStateOf(0f)
        internal set
    var wavePhase by mutableFloatStateOf(0f)
        internal set
    var flowActivity by mutableFloatStateOf(0f)
        internal set
}

@Composable
fun rememberAudioGlowState(
    isPlaying: Boolean,
    volumeFraction: Float,
    isMuted: Boolean
): AudioGlowState {
    val state = remember { AudioGlowState() }
    val reduceMotion = LocalReduceMotion.current
    val isInspection = LocalInspectionMode.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val latestEffectiveVolume by rememberUpdatedState(
        if (isMuted) 0f else volumeFraction.coerceIn(0f, 1f)
    )

    val targets = remember {
        object {
            @Volatile var rms = 0f
            @Volatile var bass = 0f
            @Volatile var mid = 0f
            @Volatile var fx = 0f
            @Volatile var pendingBeat = 0f
            var bassBaseline = 0f
            var lastBeatTimeMs = 0L
        }
    }

    LaunchedEffect(isPlaying, lifecycle, reduceMotion, isInspection) {
        if (isInspection || reduceMotion) {
            state.energy = 0f
            state.beatPulse = 0f
            state.midGlow = 0f
            state.trebleGlow = 0f
            state.volumeLevel = 0f
            state.flowActivity = 0f
            return@LaunchedEffect
        }
        if (!isPlaying) {
            targets.rms = 0f
            targets.bass = 0f
            targets.mid = 0f
            targets.fx = 0f
            targets.pendingBeat = 0f
            targets.bassBaseline = 0f
            return@LaunchedEffect
        }

        AudioTelemetryBus.telemetry
            .flowWithLifecycle(lifecycle, Lifecycle.State.STARTED)
            .collectLatest { t ->
                val combinedRms = (t.rmsNormalized * 0.60f + t.peakNormalized * 0.40f).coerceIn(0f, 1f)
                targets.rms = combinedRms
                targets.bass = t.bassEnergy.coerceIn(0f, 1f)
                targets.mid = t.midEnergy.coerceIn(0f, 1f)
                targets.fx = t.fxEnergy.coerceIn(0f, 1f)

                val nowMs = SystemClock.uptimeMillis()
                val prevBaseline = targets.bassBaseline
                val isKickOnset = t.bassEnergy > 0.16f &&
                    t.bassEnergy > (prevBaseline * 1.18f + 0.045f) &&
                    (nowMs - targets.lastBeatTimeMs) >= 180L

                if (isKickOnset) {
                    val delta = (t.bassEnergy - prevBaseline).coerceAtLeast(0.06f)
                    val strength = (0.34f + delta * 1.25f + t.bassEnergy * 0.25f).coerceIn(0.30f, 0.88f)
                    targets.pendingBeat = max(targets.pendingBeat, strength)
                    targets.lastBeatTimeMs = nowMs
                }

                val alpha = if (t.bassEnergy > prevBaseline) 0.14f else 0.06f
                targets.bassBaseline = prevBaseline + (t.bassEnergy - prevBaseline) * alpha
            }
    }

    // Smooth 60Hz draw-phase envelope + wandering drift loop — settles cleanly when paused
    LaunchedEffect(isPlaying, reduceMotion, isInspection) {
        if (isInspection || reduceMotion) return@LaunchedEffect
        var lastNanos = 0L
        val phaseWrap = (PI * 400.0).toFloat()
        while (true) {
            val shouldContinue = withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
                }
                lastNanos = frameNanos

                val rawVol = latestEffectiveVolume
                val perceptualVol = if (rawVol <= 0.005f) 0f else rawVol.pow(0.78f).coerceIn(0f, 1f)
                val volSmooth = 1f - exp(-dt * 6.5f)
                val nextVol = state.volumeLevel + (perceptualVol - state.volumeLevel) * volSmooth
                state.volumeLevel = if (nextVol < 0.003f && perceptualVol == 0f) 0f else nextVol

                val activeVol = state.volumeLevel
                val targetFlow = if (isPlaying) (0.52f + 0.48f * activeVol) else 0f
                state.flowActivity += (targetFlow - state.flowActivity) * (1f - exp(-dt * 2.2f))

                val targetEnergy = (targets.rms * 0.68f + targets.bass * 0.32f) * activeVol
                val targetMid = targets.mid * activeVol
                val targetTreble = targets.fx * activeVol

                val energyRate = if (targetEnergy > state.energy) 3.6f else 1.6f
                val midRate = if (targetMid > state.midGlow) 3.0f else 1.5f
                val trebleRate = if (targetTreble > state.trebleGlow) 3.4f else 1.7f

                state.energy += (targetEnergy - state.energy) * (1f - exp(-dt * energyRate))
                state.midGlow += (targetMid - state.midGlow) * (1f - exp(-dt * midRate))
                state.trebleGlow += (targetTreble - state.trebleGlow) * (1f - exp(-dt * trebleRate))

                val targetBeat = targets.pendingBeat * activeVol
                val beatLerp = 1f - exp(-dt * 5.2f)
                if (targetBeat > state.beatPulse) {
                    state.beatPulse += (targetBeat - state.beatPulse) * beatLerp
                } else {
                    state.beatPulse *= exp(-dt * 1.5f)
                }
                targets.pendingBeat *= exp(-dt * 3.8f)

                // Fluid full-screen wandering speed (1.5x); gently picks up pace with loudness & beats
                val wanderSpeed = state.flowActivity *
                    (0.68f + state.energy * 0.42f + state.beatPulse * 0.30f) *
                    BACKDROP_SPEED_MULTIPLIER
                val nextPhase = state.wavePhase + dt * wanderSpeed
                state.wavePhase = if (nextPhase > phaseWrap) nextPhase - phaseWrap else nextPhase

                if (!isPlaying &&
                    state.flowActivity < 0.008f &&
                    state.energy < 0.004f &&
                    state.beatPulse < 0.004f &&
                    state.midGlow < 0.004f &&
                    state.trebleGlow < 0.004f
                ) {
                    state.flowActivity = 0f
                    state.energy = 0f
                    state.beatPulse = 0f
                    state.midGlow = 0f
                    state.trebleGlow = 0f
                    false
                } else {
                    true
                }
            }
            if (!shouldContinue) break
        }
    }

    return state
}

/**
 * Subtle wandering aurora deck backdrop.
 * Soft organic color clouds roam across the entire screen along non-repeating Lissajous
 * waves, stretching, rotating, merging into new tints, and gently dimming into dark
 * troughs in sync with the music's volume, loudness, and subtle beat swells.
 */
@Composable
fun Modifier.audioReactiveDeckBackdrop(
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color = lerp(primaryColor, secondaryColor, 0.5f),
    glowState: AudioGlowState,
    isWideLayout: Boolean
): Modifier {
    val palette = deckPalette
    val bg = palette.background
    val isLight = palette.isLight
    val ribbonPath = remember { Path() }

    return this.drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@drawBehind

        val p = glowState.wavePhase
        val flow = glowState.flowActivity.coerceIn(0f, 1f)
        val energy = glowState.energy.coerceIn(0f, 1f)
        val beat = glowState.beatPulse.coerceIn(0f, 1f)
        val mid = glowState.midGlow.coerceIn(0f, 1f)
        val treble = glowState.trebleGlow.coerceIn(0f, 1f)

        val breathA = 0.5f + 0.5f * sin(p * 0.85f)
        val breathB = 0.5f + 0.5f * cos(p * 0.67f + 1.4f)
        val breathC = 0.5f + 0.5f * sin(p * 0.53f + 3.1f)
        val dimWave = 0.5f + 0.5f * sin(p * 0.61f + 2.2f)

        val moodMix = (energy * 0.55f + beat * 0.45f).coerceIn(0f, 1f)
        val blendedMid = lerp(primaryColor, secondaryColor, 0.45f + 0.25f * sin(p * 0.41f))
        val deepTint = if (isLight) {
            lerp(bg, primaryColor, 0.10f)
        } else {
            lerp(bg, Color.Black, 0.42f)
        }

        // Calm deep base canvas gradient that subtly breathes with the music
        val baseTopMix = (if (isLight) 0.11f else 0.16f) +
            BACKDROP_BRIGHTNESS_BOOST +
            moodMix * (if (isLight) 0.05f else 0.08f)
        val baseMidMix = (if (isLight) 0.05f else 0.08f) +
            BACKDROP_BRIGHTNESS_BOOST +
            mid * (if (isLight) 0.03f else 0.05f)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to lerp(bg, primaryColor, baseTopMix.coerceIn(0f, 0.33f)),
                    0.48f to lerp(bg, blendedMid, baseMidMix.coerceIn(0f, 0.25f)),
                    1.00f to bg
                )
            )
        )

        val maxDim = max(w, h)
        val cloudVisibility = (0.45f + 0.55f * flow).coerceIn(0.45f, 1f)

        // 1. Primary wandering cloud — sweeps lazily across the entire screen
        val c1X = w * (0.50f + 0.40f * sin(p * 0.47f + 0.2f) + 0.08f * cos(p * 1.13f))
        val c1Y = h * (0.50f + 0.38f * cos(p * 0.31f + 1.1f) + 0.07f * sin(p * 0.89f))
        val c1ScaleX = 1.20f + 0.36f * sin(p * 0.72f) + energy * 0.20f + beat * 0.16f
        val c1ScaleY = 0.78f + 0.30f * cos(p * 0.61f + 0.9f) + beat * 0.18f
        val c1Rotation = (p * 18f) % 360f
        val c1Radius = maxDim * (0.29f + 0.08f * breathA + energy * 0.07f + beat * 0.06f)
        val c1Alpha = (
            (if (isLight) 0.09f else 0.13f) +
                BACKDROP_BRIGHTNESS_BOOST +
                (if (isLight) 0.07f else 0.10f) * breathA * flow +
                (if (isLight) 0.06f else 0.10f) * moodMix
            ).coerceIn(0f, if (isLight) 0.28f else 0.37f) * cloudVisibility

        val c1Color = lerp(primaryColor, blendedMid, 0.24f * breathB)
        withTransform({
            translate(left = c1X, top = c1Y)
            rotate(degrees = c1Rotation, pivot = Offset.Zero)
            scale(scaleX = c1ScaleX, scaleY = c1ScaleY, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to c1Color.copy(alpha = c1Alpha),
                    0.44f to primaryColor.copy(alpha = c1Alpha * 0.48f),
                    0.82f to primaryColor.copy(alpha = c1Alpha * 0.10f),
                    1.00f to Color.Transparent,
                    center = Offset.Zero,
                    radius = c1Radius
                ),
                radius = c1Radius,
                center = Offset.Zero
            )
        }

        // 2. Secondary wandering cloud — counter-roams from corner to corner and merges with Cloud 1
        val c2X = w * (0.50f + 0.42f * cos(p * 0.39f + 2.5f) + 0.07f * sin(p * 0.97f))
        val c2Y = h * (0.50f + 0.40f * sin(p * 0.51f + 0.6f) + 0.06f * cos(p * 0.83f))
        val c2ScaleX = 0.84f + 0.38f * cos(p * 0.58f + 2.3f) + mid * 0.18f
        val c2ScaleY = 1.18f + 0.28f * sin(p * 0.69f + 0.5f) + energy * 0.16f
        val c2Rotation = (-p * 15f + 42f) % 360f
        val c2Radius = maxDim * (0.28f + 0.08f * breathB + mid * 0.07f + beat * 0.05f)
        val c2Alpha = (
            (if (isLight) 0.08f else 0.12f) +
                BACKDROP_BRIGHTNESS_BOOST +
                (if (isLight) 0.06f else 0.09f) * breathB * flow +
                (if (isLight) 0.05f else 0.08f) * (mid * 0.6f + beat * 0.4f)
            ).coerceIn(0f, if (isLight) 0.26f else 0.34f) * cloudVisibility

        val c2Color = lerp(secondaryColor, primaryColor, 0.26f * breathC)
        withTransform({
            translate(left = c2X, top = c2Y)
            rotate(degrees = c2Rotation, pivot = Offset.Zero)
            scale(scaleX = c2ScaleX, scaleY = c2ScaleY, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to c2Color.copy(alpha = c2Alpha),
                    0.46f to secondaryColor.copy(alpha = c2Alpha * 0.44f),
                    1.00f to Color.Transparent,
                    center = Offset.Zero,
                    radius = c2Radius
                ),
                radius = c2Radius,
                center = Offset.Zero
            )
        }

        // 3. Tertiary roaming cloud — weaves a 3rd neighboring tape tint across the canvas
        val c3X = w * (0.50f + 0.36f * sin(p * 0.29f + 4.0f) + 0.09f * cos(p * 0.77f + 1.2f))
        val c3Y = h * (0.50f + 0.36f * sin(p * 0.43f + 2.8f) + 0.07f * cos(p * 0.71f))
        val c3ScaleX = 1.08f + 0.34f * sin(p * 0.49f + 1.7f)
        val c3ScaleY = 0.88f + 0.32f * cos(p * 0.55f + 2.9f)
        val c3Rotation = (p * 12f + 115f) % 360f
        val c3Radius = maxDim * (0.25f + 0.08f * breathC + treble * 0.06f)
        val c3Alpha = (
            (if (isLight) 0.06f else 0.09f) +
                BACKDROP_BRIGHTNESS_BOOST +
                (if (isLight) 0.05f else 0.08f) * breathC * flow +
                (if (isLight) 0.04f else 0.07f) * (treble * 0.6f + energy * 0.4f)
            ).coerceIn(0f, if (isLight) 0.23f else 0.29f) * cloudVisibility

        val c3Color = lerp(tertiaryColor, blendedMid, 0.35f * breathA)
        withTransform({
            translate(left = c3X, top = c3Y)
            rotate(degrees = c3Rotation, pivot = Offset.Zero)
            scale(scaleX = c3ScaleX, scaleY = c3ScaleY, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to c3Color.copy(alpha = c3Alpha),
                    0.48f to tertiaryColor.copy(alpha = c3Alpha * 0.38f),
                    1.00f to Color.Transparent,
                    center = Offset.Zero,
                    radius = c3Radius
                ),
                radius = c3Radius,
                center = Offset.Zero
            )
        }

        // 4. Agile luminous accent wisp — noticeably glides across the whole viewport
        if (flow > 0.04f) {
            val wX = w * (0.50f + 0.44f * cos(p * 0.63f + 0.9f))
            val wY = h * (0.50f + 0.42f * sin(p * 0.57f + 3.4f))
            val wScaleX = 1.35f + 0.28f * sin(p * 0.92f)
            val wScaleY = 0.72f + 0.24f * cos(p * 0.84f)
            val wRotation = (-p * 24f) % 360f
            val wRadius = maxDim * (0.20f + 0.06f * breathB + beat * 0.05f + treble * 0.04f)
            val wColor = lerp(primaryColor, Color.White, if (isLight) 0.12f else 0.20f)
            val wAlpha = (
                (if (isLight) 0.05f else 0.07f) * flow +
                    BACKDROP_BRIGHTNESS_BOOST * flow +
                    (if (isLight) 0.05f else 0.08f) * (beat * 0.55f + treble * 0.45f)
                ).coerceIn(0f, if (isLight) 0.18f else 0.23f)

            withTransform({
                translate(left = wX, top = wY)
                rotate(degrees = wRotation, pivot = Offset.Zero)
                scale(scaleX = wScaleX, scaleY = wScaleY, pivot = Offset.Zero)
            }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to wColor.copy(alpha = wAlpha),
                        0.50f to primaryColor.copy(alpha = wAlpha * 0.32f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = wRadius
                    ),
                    radius = wRadius,
                    center = Offset.Zero
                )
            }
        }

        // 5. Roaming dimming shadow pool — carves calm dark-and-light rolling contrast across the screen
        val dX = w * (0.50f + 0.40f * sin(p * 0.33f + 2.7f))
        val dY = h * (0.50f + 0.38f * cos(p * 0.41f + 0.4f))
        val dScaleX = 1.25f + 0.32f * cos(p * 0.44f)
        val dScaleY = 0.85f + 0.26f * sin(p * 0.52f + 1.6f)
        val dRadius = maxDim * (0.36f + 0.10f * dimWave)
        val dAlpha = (
            (if (isLight) 0.08f else 0.24f) -
                BACKDROP_BRIGHTNESS_BOOST +
                (if (isLight) 0.07f else 0.16f) * dimWave * flow -
                moodMix * (if (isLight) 0.03f else 0.06f)
            ).coerceIn(0.02f, if (isLight) 0.13f else 0.35f)

        withTransform({
            translate(left = dX, top = dY)
            rotate(degrees = (p * 11f + 18f) % 360f, pivot = Offset.Zero)
            scale(scaleX = dScaleX, scaleY = dScaleY, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to deepTint.copy(alpha = dAlpha),
                    0.56f to deepTint.copy(alpha = dAlpha * 0.42f),
                    1.00f to Color.Transparent,
                    center = Offset.Zero,
                    radius = dRadius
                ),
                radius = dRadius,
                center = Offset.Zero
            )
        }

        // 6. Subtle undulating silk ribbon gliding vertically and horizontally across the backdrop
        if (flow > 0.04f || energy > 0.01f) {
            val baseWaveY = if (isWideLayout) 0.50f else 0.48f
            val waveY = h * (baseWaveY + 0.26f * sin(p * 0.36f + 1.5f))
            val amp = h * (0.055f + 0.030f * breathC + energy * 0.030f + beat * 0.020f)
            val bandHalfH = h * (0.12f + 0.045f * breathB + mid * 0.04f)
            val rAlpha = (
                (if (isLight) 0.045f else 0.065f) * flow +
                    BACKDROP_BRIGHTNESS_BOOST * flow +
                    (if (isLight) 0.045f else 0.065f) * (treble * 0.5f + beat * 0.5f)
                ).coerceIn(0f, if (isLight) 0.16f else 0.20f)
            val rColor = lerp(primaryColor, secondaryColor, 0.50f + 0.40f * sin(p * 0.55f))

            ribbonPath.reset()
            val y0 = waveY + sin(p * 1.1f) * amp
            val y1 = waveY + sin(p * 1.1f + 2.1f) * amp * 1.15f
            val y2 = waveY + sin(p * 1.1f + 4.2f) * amp * 0.95f
            val y3 = waveY + sin(p * 1.1f + 6.0f) * amp

            ribbonPath.moveTo(0f, y0 - bandHalfH * 0.7f)
            ribbonPath.cubicTo(
                w * 0.33f, y1 - bandHalfH * (0.85f + 0.20f * breathA),
                w * 0.66f, y2 - bandHalfH * (0.72f + 0.22f * breathB),
                w, y3 - bandHalfH * 0.8f
            )
            ribbonPath.lineTo(w, y3 + bandHalfH * 0.8f)
            ribbonPath.cubicTo(
                w * 0.66f, y2 + bandHalfH * (0.78f + 0.22f * breathC),
                w * 0.33f, y1 + bandHalfH * (0.90f + 0.18f * breathB),
                0f, y0 + bandHalfH * 0.75f
            )
            ribbonPath.close()

            drawPath(
                path = ribbonPath,
                brush = Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.50f to rColor.copy(alpha = rAlpha),
                    1.00f to Color.Transparent,
                    startY = waveY - bandHalfH - amp,
                    endY = waveY + bandHalfH + amp
                )
            )
        }
    }
}
