package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.example.data.db.TrackEntity
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.deckPalette

enum class CassetteEditorTab {
    SHELL,
    LABEL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CassetteColorPickerDialog(
    track: TrackEntity,
    onSelectColor: (Long) -> Unit,
    onSaveLabel: (
        labelText: String?,
        markerColorHex: Long?,
        labelFontStyle: String,
        labelWearStyle: String
    ) -> Unit = { _, _, _, _ -> },
    initialTab: CassetteEditorTab = CassetteEditorTab.SHELL,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    var activeTab by remember(track.id, initialTab) { mutableStateOf(initialTab) }
    var showCustomPicker by remember {
        mutableStateOf(CassetteFinishes.all.none { it.colorHex == track.cassetteColorHex })
    }

    val initialHsv = remember(track.cassetteColorHex) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(track.cassetteColorHex.toInt(), hsv)
        hsv
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0.05f, 1f)) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0.22f, 0.96f)) }

    val customArgbInt = remember(hue, saturation, brightness) {
        android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    }
    val customColorLong = remember(customArgbInt) {
        customArgbInt.toLong() and 0xFFFFFFFFL
    }
    val customPreviewColor = Color(customColorLong)
    val rimColor = if (showCustomPicker) customPreviewColor else Color(track.cassetteColorHex)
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
            borderColor = rimColor.copy(alpha = 0.48f),
            borderWidth = 1.dp,
            nearbyRimPrimary = rimColor,
            nearbyRimSecondary = nearby.secondary,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .shadow(
                    elevation = 22.dp,
                    shape = panelShape,
                    ambientColor = rimColor.copy(alpha = if (palette.isLight) 0.16f else 0.30f),
                    spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.22f else 0.65f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("cassette_color_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column {
                    Text(
                        text = if (activeTab == CassetteEditorTab.SHELL) "CASSETTE SHELL FINISH" else "CASSETTE LABEL & MARKER",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Segmented Shell / Label switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DeckRadii.Pill))
                        .background(palette.surfaceRecessed.copy(alpha = 0.72f))
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(DeckRadii.Pill))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CassetteEditorTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val tabLabel = if (tab == CassetteEditorTab.SHELL) "Shell Color" else "Label & Marker"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(DeckRadii.Pill))
                                .background(
                                    if (selected) rimColor.copy(alpha = 0.24f) else Color.Transparent
                                )
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) rimColor.copy(alpha = 0.72f) else Color.Transparent,
                                    shape = RoundedCornerShape(DeckRadii.Pill)
                                )
                                .clickable { activeTab = tab }
                                .padding(vertical = 8.dp)
                                .testTag("cassette_editor_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) palette.inkPrimary else palette.inkSecondary
                            )
                        }
                    }
                }

                if (activeTab == CassetteEditorTab.LABEL) {
                    CassetteLabelEditorContent(
                        track = track,
                        onSaveLabel = onSaveLabel,
                        onDismiss = onDismiss
                    )
                } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CassetteFinishes.all.forEach { finish ->
                        val selected = !showCustomPicker && finish.colorHex == track.cassetteColorHex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(finish.colorHex))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) palette.inkPrimary else palette.borderHighlight,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onSelectColor(finish.colorHex)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = finish.name,
                                    tint = if (finish.isLightShell) Color.Black else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color(0xFFE04848),
                                        Color(0xFFF4A236),
                                        Color(0xFF4A7C59),
                                        Color(0xFF2E6BE6),
                                        Color(0xFF9C4BB8),
                                        Color(0xFFE04848)
                                    )
                                )
                            )
                            .border(
                                width = if (showCustomPicker) 2.5.dp else 1.dp,
                                color = if (showCustomPicker) palette.inkPrimary else palette.borderHighlight,
                                shape = CircleShape
                            )
                            .clickable { showCustomPicker = !showCustomPicker }
                            .testTag("custom_color_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.PaletteRounded,
                                contentDescription = "Custom cassette color",
                                tint = palette.inkPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                if (showCustomPicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .frostedPanelSurface(
                                shape = RoundedCornerShape(DeckRadii.Card),
                                topColor = palette.surfaceElevated,
                                bottomColor = palette.surface,
                                alpha = 0.50f,
                                borderColor = customPreviewColor.copy(alpha = 0.45f),
                                nearbyPrimaryColor = customPreviewColor,
                                nearbySecondaryColor = nearby.primary
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(customPreviewColor)
                                        .border(1.dp, palette.borderHighlight, RoundedCornerShape(6.dp))
                                )
                                Text(
                                    text = "CUSTOM FINISH",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkPrimary
                                )
                            }
                            Text(
                                text = String.format("#%06X", (customArgbInt and 0xFFFFFF)),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary
                            )
                        }

                        val hueSpectrumBrush = remember {
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Red,
                                    Color.Yellow,
                                    Color.Green,
                                    Color.Cyan,
                                    Color.Blue,
                                    Color.Magenta,
                                    Color.Red
                                )
                            )
                        }
                        LiquidGlassSlider(
                            value = hue,
                            onValueChange = { hue = it },
                            valueRange = 0f..360f,
                            accentColor = customPreviewColor,
                            thumbTintColor = customPreviewColor,
                            activeTrackBrush = hueSpectrumBrush,
                            showActiveFill = false,
                            trackHeight = 10.dp,
                            modifier = Modifier.testTag("custom_hue_slider")
                        )

                        Text(
                            text = "Saturation • ${(saturation * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = palette.inkSecondary
                        )
                        LiquidGlassSlider(
                            value = saturation,
                            onValueChange = { saturation = it },
                            valueRange = 0f..1f,
                            accentColor = customPreviewColor,
                            thumbTintColor = customPreviewColor
                        )

                        Text(
                            text = "Brightness • ${(brightness * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = palette.inkSecondary
                        )
                        LiquidGlassSlider(
                            value = brightness,
                            onValueChange = { brightness = it },
                            valueRange = 0.18f..0.96f,
                            accentColor = customPreviewColor,
                            thumbTintColor = customPreviewColor
                        )

                        Button(
                            onClick = {
                                onSelectColor(customColorLong)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = customPreviewColor,
                                contentColor = if (CassetteFinishes.isLightColor(customColorLong)) Color.Black else Color.White
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .testTag("apply_custom_color_button")
                        ) {
                            Text(
                                text = "Apply Custom Color",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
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
                                nearbyPrimaryColor = rimColor,
                                nearbySecondaryColor = nearby.secondary
                            )
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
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
