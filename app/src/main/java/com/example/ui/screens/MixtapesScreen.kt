package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.PlaylistEntity
import com.example.data.db.PlaylistTrackEntry
import com.example.data.db.PlaylistWithTracks
import com.example.data.db.TrackEntity
import com.example.playback.rememberCassetteTransportSfx
import com.example.ui.components.CassetteListSkeleton
import com.example.ui.components.EmptyCassetteIllustration
import com.example.ui.components.LocalNearbyGlassColors
import com.example.ui.components.MixtapeFlipCard
import com.example.ui.components.MixtapeSpineStack
import com.example.ui.components.formatDurationMs
import com.example.ui.components.frostedPanelSurface
import com.example.ui.components.vibrantDeckBackdrop
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.DeckSpacing
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import com.example.ui.theme.vibrantizeColor

@Composable
fun MixtapesScreen(
    playlists: List<PlaylistWithTracks>,
    selectedPlaylistId: Long?,
    selectedPlaylistTracks: List<TrackEntity>,
    selectedPlaylistEntries: List<PlaylistTrackEntry> = selectedPlaylistTracks.mapIndexed { idx, t ->
        PlaylistTrackEntry(track = t, side = 0, position = idx)
    },
    allTracks: List<TrackEntity>,
    isLoading: Boolean = false,
    isSystemMuted: Boolean = false,
    onCreatePlaylistClick: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onClosePlaylist: () -> Unit,
    onPlayPlaylist: (Long, TrackEntity?) -> Unit,
    onPlayPlaylistSide: (Long, Int, TrackEntity?) -> Unit = { id, _, track -> onPlayPlaylist(id, track) },
    onEditPlaylist: (PlaylistEntity) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, TrackEntity) -> Unit,
    onAddTrackToPlaylistSide: (Long, TrackEntity, Int) -> Unit = { id, track, _ -> onAddTrackToPlaylist(id, track) },
    onMoveTrackSide: (Long, Long, Int) -> Unit = { _, _, _ -> },
    onAutoSplitSides: (Long) -> Unit = {},
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    topContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 24.dp,
    endContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val activePlaylist = playlists.find { it.playlist.id == selectedPlaylistId }?.playlist

    if (activePlaylist != null) {
        BackHandler(onBack = onClosePlaylist)
        MixtapeDetailView(
            playlist = activePlaylist,
            entries = selectedPlaylistEntries,
            allLibraryTracks = allTracks,
            isSystemMuted = isSystemMuted,
            onBack = onClosePlaylist,
            onPlaySide = { side, startTrack -> onPlayPlaylistSide(activePlaylist.id, side, startTrack) },
            onEdit = { onEditPlaylist(activePlaylist) },
            onDelete = { onDeletePlaylist(activePlaylist.id) },
            onAddTrackToSide = { track, side -> onAddTrackToPlaylistSide(activePlaylist.id, track, side) },
            onMoveTrackSide = { trackId, targetSide -> onMoveTrackSide(activePlaylist.id, trackId, targetSide) },
            onAutoSplitSides = { onAutoSplitSides(activePlaylist.id) },
            onRemoveTrack = { trackId -> onRemoveTrackFromPlaylist(activePlaylist.id, trackId) },
            topContentPadding = topContentPadding,
            bottomContentPadding = bottomContentPadding,
            endContentPadding = endContentPadding,
            modifier = modifier
        )
        return
    }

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
                .padding(start = horizontalPad, end = horizontalPad + endContentPadding)
        ) {
            Spacer(modifier = Modifier.height(14.dp + topContentPadding))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CUSTOM CASES",
                        style = MaterialTheme.typography.labelSmall,
                        color = safePrimary
                    )
                    Text(
                        text = "Mixtapes",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.inkPrimary
                    )
                }

                Button(
                    onClick = onCreatePlaylistClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(38.dp)
                        .testTag("create_mixtape_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.create_mixtape),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = MaterialTheme.typography.labelMedium.fontSize * 0.9f
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isLoading && playlists.isEmpty()) {
                CassetteListSkeleton(
                    count = 4,
                    isMixtapeStyle = true,
                    bottomPadding = bottomContentPadding,
                    modifier = Modifier.testTag("mixtapes_loading_skeleton")
                )
            } else if (playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        EmptyCassetteIllustration(
                            accentColor = safeSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.empty_mixtapes_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.inkPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.empty_mixtapes_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = bottomContentPadding),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = playlists,
                        key = { it.playlist.id },
                        contentType = { "mixtape_card" }
                    ) { item ->
                        val nearby = LocalNearbyGlassColors.current
                        val accent = Color(item.playlist.accentColorHex)
                        val readableAccent = contrastSafeAccent(accent, palette.isLight)
                        val totalDuration = remember(item.tracks) { item.tracks.sumOf { it.durationMs } }
                        val spineColors = remember(item.tracks) {
                            item.tracks.map { Color(it.cassetteColorHex) }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedPanelSurface(
                                    shape = RoundedCornerShape(DeckRadii.CardLarge),
                                    topColor = palette.surfaceElevated,
                                    bottomColor = palette.surface,
                                    alpha = 0.54f,
                                    borderColor = readableAccent.copy(alpha = 0.36f),
                                    nearbyPrimaryColor = readableAccent,
                                    nearbySecondaryColor = spineColors.firstOrNull() ?: nearby.primary
                                )
                                .clickable { onOpenPlaylist(item.playlist.id) }
                                .padding(end = 6.dp)
                                .testTag("mixtape_card_${item.playlist.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MixtapeSpineStack(
                                trackColors = spineColors,
                                fallbackAccent = accent
                            )
                            Spacer(modifier = Modifier.width(6.dp))

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 14.dp)
                            ) {
                                Text(
                                    text = item.playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${item.tracks.size} ${if (item.tracks.size == 1) "tape" else "tapes"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary
                                )
                            }

                            Text(
                                text = formatDurationMs(totalDuration),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.inkSecondary
                            )

                            IconButton(
                                onClick = { onPlayPlaylist(item.playlist.id, null) },
                                modifier = Modifier.testTag("play_mixtape_${item.playlist.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${item.playlist.name}",
                                    tint = readableAccent,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MixtapeDetailView(
    playlist: PlaylistEntity,
    entries: List<PlaylistTrackEntry>,
    allLibraryTracks: List<TrackEntity>,
    isSystemMuted: Boolean,
    onBack: () -> Unit,
    onPlaySide: (Int, TrackEntity?) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddTrackToSide: (TrackEntity, Int) -> Unit,
    onMoveTrackSide: (Long, Int) -> Unit,
    onAutoSplitSides: () -> Unit,
    onRemoveTrack: (Long) -> Unit,
    topContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 24.dp,
    endContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val haptics = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val transportSfx = rememberCassetteTransportSfx(isMuted = isSystemMuted)
    val accent = vibrantizeColor(Color(playlist.accentColorHex))
    val readableAccent = contrastSafeAccent(accent, palette.isLight)

    var activeSide by remember(playlist.id) { mutableIntStateOf(0) }
    val sideATracks = remember(entries) { entries.filter { it.side == 0 }.map { it.track } }
    val sideBTracks = remember(entries) { entries.filter { it.side == 1 }.map { it.track } }
    val sideADuration = remember(sideATracks) { sideATracks.sumOf { it.durationMs } }
    val sideBDuration = remember(sideBTracks) { sideBTracks.sumOf { it.durationMs } }
    val addableTracks = remember(entries, allLibraryTracks) {
        val existingIds = entries.mapTo(HashSet(entries.size)) { it.track.id }
        allLibraryTracks.filter { it.id !in existingIds }
    }

    val switchToSide: (Int) -> Unit = { targetSide ->
        if (targetSide != activeSide) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            transportSfx.playTapeFlipClack(toSideB = targetSide == 1)
            activeSide = targetSide
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .vibrantDeckBackdrop(
                primaryColor = accent,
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
                .padding(start = horizontalPad, end = horizontalPad + endContentPadding)
        ) {
            Spacer(modifier = Modifier.height(10.dp + topContentPadding))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("mixtape_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Mixtapes",
                        tint = palette.inkPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit mixtape", tint = palette.inkSecondary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(AppIcons.DeleteOutlineOutlined, contentDescription = "Delete mixtape", tint = palette.danger)
                    }
                }
            }

            MixtapeFlipCard(
                mixtapeName = playlist.name,
                accentColor = accent,
                readableAccent = readableAccent,
                activeSide = activeSide,
                sideATrackCount = sideATracks.size,
                sideADurationMs = sideADuration,
                sideBTrackCount = sideBTracks.size,
                sideBDurationMs = sideBDuration,
                onFlipSide = { switchToSide(if (activeSide == 0) 1 else 0) },
                onSelectSide = switchToSide,
                onPlayCurrentSide = { onPlaySide(activeSide, null) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = activeSide,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        val direction = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(260)) { it / 4 * direction } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { -it / 4 * direction } + fadeOut(tween(180)))
                    }
                },
                label = "mixtapeSideList",
                modifier = Modifier.weight(1f)
            ) { displayedSide ->
                val sideTracks = if (displayedSide == 0) sideATracks else sideBTracks
                val targetMoveSide = if (displayedSide == 0) 1 else 0
                val moveChipLabel = if (displayedSide == 0) "→ B" else "→ A"
                val sideLabel = if (displayedSide == 0) "SIDE A" else "SIDE B"

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(DeckSpacing.CardGap),
                    contentPadding = PaddingValues(bottom = bottomContentPadding),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (sideTracks.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedPanelSurface(
                                        shape = RoundedCornerShape(DeckRadii.Card),
                                        topColor = palette.surfaceElevated,
                                        bottomColor = palette.surface,
                                        alpha = 0.45f,
                                        borderColor = palette.borderSubtle,
                                        nearbyPrimaryColor = readableAccent,
                                        nearbySecondaryColor = MaterialTheme.colorScheme.secondary
                                    )
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "$sideLabel IS BLANK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = readableAccent
                                )
                                Text(
                                    text = if (displayedSide == 1 && sideATracks.size >= 2) {
                                        "Flip tracks over manually, add new ones below, or auto-split Side A evenly."
                                    } else {
                                        "Tap + below to record tracks onto $sideLabel."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary
                                )
                                if (displayedSide == 1 && sideATracks.size >= 2) {
                                    OutlinedButton(
                                        onClick = onAutoSplitSides,
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("auto_split_sides_button")
                                    ) {
                                        Text(
                                            text = "Auto-Split A / B",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = sideTracks,
                            key = { "in_${displayedSide}_${it.id}" },
                            contentType = { "mixtape_track" }
                        ) { track ->
                            val spineColor = Color(track.cassetteColorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedPanelSurface(
                                        shape = RoundedCornerShape(DeckRadii.Card),
                                        topColor = palette.surfaceElevated,
                                        bottomColor = palette.surface,
                                        alpha = 0.52f,
                                        borderColor = spineColor.copy(alpha = 0.34f),
                                        nearbyPrimaryColor = spineColor,
                                        nearbySecondaryColor = readableAccent
                                    )
                                    .clickable { onPlaySide(displayedSide, track) }
                                    .padding(end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(10.dp)
                                        .height(64.dp)
                                        .background(spineColor)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.surfaceRecessed.copy(alpha = 0.70f))
                                        .border(1.dp, palette.borderHighlight.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMoveTrackSide(track.id, targetMoveSide)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                        .testTag("move_track_side_${track.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = moveChipLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = readableAccent
                                    )
                                }
                                IconButton(onClick = { onRemoveTrack(track.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove from mixtape",
                                        tint = palette.inkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (addableTracks.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "ADD TO $sideLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        items(
                            items = addableTracks,
                            key = { "add_${displayedSide}_${it.id}" },
                            contentType = { "mixtape_addable_track" }
                        ) { track ->
                            val spineColor = Color(track.cassetteColorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedPanelSurface(
                                        shape = RoundedCornerShape(DeckRadii.CardSmall),
                                        topColor = palette.surfaceElevated,
                                        bottomColor = palette.surface,
                                        alpha = 0.48f,
                                        borderColor = palette.borderHighlight.copy(alpha = 0.45f),
                                        nearbyPrimaryColor = spineColor,
                                        nearbySecondaryColor = readableAccent
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onAddTrackToSide(track, displayedSide) },
                                    shape = RoundedCornerShape(7.dp),
                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (displayedSide == 0) "Add A" else "Add B",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.9f
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
