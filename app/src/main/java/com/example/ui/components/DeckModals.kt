package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.db.TrackEntity
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun QueueManagerSheet(
    queue: List<TrackEntity>,
    currentIndex: Int,
    allTracks: List<TrackEntity>,
    initialShowAddTracks: Boolean = false,
    onJumpToTrack: (TrackEntity) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onMoveToNext: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onShuffleUpcoming: () -> Unit,
    onClearUpcoming: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val safeAccent = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    val density = LocalDensity.current
    val queueListState = rememberLazyListState()
    var showAddTracks by remember { mutableStateOf(initialShowAddTracks) }
    var libraryFilter by remember { mutableStateOf("") }
    var draggedItemKey by remember { mutableStateOf<String?>(null) }
    val dragDeltaYState = remember { mutableFloatStateOf(0f) }

    val fallbackStepPx = with(density) { 54.dp.toPx() }
    val rowSpacingPx = with(density) { 8.dp.toPx() }
    val keyedQueue = remember(queue) { buildStableTrackKeys(queue) }
    DragAutoScrollEffect(
        draggedKey = draggedItemKey,
        listState = queueListState,
        keyedTracks = keyedQueue,
        dragDeltaYState = dragDeltaYState,
        fallbackStepPx = fallbackStepPx,
        spacingPx = rowSpacingPx,
        onMoveItem = onMoveItem
    )

    val panelShape = RoundedCornerShape(DeckRadii.CardLarge)
    val modalTopTint = Color(0xFF1F2228)
    val modalBottomTint = Color(0xFF14161B)

    BackHandler(enabled = draggedItemKey == null, onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (palette.isLight) 0.30f else 0.44f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (draggedItemKey == null) onDismiss()
                }
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        FrostedBackdropSurface(
            shape = panelShape,
            blurRadius = 30.dp,
            tintTopColor = modalTopTint,
            tintBottomColor = modalBottomTint,
            tintAlpha = if (palette.isLight) 0.62f else 0.42f,
            borderColor = safeAccent.copy(alpha = 0.44f),
            borderWidth = 1.dp,
            nearbyRimPrimary = safeAccent,
            nearbyRimSecondary = nearby.secondary,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = panelShape,
                    ambientColor = safeAccent.copy(alpha = if (palette.isLight) 0.16f else 0.30f),
                    spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.22f else 0.65f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("queue_manager_glass_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                QueueManagerHeader(
                    queueSize = queue.size,
                    showAddTracks = showAddTracks,
                    onToggleAddTracks = { showAddTracks = !showAddTracks },
                    onShuffleUpcoming = onShuffleUpcoming,
                    onClearUpcoming = onClearUpcoming,
                    onDismiss = onDismiss
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (showAddTracks) {
                    QueueAddTracksPanel(
                        queue = queue,
                        allTracks = allTracks,
                        libraryFilter = libraryFilter,
                        onFilterChange = { libraryFilter = it },
                        onEnqueueNext = onEnqueueNext,
                        onAddToQueue = onAddToQueue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    )
                } else if (queue.isEmpty()) {
                    Text(
                        text = "Queue is empty — tap Add to stack tapes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    QueueReorderableList(
                        keyedQueue = keyedQueue,
                        currentIndex = currentIndex,
                        queueListState = queueListState,
                        draggedItemKey = draggedItemKey,
                        dragDeltaYState = dragDeltaYState,
                        fallbackStepPx = fallbackStepPx,
                        rowSpacingPx = rowSpacingPx,
                        onDragStart = { key ->
                            draggedItemKey = key
                            dragDeltaYState.floatValue = 0f
                        },
                        onDragEnd = {
                            draggedItemKey = null
                            dragDeltaYState.floatValue = 0f
                        },
                        onJumpToTrack = onJumpToTrack,
                        onMoveItem = onMoveItem,
                        onMoveToNext = onMoveToNext,
                        onRemoveItem = onRemoveItem,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueManagerHeader(
    queueSize: Int,
    showAddTracks: Boolean,
    onToggleAddTracks: () -> Unit,
    onShuffleUpcoming: () -> Unit,
    onClearUpcoming: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val safeAccent = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showAddTracks) "ADD TAPES TO QUEUE" else "EDIT CASSETTE QUEUE",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("queue_manager_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close queue manager",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$queueSize Tapes Stacked",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onToggleAddTracks,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("toggle_add_tracks_queue")
                ) {
                    Icon(
                        imageVector = if (showAddTracks) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (showAddTracks) "Done" else "Add",
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (!showAddTracks && queueSize > 2) {
                    TextButton(
                        onClick = onShuffleUpcoming,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("shuffle_queue_button")
                    ) {
                        Text(
                            text = "Shuffle",
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (!showAddTracks && queueSize > 1) {
                    TextButton(
                        onClick = onClearUpcoming,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.DeleteSweepRounded,
                            contentDescription = "Clear upcoming",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (!showAddTracks && queueSize > 1) {
            Text(
                text = "Hold or drag to top or bottom to reorder",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QueueAddTracksPanel(
    queue: List<TrackEntity>,
    allTracks: List<TrackEntity>,
    libraryFilter: String,
    onFilterChange: (String) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val nearby = LocalNearbyGlassColors.current
    val safeAccent = contrastSafeAccent(MaterialTheme.colorScheme.primary, isLightTheme = false)
    val queueCountById = remember(queue) { queue.groupingBy { it.id }.eachCount() }
    val filteredLibrary = remember(allTracks, libraryFilter) {
        val q = libraryFilter.trim().lowercase()
        if (q.isEmpty()) allTracks
        else allTracks.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
    }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = libraryFilter,
            onValueChange = onFilterChange,
            placeholder = {
                Text(
                    text = "Filter tapes to add…",
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = safeAccent,
                unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("queue_add_filter_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(filteredLibrary, key = { _, t -> "add_${t.id}" }) { _, track ->
                val spineColor = Color(track.cassetteColorHex)
                val countInQueue = queueCountById[track.id] ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .frostedPanelSurface(
                            shape = RoundedCornerShape(DeckRadii.CardSmall),
                            topColor = Color(0xFF262A32),
                            bottomColor = Color(0xFF181B21),
                            alpha = 0.56f,
                            borderColor = spineColor.copy(alpha = 0.42f),
                            nearbyPrimaryColor = spineColor,
                            nearbySecondaryColor = nearby.primary
                        )
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .height(54.dp)
                            .background(spineColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (countInQueue > 0) "${track.artist} • In queue ×$countInQueue" else track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { onEnqueueNext(track) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Next",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    TextButton(
                        onClick = { onAddToQueue(track) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+ End",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueReorderableList(
    keyedQueue: List<Pair<String, TrackEntity>>,
    currentIndex: Int,
    queueListState: LazyListState,
    draggedItemKey: String?,
    dragDeltaYState: MutableFloatState,
    fallbackStepPx: Float,
    rowSpacingPx: Float,
    onDragStart: (String) -> Unit,
    onDragEnd: () -> Unit,
    onJumpToTrack: (TrackEntity) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onMoveToNext: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val nearby = LocalNearbyGlassColors.current
    val safeAccent = contrastSafeAccent(MaterialTheme.colorScheme.primary, isLightTheme = false)
    val currentKeyedQueue by rememberUpdatedState(keyedQueue)
    val currentOnMoveItem by rememberUpdatedState(onMoveItem)

    LazyColumn(
        state = queueListState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
        userScrollEnabled = draggedItemKey == null,
        modifier = modifier
    ) {
        itemsIndexed(keyedQueue, key = { _, (stableKey, _) -> stableKey }) { index, (stableKey, track) ->
            val isCurrent = index == currentIndex
            val isDraggingThis = draggedItemKey == stableKey
            val spineColor = Color(track.cassetteColorHex)
            val readableSpineAccent = contrastSafeAccent(spineColor, isLightTheme = false)

            fun handleDragDelta(deltaY: Float) {
                dragDeltaYState.floatValue = applyReorderDragDelta(
                    stableKey = stableKey,
                    deltaY = deltaY,
                    currentDragDeltaY = dragDeltaYState.floatValue,
                    keyedTracks = currentKeyedQueue,
                    listState = queueListState,
                    fallbackStepPx = fallbackStepPx,
                    spacingPx = rowSpacingPx,
                    onMoveItem = currentOnMoveItem
                )
            }

            val rowAnimModifier = if (isDraggingThis) Modifier else Modifier.animateItem()
            Row(
                modifier = rowAnimModifier
                    .fillMaxWidth()
                    .zIndex(if (isDraggingThis) 50f else 0f)
                    .graphicsLayer {
                        translationY = if (isDraggingThis) dragDeltaYState.floatValue else 0f
                        scaleX = if (isDraggingThis) 1.02f else 1f
                        scaleY = if (isDraggingThis) 1.02f else 1f
                    }
                    .shadow(
                        elevation = if (isDraggingThis) 14.dp else 0.dp,
                        shape = RoundedCornerShape(DeckRadii.CardSmall)
                    )
                    .frostedPanelSurface(
                        shape = RoundedCornerShape(DeckRadii.CardSmall),
                        topColor = if (isDraggingThis || isCurrent) Color(0xFF2B303A) else Color(0xFF1F232B),
                        bottomColor = Color(0xFF15181D),
                        alpha = if (isDraggingThis || isCurrent) 0.62f else 0.50f,
                        borderColor = when {
                            isDraggingThis -> safeAccent
                            isCurrent -> readableSpineAccent
                            else -> spineColor.copy(alpha = 0.38f)
                        },
                        borderWidth = if (isDraggingThis) 1.5.dp else 1.dp,
                        nearbyPrimaryColor = readableSpineAccent,
                        nearbySecondaryColor = nearby.primary
                    )
                    .pointerInput(stableKey) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart(stableKey) },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                handleDragDelta(dragAmount.y)
                            },
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd
                        )
                    }
                    .clickable(enabled = draggedItemKey == null) { onJumpToTrack(track) }
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .height(54.dp)
                        .background(spineColor)
                )

                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 54.dp)
                        .pointerInput(stableKey) {
                            detectDragGestures(
                                onDragStart = { onDragStart(stableKey) },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    handleDragDelta(dragAmount.y)
                                },
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragEnd
                            )
                        }
                        .testTag("queue_drag_handle_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.DragIndicatorRounded,
                        contentDescription = "Drag ${track.title} to reorder",
                        tint = if (isDraggingThis) safeAccent else Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Box(
                    modifier = Modifier.width(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrent) {
                        Icon(
                            imageVector = AppIcons.GraphicEqRounded,
                            contentDescription = "Now playing",
                            tint = readableSpineAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = formatTrackIndex(index + 1),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isCurrent && index != currentIndex + 1) {
                    TextButton(
                        onClick = { onMoveToNext(index) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                    ) {
                        Text(
                            text = "Next",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                IconButton(onClick = { onRemoveItem(index) }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove from queue",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
