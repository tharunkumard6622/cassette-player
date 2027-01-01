package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.deckPalette
import kotlin.math.roundToInt

private const val BACKDROP_BLUR_SCALE = 0.32f

@Stable
class BackdropBlurState(
    val layer: GraphicsLayer
) {
    var originInWindow: Offset = Offset.Zero
    var hasRecorded: Boolean = false
    var refreshVersion by mutableIntStateOf(0)
        private set

    fun invalidate() {
        refreshVersion++
    }
}

val LocalBackdropBlurState = compositionLocalOf<BackdropBlurState?> { null }

/**
 * Records the wrapped content subtree into [BackdropBlurState.layer] so sibling
 * [FrostedBackdropSurface] overlays above it can sample and blur pixels directly behind them
 * without offscreen full-screen blur FBO stalls.
 *
 * IMPORTANT: Never mutate Compose snapshot state inside drawWithContent — doing so causes
 * an infinite frame-invalidation storm that starves ViewRootImpl SurfaceSyncGroup commits.
 */
fun Modifier.backdropBlurSource(
    state: BackdropBlurState
): Modifier = this
    .onPlaced { coords ->
        val nextOrigin = coords.positionInWindow()
        if (nextOrigin != state.originInWindow) {
            state.originInWindow = nextOrigin
        }
    }
    .drawWithBackdropCapture(state)

private fun Modifier.drawWithBackdropCapture(
    state: BackdropBlurState
): Modifier = drawWithContent {
    state.layer.record {
        this@drawWithContent.drawContent()
    }
    state.hasRecorded = true
    drawLayer(state.layer)
}

private class SurfaceWindowPositionHolder {
    var positionInWindow: Offset = Offset.Zero
    var lastRecordedVersion: Int = -1
    var lastScaledW: Int = -1
    var lastScaledH: Int = -1
    var lastRelX: Float = Float.NaN
    var lastRelY: Float = Float.NaN
    var lastRadiusPx: Float = Float.NaN
}

/**
 * Liquid Glass backdrop surface:
 * - On Android 12+ (API 31+), samples the underlying [LocalBackdropBlurState] region directly
 *   behind this surface into a compact downsampled [GraphicsLayer] with hardware [BlurEffect],
 *   layered with a translucent optical tint, curved dome specular highlights, and a directional
 *   refractive rim border.
 * - On older Android versions, falls back cleanly to a high-clarity translucent glass veil.
 */
@Composable
fun FrostedBackdropSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    blurRadius: Dp = 28.dp,
    tintTopColor: Color = deckPalette.surfaceElevated,
    tintBottomColor: Color = deckPalette.surface,
    tintAlpha: Float = 0.72f,
    borderColor: Color = deckPalette.borderHighlight.copy(alpha = 0.45f),
    borderWidth: Dp = 1.dp,
    nearbyRimPrimary: Color = Color.Unspecified,
    nearbyRimSecondary: Color = Color.Unspecified,
    transparencyMultiplier: Float = 1f,
    edgeRefractionBoost: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val resolvedNearbyPrimary = when {
        nearbyRimPrimary != Color.Unspecified -> nearbyRimPrimary
        nearby.primary != Color.Unspecified -> nearby.primary
        else -> borderColor
    }
    val resolvedNearbySecondary = when {
        nearbyRimSecondary != Color.Unspecified -> nearbyRimSecondary
        nearby.secondary != Color.Unspecified -> nearby.secondary
        else -> resolvedNearbyPrimary
    }

    val backdropState = LocalBackdropBlurState.current
    val supportsHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropState != null
    val density = LocalDensity.current

    val positionHolder = remember { SurfaceWindowPositionHolder() }
    val localBlurLayer = if (supportsHardwareBlur) rememberGraphicsLayer() else null
    val blurRadiusPx = with(density) { blurRadius.toPx() }
    val scaledRadiusPx = remember(blurRadiusPx) {
        (blurRadiusPx * BACKDROP_BLUR_SCALE * 1.12f).coerceIn(2f, 36f)
    }
    val blurEffect = remember(scaledRadiusPx, supportsHardwareBlur) {
        if (supportsHardwareBlur) {
            BlurEffect(
                radiusX = scaledRadiusPx,
                radiusY = scaledRadiusPx,
                edgeTreatment = TileMode.Clamp
            )
        } else {
            null
        }
    }

    val safeTransparency = transparencyMultiplier.coerceIn(0.25f, 1.5f)
    val safeRefraction = edgeRefractionBoost.coerceIn(0.75f, 2.2f)

    val baseTopAlpha = if (supportsHardwareBlur) {
        ((tintAlpha - 0.36f).coerceIn(0.10f, 0.40f) * 0.54f).coerceIn(0.06f, 0.24f)
    } else {
        ((tintAlpha - 0.08f).coerceIn(0.46f, 0.70f) * 0.64f).coerceIn(0.32f, 0.48f)
    }
    val baseBottomAlpha = if (supportsHardwareBlur) {
        (baseTopAlpha + 0.06f).coerceIn(0.12f, 0.30f)
    } else {
        (baseTopAlpha + 0.06f).coerceIn(0.38f, 0.54f)
    }
    val topAlpha = (baseTopAlpha * safeTransparency).coerceIn(0.02f, 0.48f)
    val bottomAlpha = (baseBottomAlpha * safeTransparency).coerceIn(0.04f, 0.54f)

    val recessedStop = palette.surfaceRecessed
    val liquidTintBrush = remember(
        tintTopColor,
        tintBottomColor,
        recessedStop,
        resolvedNearbyPrimary,
        topAlpha,
        bottomAlpha
    ) {
        val tintedTop = lerp(tintTopColor, resolvedNearbyPrimary, 0.08f)
        Brush.verticalGradient(
            0.0f to tintedTop.copy(alpha = topAlpha),
            0.46f to tintBottomColor.copy(alpha = (topAlpha + bottomAlpha) * 0.46f),
            1.0f to recessedStop.copy(alpha = bottomAlpha)
        )
    }
    val domeSheenBrush = remember(
        palette.isLight,
        resolvedNearbyPrimary,
        resolvedNearbySecondary,
        safeTransparency
    ) {
        if (palette.isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.46f * safeTransparency).coerceIn(0f, 0.85f)),
                0.14f to lerp(Color.White, resolvedNearbyPrimary, 0.14f)
                    .copy(alpha = (0.18f * safeTransparency).coerceIn(0f, 0.6f)),
                0.48f to Color.White.copy(alpha = (0.03f * safeTransparency).coerceIn(0f, 0.3f)),
                0.82f to Color.Transparent,
                1.0f to lerp(Color.White, resolvedNearbySecondary, 0.22f)
                    .copy(alpha = (0.22f * safeTransparency).coerceIn(0f, 0.6f))
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (0.22f * safeTransparency).coerceIn(0f, 0.7f)),
                0.12f to lerp(Color.White, resolvedNearbyPrimary, 0.24f)
                    .copy(alpha = (0.09f * safeTransparency).coerceIn(0f, 0.5f)),
                0.48f to Color.Transparent,
                0.84f to Color.Black.copy(alpha = (0.03f * safeTransparency).coerceIn(0f, 0.3f)),
                1.0f to lerp(Color.White, resolvedNearbySecondary, 0.30f)
                    .copy(alpha = (0.14f * safeTransparency).coerceIn(0f, 0.55f))
            )
        }
    }
    val specularRimBrush = remember(
        borderColor,
        resolvedNearbyPrimary,
        resolvedNearbySecondary,
        palette.isLight,
        safeRefraction
    ) {
        val highlightPeak = Color.White.copy(
            alpha = ((if (palette.isLight) 0.92f else 0.62f) * safeRefraction).coerceIn(0f, 1f)
        )
        val chromaticEntry = lerp(Color.White, resolvedNearbyPrimary, 0.56f).copy(
            alpha = ((if (palette.isLight) 0.72f else 0.54f) * safeRefraction).coerceIn(0f, 0.96f)
        )
        val midRim = lerp(borderColor, resolvedNearbyPrimary, 0.38f).copy(
            alpha = ((if (palette.isLight) 0.44f else 0.34f) * (0.85f + 0.15f * safeRefraction)).coerceIn(0f, 0.80f)
        )
        val chromaticExit = lerp(Color.White, resolvedNearbySecondary, 0.62f).copy(
            alpha = ((if (palette.isLight) 0.64f else 0.48f) * safeRefraction).coerceIn(0f, 0.94f)
        )
        val bouncePeak = Color.White.copy(
            alpha = ((if (palette.isLight) 0.66f else 0.34f) * safeRefraction).coerceIn(0f, 0.92f)
        )
        Brush.linearGradient(
            0.00f to highlightPeak,
            0.22f to chromaticEntry,
            0.52f to midRim,
            0.80f to chromaticExit,
            1.00f to bouncePeak
        )
    }
    val innerCausticRimBrush = remember(
        resolvedNearbyPrimary,
        resolvedNearbySecondary,
        palette.isLight,
        safeRefraction
    ) {
        val prismEntry = lerp(Color.White, resolvedNearbyPrimary, 0.42f).copy(
            alpha = ((if (palette.isLight) 0.32f else 0.28f) * safeRefraction).coerceIn(0f, 0.78f)
        )
        val prismExit = lerp(Color.White, resolvedNearbySecondary, 0.48f).copy(
            alpha = ((if (palette.isLight) 0.26f else 0.24f) * safeRefraction).coerceIn(0f, 0.72f)
        )
        Brush.linearGradient(
            0.00f to prismEntry,
            0.48f to Color.Transparent,
            1.00f to prismExit
        )
    }
    val innerCausticWidth = if (safeRefraction > 1.1f) 0.95.dp else 0.65.dp

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (supportsHardwareBlur && backdropState != null && localBlurLayer != null && blurEffect != null) {
                    Modifier
                        .onPlaced { coords ->
                            positionHolder.positionInWindow = coords.positionInWindow()
                        }
                        .drawBehind {
                            val version = backdropState.refreshVersion
                            if (!backdropState.hasRecorded) return@drawBehind

                            val w = size.width
                            val h = size.height
                            if (w > 1f && h > 1f) {
                                val scaledW = (w * BACKDROP_BLUR_SCALE).roundToInt().coerceAtLeast(1)
                                val scaledH = (h * BACKDROP_BLUR_SCALE).roundToInt().coerceAtLeast(1)
                                val relX = positionHolder.positionInWindow.x - backdropState.originInWindow.x
                                val relY = positionHolder.positionInWindow.y - backdropState.originInWindow.y

                                val needsRecord = version != positionHolder.lastRecordedVersion ||
                                    scaledW != positionHolder.lastScaledW ||
                                    scaledH != positionHolder.lastScaledH ||
                                    relX != positionHolder.lastRelX ||
                                    relY != positionHolder.lastRelY ||
                                    scaledRadiusPx != positionHolder.lastRadiusPx

                                if (needsRecord) {
                                    positionHolder.lastRecordedVersion = version
                                    positionHolder.lastScaledW = scaledW
                                    positionHolder.lastScaledH = scaledH
                                    positionHolder.lastRelX = relX
                                    positionHolder.lastRelY = relY
                                    positionHolder.lastRadiusPx = scaledRadiusPx

                                    localBlurLayer.renderEffect = blurEffect
                                    localBlurLayer.record(size = IntSize(scaledW, scaledH)) {
                                        scale(
                                            scaleX = BACKDROP_BLUR_SCALE,
                                            scaleY = BACKDROP_BLUR_SCALE,
                                            pivot = Offset.Zero
                                        ) {
                                            translate(left = -relX, top = -relY) {
                                                drawLayer(backdropState.layer)
                                            }
                                        }
                                    }
                                }
                                scale(
                                    scaleX = w / scaledW.toFloat(),
                                    scaleY = h / scaledH.toFloat(),
                                    pivot = Offset.Zero
                                ) {
                                    drawLayer(localBlurLayer)
                                }
                            }
                        }
                } else {
                    Modifier
                }
            )
    ) {
        // Translucent liquid glass body tint
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(liquidTintBrush)
        )

        // Optical glass dome & bottom chromatic refraction sheen
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(domeSheenBrush)
        )

        if (borderWidth > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(borderWidth, specularRimBrush, shape)
                    .padding(borderWidth)
                    .border(innerCausticWidth, innerCausticRimBrush, shape)
            )
        }

        content()
    }
}

/**
 * Translucent iOS Liquid Glass card surface modifier for inner UI panels, cards, and rows,
 * reflecting neighboring UI colors along its beveled directional refractive rim.
 */
fun Modifier.frostedPanelSurface(
    shape: Shape = RoundedCornerShape(DeckRadii.Panel),
    topColor: Color = Color.Unspecified,
    bottomColor: Color = Color.Unspecified,
    alpha: Float = 0.68f,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = 1.dp,
    nearbyPrimaryColor: Color = Color.Unspecified,
    nearbySecondaryColor: Color = Color.Unspecified
): Modifier = composed {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val resolvedTop = if (topColor != Color.Unspecified) topColor else palette.surfaceElevated
    val resolvedBottom = if (bottomColor != Color.Unspecified) bottomColor else palette.surfaceRecessed
    val resolvedBorder = if (borderColor != Color.Unspecified) borderColor else palette.borderHighlight.copy(alpha = 0.45f)
    val resolvedNearbyPrimary = when {
        nearbyPrimaryColor != Color.Unspecified -> nearbyPrimaryColor
        nearby.primary != Color.Unspecified -> nearby.primary
        else -> resolvedBorder
    }
    val resolvedNearbySecondary = when {
        nearbySecondaryColor != Color.Unspecified -> nearbySecondaryColor
        nearby.secondary != Color.Unspecified -> nearby.secondary
        else -> resolvedNearbyPrimary
    }

    val baseTopAlpha = if (palette.isLight) {
        (alpha - 0.14f).coerceIn(0.24f, 0.72f)
    } else {
        (alpha - 0.26f).coerceIn(0.14f, 0.64f)
    }
    val effectiveTopAlpha = (baseTopAlpha * 0.56f).coerceIn(0.08f, 0.42f)
    val effectiveBottomAlpha = ((baseTopAlpha + 0.06f).coerceAtMost(0.80f) * 0.58f).coerceIn(0.12f, 0.48f)
    val bgBrush = remember(
        resolvedTop,
        resolvedBottom,
        resolvedNearbyPrimary,
        effectiveTopAlpha,
        effectiveBottomAlpha
    ) {
        Brush.verticalGradient(
            colors = listOf(
                lerp(resolvedTop, resolvedNearbyPrimary, 0.06f).copy(alpha = effectiveTopAlpha),
                resolvedBottom.copy(alpha = effectiveBottomAlpha)
            )
        )
    }
    val sheenBrush = remember(palette.isLight, resolvedNearbyPrimary, resolvedNearbySecondary) {
        if (palette.isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.34f),
                0.18f to lerp(Color.White, resolvedNearbyPrimary, 0.15f).copy(alpha = 0.12f),
                0.56f to Color.Transparent,
                1.0f to lerp(Color.White, resolvedNearbySecondary, 0.18f).copy(alpha = 0.14f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.16f),
                0.16f to lerp(Color.White, resolvedNearbyPrimary, 0.24f).copy(alpha = 0.05f),
                0.58f to Color.Transparent,
                1.0f to lerp(Color.White, resolvedNearbySecondary, 0.28f).copy(alpha = 0.08f)
            )
        }
    }
    val rimBrush = remember(
        resolvedBorder,
        resolvedNearbyPrimary,
        resolvedNearbySecondary,
        palette.isLight
    ) {
        Brush.linearGradient(
            0.00f to Color.White.copy(alpha = if (palette.isLight) 0.86f else 0.52f),
            0.24f to lerp(Color.White, resolvedNearbyPrimary, 0.52f).copy(alpha = if (palette.isLight) 0.66f else 0.46f),
            0.55f to resolvedBorder.copy(alpha = if (palette.isLight) 0.44f else 0.32f),
            0.82f to lerp(Color.White, resolvedNearbySecondary, 0.56f).copy(alpha = if (palette.isLight) 0.54f else 0.38f),
            1.00f to Color.White.copy(alpha = if (palette.isLight) 0.58f else 0.28f)
        )
    }
    this
        .clip(shape)
        .background(bgBrush)
        .background(sheenBrush)
        .border(borderWidth, rimBrush, shape)
}

/**
 * Soft, contrast-preserving ambient backdrop gradient behind Liquid Glass panels.
 */
fun Modifier.vibrantDeckBackdrop(
    primaryColor: Color,
    secondaryColor: Color
): Modifier = composed {
    val palette = deckPalette
    val bg = palette.background
    val isLight = palette.isLight
    val backdropBrush = remember(primaryColor, secondaryColor, bg, isLight) {
        val midMix = lerp(primaryColor, secondaryColor, 0.45f)
        val topMix = if (isLight) 0.16f else 0.24f
        val upperMidMix = if (isLight) 0.11f else 0.16f
        val midStopMix = if (isLight) 0.07f else 0.11f
        val lowerStopMix = if (isLight) 0.04f else 0.06f
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to lerp(bg, primaryColor, topMix),
                0.20f to lerp(bg, primaryColor, upperMidMix),
                0.42f to lerp(bg, midMix, midStopMix),
                0.66f to lerp(bg, secondaryColor, lowerStopMix),
                0.88f to lerp(bg, primaryColor, 0.03f),
                1.00f to bg
            )
        )
    }
    this.background(backdropBrush)
}
