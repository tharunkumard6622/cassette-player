package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.playback.PlaybackProgress
import com.example.playback.RepeatModeState
import com.example.playback.SleepTimerOption
import com.example.playback.SleepTimerState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlinx.coroutines.flow.StateFlow

@Composable
fun TransportControls(
    isPlaying: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    repeatMode: RepeatModeState,
    shuffleEnabled: Boolean,
    sleepTimer: SleepTimerState,
    keepScreenOn: Boolean = false,
    playbackVolume: Float,
    isMuted: Boolean,
    accentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onToggleKeepScreenOn: () -> Unit = {},
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onScrubStart: (fraction: Float) -> Unit = {},
    onScrubUpdate: (fraction: Float, direction: Int, speedMultiplier: Float) -> Unit = { _, _, _ -> },
    onScrubEnd: () -> Unit = {},
    onQuickSeekBurst: (isRewind: Boolean) -> Unit = {},
    onRewindHoldStart: () -> Unit = {},
    onRewindHoldEnd: () -> Unit = {},
    onFastForwardHoldStart: () -> Unit = {},
    onFastForwardHoldEnd: () -> Unit = {},
    knobSize: Dp = 96.dp,
    showScrubber: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val reduceMotion = LocalReduceMotion.current
    val animatedAccent by animateColorAsState(
        targetValue = contrastSafeAccent(accentColor, palette.isLight),
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.ColorGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "transportAccent"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        if (showScrubber) {
            DeckScrubberWithSleepTimer(
                progressFlow = progressFlow,
                sleepTimer = sleepTimer,
                keepScreenOn = keepScreenOn,
                accentColor = accentColor,
                onSeekTo = onSeekTo,
                onSleepTimerClick = onSleepTimerClick,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                onScrubStart = onScrubStart,
                onScrubUpdate = onScrubUpdate,
                onScrubEnd = onScrubEnd,
                onQuickSeekBurst = onQuickSeekBurst
            )

            Spacer(modifier = Modifier.height(14.dp))
        }

        RotaryVolumeKnobSection(
            volume = playbackVolume,
            isMuted = isMuted,
            accentColor = animatedAccent,
            onVolumeChange = onVolumeChange,
            onToggleMute = onToggleMute,
            knobSize = knobSize
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhysicalDeckKey(
                        icon = AppIcons.SkipPreviousRounded,
                        contentDescription = "Previous track. Hold to rewind",
                        tag = "previous_button",
                        onClick = onSkipPrevious,
                        onHoldStart = onRewindHoldStart,
                        onHoldEnd = onRewindHoldEnd,
                        modifier = Modifier.weight(1f)
                    )
                    PhysicalPlayPauseButton(
                        isPlaying = isPlaying,
                        accentColor = animatedAccent,
                        onClick = onTogglePlayPause,
                        modifier = Modifier.weight(1.7f)
                    )
                    PhysicalDeckKey(
                        icon = AppIcons.SkipNextRounded,
                        contentDescription = "Next track. Hold to fast-forward",
                        tag = "next_button",
                        onClick = onSkipNext,
                        onHoldStart = onFastForwardHoldStart,
                        onHoldEnd = onFastForwardHoldEnd,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhysicalModeSwitch(
                        active = shuffleEnabled,
                        activeColor = animatedAccent,
                        icon = AppIcons.ShuffleRounded,
                        label = if (shuffleEnabled) "SHUF ON" else "SHUF",
                        contentDesc = stringResource(if (shuffleEnabled) R.string.shuffle_on else R.string.shuffle_off),
                        tag = "shuffle_button",
                        onClick = onToggleShuffle,
                        modifier = Modifier.weight(1f)
                    )
                    PhysicalRepeatButton(
                        repeatMode = repeatMode,
                        activeColor = animatedAccent,
                        onClick = onCycleRepeat,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun DeckScrubberWithSleepTimer(
    progressFlow: StateFlow<PlaybackProgress>,
    sleepTimer: SleepTimerState,
    keepScreenOn: Boolean = false,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    onSleepTimerClick: () -> Unit,
    onToggleKeepScreenOn: () -> Unit = {},
    onScrubStart: (fraction: Float) -> Unit = {},
    onScrubUpdate: (fraction: Float, direction: Int, speedMultiplier: Float) -> Unit = { _, _, _ -> },
    onScrubEnd: () -> Unit = {},
    onQuickSeekBurst: (isRewind: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val haptics = LocalHapticFeedback.current
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val animatedAccent by animateColorAsState(
        targetValue = contrastSafeAccent(accentColor, palette.isLight),
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.ColorGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "scrubberAccent"
    )
    val nearbySecondary = if (nearby.secondary != Color.Unspecified) nearby.secondary else animatedAccent

    ProgressScrubber(
        progressFlow = progressFlow,
        accentColor = animatedAccent,
        onSeekTo = onSeekTo,
        onScrubStart = onScrubStart,
        onScrubUpdate = onScrubUpdate,
        onScrubEnd = onScrubEnd,
        onQuickSeekBurst = onQuickSeekBurst,
        modifier = modifier,
        centerControls = {
            val timerActive = sleepTimer.isActive
            val timerText = when {
                sleepTimer.option == SleepTimerOption.END_OF_TAPE -> "TAPE END"
                timerActive -> formatDurationMs(sleepTimer.remainingMs)
                else -> "SLEEP"
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .frostedPanelSurface(
                            shape = RoundedCornerShape(DeckRadii.Pill),
                            topColor = if (timerActive) animatedAccent else palette.surfaceElevated,
                            bottomColor = if (timerActive) animatedAccent else palette.surface,
                            alpha = if (timerActive) 0.36f else 0.54f,
                            borderColor = if (timerActive) animatedAccent else palette.borderHighlight.copy(alpha = 0.45f),
                            borderWidth = 1.dp,
                            nearbyPrimaryColor = animatedAccent,
                            nearbySecondaryColor = nearbySecondary
                        )
                        .clickable { onSleepTimerClick() }
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Sleep timer"
                            stateDescription = formatSleepTimerStatus(sleepTimer)
                        }
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                        .testTag("sleep_timer_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.BedtimeOutlined,
                        contentDescription = null,
                        tint = if (timerActive) animatedAccent else palette.inkMuted,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = if (timerActive) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (timerActive) animatedAccent else palette.inkSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .frostedPanelSurface(
                            shape = RoundedCornerShape(DeckRadii.Pill),
                            topColor = if (keepScreenOn) animatedAccent else palette.surfaceElevated,
                            bottomColor = if (keepScreenOn) animatedAccent else palette.surface,
                            alpha = if (keepScreenOn) 0.36f else 0.54f,
                            borderColor = if (keepScreenOn) animatedAccent else palette.borderHighlight.copy(alpha = 0.45f),
                            borderWidth = 1.dp,
                            nearbyPrimaryColor = animatedAccent,
                            nearbySecondaryColor = nearbySecondary
                        )
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleKeepScreenOn()
                        }
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            contentDescription = "Keep screen on"
                            stateDescription = if (keepScreenOn) "On" else "Off"
                        }
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                        .testTag("keep_screen_on_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.WbSunnyOutlined,
                        contentDescription = null,
                        tint = if (keepScreenOn) animatedAccent else palette.inkMuted,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "AWAKE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = if (keepScreenOn) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (keepScreenOn) animatedAccent else palette.inkSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }
        }
    )
}
