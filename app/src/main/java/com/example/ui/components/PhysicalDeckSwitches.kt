package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.playback.RepeatModeState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun PhysicalPlayPauseButton(
    isPlaying: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val animMs = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs
    val ledMs = if (reduceMotion) 0 else DeckMotionSpec.TabSwitchMs
    val safeAccent = contrastSafeAccent(accentColor, palette.isLight)
    val nearbyBounce = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeAccent

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val keyTravel: Dp by animateDpAsState(
        targetValue = when {
            pressed -> 3.5.dp
            isPlaying -> 1.8.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "playKeyTravel"
    )
    val shadowElev: Dp by animateDpAsState(
        targetValue = when {
            pressed -> 1.dp
            isPlaying -> 2.dp
            else -> 6.dp
        },
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "playKeyShadow"
    )
    val ledGlowAlpha by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = ledMs, easing = DeckMotionSpec.StandardEasing),
        label = "playLedAlpha"
    )

    val capTopColor by animateColorAsState(
        targetValue = when {
            pressed && isPlaying -> Color(0xFF1F2229)
            pressed -> if (palette.isLight) Color(0xFFDBD4C7) else Color(0xFFE3DED4)
            isPlaying -> Color(0xFF282B32)
            else -> if (palette.isLight) Color(0xFFFAF7F0) else Color(0xFFF5F1E8)
        },
        animationSpec = tween(animMs, easing = DeckMotionSpec.StandardEasing),
        label = "playCapTop"
    )
    val capBottomColor by animateColorAsState(
        targetValue = when {
            pressed && isPlaying -> Color(0xFF15171D)
            pressed -> if (palette.isLight) Color(0xFFC2B9A8) else Color(0xFFCCC5B7)
            isPlaying -> Color(0xFF1B1E24)
            else -> if (palette.isLight) Color(0xFFE2DBCD) else Color(0xFFDAD4C8)
        },
        animationSpec = tween(animMs, easing = DeckMotionSpec.StandardEasing),
        label = "playCapBottom"
    )
    val skirtColor = when {
        isPlaying -> Color(0xFF0E1014)
        palette.isLight -> palette.borderHighlight
        else -> Color(0xFF9E988C)
    }
    val contentTint = if (isPlaying) Color(0xFFF3EFE6) else Color(0xFF121418)
    val outerBorder = when {
        focused -> safeAccent
        pressed -> safeAccent.copy(alpha = 0.85f)
        isPlaying -> safeAccent.copy(alpha = 0.65f)
        palette.isLight -> palette.borderHighlight
        else -> Color.White.copy(alpha = 0.28f)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(54.dp)
            .shadow(shadowElev, RoundedCornerShape(DeckRadii.CardSmall))
            .clip(RoundedCornerShape(DeckRadii.CardSmall))
            .background(skirtColor)
            .border(if (focused) 2.dp else 1.dp, outerBorder, RoundedCornerShape(DeckRadii.CardSmall))
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = if (isPlaying) "Pause playback" else "Play cassette"
                stateDescription = if (isPlaying) "Playing" else "Paused"
            }
            .testTag("play_pause_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.5.dp)
                .graphicsLayer { translationY = keyTravel.toPx() }
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(colors = listOf(capTopColor, capBottomColor)))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = if (isPlaying) 0.36f else 0.78f),
                        0.5f to (if (isPlaying) accentColor else safeAccent).copy(alpha = if (isPlaying) 0.56f else 0.28f),
                        1.0f to lerp(Color.White, nearbyBounce, 0.45f).copy(alpha = if (isPlaying) 0.42f else 0.55f)
                    ),
                    shape = RoundedCornerShape(9.dp)
                )
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusLedDot(
                activeColor = accentColor,
                offColor = Color(0xFF454A54),
                glowProgress = { ledGlowAlpha },
                sizeDp = 7.dp
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (isPlaying) AppIcons.PauseRounded else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = if (isPlaying) "PAUSE" else "PLAY",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                softWrap = false,
                color = contentTint,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@Composable
fun PhysicalRepeatButton(
    repeatMode: RepeatModeState,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val animMs = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs
    val ledMs = if (reduceMotion) 0 else DeckMotionSpec.TabSwitchMs
    val safeActive = contrastSafeAccent(activeColor, palette.isLight)
    val nearbyBounce = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeActive

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val isActive = repeatMode != RepeatModeState.OFF
    val travel: Dp by animateDpAsState(
        targetValue = when {
            pressed -> 3.dp
            isActive -> 1.5.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "repeatTravel"
    )
    val shadowElev: Dp by animateDpAsState(
        targetValue = when {
            pressed -> 1.dp
            isActive -> 2.dp
            else -> 4.5.dp
        },
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "repeatShadow"
    )
    val ledGlowAlpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = ledMs, easing = DeckMotionSpec.StandardEasing),
        label = "repeatLedGlow"
    )

    val repeatOneColor = MaterialTheme.colorScheme.tertiary
    val offLedColor = if (palette.isLight) Color(0xFF9C968A) else Color(0xFF3E434D)
    val ledColor by animateColorAsState(
        targetValue = when (repeatMode) {
            RepeatModeState.OFF -> offLedColor
            RepeatModeState.ALL -> safeActive
            RepeatModeState.ONE -> repeatOneColor
        },
        animationSpec = tween(animMs, easing = DeckMotionSpec.StandardEasing),
        label = "repeatLedColor"
    )

    val repeatStateText = when (repeatMode) {
        RepeatModeState.OFF -> stringResource(R.string.repeat_off)
        RepeatModeState.ALL -> stringResource(R.string.repeat_all)
        RepeatModeState.ONE -> stringResource(R.string.repeat_one)
    }

    val capColors = if (palette.isLight) {
        when {
            pressed -> listOf(lerp(palette.surfaceRecessed, Color.Black, 0.06f), lerp(palette.surfaceRecessed, Color.Black, 0.12f))
            isActive -> listOf(palette.surfaceElevated, palette.surface)
            else -> listOf(palette.surfaceElevated, palette.surfaceRecessed)
        }
    } else {
        when {
            pressed -> listOf(Color(0xFF1D2026), Color(0xFF15171C))
            isActive -> listOf(Color(0xFF282C34), Color(0xFF1E2128))
            else -> listOf(Color(0xFF252930), Color(0xFF1B1E24))
        }
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .shadow(shadowElev, RoundedCornerShape(DeckRadii.Small))
            .clip(RoundedCornerShape(DeckRadii.Small))
            .background(if (palette.isLight) palette.borderHighlight else Color(0xFF0D0E12))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> safeActive
                    pressed -> ledColor.copy(alpha = 0.85f)
                    isActive -> ledColor.copy(alpha = 0.65f)
                    else -> palette.borderSubtle
                },
                shape = RoundedCornerShape(DeckRadii.Small)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Repeat mode"
                stateDescription = repeatStateText
            }
            .testTag("repeat_mode_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.dp)
                .graphicsLayer { translationY = travel.toPx() }
                .clip(RoundedCornerShape(7.dp))
                .background(Brush.verticalGradient(colors = capColors))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = if (palette.isLight) 0.78f else 0.24f),
                        0.5f to (if (isActive) ledColor else safeActive).copy(alpha = if (isActive) 0.52f else 0.22f),
                        1.0f to lerp(Color.White, nearbyBounce, 0.45f).copy(alpha = if (palette.isLight) 0.42f else 0.18f)
                    ),
                    shape = RoundedCornerShape(7.dp)
                )
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            StatusLedDot(
                activeColor = ledColor,
                offColor = offLedColor,
                glowProgress = { ledGlowAlpha },
                sizeDp = 5.5.dp
            )
            Icon(
                imageVector = if (repeatMode == RepeatModeState.ONE) AppIcons.RepeatOneRounded else AppIcons.RepeatRounded,
                contentDescription = null,
                tint = if (isActive) ledColor else palette.inkMuted,
                modifier = Modifier.size(13.5.dp)
            )
            Text(
                text = when (repeatMode) {
                    RepeatModeState.OFF -> "RPT OFF"
                    RepeatModeState.ALL -> "RPT ALL"
                    RepeatModeState.ONE -> "RPT 1"
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                softWrap = false,
                color = if (isActive) palette.inkPrimary else palette.inkSecondary,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@Composable
fun PhysicalModeSwitch(
    active: Boolean,
    activeColor: Color,
    icon: ImageVector,
    label: String,
    contentDesc: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    switchRole: Role = Role.Switch,
    stateDesc: String = if (active) "On" else "Off"
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val animMs = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs
    val ledMs = if (reduceMotion) 0 else DeckMotionSpec.TabSwitchMs
    val safeActive = contrastSafeAccent(activeColor, palette.isLight)
    val nearbyBounce = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeActive

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val travel: Dp by animateDpAsState(
        targetValue = when {
            pressed -> 3.dp
            active -> 1.5.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "modeSwitchTravel"
    )
    val shadowElev: Dp by animateDpAsState(
        targetValue = when {
            pressed -> 1.dp
            active -> 2.dp
            else -> 4.5.dp
        },
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "modeSwitchShadow"
    )
    val ledGlowAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = ledMs, easing = DeckMotionSpec.StandardEasing),
        label = "modeLedGlow"
    )

    val capColors = if (palette.isLight) {
        if (pressed) {
            listOf(lerp(palette.surfaceRecessed, Color.Black, 0.06f), lerp(palette.surfaceRecessed, Color.Black, 0.12f))
        } else {
            listOf(palette.surfaceElevated, palette.surfaceRecessed)
        }
    } else {
        if (pressed) {
            listOf(Color(0xFF1C2026), Color(0xFF14161B))
        } else {
            listOf(Color(0xFF252930), Color(0xFF1B1E24))
        }
    }
    val offLedColor = if (palette.isLight) Color(0xFF9C968A) else Color(0xFF3E434D)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .shadow(shadowElev, RoundedCornerShape(DeckRadii.Small))
            .clip(RoundedCornerShape(DeckRadii.Small))
            .background(if (palette.isLight) palette.borderHighlight else Color(0xFF0D0E12))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> safeActive
                    pressed -> safeActive.copy(alpha = 0.85f)
                    active -> safeActive.copy(alpha = 0.65f)
                    else -> palette.borderSubtle
                },
                shape = RoundedCornerShape(DeckRadii.Small)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = switchRole
                contentDescription = contentDesc
                stateDescription = stateDesc
            }
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.dp)
                .graphicsLayer { translationY = travel.toPx() }
                .clip(RoundedCornerShape(7.dp))
                .background(Brush.verticalGradient(colors = capColors))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = if (palette.isLight) 0.78f else 0.24f),
                        0.5f to safeActive.copy(alpha = if (active) 0.50f else 0.22f),
                        1.0f to lerp(Color.White, nearbyBounce, 0.45f).copy(alpha = if (palette.isLight) 0.42f else 0.18f)
                    ),
                    shape = RoundedCornerShape(7.dp)
                )
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            StatusLedDot(
                activeColor = safeActive,
                offColor = offLedColor,
                glowProgress = { ledGlowAlpha },
                sizeDp = 5.dp
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) safeActive else palette.inkMuted,
                modifier = Modifier.size(12.5.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                maxLines = 1,
                softWrap = false,
                color = if (active) palette.inkPrimary else palette.inkSecondary,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@Composable
fun PhysicalDeckKey(
    icon: ImageVector,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit,
    onHoldStart: (() -> Unit)? = null,
    onHoldEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val animMs = if (reduceMotion) 0 else DeckMotionSpec.KeyPressMs
    val scope = rememberCoroutineScope()

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnHoldStart by rememberUpdatedState(onHoldStart)
    val latestOnHoldEnd by rememberUpdatedState(onHoldEnd)

    val travel: Dp by animateDpAsState(
        targetValue = if (pressed) 3.dp else 0.dp,
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "deckKeyTravel"
    )
    val shadowElev: Dp by animateDpAsState(
        targetValue = if (pressed) 1.dp else 5.dp,
        animationSpec = tween(durationMillis = animMs, easing = DeckMotionSpec.StandardEasing),
        label = "deckKeyShadow"
    )
    val accent = MaterialTheme.colorScheme.primary

    val capColors = if (palette.isLight) {
        if (pressed) {
            listOf(lerp(palette.surfaceRecessed, Color.Black, 0.05f), lerp(palette.surfaceRecessed, Color.Black, 0.12f))
        } else {
            listOf(palette.surfaceElevated, palette.surfaceRecessed)
        }
    } else {
        if (pressed) {
            listOf(Color(0xFF1A1D23), Color(0xFF121419))
        } else {
            listOf(palette.surfaceElevated, Color(0xFF181A1F))
        }
    }

    val interactionModifier = if (onHoldStart != null && onHoldEnd != null) {
        Modifier
            .focusable(interactionSource = interactionSource)
            .indication(interactionSource = interactionSource, indication = ripple())
            .pointerInput(interactionSource) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    scope.launch { interactionSource.emit(press) }
                    var holding = false
                    var releasedCleanly = false
                    try {
                        val upBeforeHold = withTimeoutOrNull(260L) {
                            waitForUpOrCancellation()
                        }
                        if (upBeforeHold != null) {
                            releasedCleanly = true
                            upBeforeHold.consume()
                            latestOnClick()
                        } else {
                            // Still pressed past hold threshold -> enter FF/REW mode
                            holding = true
                            latestOnHoldStart?.invoke()
                            val upAfterHold = waitForUpOrCancellation()
                            if (upAfterHold != null) {
                                releasedCleanly = true
                                upAfterHold.consume()
                            }
                        }
                    } finally {
                        if (holding) {
                            latestOnHoldEnd?.invoke()
                        }
                        scope.launch {
                            interactionSource.emit(
                                if (releasedCleanly) PressInteraction.Release(press)
                                else PressInteraction.Cancel(press)
                            )
                        }
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
                semanticsOnClick(label = contentDescription) {
                    latestOnClick()
                    true
                }
            }
    } else {
        Modifier
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
            }
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(54.dp)
            .shadow(shadowElev, RoundedCornerShape(DeckRadii.CardSmall))
            .clip(RoundedCornerShape(DeckRadii.CardSmall))
            .background(if (palette.isLight) palette.borderHighlight else Color(0xFF0E1014))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> accent
                    pressed -> accent.copy(alpha = 0.7f)
                    else -> palette.borderHighlight.copy(alpha = 0.7f)
                },
                shape = RoundedCornerShape(DeckRadii.CardSmall)
            )
            .then(interactionModifier)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.5.dp)
                .graphicsLayer { translationY = travel.toPx() }
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(colors = capColors))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        0.0f to if (palette.isLight) Color.White.copy(alpha = if (pressed) 0.42f else 0.84f)
                        else Color.White.copy(alpha = if (pressed) 0.14f else 0.26f),
                        0.5f to accent.copy(alpha = 0.24f),
                        1.0f to (if (nearby.secondary != Color.Unspecified) nearby.secondary else accent).copy(alpha = 0.22f)
                    ),
                    shape = RoundedCornerShape(9.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.inkPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatusLedDot(
    activeColor: Color,
    offColor: Color,
    glowProgress: () -> Float,
    sizeDp: Dp
) {
    Canvas(modifier = Modifier.size(sizeDp * 2.2f)) {
        val t = glowProgress().coerceIn(0f, 1f)
        val dotR = sizeDp.toPx() * 0.5f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        if (t > 0.02f) {
            drawCircle(
                color = activeColor.copy(alpha = 0.34f * t),
                radius = dotR * 2.1f,
                center = center
            )
        }
        drawCircle(
            color = if (t > 0.5f) activeColor else offColor,
            radius = dotR,
            center = center
        )
    }
}
