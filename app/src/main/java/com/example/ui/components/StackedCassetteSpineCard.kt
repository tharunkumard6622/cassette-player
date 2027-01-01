package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.TrackEntity
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun StackedCassetteSpineCard(
    track: TrackEntity,
    stableKey: String,
    index: Int,
    isBeingDraggedToDeck: Boolean,
    onTapPlay: () -> Unit,
    onDeckDragStart: (Offset) -> Unit,
    onDeckDragMove: (Offset) -> Unit,
    onDeckDragEnd: () -> Unit,
    onDeckDragCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val horizontalInset = (index.coerceAtMost(4) * 3).dp
    val spineColor = Color(track.cassetteColorHex)
    val readableSpineAccent = contrastSafeAccent(spineColor, palette.isLight)
    val themeAccent = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var gripCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .onGloballyPositioned { cardCoords = it }
            .alpha(if (isBeingDraggedToDeck) 0.25f else 1f)
            .clip(RoundedCornerShape(DeckRadii.CardSmall))
            .background(
                when {
                    isBeingDraggedToDeck -> palette.surfaceRecessed
                    index == 0 -> palette.surfaceElevated
                    else -> palette.surface
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> themeAccent
                    index == 0 -> readableSpineAccent.copy(alpha = 0.55f)
                    else -> palette.borderHighlight.copy(alpha = 0.55f)
                },
                shape = RoundedCornerShape(DeckRadii.CardSmall)
            )
            .pointerInput(stableKey) {
                var currentRootOffset = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        val rootPos = cardCoords?.localToRoot(localOffset) ?: localOffset
                        currentRootOffset = rootPos
                        onDeckDragStart(rootPos)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentRootOffset += dragAmount
                        onDeckDragMove(currentRootOffset)
                    },
                    onDragEnd = onDeckDragEnd,
                    onDragCancel = onDeckDragCancel
                )
            }
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTapPlay
            )
            .padding(end = 2.dp)
            .height(52.dp)
            .testTag("stacked_cassette_$index"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(52.dp)
                .background(spineColor)
        )

        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 52.dp)
                .onGloballyPositioned { gripCoords = it }
                .pointerInput(stableKey) {
                    var currentRootOffset = Offset.Zero
                    detectDragGestures(
                        onDragStart = { localOffset ->
                            val rootPos = gripCoords?.localToRoot(localOffset) ?: localOffset
                            currentRootOffset = rootPos
                            onDeckDragStart(rootPos)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            currentRootOffset += dragAmount
                            onDeckDragMove(currentRootOffset)
                        },
                        onDragEnd = onDeckDragEnd,
                        onDragCancel = onDeckDragCancel
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.DragIndicatorRounded,
                contentDescription = "Drag ${track.title} to deck to play",
                tint = palette.inkMuted,
                modifier = Modifier.size(16.dp)
            )
        }

        Text(
            text = formatTrackIndex(index + 1),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
            color = readableSpineAccent
        )
        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = formatDurationMs(track.durationMs),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = palette.inkMuted
        )
        Spacer(modifier = Modifier.width(2.dp))

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onTapPlay)
                .testTag("play_stacked_cassette_$index"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == 0) themeAccent.copy(alpha = 0.16f)
                        else if (palette.isLight) palette.surfaceRecessed.copy(alpha = 0.80f)
                        else Color.White.copy(alpha = 0.06f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = if (index == 0) themeAccent else palette.inkPrimary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

internal fun formatTrackIndex(number: Int): String =
    if (number < 10) "0$number" else number.toString()
