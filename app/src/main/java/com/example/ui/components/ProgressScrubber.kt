package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.playback.PlaybackProgress
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * Isolated studio tape scrubber & elapsed/duration display.
 * Collects [progressFlow] locally so 65ms playback ticks only recompose this component
 * and never trigger recompositions in parent screens or track lists.
 */
@Composable
fun ProgressScrubber(
    progressFlow: StateFlow<PlaybackProgress>,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    onScrubStart: (fraction: Float) -> Unit = {},
    onScrubUpdate: (fraction: Float, direction: Int, speedMultiplier: Float) -> Unit = { _, _, _ -> },
    onScrubEnd: () -> Unit = {},
    onQuickSeekBurst: (isRewind: Boolean) -> Unit = {},
    centerControls: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val safeAccent = contrastSafeAccent(accentColor, palette.isLight)
    val progress by progressFlow.collectAsStateWithLifecycle()
    val safeDuration = progress.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastEventFraction by remember { mutableFloatStateOf(0f) }
    var lastEventTimeMs by remember { mutableLongStateOf(0L) }
    var lastDirection by remember { mutableIntStateOf(0) }

    // If user holds the scrubber thumb still, gently settle reel spin speed to idle
    LaunchedEffect(isDragging, lastEventTimeMs) {
        if (!isDragging) return@LaunchedEffect
        delay(140L)
        if (isDragging) {
            onScrubUpdate(dragFraction, 0, 0.35f)
        }
    }

    val sliderValue = if (isDragging) {
        dragFraction
    } else {
        (progress.positionMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    }
    val displayPosMs = if (isDragging) {
        (dragFraction * safeDuration).toLong()
    } else {
        progress.positionMs
    }
    val elapsedText = formatDurationMs(displayPosMs)
    val totalDurationText = formatDurationMs(progress.durationMs)

    val handleScrubValueChange: (Float) -> Unit = { value ->
        val clamped = value.coerceIn(0f, 1f)
        val now = SystemClock.uptimeMillis()
        if (!isDragging) {
            isDragging = true
            dragFraction = clamped
            lastEventFraction = clamped
            lastEventTimeMs = now
            lastDirection = 0
            onScrubStart(clamped)
        } else {
            val delta = clamped - lastEventFraction
            val dtSec = ((now - lastEventTimeMs) / 1000f).coerceAtLeast(0.012f)
            dragFraction = clamped
            lastEventFraction = clamped
            lastEventTimeMs = now

            if (abs(delta) > 0.0008f) {
                val direction = if (delta > 0f) 1 else -1
                lastDirection = direction
                val speedFracPerSec = abs(delta) / dtSec
                val speedMultiplier = (0.65f + speedFracPerSec * 1.15f).coerceIn(0.65f, 1.85f)
                onScrubUpdate(clamped, direction, speedMultiplier)
            } else {
                onScrubUpdate(clamped, lastDirection, 0.45f)
            }
        }
    }

    val handleScrubFinish: (Float) -> Unit = { finalFraction ->
        val targetMs = (finalFraction.coerceIn(0f, 1f) * safeDuration).toLong()
        isDragging = false
        lastDirection = 0
        onScrubEnd()
        onSeekTo(targetMs)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        AnalogTapeScrubberBar(
            value = sliderValue,
            isDragging = isDragging,
            accentColor = safeAccent,
            onValueChange = handleScrubValueChange,
            onValueChangeFinished = { handleScrubFinish(dragFraction) },
            onTapSeek = { frac ->
                val isRewind = frac < (progress.positionMs.toFloat() / safeDuration)
                onQuickSeekBurst(isRewind)
                onSeekTo((frac.coerceIn(0f, 1f) * safeDuration).toLong())
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Playback position"
                    stateDescription = "$elapsedText of $totalDurationText"
                    progressBarRangeInfo = ProgressBarRangeInfo(sliderValue, 0f..1f)
                    setProgress { targetValue ->
                        val clamped = targetValue.coerceIn(0f, 1f)
                        onSeekTo((clamped * safeDuration).toLong())
                        true
                    }
                    customActions = listOf(
                        CustomAccessibilityAction("Seek forward 10 seconds") {
                            if (progress.durationMs <= 0L) return@CustomAccessibilityAction false
                            val nextPos = (progress.positionMs + 10_000L).coerceIn(0L, progress.durationMs)
                            onQuickSeekBurst(false)
                            onSeekTo(nextPos)
                            true
                        },
                        CustomAccessibilityAction("Rewind 10 seconds") {
                            if (progress.durationMs <= 0L) return@CustomAccessibilityAction false
                            val nextPos = (progress.positionMs - 10_000L).coerceIn(0L, progress.durationMs)
                            onQuickSeekBurst(true)
                            onSeekTo(nextPos)
                            true
                        }
                    )
                }
                .testTag("tape_seek_slider")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = elapsedText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isDragging) safeAccent else palette.inkPrimary,
                modifier = Modifier.semantics {
                    contentDescription = "Elapsed time $elapsedText"
                }
            )

            centerControls()

            Text(
                text = totalDurationText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = palette.inkSecondary,
                modifier = Modifier.semantics {
                    contentDescription = "Total duration $totalDurationText"
                }
            )
        }
    }
}

/**
 * Tactile analog tape scrubber inspired by physical studio fader tracks:
 * features a matte recessed channel, precision ruled millimeter ticks, a solid
 * magnetic tape fill, and a machined capstan playhead needle with hairline notch.
 */
@Composable
private fun AnalogTapeScrubberBar(
    value: Float,
    isDragging: Boolean,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onTapSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val haptics = LocalHapticFeedback.current
    val snowState = LocalWinterSnowState.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinish by rememberUpdatedState(onValueChangeFinished)
    val currentOnTapSeek by rememberUpdatedState(onTapSeek)

    val pressScale by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
        label = "scrubberCapPress"
    )

    val wellColor = if (palette.isLight) palette.surfaceRecessed else palette.background
    val wellBorder = if (palette.isLight) palette.borderSubtle else palette.borderHighlight.copy(alpha = 0.45f)
    val unfilledTickColor = palette.inkMuted.copy(alpha = if (palette.isLight) 0.45f else 0.38f)
    val thumbTopColor = if (palette.isLight) palette.surfaceElevated else Color.White.copy(alpha = 0.94f)
    val thumbBottomColor = if (palette.isLight) palette.surface else lerp(palette.surfaceElevated, Color.White, 0.70f)
    val thumbEdgeColor = if (palette.isLight) palette.borderHighlight else Color.Black.copy(alpha = 0.42f)

    Box(
        modifier = modifier
            .height(48.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val padPx = 8.dp.toPx()
                    val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                    val fraction = ((offset.x - padPx) / usable).coerceIn(0f, 1f)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnTapSeek(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val padPx = 8.dp.toPx()
                        val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val fraction = ((startOffset.x - padPx) / usable).coerceIn(0f, 1f)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnValueChange(fraction)
                    },
                    onDragEnd = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnFinish()
                    },
                    onDragCancel = {
                        currentOnFinish()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val padPx = 8.dp.toPx()
                        val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val fraction = ((change.position.x - padPx) / usable).coerceIn(0f, 1f)
                        currentOnValueChange(fraction)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            val hPad = 8.dp.toPx()
            val usableW = (size.width - hPad * 2f).coerceAtLeast(1f)
            val centerY = size.height * 0.5f

            // 1. Matte recessed tape-bay channel
            val channelH = 16.dp.toPx()
            val channelTop = centerY - channelH * 0.5f
            val channelCorner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            val clampedValue = value.coerceIn(0f, 1f)
            val playheadX = hPad + usableW * clampedValue

            drawRoundRect(
                color = wellColor,
                topLeft = Offset(hPad, channelTop),
                size = Size(usableW, channelH),
                cornerRadius = channelCorner
            )

            // Subtle inner recessed top shadow inside the track bay
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = if (palette.isLight) 0.14f else 0.42f),
                    0.5f to Color.Transparent,
                    1f to Color.White.copy(alpha = if (palette.isLight) 0.25f else 0.05f),
                    startY = channelTop,
                    endY = channelTop + channelH
                ),
                topLeft = Offset(hPad, channelTop),
                size = Size(usableW, channelH),
                cornerRadius = channelCorner
            )

            // 2. Matte solid magnetic tape fill (no glow/bloom)
            val fillW = (playheadX - hPad).coerceAtLeast(0f)
            if (fillW > 1f) {
                drawRoundRect(
                    color = accentColor.copy(alpha = if (palette.isLight) 0.88f else 0.82f),
                    topLeft = Offset(hPad + 1.dp.toPx(), channelTop + 1.5.dp.toPx()),
                    size = Size((fillW - 1.dp.toPx()).coerceAtLeast(0f), channelH - 3.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            // 3. Precision ruled studio tape scale ticks across the track
            val tickCount = 32
            for (i in 1 until tickCount) {
                val frac = i.toFloat() / tickCount
                val tx = hPad + usableW * frac
                val isMajor = i % 8 == 0
                val isMid = i % 4 == 0
                val tickHalfH = when {
                    isMajor -> 4.5.dp.toPx()
                    isMid -> 3.0.dp.toPx()
                    else -> 1.8.dp.toPx()
                }
                val isElapsed = tx <= playheadX
                val tickColor = if (isElapsed) {
                    Color.Black.copy(alpha = if (isMajor) 0.36f else 0.22f)
                } else {
                    unfilledTickColor
                }
                drawLine(
                    color = tickColor,
                    start = Offset(tx, centerY - tickHalfH),
                    end = Offset(tx, centerY + tickHalfH),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Crisp hairline border framing the recessed channel
            drawRoundRect(
                color = wellBorder,
                topLeft = Offset(hPad, channelTop),
                size = Size(usableW, channelH),
                cornerRadius = channelCorner,
                style = Stroke(width = 1.dp.toPx())
            )

            // 4. Machined vertical capstan playhead slider cap with center index notch
            val capW = (11.dp.toPx() + 3.dp.toPx() * pressScale)
            val capH = (26.dp.toPx() + 4.dp.toPx() * pressScale)
            val capLeft = playheadX - capW * 0.5f
            val capTop = centerY - capH * 0.5f
            val capCorner = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())

            // Grounded contact drop shadow underneath the physical fader cap
            drawRoundRect(
                color = Color.Black.copy(alpha = if (palette.isLight) 0.24f else 0.52f),
                topLeft = Offset(capLeft, capTop + 2.dp.toPx()),
                size = Size(capW, capH),
                cornerRadius = capCorner
            )

            // Machined matte ivory/silver fader cap body
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to thumbTopColor,
                    1f to thumbBottomColor,
                    startY = capTop,
                    endY = capTop + capH
                ),
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = capCorner
            )

            // Cap hairline outline
            drawRoundRect(
                color = thumbEdgeColor,
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = capCorner,
                style = Stroke(width = 1.dp.toPx())
            )

            // Engraved center hairline needle mark on the capstan cap
            val needleTop = capTop + 4.5.dp.toPx()
            val needleBottom = capTop + capH - 4.5.dp.toPx()
            drawLine(
                color = accentColor,
                start = Offset(playheadX, needleTop),
                end = Offset(playheadX, needleBottom),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Delicate seasonal accents resting along the scrubber channel during idle easter eggs
            val seasonalAmount = snowState.snowAmount.coerceIn(0f, 1f)
            if (seasonalAmount > 0.01f) {
                when (snowState.displayedEffect) {
                    SeasonalEffect.SNOW -> {
                        val lipStartX = hPad + 6.dp.toPx()
                        val lipW = (usableW - 12.dp.toPx()).coerceAtLeast(1f)
                        val lipH = 3.2.dp.toPx() * seasonalAmount
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.88f * seasonalAmount),
                            topLeft = Offset(lipStartX, channelTop - lipH * 0.65f),
                            size = Size(lipW, lipH),
                            cornerRadius = CornerRadius(lipH, lipH)
                        )
                    }
                    SeasonalEffect.AUTUMN -> {
                        val leafColors = listOf(Color(0xFFD9642B), Color(0xFFC83E2B), Color(0xFFE09A2B))
                        listOf(0.18f, 0.56f, 0.84f).forEachIndexed { idx, frac ->
                            val lx = hPad + usableW * frac
                            drawCircle(
                                color = leafColors[idx].copy(alpha = 0.90f * seasonalAmount),
                                radius = 2.6.dp.toPx() * seasonalAmount,
                                center = Offset(lx, channelTop - 1.dp.toPx())
                            )
                        }
                    }
                    SeasonalEffect.FIREFLIES -> {
                        listOf(0.24f, 0.74f).forEach { frac ->
                            val fx = hPad + usableW * frac
                            drawCircle(
                                color = Color(0xFFE8FF70).copy(alpha = 0.48f * seasonalAmount),
                                radius = 6.dp.toPx() * seasonalAmount,
                                center = Offset(fx, channelTop - 2.dp.toPx())
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.88f * seasonalAmount),
                                radius = 1.4.dp.toPx() * seasonalAmount,
                                center = Offset(fx, channelTop - 2.dp.toPx())
                            )
                        }
                    }
                    SeasonalEffect.NONE -> Unit
                }
            }
        }
    }
}
