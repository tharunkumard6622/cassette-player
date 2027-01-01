package com.example.ui.screens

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ImportProgress
import com.example.data.LibrarySortOrder
import com.example.data.LibraryTab
import com.example.data.db.TrackEntity
import com.example.ui.components.CassetteListSkeleton
import com.example.ui.components.EmptyCassetteIllustration
import com.example.ui.components.LocalNearbyGlassColors
import com.example.ui.components.formatDurationMs
import com.example.ui.components.frostedPanelSurface
import com.example.ui.components.vibrantDeckBackdrop
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.DeckSpacing
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun TapesLibraryScreen(
    tracks: List<TrackEntity>,
    searchQuery: String,
    activeTrackId: Long?,
    isPlaying: Boolean,
    isLoading: Boolean = false,
    importProgress: ImportProgress? = null,
    selectedTab: LibraryTab = LibraryTab.ALL,
    mostPlayedCount: Int = 0,
    favoriteCount: Int = 0,
    onSelectTab: (LibraryTab) -> Unit = {},
    sortOrder: LibrarySortOrder = LibrarySortOrder.RECENT,
    sortAscending: Boolean = sortOrder.defaultAscending,
    onSelectSort: (LibrarySortOrder) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onImportAudioClick: () -> Unit,
    onPlayTrack: (TrackEntity) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit = {},
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onChangeColor: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
    onEasterEggMessage: (String) -> Unit = {},
    topContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 24.dp,
    endContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val safePrimary = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)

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
                var fortuneTaps by remember { mutableIntStateOf(0) }
                var fortuneIndex by remember { mutableIntStateOf(0) }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val next = fortuneTaps + 1
                            if (next >= 7) {
                                fortuneTaps = 0
                                val pool = com.example.ui.components.TapeArchiveFortunes
                                onEasterEggMessage(pool[fortuneIndex % pool.size])
                                fortuneIndex++
                            } else {
                                fortuneTaps = next
                            }
                        }
                        .padding(vertical = 2.dp)
                ) {
                    val eyebrowText = when (selectedTab) {
                        LibraryTab.ALL -> if (tracks.isEmpty()) {
                            "TAPE ARCHIVE"
                        } else {
                            "TAPE ARCHIVE // ${tracks.size} ${if (tracks.size == 1) "TAPE" else "TAPES"}"
                        }
                        LibraryTab.MOST_PLAYED -> if (tracks.isEmpty()) {
                            "HEAVY ROTATION"
                        } else {
                            "HEAVY ROTATION // ${tracks.size} PLAYED"
                        }
                        LibraryTab.FAVORITES -> if (tracks.isEmpty()) {
                            "FAVORITE TAPES"
                        } else {
                            "FAVORITE TAPES // ${tracks.size} SAVED"
                        }
                    }
                    Text(
                        text = eyebrowText,
                        style = MaterialTheme.typography.labelSmall,
                        color = safePrimary
                    )
                    Text(
                        text = "Offline Library",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.inkPrimary
                    )
                }

                Button(
                    onClick = onImportAudioClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(38.dp)
                        .testTag("import_audio_button")
                ) {
                    Icon(
                        imageVector = AppIcons.FileOpenOutlined,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.import_audio),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = MaterialTheme.typography.labelMedium.fontSize * 0.9f
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LibraryTabBar(
                selectedTab = selectedTab,
                mostPlayedCount = mostPlayedCount,
                favoriteCount = favoriteCount,
                accentColor = safePrimary,
                onSelectTab = onSelectTab
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (selectedTab == LibraryTab.MOST_PLAYED) {
                Text(
                    text = stringResource(R.string.most_played_sort_caption),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSecondary.copy(alpha = 0.82f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LibrarySortBar(
                    selectedOrder = sortOrder,
                    ascending = sortAscending,
                    accentColor = safePrimary,
                    onSelectSort = onSelectSort
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (searchQuery.isNotBlank()) {
                val nearby = LocalNearbyGlassColors.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .frostedPanelSurface(
                            shape = RoundedCornerShape(DeckRadii.Card),
                            topColor = palette.surfaceElevated,
                            bottomColor = palette.surface,
                            alpha = 0.56f,
                            borderColor = safePrimary.copy(alpha = 0.45f),
                            nearbyPrimaryColor = safePrimary,
                            nearbySecondaryColor = nearby.secondary
                        )
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Filter: \"$searchQuery\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("clear_library_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = palette.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (importProgress != null && importProgress.total > 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Indexing offline tapes ${importProgress.processed} / ${importProgress.total}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkSecondary
                    )
                    LinearProgressIndicator(
                        progress = {
                            (importProgress.processed.toFloat() / importProgress.total).coerceIn(0f, 1f)
                        },
                        color = safePrimary,
                        trackColor = palette.borderSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }

            if (isLoading && tracks.isEmpty()) {
                CassetteListSkeleton(
                    count = 5,
                    isMixtapeStyle = false,
                    bottomPadding = bottomContentPadding,
                    modifier = Modifier.testTag("tapes_loading_skeleton")
                )
            } else if (tracks.isEmpty()) {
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
                            accentColor = safePrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val emptyTitle = when {
                            searchQuery.isNotBlank() -> "No matching tapes"
                            selectedTab == LibraryTab.MOST_PLAYED -> stringResource(R.string.empty_most_played_title)
                            selectedTab == LibraryTab.FAVORITES -> stringResource(R.string.empty_favorites_title)
                            else -> stringResource(R.string.empty_library_title)
                        }
                        val emptyBody = when {
                            searchQuery.isNotBlank() -> "Try a different title, artist, or album keyword."
                            selectedTab == LibraryTab.MOST_PLAYED -> stringResource(R.string.empty_most_played_body)
                            selectedTab == LibraryTab.FAVORITES -> stringResource(R.string.empty_favorites_body)
                            else -> stringResource(R.string.empty_library_body)
                        }
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.inkPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = emptyBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(DeckSpacing.CardGap),
                    contentPadding = PaddingValues(bottom = bottomContentPadding),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = tracks.withIndex().toList(),
                        key = { (_, track) -> track.id },
                        contentType = { "library_track" }
                    ) { (index, track) ->
                        val isMostPlayed = selectedTab == LibraryTab.MOST_PLAYED
                        CassetteTrackRow(
                            track = track,
                            isActive = track.id == activeTrackId,
                            isPlaying = track.id == activeTrackId && isPlaying,
                            rank = if (isMostPlayed) index + 1 else null,
                            showPlayCount = isMostPlayed,
                            onPlay = { onPlayTrack(track) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onEnqueueNext = { onEnqueueNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onChangeColor = { onChangeColor(track) },
                            onDelete = { onDeleteTrack(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTabBar(
    selectedTab: LibraryTab,
    mostPlayedCount: Int,
    favoriteCount: Int,
    accentColor: Color,
    onSelectTab: (LibraryTab) -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val pillShape = RoundedCornerShape(DeckRadii.Pill)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = 0.5.dp)
                .frostedPanelSurface(
                    shape = pillShape,
                    topColor = palette.surfaceElevated,
                    bottomColor = palette.surface,
                    alpha = 0.56f,
                    borderColor = palette.borderSubtle,
                    nearbyPrimaryColor = accentColor,
                    nearbySecondaryColor = nearby.secondary
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val baseLabel = when (tab) {
                    LibraryTab.ALL -> stringResource(R.string.library_tab_all)
                    LibraryTab.MOST_PLAYED -> stringResource(R.string.library_tab_most_played)
                    LibraryTab.FAVORITES -> stringResource(R.string.library_tab_favorites)
                }
                val tabWeight = when (tab) {
                    LibraryTab.ALL -> 0.80f
                    LibraryTab.MOST_PLAYED -> 1.28f
                    LibraryTab.FAVORITES -> 1.04f
                }
                val count = when (tab) {
                    LibraryTab.ALL -> null
                    LibraryTab.MOST_PLAYED -> mostPlayedCount.takeIf { it > 0 }
                    LibraryTab.FAVORITES -> favoriteCount.takeIf { it > 0 }
                }
                val icon = when (tab) {
                    LibraryTab.ALL -> if (isSelected) AppIcons.LibraryMusicFilled else AppIcons.LibraryMusicOutlined
                    LibraryTab.MOST_PLAYED -> if (isSelected) AppIcons.GraphicEqRounded else AppIcons.GraphicEqOutlined
                    LibraryTab.FAVORITES -> if (isSelected) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
                }
                val contentColor = when {
                    isSelected && tab == LibraryTab.FAVORITES -> palette.danger
                    isSelected -> accentColor
                    else -> palette.inkSecondary
                }
                val activeBg = when {
                    isSelected && tab == LibraryTab.FAVORITES -> palette.danger.copy(alpha = if (palette.isLight) 0.16f else 0.24f)
                    isSelected -> accentColor.copy(alpha = if (palette.isLight) 0.18f else 0.24f)
                    else -> palette.surface.copy(alpha = if (palette.isLight) 0.30f else 0.24f)
                }
                val activeBorder = when {
                    isSelected && tab == LibraryTab.FAVORITES -> palette.danger.copy(alpha = 0.72f)
                    isSelected -> accentColor.copy(alpha = 0.78f)
                    else -> palette.borderSubtle.copy(alpha = 0.45f)
                }

                Box(
                    modifier = Modifier
                        .weight(tabWeight)
                        .minimumInteractiveComponentSize()
                        .clip(pillShape)
                        .clickable { onSelectTab(tab) }
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .padding(vertical = 4.dp)
                        .testTag("library_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(pillShape)
                            .background(activeBg)
                            .border(width = 1.dp, color = activeBorder, shape = pillShape)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = baseLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (count != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(pillShape)
                                        .background(contentColor.copy(alpha = if (isSelected) 0.22f else 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = contentColor,
                                        maxLines = 1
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

@Composable
private fun LibrarySortBar(
    selectedOrder: LibrarySortOrder,
    ascending: Boolean,
    accentColor: Color,
    onSelectSort: (LibrarySortOrder) -> Unit
) {
    val palette = deckPalette
    val scrollState = rememberScrollState()
    val chipShape = RoundedCornerShape(DeckRadii.Pill)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.sort_label),
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkSecondary.copy(alpha = 0.78f),
            modifier = Modifier.padding(end = 2.dp)
        )

        LibrarySortOrder.entries.forEach { order ->
            val isSelected = order == selectedOrder
            val containerColor = if (isSelected) {
                accentColor.copy(alpha = if (palette.isLight) 0.16f else 0.22f)
            } else {
                palette.surface.copy(alpha = if (palette.isLight) 0.78f else 0.68f)
            }
            val borderColor = if (isSelected) {
                accentColor.copy(alpha = 0.78f)
            } else {
                palette.borderSubtle
            }
            val contentColor = if (isSelected) accentColor else palette.inkSecondary
            val directionDesc = if (ascending) {
                stringResource(R.string.sort_ascending_desc)
            } else {
                stringResource(R.string.sort_descending_desc)
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(chipShape)
                    .background(containerColor)
                    .border(width = 1.dp, color = borderColor, shape = chipShape)
                    .clickable { onSelectSort(order) }
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("sort_chip_${order.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = order.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                        maxLines = 1
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = if (ascending) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = directionDesc,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CassetteTrackRow(
    track: TrackEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    rank: Int? = null,
    showPlayCount: Boolean = false,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onEnqueueNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onChangeColor: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    val spineColor = Color(track.cassetteColorHex)
    val readableSpineAccent = contrastSafeAccent(spineColor, palette.isLight)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .frostedPanelSurface(
                shape = RoundedCornerShape(DeckRadii.Card),
                topColor = if (isActive) palette.surfaceElevated else palette.surface,
                bottomColor = palette.background,
                alpha = if (isActive) 0.58f else 0.48f,
                borderColor = if (isActive) readableSpineAccent.copy(alpha = 0.85f) else spineColor.copy(alpha = 0.35f),
                nearbyPrimaryColor = readableSpineAccent,
                nearbySecondaryColor = nearby.primary
            )
            .clickable(onClick = onPlay)
            .padding(end = 2.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Colored cassette spine indicator
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(66.dp)
                .background(spineColor)
        )
        Spacer(modifier = Modifier.width(10.dp))

        if (rank != null) {
            Text(
                text = rank.toString().padStart(2, '0'),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (rank <= 3) readableSpineAccent else palette.inkSecondary,
                modifier = Modifier.padding(end = 10.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isActive) {
                    Icon(
                        imageVector = if (isPlaying) AppIcons.GraphicEqRounded else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = readableSpineAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            val durationText = formatDurationMs(track.durationMs)
            val metaText = if (showPlayCount && track.playCount > 0) {
                val playLabel = if (track.playCount == 1) "1 play" else "${track.playCount} plays"
                "${track.artist} • $durationText • $playLabel"
            } else {
                "${track.artist} • $durationText"
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive) readableSpineAccent else palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("favorite_track_${track.id}")
        ) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (track.isFavorite) {
                    stringResource(R.string.favorite_remove_desc)
                } else {
                    stringResource(R.string.favorite_add_desc)
                },
                tint = if (track.isFavorite) palette.danger else palette.inkSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("track_menu_${track.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = palette.inkSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = palette.surfaceElevated
            ) {
                DropdownMenuItem(
                    text = { Text("Play Next in Stack", color = palette.inkPrimary) },
                    leadingIcon = {
                        Icon(AppIcons.QueueMusicRounded, null, tint = palette.inkPrimary)
                    },
                    onClick = {
                        menuExpanded = false
                        onEnqueueNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Queue", color = palette.inkPrimary) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Add, null, tint = palette.inkPrimary)
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Mixtape", color = palette.inkPrimary) },
                    leadingIcon = {
                        Icon(AppIcons.PlaylistAddRounded, null, tint = palette.inkPrimary)
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Cassette Color", color = palette.inkPrimary) },
                    leadingIcon = {
                        Icon(AppIcons.PaletteOutlined, null, tint = readableSpineAccent)
                    },
                    onClick = {
                        menuExpanded = false
                        onChangeColor()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Remove from Archive", color = palette.danger) },
                    leadingIcon = {
                        Icon(AppIcons.DeleteOutlineOutlined, null, tint = palette.danger)
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("remove_track_${track.id}")
                )
            }
        }
    }
}
