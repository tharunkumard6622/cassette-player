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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.PlaylistEntity
import com.example.data.db.PlaylistWithTracks
import com.example.data.db.TrackEntity
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.deckPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrEditPlaylistDialog(
    existing: PlaylistEntity?,
    onConfirm: (String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var selectedColor by remember {
        mutableLongStateOf(existing?.accentColorHex ?: CassetteFinishes.Amber.colorHex)
    }
    val selectedAccent = Color(selectedColor)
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
            borderColor = selectedAccent.copy(alpha = 0.48f),
            borderWidth = 1.dp,
            nearbyRimPrimary = selectedAccent,
            nearbyRimSecondary = nearby.secondary,
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 22.dp,
                    shape = panelShape,
                    ambientColor = selectedAccent.copy(alpha = if (palette.isLight) 0.16f else 0.30f),
                    spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.22f else 0.65f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (existing == null) "New Custom Mixtape" else "Edit Mixtape",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Mixtape Label") },
                    placeholder = {
                        Text(
                            text = "e.g. Late Night Tape",
                            color = if (palette.isLight) palette.inkMuted else Color.White.copy(alpha = 0.85f)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = selectedAccent,
                        unfocusedBorderColor = palette.borderHighlight.copy(alpha = 0.45f),
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )

                Text(
                    text = "CASE SPINE COLOR",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkMuted
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CassetteFinishes.all.take(6).forEach { finish ->
                        val isSelected = finish.colorHex == selectedColor
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(finish.colorHex))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) palette.inkPrimary else palette.borderHighlight,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = finish.colorHex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = finish.name,
                                    tint = if (finish.isLightShell) Color.Black else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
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
                                nearbyPrimaryColor = selectedAccent,
                                nearbySecondaryColor = nearby.secondary
                            )
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary)
                    }

                    val confirmInk = if (selectedAccent.luminance() > 0.44f) Color(0xFF14161A) else Color.White
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onConfirm(name, selectedColor)
                                onDismiss()
                            }
                        },
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = selectedAccent,
                            contentColor = confirmInk
                        ),
                        shape = RoundedCornerShape(DeckRadii.Pill),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("confirm_playlist_button")
                    ) {
                        Text(if (existing == null) "Create" else "Save", color = confirmInk)
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistSheet(
    track: TrackEntity,
    playlists: List<PlaylistWithTracks>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val trackAccent = Color(track.cassetteColorHex)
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
            .padding(horizontal = 18.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        FrostedBackdropSurface(
            shape = panelShape,
            blurRadius = 30.dp,
            tintTopColor = palette.surfaceElevated,
            tintBottomColor = palette.surface,
            tintAlpha = if (palette.isLight) 0.56f else 0.38f,
            borderColor = trackAccent.copy(alpha = 0.45f),
            borderWidth = 1.dp,
            nearbyRimPrimary = trackAccent,
            nearbyRimSecondary = nearby.secondary,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .shadow(
                    elevation = 22.dp,
                    shape = panelShape,
                    ambientColor = trackAccent.copy(alpha = if (palette.isLight) 0.16f else 0.30f),
                    spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.22f else 0.65f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ADD TO MIXTAPE",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close add to mixtape",
                            tint = palette.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                playlists.forEach { item ->
                    val accent = Color(item.playlist.accentColorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .frostedPanelSurface(
                                shape = RoundedCornerShape(DeckRadii.CardSmall),
                                topColor = palette.surfaceElevated,
                                bottomColor = palette.surface,
                                alpha = 0.50f,
                                borderColor = accent.copy(alpha = 0.38f),
                                nearbyPrimaryColor = accent,
                                nearbySecondaryColor = trackAccent
                            )
                            .clickable {
                                onSelectPlaylist(item.playlist.id)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item.playlist.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.inkPrimary
                            )
                        }
                        Text(
                            text = "${item.tracks.size} tapes",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary
                        )
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onCreateNewPlaylist()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Create New Mixtape")
                }
            }
        }
    }
}
