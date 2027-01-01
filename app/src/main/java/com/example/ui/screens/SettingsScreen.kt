package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.DeckSettings
import com.example.data.FadeCurve
import com.example.playback.SleepTimerOption
import com.example.playback.SleepTimerState
import com.example.ui.components.LiquidGlassSlider
import com.example.ui.components.LiquidGlassSwitch
import com.example.ui.components.LocalWinterSnowState
import com.example.ui.components.SeasonalEffect
import com.example.ui.components.formatSleepTimerStatus
import com.example.ui.components.snowCapOverlay
import com.example.ui.components.vibrantDeckBackdrop
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.DeckSpacing
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: DeckSettings,
    sleepTimer: SleepTimerState,
    onFadeEnabledChange: (Boolean) -> Unit,
    onFadeDurationChange: (Float) -> Unit,
    onFadeCurveChange: (FadeCurve) -> Unit,
    onFadeOnPlayPauseChange: (Boolean) -> Unit,
    onCrossfadeEnabledChange: (Boolean) -> Unit,
    onSleepTimerSelect: (SleepTimerOption) -> Unit,
    onShakeToSkipEnabledChange: (Boolean) -> Unit,
    onShakeSensitivityChange: (Float) -> Unit,
    onEasterEggMessage: (String) -> Unit = {},
    topContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 16.dp,
    endContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val safePrimary = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    val safeSecondary = contrastSafeAccent(MaterialTheme.colorScheme.secondary, palette.isLight)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .vibrantDeckBackdrop(
                primaryColor = MaterialTheme.colorScheme.primary,
                secondaryColor = MaterialTheme.colorScheme.secondary
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPad = if (maxWidth < 360.dp) {
            DeckSpacing.ScreenHorizontalCompact
        } else {
            DeckSpacing.ScreenHorizontal
        }
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = horizontalPad,
                    top = 14.dp + topContentPadding,
                    end = horizontalPad + endContentPadding,
                    bottom = bottomContentPadding
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val snowState = LocalWinterSnowState.current
            var headerTapCount by remember { mutableIntStateOf(0) }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        val next = headerTapCount + 1
                        if (next >= 5) {
                            headerTapCount = 0
                            when (snowState.activeEffect) {
                                SeasonalEffect.NONE -> {
                                    snowState.triggerSeason(SeasonalEffect.SNOW, fromIdle = false)
                                    onEasterEggMessage("Snow (Dec–Jan) — swipe or shake to clear")
                                }
                                SeasonalEffect.SNOW -> {
                                    snowState.triggerSeason(SeasonalEffect.AUTUMN, fromIdle = false)
                                    onEasterEggMessage("Autumn leaves (Sep–Nov) — shake to clear")
                                }
                                SeasonalEffect.AUTUMN -> {
                                    snowState.triggerSeason(SeasonalEffect.FIREFLIES, fromIdle = false)
                                    onEasterEggMessage("Fireflies (May–Jun) — tap screen to fly away")
                                }
                                SeasonalEffect.FIREFLIES -> {
                                    snowState.clearActiveEffect()
                                    onEasterEggMessage("Seasonal effects cleared")
                                }
                            }
                        } else {
                            headerTapCount = next
                        }
                    }
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = "HARDWARE PREFERENCES",
                    style = MaterialTheme.typography.labelSmall,
                    color = safePrimary
                )
                Text(
                    text = "Deck Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.inkPrimary
                )
            }

            // Section 1: Playback & Crossfade
            SettingsSectionCard(
                icon = AppIcons.GraphicEqOutlined,
                title = "PLAYBACK & CROSSFADE",
                accentColor = safePrimary
            ) {
                SettingSwitchRow(
                    title = "Track Fade Transitions",
                    subtitle = "Smooth volume fade-out and fade-in between cassettes",
                    checked = settings.fadeEnabled,
                    tag = "setting_fade_toggle",
                    onCheckedChange = onFadeEnabledChange
                )

                AnimatedVisibility(visible = settings.fadeEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsSliderHeader(
                            label = "Fade Duration",
                            subtitle = "Length of automatic fade ramps and sleep timer fade-out",
                            valueText = String.format("%.1fs", settings.fadeDurationSec),
                            valueColor = safePrimary
                        )

                        LiquidGlassSlider(
                            value = settings.fadeDurationSec,
                            onValueChange = {
                                val snapped = (it * 2f).roundToInt() / 2f
                                if (snapped != settings.fadeDurationSec) {
                                    onFadeDurationChange(snapped)
                                }
                            },
                            valueRange = 0.5f..8.0f,
                            accentColor = safePrimary,
                            modifier = Modifier.testTag("fade_duration_slider")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0.5f, 1.5f, 3.0f, 5.0f, 8.0f).forEach { preset ->
                                val selected = abs(settings.fadeDurationSec - preset) < 0.1f
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(DeckRadii.Small))
                                        .background(
                                            if (selected) safePrimary.copy(alpha = 0.20f)
                                            else palette.surfaceElevated
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) safePrimary else palette.borderHighlight,
                                            shape = RoundedCornerShape(DeckRadii.Small)
                                        )
                                        .clickable { onFadeDurationChange(preset) }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${preset}s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) palette.inkPrimary else palette.inkSecondary
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "FADE CURVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkMuted
                            )
                            Text(
                                text = "Select the volume taper shape used during track transitions",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )

                            FadeCurve.entries.forEach { curve ->
                                val selected = settings.fadeCurve == curve
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(DeckRadii.CardSmall))
                                        .background(
                                            if (selected) safePrimary.copy(alpha = 0.16f)
                                            else palette.surfaceRecessed
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) safePrimary else palette.borderSubtle,
                                            shape = RoundedCornerShape(DeckRadii.CardSmall)
                                        )
                                        .clickable { onFadeCurveChange(curve) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("fade_curve_${curve.name.lowercase()}"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = curve.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.inkPrimary
                                        )
                                        Text(
                                            text = curve.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkSecondary
                                        )
                                    }
                                    if (selected) {
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = safePrimary
                                        )
                                    }
                                }
                            }
                        }

                        SettingSwitchRow(
                            title = "Fade on Play & Pause",
                            subtitle = "Soft ramp when starting or pausing playback",
                            checked = settings.fadeOnPlayPause,
                            tag = "setting_fade_play_pause_toggle",
                            onCheckedChange = onFadeOnPlayPauseChange
                        )

                        SettingSwitchRow(
                            title = "Crossfade Between Cassettes",
                            subtitle = "Overlap tracks during automatic cassette transitions",
                            checked = settings.crossfadeEnabled,
                            tag = "setting_crossfade_toggle",
                            onCheckedChange = onCrossfadeEnabledChange
                        )
                    }
                }
            }

            // Section 2: Sleep Timer
            SettingsSectionCard(
                icon = AppIcons.BedtimeOutlined,
                title = "SLEEP TIMER",
                accentColor = safePrimary
            ) {
                SettingsSliderHeader(
                    label = "Auto-Fade Timer",
                    subtitle = "Fades out and stops playback automatically using your fade curve",
                    valueText = formatSleepTimerStatus(sleepTimer),
                    valueColor = safePrimary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SleepTimerOption.entries.forEach { option ->
                        val selected = sleepTimer.option == option
                        val chipLabel = when (option) {
                            SleepTimerOption.OFF -> "Off"
                            SleepTimerOption.MIN_15 -> "15 min"
                            SleepTimerOption.MIN_30 -> "30 min"
                            SleepTimerOption.MIN_45 -> "45 min"
                            SleepTimerOption.MIN_60 -> "60 min"
                            SleepTimerOption.END_OF_TAPE -> "End of tape"
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(DeckRadii.Small))
                                .background(
                                    if (selected) safePrimary.copy(alpha = 0.20f)
                                    else palette.surfaceElevated
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) safePrimary else palette.borderHighlight,
                                    shape = RoundedCornerShape(DeckRadii.Small)
                                )
                                .clickable { onSleepTimerSelect(option) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("settings_sleep_timer_${option.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) palette.inkPrimary else palette.inkSecondary
                            )
                        }
                    }
                }
            }

            // Section 4: Motion Gesture
            SettingsSectionCard(
                icon = AppIcons.ScreenRotationOutlined,
                title = "MOTION GESTURE",
                accentColor = safeSecondary
            ) {
                SettingSwitchRow(
                    title = "Shake to Skip Track",
                    subtitle = "Single shake for next cassette, double shake for previous cassette",
                    checked = settings.shakeToSkipEnabled,
                    tag = "setting_shake_toggle",
                    onCheckedChange = onShakeToSkipEnabledChange
                )

                AnimatedVisibility(visible = settings.shakeToSkipEnabled) {
                    val sensitivityPct = (settings.shakeSensitivity * 100f).roundToInt()
                    val sensitivityLabel = when {
                        settings.shakeSensitivity >= 0.85f -> "Hair-Trigger"
                        settings.shakeSensitivity >= 0.60f -> "Responsive"
                        settings.shakeSensitivity >= 0.35f -> "Balanced"
                        else -> "Firm"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsSliderHeader(
                            label = "Shake Sensitivity",
                            subtitle = "Adjust accelerometer trigger threshold for motion skipping",
                            valueText = "$sensitivityLabel • $sensitivityPct%",
                            valueColor = safeSecondary
                        )
                        LiquidGlassSlider(
                            value = settings.shakeSensitivity,
                            onValueChange = { raw ->
                                val stepped = (raw * 20f).roundToInt() / 20f
                                if (stepped != settings.shakeSensitivity) {
                                    onShakeSensitivityChange(stepped.coerceIn(0.1f, 1.0f))
                                }
                            },
                            valueRange = 0.1f..1.0f,
                            accentColor = safeSecondary,
                            modifier = Modifier.testTag("shake_sensitivity_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Firm Shake",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary
                            )
                            Text(
                                text = "Light Flick",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    accentColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = deckPalette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .snowCapOverlay(
                cornerRadius = DeckRadii.Panel,
                driftHeight = 7.dp,
                insetHorizontal = 12.dp,
                seed = title.hashCode()
            )
            .clip(RoundedCornerShape(DeckRadii.Panel))
            .background(palette.surface)
            .border(
                width = 1.dp,
                color = palette.borderSubtle,
                shape = RoundedCornerShape(DeckRadii.Panel)
            )
            .padding(DeckSpacing.PanelPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor
            )
        }
        content()
    }
}

@Composable
private fun SettingsSliderHeader(
    label: String,
    subtitle: String,
    valueText: String,
    valueColor: Color
) {
    val palette = deckPalette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = palette.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary
            )
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = deckPalette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary
            )
        }
        LiquidGlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(tag)
        )
    }
}
