package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.TrackEntity
import com.example.playback.PlaybackProgress
import com.example.playback.TransportScrubMode
import com.example.playback.TransportScrubState
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckBorderSubtle
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.DeckSurfaceRecessed
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun CassetteDeckVisual(
    track: TrackEntity?,
    isPlaying: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    onChangeColorClick: () -> Unit,
    onEditLabelClick: () -> Unit = onChangeColorClick,
    modifier: Modifier = Modifier,
    isDraggingCassette: Boolean = false,
    isDropTargetHovered: Boolean = false,
    scrubState: TransportScrubState = TransportScrubState(),
    fadeDurationMs: Int = 450
) {
    val reduceMotion = LocalReduceMotion.current
    val targetShellColor = remember(track?.cassetteColorHex) {
        Color(track?.cassetteColorHex ?: CassetteFinishes.Amber.colorHex)
    }
    val animatedShellColor by animateColorAsState(
        targetValue = targetShellColor,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.ColorGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "cassetteShellColor"
    )
    val isLightShell = remember(track?.cassetteColorHex) {
        CassetteFinishes.isLightColor(track?.cassetteColorHex ?: CassetteFinishes.Amber.colorHex)
    }

    val deckScale by animateFloatAsState(
        targetValue = if (isDropTargetHovered) 1.02f else 1f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = DeckMotionSpec.KeyPressMs,
                easing = DeckMotionSpec.StandardEasing
            )
        },
        label = "deckDropScale"
    )

    val activeId = track?.id ?: -1L
    val trackSnapshots = remember { mutableStateMapOf<Long, TrackEntity>() }
    LaunchedEffect(track) {
        if (track != null) {
            trackSnapshots[track.id] = track
            if (trackSnapshots.size > 4) {
                val staleKeys = trackSnapshots.keys.filter { it != track.id }.dropLast(2)
                staleKeys.forEach { trackSnapshots.remove(it) }
            }
        }
    }

    val swapInMs = if (reduceMotion) 0 else fadeDurationMs.coerceIn(220, DeckMotionSpec.CassetteInsertMs)
    val swapOutMs = if (reduceMotion) 0 else DeckMotionSpec.CassetteEjectMs
    AnimatedContent(
        targetState = activeId,
        transitionSpec = {
            if (reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (slideInVertically(
                    animationSpec = tween(durationMillis = swapInMs, easing = DeckMotionSpec.StandardEasing),
                    initialOffsetY = { -it / 8 }
                ) + scaleIn(
                    animationSpec = tween(durationMillis = swapInMs, easing = DeckMotionSpec.StandardEasing),
                    initialScale = 0.94f
                ) + fadeIn(
                    animationSpec = tween(durationMillis = swapInMs, easing = DeckMotionSpec.StandardEasing)
                )) togetherWith (slideOutVertically(
                    animationSpec = tween(durationMillis = swapOutMs, easing = DeckMotionSpec.StandardEasing),
                    targetOffsetY = { it / 9 }
                ) + scaleOut(
                    animationSpec = tween(durationMillis = swapOutMs, easing = DeckMotionSpec.StandardEasing),
                    targetScale = 0.96f
                ) + fadeOut(
                    animationSpec = tween(durationMillis = swapOutMs, easing = DeckMotionSpec.StandardEasing)
                )) using SizeTransform(clip = false)
            }
        },
        label = "cassetteSwap",
        modifier = modifier.graphicsLayer {
            scaleX = deckScale
            scaleY = deckScale
        }
    ) { slotTrackId ->
        val slotTrack = if (slotTrackId == activeId) track else trackSnapshots[slotTrackId]
        val slotShellColor = if (slotTrackId == activeId) {
            animatedShellColor
        } else {
            Color(slotTrack?.cassetteColorHex ?: CassetteFinishes.Amber.colorHex)
        }
        val slotIsLightShell = if (slotTrackId == activeId) {
            isLightShell
        } else {
            CassetteFinishes.isLightColor(slotTrack?.cassetteColorHex ?: CassetteFinishes.Amber.colorHex)
        }
        val themeAccent = MaterialTheme.colorScheme.primary
        val activeBorderColor = when {
            isDropTargetHovered -> themeAccent
            isDraggingCassette -> themeAccent.copy(alpha = 0.65f)
            slotIsLightShell -> Color.Black.copy(alpha = 0.22f)
            else -> Color.White.copy(alpha = 0.20f)
        }
        val shellHighlight = lerp(slotShellColor, Color.White, if (slotIsLightShell) 0.22f else 0.14f)
        val shellMid = slotShellColor
        val shellBottom = lerp(slotShellColor, Color.Black, if (slotIsLightShell) 0.14f else 0.24f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.56f)
                .snowCapOverlay(
                    cornerRadius = DeckRadii.Shell,
                    driftHeight = 11.dp,
                    insetHorizontal = 12.dp,
                    seed = 1
                )
                .shadow(
                    elevation = if (isDropTargetHovered) 16.dp else 10.dp,
                    shape = RoundedCornerShape(DeckRadii.Shell)
                )
                .clip(RoundedCornerShape(DeckRadii.Shell))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(shellHighlight, shellMid, shellBottom)
                    )
                )
                .border(
                    width = if (isDropTargetHovered) 2.5.dp else 1.5.dp,
                    color = activeBorderColor,
                    shape = RoundedCornerShape(DeckRadii.Shell)
                )
        ) {
            // Subtle molded plastic grain, top-edge bevel highlight, and recessed side grooves
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cornerPx = 18.dp.toPx()
                // Soft top-edge rim highlight
                drawLine(
                    color = Color.White.copy(alpha = if (slotIsLightShell) 0.55f else 0.30f),
                    start = Offset(cornerPx, 1.5f),
                    end = Offset(size.width - cornerPx, 1.5f),
                    strokeWidth = 2f
                )
                // Soft bottom rim shadow
                drawLine(
                    color = Color.Black.copy(alpha = if (slotIsLightShell) 0.18f else 0.32f),
                    start = Offset(cornerPx, size.height - 1.5f),
                    end = Offset(size.width - cornerPx, size.height - 1.5f),
                    strokeWidth = 2f
                )
                // Fine horizontal matte plastic molding grain (GPU-light sparse hairlines)
                val step = 5.dp.toPx()
                var y = step
                val grainLight = Color.White.copy(alpha = if (slotIsLightShell) 0.03f else 0.022f)
                val grainDark = Color.Black.copy(alpha = if (slotIsLightShell) 0.025f else 0.03f)
                var rowIdx = 0
                while (y < size.height) {
                    drawLine(
                        color = if (rowIdx % 2 == 0) grainLight else grainDark,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += step
                    rowIdx++
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                CassetteCornerScrews(
                    isLightShell = slotIsLightShell,
                    modifier = Modifier.fillMaxSize()
                )

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    CassetteTopLabel(
                        track = slotTrack,
                        isLightShell = slotIsLightShell,
                        shellColor = slotShellColor,
                        isPlaying = isPlaying && slotTrackId == activeId,
                        reduceMotion = reduceMotion,
                        onChangeColorClick = {
                            onChangeColorClick()
                        },
                        onEditLabelClick = {
                            onEditLabelClick()
                        }
                    )

                    CassetteTapeWindow(
                        isActiveSlot = slotTrackId == activeId,
                        isPlaying = isPlaying && slotTrackId == activeId,
                        scrubState = if (slotTrackId == activeId) scrubState else TransportScrubState(),
                        reduceMotion = reduceMotion,
                        progressFlow = progressFlow,
                        shellColor = slotShellColor,
                        isLightShell = slotIsLightShell,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    CassetteBottomBridge(
                        isPlaying = isPlaying && slotTrackId == activeId,
                        accentColor = slotShellColor,
                        isLightShell = slotIsLightShell
                    )
                }

                AnimatedVisibility(
                    visible = isDraggingCassette,
                    enter = fadeIn(
                        tween(
                            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs,
                            easing = DeckMotionSpec.StandardEasing
                        )
                    ),
                    exit = fadeOut(
                        tween(
                            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs,
                            easing = DeckMotionSpec.StandardEasing
                        )
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(DeckRadii.Card))
                            .background(
                                Color(0xFF0E0F12).copy(alpha = if (isDropTargetHovered) 0.72f else 0.42f)
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (isDropTargetHovered) themeAccent else Color.White.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(DeckRadii.Card)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DeckRadii.Small))
                                .background(if (isDropTargetHovered) themeAccent else Color(0xFF1A1D22))
                                .border(
                                    1.dp,
                                    if (isDropTargetHovered) Color.White.copy(alpha = 0.5f) else themeAccent.copy(alpha = 0.6f),
                                    RoundedCornerShape(DeckRadii.Small)
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (isDropTargetHovered) "RELEASE TO LOAD & PLAY" else "DROP CASSETTE HERE",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isDropTargetHovered) MaterialTheme.colorScheme.onPrimary else Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CassetteTapeWindow(
    isActiveSlot: Boolean,
    isPlaying: Boolean,
    scrubState: TransportScrubState,
    reduceMotion: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    shellColor: Color,
    isLightShell: Boolean = false,
    modifier: Modifier = Modifier
) {
    val progressState = progressFlow.collectAsStateWithLifecycle()
    val physicsState = remember {
        androidx.compose.runtime.mutableStateOf(CassetteReelPhysicsState())
    }
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestScrubState by rememberUpdatedState(scrubState)
    val latestProgress by rememberUpdatedState(progressState.value.fraction)

    val shouldAnimateReels = !reduceMotion && (
        isPlaying ||
            scrubState.isActive ||
            physicsState.value.isMovingOrSettling
        )

    LaunchedEffect(shouldAnimateReels, isPlaying, scrubState.mode, scrubState.direction, reduceMotion) {
        if (reduceMotion) {
            physicsState.value = CassetteReelPhysicsState(
                leftAngleDeg = physicsState.value.leftAngleDeg,
                rightAngleDeg = physicsState.value.rightAngleDeg
            )
            return@LaunchedEffect
        }
        if (!shouldAnimateReels) return@LaunchedEffect

        var lastTimeNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtSeconds = ((now - lastTimeNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastTimeNanos = now

            val scrub = latestScrubState
            val effectiveProgress = (scrub.previewFraction ?: latestProgress).coerceIn(0f, 1f)
            val next = stepCassetteReelPhysics(
                current = physicsState.value,
                dtSecondsRaw = dtSeconds,
                progress = effectiveProgress,
                isPlaying = latestIsPlaying,
                scrub = scrub
            )
            physicsState.value = next

            if (!latestIsPlaying && !scrub.isActive && !next.isMovingOrSettling) {
                break
            }
        }
    }

    Box(
        modifier = modifier
            .padding(vertical = 8.dp, horizontal = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0C0F),
                        Color(0xFF13161C),
                        DeckSurfaceRecessed
                    )
                )
            )
            .border(
                width = 1.25.dp,
                color = if (isLightShell) Color.Black.copy(alpha = 0.30f) else DeckBorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        // Reels, oxide tape spools, flexing tension ribbon, and faint inner window recessed shadow
        Canvas(modifier = Modifier.fillMaxSize()) {
            val preview = if (isActiveSlot) scrubState.previewFraction else null
            val clampedProgress = (preview ?: if (isActiveSlot) progressState.value.fraction else 0f).coerceIn(0f, 1f)
            val physics = if (isActiveSlot) physicsState.value else CassetteReelPhysicsState()
            // Fuller spool shows slightly softer tension recoil than empty spool
            val leftAngle = physics.leftAngleDeg - physics.tensionRecoilDeg * (0.65f + clampedProgress * 0.55f)
            val rightAngle = physics.rightAngleDeg - physics.tensionRecoilDeg * (1.20f - clampedProgress * 0.55f)
            val w = size.width
            val h = size.height
            val centerY = h * 0.5f
            val leftX = w * 0.22f
            val rightX = w * 0.78f

            // Faint inner shadow along top and sides of the recessed tape bay
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.58f),
                    0.22f to Color.Transparent,
                    0.85f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = 0.06f)
                )
            )

            val minTapeR = h * 0.24f
            val maxTapeR = h * 0.45f
            val leftTapeRadius = minTapeR + (maxTapeR - minTapeR) * (1f - clampedProgress)
            val rightTapeRadius = minTapeR + (maxTapeR - minTapeR) * clampedProgress

            // Dynamic magnetic tape ribbon bowing subtly under slack/tension impulses
            val startX = leftX
            val startY = centerY + leftTapeRadius * 0.78f
            val endX = rightX
            val endY = centerY + rightTapeRadius * 0.78f
            val bowPx = physics.visualRibbonBow * h * 0.085f
            val ribbonPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(startX, startY)
                quadraticTo(
                    (startX + endX) * 0.5f,
                    (startY + endY) * 0.5f + bowPx,
                    endX,
                    endY
                )
            }
            val speedNorm = (abs(physics.linearTapeSpeed) / 8f).coerceIn(0f, 1f)
            drawPath(
                path = ribbonPath,
                color = lerp(Color(0xFF33261F), Color(0xFF564034), speedNorm * 0.65f),
                style = Stroke(width = 3.2f)
            )

            // Subtle motion-blur oxide ring sheen during high-speed FF/REW/scrub
            val motionSheenAlpha = (speedNorm * 0.22f).coerceIn(0f, 0.22f)

            // Left supply spool with wound oxide rings
            drawCircle(
                color = Color(0xFF211A16),
                radius = leftTapeRadius,
                center = Offset(leftX, centerY)
            )
            drawCircle(
                color = lerp(Color(0xFF3A2D25), Color.White, motionSheenAlpha),
                radius = leftTapeRadius * 0.91f,
                center = Offset(leftX, centerY),
                style = Stroke(width = 1.4f + speedNorm * 0.5f)
            )
            drawCircle(
                color = Color(0xFF2D221C),
                radius = leftTapeRadius * 0.78f,
                center = Offset(leftX, centerY),
                style = Stroke(width = 1.1f)
            )
            drawCassetteReel(
                center = Offset(leftX, centerY),
                hubRadius = h * 0.21f,
                angle = leftAngle,
                accentColor = shellColor
            )

            // Right take-up spool with wound oxide rings
            drawCircle(
                color = Color(0xFF211A16),
                radius = rightTapeRadius,
                center = Offset(rightX, centerY)
            )
            drawCircle(
                color = lerp(Color(0xFF3A2D25), Color.White, motionSheenAlpha),
                radius = rightTapeRadius * 0.91f,
                center = Offset(rightX, centerY),
                style = Stroke(width = 1.4f + speedNorm * 0.5f)
            )
            drawCircle(
                color = Color(0xFF2D221C),
                radius = rightTapeRadius * 0.78f,
                center = Offset(rightX, centerY),
                style = Stroke(width = 1.1f)
            )
            drawCassetteReel(
                center = Offset(rightX, centerY),
                hubRadius = h * 0.21f,
                angle = rightAngle,
                accentColor = shellColor
            )
        }

        CenterAudioLevelWindow(
            isPlaying = isPlaying || (isActiveSlot && scrubState.isActive),
            accentColor = shellColor,
            modifier = Modifier
                .align(Alignment.Center)
                .width(86.dp)
                .height(59.dp)
                .testTag("cassette_center_audio_level")
        )

        AnimatedVisibility(
            visible = isActiveSlot && scrubState.isActive,
            enter = fadeIn(tween(if (reduceMotion) 0 else 110)),
            exit = fadeOut(tween(if (reduceMotion) 0 else 160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 5.dp)
        ) {
            val badgeText = when (scrubState.mode) {
                TransportScrubMode.REWIND -> "<< REW"
                TransportScrubMode.FAST_FORWARD -> "FF >>"
                TransportScrubMode.SCRUB -> if (scrubState.direction < 0) "<< SCRUB" else "SCRUB >>"
                TransportScrubMode.NONE -> ""
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(DeckRadii.Pill))
                    .background(Color(0xD90E1014))
                    .border(
                        width = 0.85.dp,
                        color = shellColor.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(DeckRadii.Pill)
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .testTag("cassette_scrub_badge")
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        // Faint diagonal acrylic glass reflection over the entire tape window
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val reflectionPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.08f, 0f)
                lineTo(w * 0.34f, 0f)
                lineTo(w * 0.14f, h)
                lineTo(0f, h)
                lineTo(0f, h * 0.45f)
                close()
            }
            drawPath(
                path = reflectionPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.075f),
                        Color.White.copy(alpha = 0.015f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.3f, h)
                )
            )
            // Secondary delicate glass streak on right
            val secondaryPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.72f, 0f)
                lineTo(w * 0.80f, 0f)
                lineTo(w * 0.62f, h)
                lineTo(w * 0.56f, h)
                close()
            }
            drawPath(
                path = secondaryPath,
                color = Color.White.copy(alpha = 0.032f)
            )
        }
    }
}
