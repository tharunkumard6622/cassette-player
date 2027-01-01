package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

/**
 * Precision tactile pill toggle switch with a recessed matte track, subtle I/O
 * state markers, and a solid circular thumb with a machined center indicator dot.
 */
@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val palette = deckPalette
    val reduceMotion = LocalReduceMotion.current
    val safeAccent = contrastSafeAccent(accentColor, palette.isLight)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current

    val trackWidth = 52.dp
    val trackHeight = 28.dp
    val thumbPad = 3.dp
    val thumbHeight = 22.dp
    val restingThumbWidth = 22.dp
    val pressedThumbWidth = 26.dp

    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) tween(0) else spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = 0.78f
        ),
        label = "switchProgress"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed && !reduceMotion) pressedThumbWidth else restingThumbWidth,
        animationSpec = if (reduceMotion) tween(0) else spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = 0.74f
        ),
        label = "switchThumbWidth"
    )

    val trackColor by animateColorAsState(
        targetValue = if (checked) safeAccent else palette.surfaceRecessed,
        animationSpec = if (reduceMotion) tween(0) else tween(
            DeckMotionSpec.KeyPressMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "switchTrackColor"
    )
    val trackBorderColor by animateColorAsState(
        targetValue = if (checked) {
            lerp(safeAccent, Color.White, 0.16f)
        } else {
            palette.borderHighlight
        },
        animationSpec = if (reduceMotion) tween(0) else tween(
            DeckMotionSpec.KeyPressMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "switchTrackBorder"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) {
            Color.White
        } else if (palette.isLight) {
            Color.White
        } else {
            Color(0xFFE6E9EF)
        },
        animationSpec = if (reduceMotion) tween(0) else tween(
            DeckMotionSpec.KeyPressMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "switchThumbColor"
    )
    val dotColor by animateColorAsState(
        targetValue = if (checked) safeAccent else palette.inkMuted.copy(alpha = 0.55f),
        animationSpec = if (reduceMotion) tween(0) else tween(
            DeckMotionSpec.KeyPressMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "switchDotColor"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = onCheckedChange
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor)
                .border(width = 1.dp, color = trackBorderColor, shape = CircleShape)
        ) {
            // Subtle I / O hardware markers inside the track
            val onGlyphColor = if (safeAccent.luminance() > 0.52f) Color(0xFF14161A) else Color.White
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(width = 2.dp, height = 8.dp)
                    .graphicsLayer { alpha = (thumbProgress * 0.85f).coerceIn(0f, 1f) }
                    .clip(CircleShape)
                    .background(onGlyphColor)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 9.dp)
                    .size(8.dp)
                    .graphicsLayer { alpha = ((1f - thumbProgress) * 0.65f).coerceIn(0f, 1f) }
                    .border(
                        width = 1.5.dp,
                        color = palette.inkSecondary,
                        shape = CircleShape
                    )
            )

            val maxTravelPx = with(density) {
                (trackWidth - thumbPad * 2 - thumbWidth).toPx().coerceAtLeast(0f)
            }
            val effectiveProgress = if (isRtl) 1f - thumbProgress else thumbProgress

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = thumbPad)
                    .size(width = thumbWidth, height = thumbHeight)
                    .graphicsLayer {
                        translationX = effectiveProgress * maxTravelPx
                    }
                    .shadow(
                        elevation = if (isPressed) 5.dp else 2.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .clip(CircleShape)
                    .background(thumbColor),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

/**
 * iOS-style Liquid Glass slider built on top of Material 3 [Slider] so accessibility,
 * drag gestures, and semantics remain standard while the track and thumb render with
 * translucent glass fills, top specular glazes, and a clear refractive capsule thumb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    thumbTintColor: Color = accentColor,
    activeTrackBrush: Brush? = null,
    showActiveFill: Boolean = true,
    trackHeight: Dp = 8.dp
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val safeAccent = contrastSafeAccent(accentColor, palette.isLight)
    val nearbySecondary = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeAccent
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isEngaged = isDragged || isPressed

    val thumbWidth by animateDpAsState(
        targetValue = if (isEngaged && !reduceMotion) 32.dp else 24.dp,
        animationSpec = if (reduceMotion) tween(0) else spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = 0.70f
        ),
        label = "liquidSliderThumbWidth"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isEngaged && !reduceMotion) 20.dp else 17.dp,
        animationSpec = if (reduceMotion) tween(0) else spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = 0.70f
        ),
        label = "liquidSliderThumbHeight"
    )

    val inactiveRailBrush = remember(palette.isLight) {
        if (palette.isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.34f),
                1.0f to palette.surfaceRecessed.copy(alpha = 0.28f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.10f),
                1.0f to palette.surfaceRecessed.copy(alpha = 0.26f)
            )
        }
    }
    val inactiveRimBrush = remember(palette.isLight, safeAccent, nearbySecondary) {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = if (palette.isLight) 0.78f else 0.36f),
            0.5f to lerp(Color.White, safeAccent, 0.30f).copy(alpha = if (palette.isLight) 0.44f else 0.28f),
            1.0f to lerp(Color.White, nearbySecondary, 0.30f).copy(alpha = if (palette.isLight) 0.42f else 0.22f)
        )
    }
    val resolvedActiveBrush = activeTrackBrush ?: remember(safeAccent, palette.isLight) {
        Brush.horizontalGradient(
            0.0f to lerp(safeAccent, Color.White, 0.22f).copy(alpha = 0.70f),
            1.0f to safeAccent.copy(alpha = 0.84f)
        )
    }
    val activeGlossBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.42f),
            0.55f to Color.Transparent,
            1.0f to Color.Black.copy(alpha = 0.08f)
        )
    }

    val thumbFillBrush = remember(isEngaged, thumbTintColor, palette.isLight) {
        if (isEngaged) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = if (palette.isLight) 0.52f else 0.34f),
                0.45f to lerp(Color.White, thumbTintColor, 0.18f).copy(
                    alpha = if (palette.isLight) 0.18f else 0.10f
                ),
                1.0f to Color.White.copy(alpha = if (palette.isLight) 0.38f else 0.22f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = if (palette.isLight) 0.62f else 0.46f),
                0.42f to lerp(Color.White, thumbTintColor, 0.18f).copy(
                    alpha = if (palette.isLight) 0.24f else 0.14f
                ),
                1.0f to lerp(Color.White, thumbTintColor, 0.22f).copy(
                    alpha = if (palette.isLight) 0.46f else 0.28f
                )
            )
        }
    }
    val thumbRimBrush = remember(isEngaged, thumbTintColor, nearbySecondary, palette.isLight) {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = if (isEngaged) 0.98f else 0.90f),
            0.45f to lerp(Color.White, thumbTintColor, 0.45f).copy(alpha = if (palette.isLight) 0.64f else 0.56f),
            0.80f to lerp(Color.White, nearbySecondary, 0.40f).copy(alpha = if (palette.isLight) 0.56f else 0.48f),
            1.0f to Color.White.copy(alpha = if (isEngaged) 0.84f else 0.64f)
        )
    }

    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled,
        valueRange = valueRange,
        interactionSource = interactionSource,
        modifier = modifier,
        thumb = {
            Box(
                modifier = Modifier
                    .size(width = thumbWidth, height = thumbHeight)
                    .shadow(
                        elevation = if (isEngaged) 8.dp else 4.dp,
                        shape = CircleShape,
                        ambientColor = safeAccent.copy(alpha = 0.28f),
                        spotColor = Color.Black.copy(alpha = 0.38f)
                    )
                    .clip(CircleShape)
                    .background(thumbFillBrush)
                    .border(width = 1.dp, brush = thumbRimBrush, shape = CircleShape)
            )
        },
        track = { sliderState ->
            val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                .takeIf { it > 0f } ?: 1f
            val fraction = ((sliderState.value - sliderState.valueRange.start) / span)
                .coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(inactiveRailBrush)
                    .border(width = 0.75.dp, brush = inactiveRimBrush, shape = CircleShape)
            ) {
                if (showActiveFill && fraction > 0.002f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(resolvedActiveBrush)
                            .background(activeGlossBrush)
                    )
                } else if (!showActiveFill && activeTrackBrush != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(activeTrackBrush)
                            .background(activeGlossBrush)
                    )
                }
            }
        }
    )
}
