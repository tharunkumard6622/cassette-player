package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.TrackEntity
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.deckPalette

private const val MAX_LABEL_LENGTH = 42

data class LabelMarkerPreset(
    val name: String,
    val colorHex: Long
)

private val PaperStockMarkerPresets = listOf(
    LabelMarkerPreset("Jet Ink", 0xFF16181C),
    LabelMarkerPreset("Crimson Marker", 0xFFC62828),
    LabelMarkerPreset("Cobalt Sharpie", 0xFF1557C0),
    LabelMarkerPreset("Forest Pen", 0xFF1B6E47),
    LabelMarkerPreset("Burnt Orange", 0xFFD84F14),
    LabelMarkerPreset("Plum Ink", 0xFF7B2B9A),
    LabelMarkerPreset("Sepia Brown", 0xFF6B4226),
    LabelMarkerPreset("Teal Marker", 0xFF0E7478)
)

private val DarkStockMarkerPresets = listOf(
    LabelMarkerPreset("Chalk White", 0xFFF5F1E7),
    LabelMarkerPreset("Coral Marker", 0xFFFF6B6B),
    LabelMarkerPreset("Sky Sharpie", 0xFF5FB0FF),
    LabelMarkerPreset("Mint Pen", 0xFF4BE0A0),
    LabelMarkerPreset("Amber Glow", 0xFFFFBE3B),
    LabelMarkerPreset("Lilac Ink", 0xFFD48FFF),
    LabelMarkerPreset("Peach Chalk", 0xFFFF9A62),
    LabelMarkerPreset("Ice Cyan", 0xFF4AE8E8)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CassetteLabelEditorContent(
    track: TrackEntity,
    onSaveLabel: (
        labelText: String?,
        markerColorHex: Long?,
        labelFontStyle: String,
        labelWearStyle: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val isLightShell = remember(track.cassetteColorHex) {
        CassetteFinishes.isLightColor(track.cassetteColorHex)
    }
    val shellColor = remember(track.cassetteColorHex) { Color(track.cassetteColorHex) }
    val defaultInkColor = if (isLightShell) Color(0xFFF5F1E7) else Color(0xFF16181C)
    val defaultInkHex = if (isLightShell) 0xFFF5F1E7L else 0xFF16181CL
    val markerPresets = if (isLightShell) DarkStockMarkerPresets else PaperStockMarkerPresets

    var labelText by remember(track.id, track.customLabelText) {
        mutableStateOf(track.customLabelText.orEmpty())
    }
    var selectedMarkerHex by remember(track.id, track.labelMarkerColorHex) {
        mutableStateOf(track.labelMarkerColorHex)
    }
    var selectedFont by remember(track.id, track.labelFontStyle) {
        mutableStateOf(CassetteLabelFont.fromKey(track.labelFontStyle))
    }
    var selectedWear by remember(track.id, track.labelWearStyle) {
        mutableStateOf(CassetteLabelWear.fromKey(track.labelWearStyle))
    }
    var showCustomMarker by remember(track.id, track.labelMarkerColorHex) {
        mutableStateOf(
            track.labelMarkerColorHex != null &&
                markerPresets.none { it.colorHex == track.labelMarkerColorHex }
        )
    }

    val initialHsv = remember(track.labelMarkerColorHex, defaultInkHex) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV((track.labelMarkerColorHex ?: defaultInkHex).toInt(), hsv)
        hsv
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0.05f, 1f)) }
    var brightness by remember {
        mutableFloatStateOf(
            initialHsv[2].coerceIn(if (isLightShell) 0.45f else 0.12f, 0.96f)
        )
    }

    val customArgbInt = remember(hue, saturation, brightness) {
        android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    }
    val customColorLong = remember(customArgbInt) {
        customArgbInt.toLong() and 0xFFFFFFFFL
    }
    val activeMarkerHex = if (showCustomMarker) customColorLong else selectedMarkerHex
    val activeMarkerColor = activeMarkerHex?.let { Color(it) } ?: defaultInkColor
    val activeStripeColor = activeMarkerHex?.let { Color(it) } ?: shellColor.copy(alpha = 0.92f)
    val previewTitle = labelText.trim().ifEmpty { track.title }
    val hasCustomizations = labelText.isNotBlank() ||
        selectedMarkerHex != null ||
        showCustomMarker ||
        selectedFont != CassetteLabelFont.STUDIO ||
        selectedWear != CassetteLabelWear.CLEAN

    val saveCurrent: () -> Unit = {
        val cleanedText = labelText.trim().takeIf { it.isNotEmpty() }?.take(MAX_LABEL_LENGTH)
        onSaveLabel(cleanedText, activeMarkerHex, selectedFont.storageKey, selectedWear.storageKey)
        onDismiss()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live miniature cassette label preview matching the real active tape sticker
        CassetteLabelPreviewCard(
            labelTitle = previewTitle,
            artist = track.artist,
            isLightShell = isLightShell,
            titleColor = activeMarkerColor,
            stripeColor = activeStripeColor,
            labelFont = selectedFont,
            labelWear = selectedWear,
            seed = track.id.toInt()
        )

        // Custom label text input
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LABEL TEXT",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkMuted
                )
                Text(
                    text = "${labelText.length}/$MAX_LABEL_LENGTH",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = palette.inkSecondary
                )
            }

            OutlinedTextField(
                value = labelText,
                onValueChange = { raw ->
                    labelText = raw.replace('\n', ' ').take(MAX_LABEL_LENGTH)
                },
                placeholder = {
                    Text(
                        text = track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = palette.inkMuted
                    )
                },
                singleLine = true,
                trailingIcon = {
                    if (labelText.isNotEmpty()) {
                        IconButton(
                            onClick = { labelText = "" },
                            modifier = Modifier.testTag("clear_label_text_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear custom label text",
                                tint = palette.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { saveCurrent() }),
                shape = RoundedCornerShape(DeckRadii.CardSmall),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = activeMarkerColor.copy(alpha = 0.85f),
                    unfocusedBorderColor = palette.borderHighlight.copy(alpha = 0.55f),
                    focusedContainerColor = palette.surfaceRecessed.copy(alpha = 0.72f),
                    unfocusedContainerColor = palette.surfaceRecessed.copy(alpha = 0.52f),
                    focusedTextColor = palette.inkPrimary,
                    unfocusedTextColor = palette.inkPrimary,
                    cursorColor = activeMarkerColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cassette_label_text_input")
            )
            Text(
                text = "Leave blank to display the track title",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = palette.inkMuted
            )
        }

        // Font Style selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "LABEL FONT",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CassetteLabelFont.entries.forEach { fontOption ->
                    val selected = selectedFont == fontOption
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(DeckRadii.Small))
                            .background(
                                if (selected) shellColor.copy(alpha = 0.22f)
                                else palette.surfaceRecessed.copy(alpha = 0.65f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) shellColor else palette.borderSubtle,
                                shape = RoundedCornerShape(DeckRadii.Small)
                            )
                            .clickable { selectedFont = fontOption }
                            .padding(horizontal = 6.dp, vertical = 7.dp)
                            .testTag("label_font_${fontOption.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = fontOption.sampleGlyph,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = fontOption.fontFamily,
                                    fontSize = if (fontOption == CassetteLabelFont.MARKER) 14.sp else 13.sp,
                                    fontWeight = if (fontOption == CassetteLabelFont.STUDIO) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) palette.inkPrimary else palette.inkSecondary,
                                maxLines = 1
                            )
                            Text(
                                text = fontOption.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = if (selected) shellColor else palette.inkMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Paper Wear selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "STICKER WEAR",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CassetteLabelWear.entries.forEach { wearOption ->
                    val selected = selectedWear == wearOption
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(DeckRadii.Small))
                            .background(
                                if (selected) shellColor.copy(alpha = 0.22f)
                                else palette.surfaceRecessed.copy(alpha = 0.65f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) shellColor else palette.borderSubtle,
                                shape = RoundedCornerShape(DeckRadii.Small)
                            )
                            .clickable { selectedWear = wearOption }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("label_wear_${wearOption.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = wearOption.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) palette.inkPrimary else palette.inkSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Marker ink color picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MARKER COLOR",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkMuted
                )
                Text(
                    text = when {
                        showCustomMarker -> String.format("#%06X", (customArgbInt and 0xFFFFFF))
                        selectedMarkerHex == null -> "Default Ink"
                        else -> markerPresets.find { it.colorHex == selectedMarkerHex }?.name ?: "Custom"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = palette.inkSecondary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Default / Auto ink swatch
                val defaultSelected = !showCustomMarker && selectedMarkerHex == null
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(defaultInkColor)
                        .border(
                            width = if (defaultSelected) 2.5.dp else 1.dp,
                            color = if (defaultSelected) shellColor else palette.borderHighlight,
                            shape = CircleShape
                        )
                        .clickable {
                            showCustomMarker = false
                            selectedMarkerHex = null
                        }
                        .testTag("marker_color_default"),
                    contentAlignment = Alignment.Center
                ) {
                    if (defaultSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Default ink color",
                            tint = if (defaultInkColor.luminance() > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                markerPresets.forEach { preset ->
                    val selected = !showCustomMarker && selectedMarkerHex == preset.colorHex
                    val swatchColor = Color(preset.colorHex)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) palette.inkPrimary else palette.borderHighlight,
                                shape = CircleShape
                            )
                            .clickable {
                                showCustomMarker = false
                                selectedMarkerHex = preset.colorHex
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = preset.name,
                                tint = if (swatchColor.luminance() > 0.48f) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Custom HSV marker wheel button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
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
                            width = if (showCustomMarker) 2.5.dp else 1.dp,
                            color = if (showCustomMarker) palette.inkPrimary else palette.borderHighlight,
                            shape = CircleShape
                        )
                        .clickable { showCustomMarker = !showCustomMarker }
                        .testTag("custom_marker_color_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.PaletteRounded,
                            contentDescription = "Custom marker color",
                            tint = palette.inkPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        if (showCustomMarker) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedPanelSurface(
                        shape = RoundedCornerShape(DeckRadii.Card),
                        topColor = palette.surfaceElevated,
                        bottomColor = palette.surface,
                        alpha = 0.50f,
                        borderColor = Color(customColorLong).copy(alpha = 0.45f),
                        nearbyPrimaryColor = Color(customColorLong),
                        nearbySecondaryColor = nearby.primary
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    accentColor = Color(customColorLong),
                    thumbTintColor = Color(customColorLong),
                    activeTrackBrush = hueSpectrumBrush,
                    showActiveFill = false,
                    trackHeight = 10.dp,
                    modifier = Modifier.testTag("custom_marker_hue_slider")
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
                    accentColor = Color(customColorLong),
                    thumbTintColor = Color(customColorLong)
                )
                Text(
                    text = "Brightness • ${(brightness * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = palette.inkSecondary
                )
                LiquidGlassSlider(
                    value = brightness,
                    onValueChange = { brightness = it },
                    valueRange = 0.08f..0.96f,
                    accentColor = Color(customColorLong),
                    thumbTintColor = Color(customColorLong)
                )
            }
        }

        // Reset + Save action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasCustomizations) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .frostedPanelSurface(
                            shape = RoundedCornerShape(9.dp),
                            topColor = palette.surfaceElevated,
                            bottomColor = palette.surface,
                            alpha = 0.50f,
                            borderColor = palette.borderHighlight.copy(alpha = 0.45f),
                            nearbyPrimaryColor = activeStripeColor,
                            nearbySecondaryColor = nearby.secondary
                        )
                        .clickable {
                            labelText = ""
                            selectedMarkerHex = null
                            selectedFont = CassetteLabelFont.STUDIO
                            selectedWear = CassetteLabelWear.CLEAN
                            showCustomMarker = false
                            onSaveLabel(
                                null,
                                null,
                                CassetteLabelFont.STUDIO.storageKey,
                                CassetteLabelWear.CLEAN.storageKey
                            )
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("reset_cassette_label_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkSecondary
                    )
                }
            }

            Button(
                onClick = saveCurrent,
                colors = ButtonDefaults.buttonColors(
                    containerColor = shellColor,
                    contentColor = if (isLightShell) Color.Black else Color.White
                ),
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(42.dp)
                    .testTag("save_cassette_label_button")
            ) {
                Text(
                    text = "Save Label",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun CassetteLabelPreviewCard(
    labelTitle: String,
    artist: String,
    isLightShell: Boolean,
    titleColor: Color,
    stripeColor: Color,
    labelFont: CassetteLabelFont,
    labelWear: CassetteLabelWear,
    seed: Int
) {
    val stickerTop = if (isLightShell) Color(0xFF1F2229) else Color(0xFFF7F2E6)
    val stickerBottom = if (isLightShell) Color(0xFF15171C) else Color(0xFFEBE4D3)
    val stickerBorder = if (isLightShell) Color.White.copy(alpha = 0.14f) else Color(0xFFCFC7B6)
    val ruledLineColor = if (isLightShell) Color.White.copy(alpha = 0.08f) else Color(0xFF17191D).copy(alpha = 0.10f)
    val subInk = if (isLightShell) Color(0xFFC5CBD4) else Color(0xFF474D57)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(7.dp),
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.35f)
            )
            .clip(RoundedCornerShape(7.dp))
            .background(Brush.verticalGradient(listOf(stickerTop, stickerBottom)))
            .border(0.8.dp, stickerBorder, RoundedCornerShape(7.dp))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val topRuleY = size.height * 0.56f
            drawLine(
                color = ruledLineColor,
                start = Offset(14.dp.toPx(), topRuleY),
                end = Offset(size.width - 14.dp.toPx(), topRuleY),
                strokeWidth = 0.8f
            )
            drawLine(
                color = Color.White.copy(alpha = if (isLightShell) 0.10f else 0.55f),
                start = Offset(2.dp.toPx(), 1f),
                end = Offset(size.width - 2.dp.toPx(), 1f),
                strokeWidth = 1f
            )
            drawStickerWearOverlay(
                wear = labelWear,
                isLightShell = isLightShell,
                seed = seed
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.2.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(stripeColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = labelTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = labelFont.fontFamily,
                        fontSize = if (labelFont == CassetteLabelFont.MARKER) 14.5.sp else 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = if (labelFont == CassetteLabelFont.STUDIO) FontWeight.SemiBold else FontWeight.Normal,
                        letterSpacing = when (labelFont) {
                            CassetteLabelFont.MARKER -> 0.4.sp
                            CassetteLabelFont.TYPEWRITER -> 0.3.sp
                            CassetteLabelFont.STUDIO -> 0.1.sp
                        }
                    ),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("cassette_label_preview_text")
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = subInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
