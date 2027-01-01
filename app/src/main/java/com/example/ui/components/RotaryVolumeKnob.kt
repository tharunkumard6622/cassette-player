package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val KNOB_START_ANGLE_DEG = 135f
private const val KNOB_SWEEP_DEG = 270f
private const val KNOB_TICK_COUNT = 24
private val KNOB_TICK_COS = FloatArray(KNOB_TICK_COUNT + 1) { i ->
    val deg = KNOB_START_ANGLE_DEG + (i.toFloat() / KNOB_TICK_COUNT) * KNOB_SWEEP_DEG
    cos(Math.toRadians(deg.toDouble())).toFloat()
}
private val KNOB_TICK_SIN = FloatArray(KNOB_TICK_COUNT + 1) { i ->
    val deg = KNOB_START_ANGLE_DEG + (i.toFloat() / KNOB_TICK_COUNT) * KNOB_SWEEP_DEG
    sin(Math.toRadians(deg.toDouble())).toFloat()
}

@Composable
fun RotaryVolumeKnobSection(
    volume: Float,
    isMuted: Boolean,
    accentColor: Color,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    knobSize: Dp = 96.dp,
    trailingContent: @Composable RowScope.() -> Unit = {}
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val safeAccent = contrastSafeAccent(accentColor, palette.isLight)
    val nearbySecondary = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeAccent

    var draggingVolume by remember { mutableStateOf<Float?>(null) }
    var showDragReadout by remember { mutableStateOf(false) }
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestOnToggleMute by rememberUpdatedState(onToggleMute)

    LaunchedEffect(draggingVolume) {
        if (draggingVolume != null) {
            showDragReadout = true
        } else if (showDragReadout) {
            delay(550L)
            showDragReadout = false
        }
    }

    val dragReadoutAlpha by animateFloatAsState(
        targetValue = if (showDragReadout) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else if (showDragReadout) 140 else 280,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "knobDragReadoutAlpha"
    )

    val activeVolume = if (isMuted && draggingVolume == null) {
        0f
    } else {
        (draggingVolume ?: volume).coerceIn(0f, 1f)
    }
    val effectiveMuted = isMuted || activeVolume <= 0.005f
    val volumePct = (activeVolume * 100f).roundToInt()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .frostedPanelSurface(
                shape = RoundedCornerShape(DeckRadii.Panel),
                topColor = palette.surfaceElevated,
                bottomColor = palette.surfaceRecessed,
                alpha = 0.56f,
                borderColor = safeAccent.copy(alpha = 0.36f),
                nearbyPrimaryColor = safeAccent,
                nearbySecondaryColor = nearbySecondary
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.TopCenter) {
                RotaryKnobDial(
                    value = activeVolume,
                    isMuted = effectiveMuted,
                    isDragging = draggingVolume != null,
                    accentColor = safeAccent,
                    onDragStart = {
                        draggingVolume = activeVolume
                    },
                    onValueUpdated = { newVal ->
                        draggingVolume = newVal
                        latestOnVolumeChange(newVal)
                    },
                    onTapSetValue = { newVal ->
                        draggingVolume = null
                        showDragReadout = true
                        latestOnVolumeChange(newVal)
                    },
                    onDragFinished = {
                        draggingVolume = null
                    },
                    onDoubleTap = {
                        latestOnToggleMute()
                    },
                    modifier = Modifier
                        .size(knobSize)
                        .minimumInteractiveComponentSize()
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Master output volume"
                            stateDescription = if (effectiveMuted) "Muted" else "$volumePct percent"
                            progressBarRangeInfo = ProgressBarRangeInfo(
                                current = activeVolume,
                                range = 0f..1f,
                                steps = KNOB_TICK_COUNT - 1
                            )
                            setProgress { target ->
                                val clamped = target.coerceIn(0f, 1f)
                                latestOnVolumeChange(clamped)
                                true
                            }
                            val stepDelta = 1f / KNOB_TICK_COUNT
                            customActions = listOf(
                                CustomAccessibilityAction("Increase volume") {
                                    val next = (activeVolume + stepDelta).coerceIn(0f, 1f)
                                    latestOnVolumeChange(next)
                                    true
                                },
                                CustomAccessibilityAction("Decrease volume") {
                                    val next = (activeVolume - stepDelta).coerceIn(0f, 1f)
                                    latestOnVolumeChange(next)
                                    true
                                },
                                CustomAccessibilityAction(if (effectiveMuted) "Unmute volume" else "Mute volume") {
                                    latestOnToggleMute()
                                    true
                                }
                            )
                            onClick(label = if (effectiveMuted) "Unmute" else "Mute") {
                                latestOnToggleMute()
                                true
                            }
                        }
                        .testTag("rotary_volume_knob")
                )

                // Floating drag readout badge that fades smoothly after release
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = dragReadoutAlpha
                            translationY = (-6).dp.toPx() * dragReadoutAlpha
                        }
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.background.copy(alpha = 0.94f))
                        .border(1.dp, safeAccent.copy(alpha = 0.70f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                        .clearAndSetSemantics {}
                ) {
                    Text(
                        text = if (effectiveMuted) "MUTE" else "$volumePct%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (effectiveMuted) palette.danger else safeAccent
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (effectiveMuted) "MUTED" else "$volumePct%",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = if (effectiveMuted) palette.danger else palette.inkPrimary,
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .testTag("volume_value_text")
            )
        }

        trailingContent()
    }
}

@Composable
private fun RotaryKnobDial(
    value: Float,
    isMuted: Boolean,
    isDragging: Boolean,
    accentColor: Color,
    onDragStart: () -> Unit,
    onValueUpdated: (Float) -> Unit,
    onTapSetValue: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val reduceMotion = LocalReduceMotion.current

    val latestValue by rememberUpdatedState(value)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnValueUpdated by rememberUpdatedState(onValueUpdated)
    val latestOnTapSetValue by rememberUpdatedState(onTapSetValue)
    val latestOnDragFinished by rememberUpdatedState(onDragFinished)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)

    val focusInteractionSource = remember { MutableInteractionSource() }
    val focused by focusInteractionSource.collectIsFocusedAsState()

    var currentTrackedValue by remember { mutableFloatStateOf(value) }
    var lastAngleRad by remember { mutableFloatStateOf(0f) }

    val knobScale by animateFloatAsState(
        targetValue = if (isDragging) 0.96f else 1f,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "knobPressScale"
    )

    val activeArcColor = if (isMuted) palette.danger.copy(alpha = 0.80f) else accentColor
    val glowArcColor = remember(activeArcColor) { lerp(activeArcColor, Color.White, 0.25f) }
    val dimTickColor = palette.borderHighlight.copy(alpha = 0.72f)
    val majorDimTickColor = palette.inkMuted
    val trackRecessColor = palette.borderSubtle
    val innerChamferColor = palette.surfaceRecessed
    val shadowColor = Color.Black.copy(alpha = if (palette.isLight) 0.24f else 0.58f)
    val bezelHighlightColor = if (palette.isLight) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.16f)

    Box(
        modifier = modifier
            .focusable(interactionSource = focusInteractionSource)
            .graphicsLayer {
                scaleX = knobScale
                scaleY = knobScale
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { latestOnDoubleTap() },
                    onTap = { tapOffset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = tapOffset.x - cx
                        val dy = tapOffset.y - cy
                        val radius = hypot(dx, dy)
                        val minDim = minOf(size.width, size.height).toFloat()
                        if (radius >= minDim * 0.28f) {
                            var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (deg < 0f) deg += 360f
                            val relative = ((deg - KNOB_START_ANGLE_DEG) + 360f) % 360f
                            if (relative <= KNOB_SWEEP_DEG) {
                                val next = (relative / KNOB_SWEEP_DEG).coerceIn(0f, 1f)
                                currentTrackedValue = next
                                latestOnTapSetValue(next)
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        currentTrackedValue = latestValue
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        lastAngleRad = atan2(
                            (startOffset.y - cy).toDouble(),
                            (startOffset.x - cx).toDouble()
                        ).toFloat()
                        latestOnDragStart()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val px = change.position.x - cx
                        val py = change.position.y - cy
                        val distFromCenter = hypot(px, py)

                        val minDim = minOf(size.width, size.height).toFloat()
                        val deltaNorm = if (distFromCenter > minDim * 0.14f) {
                            val newAngle = atan2(py.toDouble(), px.toDouble()).toFloat()
                            var deltaRad = newAngle - lastAngleRad
                            while (deltaRad > PI.toFloat()) deltaRad -= (2.0 * PI).toFloat()
                            while (deltaRad < -PI.toFloat()) deltaRad += (2.0 * PI).toFloat()
                            lastAngleRad = newAngle
                            val deltaDeg = Math.toDegrees(deltaRad.toDouble()).toFloat()
                            deltaDeg / KNOB_SWEEP_DEG
                        } else {
                            (-dragAmount.y + dragAmount.x * 0.5f) / (minDim * 1.15f)
                        }

                        val unclamped = currentTrackedValue + deltaNorm
                        val next = unclamped.coerceIn(0f, 1f)
                        if (next != currentTrackedValue) {
                            currentTrackedValue = next
                            latestOnValueUpdated(next)
                        }
                    },
                    onDragEnd = { latestOnDragFinished() },
                    onDragCancel = { latestOnDragFinished() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val tickOuterR = minDim * 0.475f
            val tickInnerMinorR = minDim * 0.435f
            val tickInnerMajorR = minDim * 0.41f
            val arcRadius = minDim * 0.37f
            val knobRadius = minDim * 0.305f

            // Accessibility focus ring when focused via keyboard/switch access
            if (focused) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.85f),
                    radius = minDim * 0.495f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Radial tick marks around 270 deg sweep
            val activeTicks = (value * KNOB_TICK_COUNT).roundToInt()
            for (i in 0..KNOB_TICK_COUNT) {
                val c = KNOB_TICK_COS[i]
                val s = KNOB_TICK_SIN[i]
                val isMajor = i % 6 == 0
                val innerR = if (isMajor) tickInnerMajorR else tickInnerMinorR
                val start = Offset(center.x + innerR * c, center.y + innerR * s)
                val end = Offset(center.x + tickOuterR * c, center.y + tickOuterR * s)
                val isLit = !isMuted && i <= activeTicks && (value > 0.005f || i == 0)
                if (isLit && isMajor) {
                    drawLine(
                        color = activeArcColor.copy(alpha = 0.32f),
                        start = start,
                        end = end,
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }
                drawLine(
                    color = when {
                        isLit -> activeArcColor
                        isMajor -> majorDimTickColor
                        else -> dimTickColor
                    },
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.5f else 1.4f,
                    cap = StrokeCap.Round
                )
            }

            // Recessed track arc
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            drawArc(
                color = trackRecessColor,
                startAngle = KNOB_START_ANGLE_DEG,
                sweepAngle = KNOB_SWEEP_DEG,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )

            // Active illuminated arc + soft drawn glow
            if (value > 0.005f) {
                drawArc(
                    color = activeArcColor.copy(alpha = 0.24f),
                    startAngle = KNOB_START_ANGLE_DEG,
                    sweepAngle = value * KNOB_SWEEP_DEG,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 9.5f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = activeArcColor,
                    startAngle = KNOB_START_ANGLE_DEG,
                    sweepAngle = value * KNOB_SWEEP_DEG,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 5.5f, cap = StrokeCap.Round)
                )
            }

            // Knob drop-shadow / skirt (tightens when pressed)
            drawCircle(
                color = shadowColor,
                radius = knobRadius + if (isDragging) 1.5f else 3f,
                center = center.copy(y = center.y + if (isDragging) 1.5f else 2.8f)
            )

            // Brushed aluminum dark dial cap
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF373D48), Color(0xFF1A1D23)),
                    center = Offset(center.x - knobRadius * 0.2f, center.y - knobRadius * 0.25f),
                    radius = knobRadius * 1.4f
                ),
                radius = knobRadius,
                center = center
            )

            // Bezel edge highlight
            drawCircle(
                color = if (isDragging) activeArcColor.copy(alpha = 0.55f) else bezelHighlightColor,
                radius = knobRadius,
                center = center,
                style = Stroke(width = if (isDragging) 2f else 1.5f)
            )

            // Inner chamfer ring
            drawCircle(
                color = innerChamferColor,
                radius = knobRadius * 0.78f,
                center = center,
                style = Stroke(width = 1f)
            )

            // Glowing rotating indicator line & LED dot on dial face
            val pointerDeg = KNOB_START_ANGLE_DEG + value * KNOB_SWEEP_DEG
            val pointerRad = Math.toRadians(pointerDeg.toDouble())
            val pCos = cos(pointerRad).toFloat()
            val pSin = sin(pointerRad).toFloat()
            val lineStart = Offset(center.x + knobRadius * 0.25f * pCos, center.y + knobRadius * 0.25f * pSin)
            val lineEnd = Offset(center.x + knobRadius * 0.78f * pCos, center.y + knobRadius * 0.78f * pSin)

            // Soft drawn halo beneath indicator line
            drawLine(
                color = activeArcColor.copy(alpha = if (isDragging) 0.45f else 0.28f),
                start = lineStart,
                end = lineEnd,
                strokeWidth = 7.5f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = if (isMuted) palette.danger else lerp(Color(0xFFF3EFE6), glowArcColor, 0.35f),
                start = lineStart,
                end = lineEnd,
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = activeArcColor.copy(alpha = 0.42f),
                radius = 5.5f,
                center = lineEnd
            )
            drawCircle(
                color = activeArcColor,
                radius = 3.0f,
                center = lineEnd
            )
        }
    }
}
