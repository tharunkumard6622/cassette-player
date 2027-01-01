package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import com.example.data.db.TrackEntity
import com.example.playback.AudioTelemetryBus
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckSurfaceRecessed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.PeakRed
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun CassetteTopLabel(
    track: TrackEntity?,
    isLightShell: Boolean,
    shellColor: Color,
    onChangeColorClick: () -> Unit,
    onEditLabelClick: () -> Unit = onChangeColorClick,
    isPlaying: Boolean = false,
    reduceMotion: Boolean = false
) {
    // Paper sticker finish: warm off-white stock on dark/rich shells, dark charcoal stock on light shells for crisp contrast
    val stickerTop = if (isLightShell) Color(0xFF1F2229) else Color(0xFFF7F2E6)
    val stickerBottom = if (isLightShell) Color(0xFF15171C) else Color(0xFFEBE4D3)
    val stickerBorder = if (isLightShell) Color.White.copy(alpha = 0.14f) else Color(0xFFCFC7B6)
    val ruledLineColor = if (isLightShell) Color.White.copy(alpha = 0.08f) else Color(0xFF17191D).copy(alpha = 0.10f)
    val defaultLabelInk = if (isLightShell) Color(0xFFF5F1E7) else Color(0xFF16181C)
    val markerColor = remember(track?.labelMarkerColorHex) {
        track?.labelMarkerColorHex?.let { Color(it) }
    }
    val labelFont = remember(track?.labelFontStyle) {
        CassetteLabelFont.fromKey(track?.labelFontStyle)
    }
    val labelWear = remember(track?.labelWearStyle) {
        CassetteLabelWear.fromKey(track?.labelWearStyle)
    }
    val labelTitleInk = markerColor ?: defaultLabelInk
    val labelStripeColor = markerColor ?: shellColor.copy(alpha = 0.92f)
    val labelSubInk = if (isLightShell) Color(0xFFC5CBD4) else Color(0xFF474D57)

    val titleModifier = if (isPlaying && !reduceMotion && track != null) {
        Modifier.basicMarquee(
            iterations = Int.MAX_VALUE,
            velocity = 24.dp,
            initialDelayMillis = 1800
        )
    } else {
        Modifier
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .shadow(
                    elevation = 2.dp,
                    shape = RoundedCornerShape(6.dp),
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.35f)
                )
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(stickerTop, stickerBottom)))
                .border(0.8.dp, stickerBorder, RoundedCornerShape(6.dp))
        ) {
            // Subtle archival paper ruled lines
            Canvas(modifier = Modifier.matchParentSize()) {
                val topRuleY = size.height * 0.56f
                drawLine(
                    color = ruledLineColor,
                    start = Offset(14.dp.toPx(), topRuleY),
                    end = Offset(size.width - 38.dp.toPx(), topRuleY),
                    strokeWidth = 0.8f
                )
                // Soft top highlight edge of paper stock
                drawLine(
                    color = Color.White.copy(alpha = if (isLightShell) 0.10f else 0.55f),
                    start = Offset(2.dp.toPx(), 1f),
                    end = Offset(size.width - 2.dp.toPx(), 1f),
                    strokeWidth = 1f
                )
                drawStickerWearOverlay(
                    wear = labelWear,
                    isLightShell = isLightShell,
                    seed = (track?.id ?: 7L).toInt()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 4.5.dp, bottom = 4.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(enabled = track != null, onClick = onEditLabelClick)
                        .testTag("cassette_label_edit_area"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Marker / cassette color stripe (no Side A badge)
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(labelStripeColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.displayLabelText ?: "No Tape Inserted",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = labelFont.fontFamily,
                                fontSize = if (labelFont == CassetteLabelFont.MARKER) 13.5.sp else 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (labelFont == CassetteLabelFont.STUDIO) FontWeight.SemiBold else FontWeight.Normal,
                                letterSpacing = when (labelFont) {
                                    CassetteLabelFont.MARKER -> 0.4.sp
                                    CassetteLabelFont.TYPEWRITER -> 0.3.sp
                                    CassetteLabelFont.STUDIO -> 0.1.sp
                                }
                            ),
                            color = labelTitleInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = titleModifier
                        )
                        Spacer(modifier = Modifier.height(1.5.dp))
                        Text(
                            text = track?.artist ?: "Import offline audio in Tapes",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = labelSubInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(3.dp))

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = track != null, onClick = onChangeColorClick)
                        .testTag("change_cassette_color_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(defaultLabelInk.copy(alpha = 0.08f))
                            .border(0.75.dp, defaultLabelInk.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.PaletteOutlined,
                            contentDescription = "Customize cassette shell and label",
                            tint = defaultLabelInk,
                            modifier = Modifier.size(14.5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CenterAudioLevelWindow(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val isInspection = LocalInspectionMode.current
    val animatedRms = remember { Animatable(if (isInspection && isPlaying) 0.72f else 0f) }
    val animatedPeak = remember { Animatable(if (isInspection && isPlaying) 0.88f else 0f) }
    val animatedBass = remember { Animatable(if (isInspection && isPlaying) 0.82f else 0f) }
    val animatedMid = remember { Animatable(if (isInspection && isPlaying) 0.68f else 0f) }
    val animatedFx = remember { Animatable(if (isInspection && isPlaying) 0.56f else 0f) }
    val rmsSpec = remember { spring<Float>(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f) }
    val peakSpec = remember { spring<Float>(stiffness = Spring.StiffnessMedium, dampingRatio = 0.58f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(isPlaying, lifecycle) {
        if (isInspection) return@LaunchedEffect
        if (!isPlaying) {
            coroutineScope {
                launch { animatedRms.animateTo(0f, rmsSpec) }
                launch { animatedPeak.animateTo(0f, peakSpec) }
                launch { animatedBass.animateTo(0f, rmsSpec) }
                launch { animatedMid.animateTo(0f, rmsSpec) }
                launch { animatedFx.animateTo(0f, rmsSpec) }
            }
        } else {
            AudioTelemetryBus.telemetry
                .flowWithLifecycle(lifecycle, Lifecycle.State.STARTED)
                .collectLatest { t ->
                    coroutineScope {
                        launch { animatedRms.animateTo(t.rmsNormalized, rmsSpec) }
                        launch { animatedPeak.animateTo(t.peakNormalized, peakSpec) }
                        launch { animatedBass.animateTo(t.bassEnergy, rmsSpec) }
                        launch { animatedMid.animateTo(t.midEnergy, rmsSpec) }
                        launch { animatedFx.animateTo(t.fxEnergy, rmsSpec) }
                    }
                }
        }
    }

    val barTrackColor = Color(0xFF1A1E25)
    val darkAnchorColor = Color(0xFF0B0D11)
    val primaryMeterAccent = accentColor.copy(alpha = 0.98f)
    val warmPeakAccent = remember(accentColor) { lerp(accentColor, Color(0xFFFFD166), 0.42f) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF0F1115).copy(alpha = 0.96f))
            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(7.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rms = animatedRms.value.coerceIn(0f, 1f)
            val peak = animatedPeak.value.coerceIn(0f, 1f)
            val bass = animatedBass.value.coerceIn(0f, 1f)
            val mid = animatedMid.value.coerceIn(0f, 1f)
            val fx = animatedFx.value.coerceIn(0f, 1f)

            val barCount = 12
            val gap = 2.dp.toPx()
            val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
            val barCorner = CornerRadius(barW * 0.45f, barW * 0.45f)
            val minActiveH = 3.5.dp.toPx()
            val hasBandTelemetry = bass + mid + fx > 0.01f

            for (i in 0 until barCount) {
                val x = i * (barW + gap)
                val tNorm = i / (barCount - 1f)

                // Recessed vertical track slot
                drawRoundRect(
                    color = barTrackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = barCorner
                )

                val bassWeight = (1f - tNorm * 1.85f).coerceIn(0f, 1f)
                val midWeight = (1f - abs(tNorm - 0.5f) * 2.1f).coerceIn(0f, 1f)
                val fxWeight = ((tNorm - 0.45f) * 1.85f).coerceIn(0f, 1f)
                val bandSignal = if (hasBandTelemetry) {
                    val weightSum = (bassWeight + midWeight + fxWeight).coerceAtLeast(1f)
                    (bass * bassWeight + mid * midWeight + fx * fxWeight) / weightSum
                } else {
                    rms
                }

                // Gentle harmonic envelope across the 12 bars scaled by real loudness
                val contour = 0.80f + 0.20f * sin(tNorm * PI).toFloat()
                val barLevel = ((rms * 0.56f + bandSignal * 0.34f + peak * 0.20f) * contour)
                    .coerceIn(0f, 1f)

                if (isPlaying || barLevel > 0.02f) {
                    val activeH = (size.height * barLevel).coerceIn(minActiveH, size.height)
                    val barTop = size.height - activeH

                    // Light-to-dark vertical gradient reacting to loudness
                    val loudTint = if (barLevel > 0.86f) {
                        lerp(warmPeakAccent, PeakRed, ((barLevel - 0.86f) / 0.14f).coerceIn(0f, 0.55f))
                    } else {
                        lerp(primaryMeterAccent, warmPeakAccent, (barLevel * 0.5f).coerceIn(0f, 0.4f))
                    }
                    val lightCrest = lerp(
                        loudTint,
                        Color.White,
                        (0.22f + 0.56f * barLevel).coerceIn(0.20f, 0.78f)
                    )
                    val midTone = lerp(
                        primaryMeterAccent,
                        darkAnchorColor,
                        (0.28f - 0.20f * barLevel).coerceIn(0.06f, 0.32f)
                    )
                    val darkBase = lerp(
                        primaryMeterAccent,
                        darkAnchorColor,
                        (0.84f - 0.26f * barLevel).coerceIn(0.54f, 0.88f)
                    )

                    if (barLevel > 0.28f) {
                        // Subtle GPU-friendly halo behind louder bars
                        drawRoundRect(
                            color = lightCrest.copy(alpha = (barLevel * 0.24f).coerceIn(0.05f, 0.24f)),
                            topLeft = Offset(x - 0.8.dp.toPx(), (barTop - 1.dp.toPx()).coerceAtLeast(0f)),
                            size = Size(barW + 1.6.dp.toPx(), (activeH + 1.dp.toPx()).coerceAtMost(size.height)),
                            cornerRadius = barCorner
                        )
                    }

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0.0f to lightCrest,
                            0.44f to midTone,
                            1.0f to darkBase,
                            startY = barTop,
                            endY = size.height
                        ),
                        topLeft = Offset(x, barTop),
                        size = Size(barW, activeH),
                        cornerRadius = barCorner
                    )

                    // Bright peak cap on crest for loud transients
                    if (barLevel > 0.16f) {
                        val capH = 1.6.dp.toPx().coerceAtMost(activeH * 0.3f)
                        drawRoundRect(
                            color = Color.White.copy(alpha = (0.35f + 0.55f * barLevel).coerceIn(0f, 0.9f)),
                            topLeft = Offset(x, barTop),
                            size = Size(barW, capH),
                            cornerRadius = barCorner
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CassetteBottomBridge(
    isPlaying: Boolean,
    accentColor: Color,
    isLightShell: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .padding(horizontal = 34.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.06f, h)
                lineTo(w * 0.13f, 0f)
                lineTo(w * 0.87f, 0f)
                lineTo(w * 0.94f, h)
                close()
            }
            drawPath(path, color = Color(0xFF14161A).copy(alpha = if (isLightShell) 0.90f else 0.84f))
            drawPath(
                path,
                color = if (isLightShell) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.16f),
                style = Stroke(width = 1.5f)
            )
            // Molded inner ridge line on trapezoid
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(w * 0.16f, h * 0.18f),
                end = Offset(w * 0.84f, h * 0.18f),
                strokeWidth = 1f
            )

            // Capstan alignment holes & pins
            val holeRingColor = Color(0xFF0A0B0E)
            val pinColor = Color(0xFFA0A7B2)
            drawCircle(holeRingColor, radius = 4.6.dp.toPx(), center = Offset(w * 0.25f, h * 0.56f))
            drawCircle(pinColor, radius = 3.2.dp.toPx(), center = Offset(w * 0.25f, h * 0.56f))

            drawCircle(holeRingColor, radius = 4.6.dp.toPx(), center = Offset(w * 0.75f, h * 0.56f))
            drawCircle(pinColor, radius = 3.2.dp.toPx(), center = Offset(w * 0.75f, h * 0.56f))

            // Guide pins (square alignment notches)
            val notchSize = 4.2.dp.toPx()
            drawRoundRect(
                color = holeRingColor,
                topLeft = Offset(w * 0.37f - notchSize / 2f, h * 0.56f - notchSize / 2f),
                size = Size(notchSize, notchSize),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
            drawRoundRect(
                color = holeRingColor,
                topLeft = Offset(w * 0.63f - notchSize / 2f, h * 0.56f - notchSize / 2f),
                size = Size(notchSize, notchSize),
                cornerRadius = CornerRadius(1.dp.toPx())
            )

            // Active status LED with drawn halo
            if (isPlaying) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.36f),
                    radius = 7.5.dp.toPx(),
                    center = Offset(w * 0.5f, h * 0.54f)
                )
            }
            drawCircle(
                color = if (isPlaying) accentColor else Color(0xFF333842),
                radius = 3.dp.toPx(),
                center = Offset(w * 0.5f, h * 0.54f)
            )
        }
    }
}

@Composable
fun CassetteCornerScrews(
    isLightShell: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val inset = 8.5.dp.toPx()
        val r = 3.6.dp.toPx()
        val corners = listOf(
            Offset(inset, inset),
            Offset(size.width - inset, inset),
            Offset(inset, size.height - inset),
            Offset(size.width - inset, size.height - inset)
        )
        val wellColor = if (isLightShell) Color.Black.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.55f)
        val headLight = if (isLightShell) Color(0xFF4F545E) else Color(0xFF3B404A)
        val headDark = if (isLightShell) Color(0xFF282B31) else Color(0xFF191C22)
        val slotDark = Color(0xFF0A0B0E)
        val slotEdge = Color.White.copy(alpha = 0.24f)

        corners.forEachIndexed { idx, c ->
            // Outer recessed screw seat
            drawCircle(color = wellColor, radius = r * 1.24f, center = c)
            // Metallic beveled screw dome
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(headLight, headDark),
                    center = Offset(c.x - r * 0.28f, c.y - r * 0.28f),
                    radius = r * 1.3f
                ),
                radius = r,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = if (isLightShell) 0.16f else 0.12f),
                radius = r,
                center = c,
                style = Stroke(width = 0.8f)
            )
            // Slightly varied screw slot angles for hardware realism
            rotate(degrees = 22f + idx * 31f, pivot = c) {
                drawLine(
                    color = slotDark,
                    start = Offset(c.x - r * 0.62f, c.y),
                    end = Offset(c.x + r * 0.62f, c.y),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = slotDark,
                    start = Offset(c.x, c.y - r * 0.62f),
                    end = Offset(c.x, c.y + r * 0.62f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = slotEdge,
                    start = Offset(c.x - r * 0.55f, c.y + 0.8f),
                    end = Offset(c.x + r * 0.55f, c.y + 0.8f),
                    strokeWidth = 0.7f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

fun DrawScope.drawCassetteReel(
    center: Offset,
    hubRadius: Float,
    angle: Float,
    accentColor: Color
) {
    rotate(degrees = angle, pivot = center) {
        // Outer white/ivory sprocket ring
        drawCircle(
            color = InkPrimary.copy(alpha = 0.94f),
            radius = hubRadius,
            center = center
        )
        // Outer subtle bevel rim
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = hubRadius * 0.86f,
            center = center,
            style = Stroke(width = hubRadius * 0.08f)
        )
        // Recessed sprocket well
        drawCircle(
            color = DeckSurfaceRecessed,
            radius = hubRadius * 0.72f,
            center = center
        )
        // 6 gear teeth / drive spokes
        for (i in 0 until 6) {
            rotate(degrees = i * 60f, pivot = center) {
                drawLine(
                    color = InkPrimary.copy(alpha = 0.94f),
                    start = Offset(center.x, center.y - hubRadius * 0.72f),
                    end = Offset(center.x, center.y - hubRadius * 0.36f),
                    strokeWidth = hubRadius * 0.21f,
                    cap = StrokeCap.Butt
                )
            }
        }
        // Inner spindle collar
        drawCircle(
            color = InkPrimary.copy(alpha = 0.30f),
            radius = hubRadius * 0.36f,
            center = center,
            style = Stroke(width = 1.2f)
        )
        // Center capstan pin tinted with shell accent
        drawCircle(
            color = accentColor.copy(alpha = 0.85f),
            radius = hubRadius * 0.22f,
            center = center
        )
        drawCircle(
            color = DeckSurfaceRecessed,
            radius = hubRadius * 0.09f,
            center = center
        )
    }
}
