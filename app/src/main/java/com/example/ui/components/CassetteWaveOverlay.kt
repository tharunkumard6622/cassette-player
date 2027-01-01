package com.example.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

@Immutable
private data class ActiveCassetteWave(
    val id: Long,
    val fromColor: Color,
    val toColor: Color,
    val progress: Animatable<Float, AnimationVector1D>
)

private val CircularWaveEasing = CubicBezierEasing(0.16f, 0.80f, 0.30f, 1.0f)

private val RING_STOP_FRACS_ZERO = FloatArray(16) { idx -> idx / 15f }
private val RING_STOP_WEIGHTS_INNER = FloatArray(16) { idx ->
    if (idx == 0) 0f else {
        val u = (idx - 1) / 14f
        val bandPos = (-1f + 2f * u).coerceIn(-1f, 1f)
        (0.5 * (1.0 + cos(PI * bandPos))).toFloat().pow(1.5f)
    }
}
private val RING_STOP_WEIGHTS_FULL = FloatArray(16) { idx ->
    val bandPos = ((idx / 15f) * 2f - 1f).coerceIn(-1f, 1f)
    (0.5 * (1.0 + cos(PI * bandPos))).toFloat().pow(1.5f)
}

/**
 * Emits a cautious, Gaussian-blurred circular gradient wave tinted with the cassette's color,
 * radiating outward from the center of the cassette across the entire screen whenever the active tape changes.
 */
@Composable
fun CassetteWaveOverlay(
    trackId: Long?,
    cassetteColor: Color,
    originRectInOverlay: Rect?,
    modifier: Modifier = Modifier
) {
    var lastTrackId by remember { mutableStateOf<Long?>(null) }
    var lastColor by remember { mutableStateOf(cassetteColor) }
    var nextWaveId by remember { mutableLongStateOf(0L) }
    val activeWaves = remember { mutableStateListOf<ActiveCassetteWave>() }
    val waveScope = rememberCoroutineScope()

    val outerBlurPaint = remember {
        Paint().apply {
            style = PaintingStyle.Stroke
            isAntiAlias = true
        }
    }
    val innerBlurPaint = remember {
        Paint().apply {
            style = PaintingStyle.Stroke
            isAntiAlias = true
        }
    }
    val blurCache = remember { HashMap<Int, BlurMaskFilter>(24) }
    val stopScratch = remember { Array(16) { 0f to Color.Transparent } }

    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(trackId, reduceMotion) {
        if (trackId == null) return@LaunchedEffect
        val previousId = lastTrackId
        val previousColor = lastColor
        lastTrackId = trackId
        lastColor = cassetteColor
        if (reduceMotion) {
            activeWaves.clear()
            return@LaunchedEffect
        }
        if (previousId != null && previousId != trackId) {
            val wave = ActiveCassetteWave(
                id = ++nextWaveId,
                fromColor = previousColor,
                toColor = cassetteColor,
                progress = Animatable(0f)
            )
            activeWaves.add(wave)
            waveScope.launch {
                try {
                    wave.progress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 1850,
                            easing = CircularWaveEasing
                        )
                    )
                } finally {
                    activeWaves.remove(wave)
                }
            }
        }
    }

    if (reduceMotion || activeWaves.isEmpty()) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("cassette_change_wave")
    ) {
        val center = originRectInOverlay?.center ?: Offset(size.width * 0.5f, size.height * 0.28f)
        val maxCornerDist = max(
            max(hypot(center.x, center.y), hypot(size.width - center.x, center.y)),
            max(hypot(center.x, size.height - center.y), hypot(size.width - center.x, size.height - center.y))
        )
        val bandHalfWidth = (size.minDimension * 0.28f).coerceAtLeast(125.dp.toPx())
        val startRadius = ((originRectInOverlay?.minDimension ?: 160.dp.toPx()) * 0.05f).coerceAtLeast(8.dp.toPx())
        val endRadius = maxCornerDist + bandHalfWidth * 0.78f

        activeWaves.forEach { wave ->
            val t = wave.progress.value.coerceIn(0f, 1f)
            if (t <= 0.001f || t >= 0.999f) return@forEach

            // Cautious fade-in and long seamless fade-out
            val fadeIn = smoothStep(0f, 0.18f, t)
            val fadeOut = 1f - smoothStep(0.32f, 1f, t)
            val envelope = (fadeIn * fadeOut).coerceIn(0f, 1f)
            if (envelope <= 0.002f) return@forEach

            // Smooth hue transition from previous cassette color into the new cassette color
            val colorBlendFraction = smoothStep(0f, 0.45f, t)
            val activeColor = lerp(wave.fromColor, wave.toColor, 0.30f + 0.70f * colorBlendFraction)
            val softenedMistColor = lerp(activeColor, Color.White, 0.14f)

            val currentRadius = startRadius + (endRadius - startRadius) * t

            // 1. Gentle soft bloom at the center of the cassette as the wave launches
            if (t < 0.48f) {
                val originEnv = (smoothStep(0f, 0.12f, t) * (1f - smoothStep(0.14f, 0.48f, t))).coerceIn(0f, 1f)
                if (originEnv > 0.004f) {
                    val bloomRadius = (bandHalfWidth * (0.65f + 0.75f * t)).coerceAtLeast(40.dp.toPx())
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to softenedMistColor.copy(alpha = (0.18f * originEnv).coerceIn(0f, 1f)),
                            0.45f to activeColor.copy(alpha = (0.10f * originEnv).coerceIn(0f, 1f)),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = bloomRadius
                        ),
                        center = center,
                        radius = bloomRadius
                    )
                }
            }

            // 2. Wide cosine-feathered radial gradient ring expanding circularly across the screen
            val maxWashAlpha = (0.22f * envelope).coerceIn(0f, 1f)
            if (maxWashAlpha > 0.004f) {
                drawFeatheredRadialRing(
                    center = center,
                    ringRadius = currentRadius,
                    bandHalfWidth = bandHalfWidth,
                    color = activeColor,
                    maxAlpha = maxWashAlpha,
                    stopScratch = stopScratch
                )
            }

            // 3. Primary Gaussian-blurred circular wave crest expanding from the cassette center
            drawBlurredCircleWave(
                center = center,
                radius = currentRadius,
                outerColor = activeColor.copy(alpha = (0.22f * envelope).coerceIn(0f, 1f)),
                innerColor = softenedMistColor.copy(alpha = (0.22f * envelope).coerceIn(0f, 1f)),
                outerStrokePx = (52.dp.toPx() * (0.88f + 0.32f * t)).coerceAtLeast(12f),
                innerStrokePx = (22.dp.toPx() * (0.88f + 0.25f * t)).coerceAtLeast(6f),
                outerBlurPx = (38.dp.toPx() * (0.85f + 0.40f * t)).coerceIn(8f, 110f),
                innerBlurPx = (22.dp.toPx() * (0.85f + 0.35f * t)).coerceIn(6f, 85f),
                outerPaint = outerBlurPaint,
                innerPaint = innerBlurPaint,
                blurCache = blurCache
            )

            // 4. Secondary trailing circular mist wave following behind from the cassette center
            val t2 = ((t - 0.17f) / 0.83f).coerceIn(0f, 1f)
            if (t2 > 0.01f && t2 < 0.99f) {
                val echoEnv = (smoothStep(0f, 0.24f, t2) * (1f - smoothStep(0.32f, 1f, t2))).coerceIn(0f, 1f)
                if (echoEnv > 0.003f) {
                    val echoRadius = startRadius + (endRadius - startRadius) * (t2 * 0.90f)
                    drawBlurredCircleWave(
                        center = center,
                        radius = echoRadius,
                        outerColor = wave.toColor.copy(alpha = (0.14f * echoEnv).coerceIn(0f, 1f)),
                        innerColor = lerp(wave.toColor, Color.White, 0.12f)
                            .copy(alpha = (0.15f * echoEnv).coerceIn(0f, 1f)),
                        outerStrokePx = (44.dp.toPx() * (0.90f + 0.25f * t2)).coerceAtLeast(10f),
                        innerStrokePx = 17.dp.toPx(),
                        outerBlurPx = (42.dp.toPx() * (0.85f + 0.35f * t2)).coerceIn(8f, 110f),
                        innerBlurPx = (24.dp.toPx() * (0.85f + 0.35f * t2)).coerceIn(6f, 85f),
                        outerPaint = outerBlurPaint,
                        innerPaint = innerBlurPaint,
                        blurCache = blurCache
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFeatheredRadialRing(
    center: Offset,
    ringRadius: Float,
    bandHalfWidth: Float,
    color: Color,
    maxAlpha: Float,
    stopScratch: Array<Pair<Float, Color>>
) {
    val innerR = (ringRadius - bandHalfWidth).coerceAtLeast(0f)
    val outerR = (ringRadius + bandHalfWidth).coerceAtLeast(1f)
    if (innerR > 1f) {
        val startFrac = (innerR / outerR).coerceIn(0.001f, 0.97f)
        val span = 1f - startFrac
        stopScratch[0] = 0f to Color.Transparent
        for (idx in 1..15) {
            val u = (idx - 1) / 14f
            val frac = (startFrac + span * u).coerceIn(0f, 1f)
            val bell = RING_STOP_WEIGHTS_INNER[idx]
            stopScratch[idx] = frac to color.copy(alpha = (maxAlpha * bell).coerceIn(0f, 1f))
        }
    } else {
        for (idx in 0..15) {
            val frac = RING_STOP_FRACS_ZERO[idx]
            val r = frac * outerR
            val bandPos = ((r - ringRadius) / bandHalfWidth).coerceIn(-1f, 1f)
            val bell = if (innerR == 0f && ringRadius <= bandHalfWidth * 0.05f) {
                RING_STOP_WEIGHTS_FULL[idx]
            } else {
                (0.5 * (1.0 + cos(PI * bandPos))).toFloat().pow(1.5f)
            }
            stopScratch[idx] = frac to color.copy(alpha = (maxAlpha * bell).coerceIn(0f, 1f))
        }
    }

    drawCircle(
        brush = Brush.radialGradient(
            colorStops = stopScratch,
            center = center,
            radius = outerR
        ),
        center = center,
        radius = outerR
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlurredCircleWave(
    center: Offset,
    radius: Float,
    outerColor: Color,
    innerColor: Color,
    outerStrokePx: Float,
    innerStrokePx: Float,
    outerBlurPx: Float,
    innerBlurPx: Float,
    outerPaint: Paint,
    innerPaint: Paint,
    blurCache: HashMap<Int, BlurMaskFilter>
) {
    if (radius <= 0.5f) return
    val outerBucket = (outerBlurPx.coerceAtLeast(2f) / 2f).toInt() * 2
    val innerBucket = (innerBlurPx.coerceAtLeast(2f) / 2f).toInt() * 2
    val outerMask = blurCache.getOrPut(outerBucket) {
        BlurMaskFilter(outerBucket.toFloat(), BlurMaskFilter.Blur.NORMAL)
    }
    val innerMask = blurCache.getOrPut(innerBucket) {
        BlurMaskFilter(innerBucket.toFloat(), BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas { canvas ->
        outerPaint.color = outerColor
        outerPaint.strokeWidth = outerStrokePx
        outerPaint.asFrameworkPaint().maskFilter = outerMask
        canvas.drawCircle(center, radius, outerPaint)

        innerPaint.color = innerColor
        innerPaint.strokeWidth = innerStrokePx
        innerPaint.asFrameworkPaint().maskFilter = innerMask
        canvas.drawCircle(center, radius, innerPaint)
    }
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}
