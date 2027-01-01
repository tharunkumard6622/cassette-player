package com.example.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import com.example.data.db.TrackEntity

internal fun buildStableTrackKeys(tracks: List<TrackEntity>): List<Pair<String, TrackEntity>> {
    val counts = HashMap<Long, Int>(tracks.size)
    return tracks.map { track ->
        val count = counts.getOrDefault(track.id, 0)
        counts[track.id] = count + 1
        "${track.id}_$count" to track
    }
}

@Composable
internal fun DragAutoScrollEffect(
    draggedKey: String?,
    listState: LazyListState,
    keyedTracks: List<Pair<String, TrackEntity>>,
    dragDeltaYState: MutableFloatState,
    fallbackStepPx: Float,
    spacingPx: Float,
    onMoveItem: (Int, Int) -> Unit
) {
    val currentKeyed by rememberUpdatedState(keyedTracks)
    val currentOnMoveItem by rememberUpdatedState(onMoveItem)

    LaunchedEffect(draggedKey) {
        val activeKey = draggedKey ?: return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            val frameNanos = withFrameNanos { it }
            val dtFactor = if (lastFrameNanos == 0L) {
                1f
            } else {
                ((frameNanos - lastFrameNanos) / 16_666_667f).coerceIn(0.5f, 2.5f)
            }
            lastFrameNanos = frameNanos

            val tracks = currentKeyed
            val activeIdx = tracks.indexOfFirst { it.first == activeKey }
            if (activeIdx < 0) continue

            val layoutInfo = listState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIdx }
            if (itemInfo != null) {
                val stepPx = (itemInfo.size.toFloat() + spacingPx).coerceAtLeast(1f)
                val scrollEdgeMargin = (itemInfo.size * 0.85f).coerceAtLeast(52f)
                val topEdge = itemInfo.offset + dragDeltaYState.floatValue
                val bottomEdge = topEdge + itemInfo.size
                val topTrigger = layoutInfo.viewportStartOffset + scrollEdgeMargin
                val bottomTrigger = layoutInfo.viewportEndOffset - scrollEdgeMargin
                val maxSpeedPx = (itemInfo.size * 0.34f).coerceIn(14f, 28f) * dtFactor

                val scrollRequested = when {
                    topEdge < topTrigger && listState.canScrollBackward -> {
                        val intensity = ((topTrigger - topEdge) / scrollEdgeMargin).coerceIn(0.4f, 1.6f)
                        -maxSpeedPx * intensity
                    }
                    bottomEdge > bottomTrigger && listState.canScrollForward -> {
                        val intensity = ((bottomEdge - bottomTrigger) / scrollEdgeMargin).coerceIn(0.4f, 1.6f)
                        maxSpeedPx * intensity
                    }
                    else -> 0f
                }

                if (scrollRequested != 0f) {
                    val scrolled = listState.scrollBy(scrollRequested)
                    if (scrolled != 0f) {
                        dragDeltaYState.floatValue = applyReorderDragDelta(
                            stableKey = activeKey,
                            deltaY = scrolled,
                            currentDragDeltaY = dragDeltaYState.floatValue,
                            keyedTracks = tracks,
                            listState = listState,
                            fallbackStepPx = fallbackStepPx,
                            spacingPx = spacingPx,
                            onMoveItem = currentOnMoveItem
                        )
                    }
                } else if (
                    topEdge < layoutInfo.viewportStartOffset + itemInfo.size * 0.58f &&
                    !listState.canScrollBackward &&
                    activeIdx > 0 &&
                    dragDeltaYState.floatValue <= -stepPx * 0.47f
                ) {
                    currentOnMoveItem(activeIdx, activeIdx - 1)
                    dragDeltaYState.floatValue += stepPx
                } else if (
                    bottomEdge > layoutInfo.viewportEndOffset - itemInfo.size * 0.58f &&
                    !listState.canScrollForward &&
                    activeIdx < tracks.lastIndex &&
                    dragDeltaYState.floatValue >= stepPx * 0.47f
                ) {
                    currentOnMoveItem(activeIdx, activeIdx + 1)
                    dragDeltaYState.floatValue -= stepPx
                }
            } else {
                val firstVisible = listState.firstVisibleItemIndex
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: firstVisible
                val recoverySpeed = (fallbackStepPx * 0.34f).coerceIn(14f, 28f) * dtFactor
                val recoveryScroll = when {
                    activeIdx < firstVisible && listState.canScrollBackward -> -recoverySpeed
                    activeIdx > lastVisible && listState.canScrollForward -> recoverySpeed
                    else -> 0f
                }
                if (recoveryScroll != 0f) {
                    val scrolled = listState.scrollBy(recoveryScroll)
                    if (scrolled != 0f) {
                        dragDeltaYState.floatValue = applyReorderDragDelta(
                            stableKey = activeKey,
                            deltaY = scrolled,
                            currentDragDeltaY = dragDeltaYState.floatValue,
                            keyedTracks = tracks,
                            listState = listState,
                            fallbackStepPx = fallbackStepPx,
                            spacingPx = spacingPx,
                            onMoveItem = currentOnMoveItem
                        )
                    }
                }
            }
        }
    }
}

internal fun applyReorderDragDelta(
    stableKey: String,
    deltaY: Float,
    currentDragDeltaY: Float,
    keyedTracks: List<Pair<String, TrackEntity>>,
    listState: LazyListState,
    fallbackStepPx: Float,
    spacingPx: Float,
    onMoveItem: (Int, Int) -> Unit
): Float {
    var updatedDelta = currentDragDeltaY + deltaY
    var activeIdx = keyedTracks.indexOfFirst { it.first == stableKey }
    if (activeIdx < 0) return updatedDelta

    val visibleInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIdx }
    val stepPx = ((visibleInfo?.size?.toFloat() ?: fallbackStepPx) + spacingPx).coerceAtLeast(1f)
    val threshold = stepPx * 0.54f
    while (updatedDelta > threshold && activeIdx < keyedTracks.lastIndex) {
        onMoveItem(activeIdx, activeIdx + 1)
        activeIdx++
        updatedDelta -= stepPx
    }
    while (updatedDelta < -threshold && activeIdx > 0) {
        onMoveItem(activeIdx, activeIdx - 1)
        activeIdx--
        updatedDelta += stepPx
    }
    return updatedDelta
}
