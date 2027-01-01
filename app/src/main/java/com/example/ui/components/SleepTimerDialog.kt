package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.playback.SleepTimerOption
import com.example.playback.SleepTimerState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun SleepTimerDialog(
    sleepTimer: SleepTimerState,
    onSelectOption: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val accent = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    val panelShape = RoundedCornerShape(DeckRadii.CardLarge)

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (palette.isLight) 0.24f else 0.44f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        FrostedBackdropSurface(
            shape = panelShape,
            blurRadius = 30.dp,
            tintTopColor = palette.surfaceElevated,
            tintBottomColor = palette.surface,
            tintAlpha = if (palette.isLight) 0.56f else 0.38f,
            borderColor = accent.copy(alpha = 0.44f),
            borderWidth = 1.dp,
            nearbyRimPrimary = accent,
            nearbyRimSecondary = nearby.secondary,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 22.dp,
                    shape = panelShape,
                    ambientColor = accent.copy(alpha = if (palette.isLight) 0.16f else 0.30f),
                    spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.22f else 0.65f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("sleep_timer_glass_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AppIcons.BedtimeOutlined,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "SLEEP TIMER",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        Text(
                            text = formatSleepTimerStatus(sleepTimer),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.inkPrimary
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.forEach { option ->
                        val selected = sleepTimer.option == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .frostedPanelSurface(
                                    shape = RoundedCornerShape(DeckRadii.CardSmall),
                                    topColor = if (selected) accent else palette.surfaceElevated,
                                    bottomColor = if (selected) accent else palette.surface,
                                    alpha = if (selected) 0.34f else 0.48f,
                                    borderColor = if (selected) accent else palette.borderHighlight.copy(alpha = 0.40f),
                                    borderWidth = if (selected) 1.25.dp else 1.dp,
                                    nearbyPrimaryColor = accent,
                                    nearbySecondaryColor = nearby.secondary
                                )
                                .clickable {
                                    onSelectOption(option)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("sleep_timer_option_${option.name.lowercase()}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (option) {
                                    SleepTimerOption.OFF -> "Timer Off"
                                    SleepTimerOption.MIN_15 -> "15 minutes"
                                    SleepTimerOption.MIN_30 -> "30 minutes"
                                    SleepTimerOption.MIN_45 -> "45 minutes"
                                    SleepTimerOption.MIN_60 -> "60 minutes"
                                    SleepTimerOption.END_OF_TAPE -> "End of current tape"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) palette.inkPrimary else palette.inkSecondary
                            )
                            if (selected) {
                                Text(
                                    text = "ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            } else if (option != SleepTimerOption.OFF) {
                                Text(
                                    text = "FADE OUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkMuted
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Uses your configured fade curve and duration when the timer completes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .frostedPanelSurface(
                                shape = RoundedCornerShape(DeckRadii.Pill),
                                topColor = palette.surfaceElevated,
                                bottomColor = palette.surface,
                                alpha = 0.50f,
                                borderColor = palette.borderHighlight.copy(alpha = 0.45f),
                                nearbyPrimaryColor = accent,
                                nearbySecondaryColor = nearby.secondary
                            )
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("sleep_timer_close_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Close",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkPrimary
                        )
                    }
                }
            }
        }
    }
}

fun formatSleepTimerStatus(state: SleepTimerState): String = when (state.option) {
    SleepTimerOption.OFF -> "Off"
    SleepTimerOption.END_OF_TAPE -> "End of current tape"
    else -> "${formatDurationMs(state.remainingMs)} left"
}
