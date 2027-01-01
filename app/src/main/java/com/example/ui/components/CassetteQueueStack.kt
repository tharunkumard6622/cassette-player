package com.example.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.TrackEntity
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun CassetteQueueStack(
    upcomingTracks: List<TrackEntity>,
    draggedTrackId: Long?,
    onSelectStackedTrack: (TrackEntity) -> Unit,
    onManageQueueClick: (Boolean) -> Unit,
    onCassetteDragStart: (TrackEntity, Offset) -> Unit,
    onCassetteDragMove: (Offset) -> Unit,
    onCassetteDragEnd: () -> Unit,
    onCassetteDragCancel: () -> Unit,
    fillAvailableHeight: Boolean = false,
    parentScrollState: ScrollState? = null,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val themeAccent = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    val listState = rememberLazyListState()
    val keyedUpcoming = remember(upcomingTracks) { buildStableTrackKeys(upcomingTracks) }
    val disableWave = reduceMotion || draggedTrackId != null
    val waveState = rememberCassetteStackWaveState(
        listState = listState,
        parentScrollState = parentScrollState,
        isDisabled = disableWave
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cassette_queue_stack")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "UP NEXT (${upcomingTracks.size})",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )

            TextButton(
                onClick = { onManageQueueClick(false) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .testTag("manage_queue_button")
            ) {
                Icon(
                    imageVector = AppIcons.QueueMusicRounded,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.view_full_queue),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (upcomingTracks.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedPanelSurface(
                        shape = RoundedCornerShape(DeckRadii.Card),
                        topColor = palette.surfaceElevated,
                        bottomColor = palette.surface,
                        alpha = 0.56f,
                        borderColor = palette.borderSubtle,
                        nearbyPrimaryColor = themeAccent,
                        nearbySecondaryColor = nearby.primary
                    )
                    .clickable { onManageQueueClick(true) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.no_up_next),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add tapes to queue",
                    tint = themeAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            val listModifier = if (fillAvailableHeight) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 330.dp)
            }

            LazyColumn(
                state = listState,
                modifier = listModifier.testTag("cassette_stack_list"),
                verticalArrangement = Arrangement.spacedBy((-3).dp),
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = 10.dp,
                    bottom = if (fillAvailableHeight) 18.dp else 10.dp
                ),
                userScrollEnabled = draggedTrackId == null
            ) {
                itemsIndexed(
                    items = keyedUpcoming,
                    key = { _, (stableKey, _) -> stableKey },
                    contentType = { _, _ -> "stacked_cassette" }
                ) { index, (stableKey, track) ->
                    StackedCassetteSpineCard(
                        track = track,
                        stableKey = stableKey,
                        index = index,
                        isBeingDraggedToDeck = draggedTrackId == track.id,
                        onTapPlay = { onSelectStackedTrack(track) },
                        onDeckDragStart = { rootPos -> onCassetteDragStart(track, rootPos) },
                        onDeckDragMove = onCassetteDragMove,
                        onDeckDragEnd = onCassetteDragEnd,
                        onDeckDragCancel = onCassetteDragCancel,
                        modifier = Modifier.cassetteStackWaveItem(
                            index = index,
                            listState = listState,
                            waveState = waveState,
                            isLightTheme = palette.isLight,
                            isDisabled = disableWave
                        )
                    )
                }
            }
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val mStr = if (mins < 10L) "0$mins" else mins.toString()
    val sStr = if (secs < 10L) "0$secs" else secs.toString()
    return "$mStr:$sStr"
}
