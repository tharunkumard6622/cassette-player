package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.TrackEntity
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette

@Composable
fun DeckSearchFloatingOverlay(
    isExpanded: Boolean,
    deckSearchQuery: String,
    tracksToDisplay: List<TrackEntity>,
    ambientColor: Color,
    onOpenSearch: () -> Unit,
    onCollapseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onPlayResult: (TrackEntity) -> Unit,
    onEnqueueResult: (TrackEntity) -> Unit,
    showCollapsedButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val safeAccent = contrastSafeAccent(ambientColor, palette.isLight)
    val nearbySecondary = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeAccent

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    val scrimEnter = if (reduceMotion) EnterTransition.None else fadeIn(tween(DeckMotionSpec.TabSwitchMs, easing = DeckMotionSpec.StandardEasing))
    val scrimExit = if (reduceMotion) ExitTransition.None else fadeOut(tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing))
    val fabEnter = if (reduceMotion) EnterTransition.None else (fadeIn(tween(DeckMotionSpec.TabSwitchMs, easing = DeckMotionSpec.StandardEasing)) + scaleIn(initialScale = 0.88f, animationSpec = tween(DeckMotionSpec.TabSwitchMs, easing = DeckMotionSpec.StandardEasing)))
    val fabExit = if (reduceMotion) ExitTransition.None else (fadeOut(tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing)) + scaleOut(targetScale = 0.88f, animationSpec = tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing)))
    val panelEnter = if (reduceMotion) EnterTransition.None else (fadeIn(tween(DeckMotionSpec.TabSwitchMs, easing = DeckMotionSpec.StandardEasing)) + slideInVertically(animationSpec = tween(DeckMotionSpec.CassetteInsertMs, easing = DeckMotionSpec.StandardEasing), initialOffsetY = { -it / 5 }))
    val panelExit = if (reduceMotion) ExitTransition.None else (fadeOut(tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing)) + slideOutVertically(animationSpec = tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing), targetOffsetY = { -it / 5 }))

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = isExpanded,
            enter = scrimEnter,
            exit = scrimExit
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (palette.isLight) 0.20f else 0.34f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        onCollapseSearch()
                    }
            )
        }

        AnimatedVisibility(
            visible = showCollapsedButton && !isExpanded,
            enter = fabEnter,
            exit = fabExit,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            FrostedBackdropSurface(
                shape = CircleShape,
                blurRadius = 10.dp,
                tintTopColor = Color(0xFF1F2228),
                tintBottomColor = Color(0xFF14161B),
                tintAlpha = if (palette.isLight) 0.62f else 0.42f,
                borderColor = safeAccent.copy(alpha = 0.52f),
                borderWidth = 1.25.dp,
                nearbyRimPrimary = safeAccent,
                nearbyRimSecondary = nearbySecondary,
                transparencyMultiplier = 0.50f,
                modifier = Modifier
                    .size(52.dp)
                    .minimumInteractiveComponentSize()
                    .shadow(
                        elevation = 6.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (palette.isLight) 0.08f else 0.22f),
                        spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.10f else 0.28f)
                    )
                    .clickable {
                        onOpenSearch()
                    }
                    .testTag("deck_search_button")
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search tapes",
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                    if (deckSearchQuery.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(11.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(safeAccent)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = panelEnter,
            exit = panelExit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                // Search bar at the top
                FrostedBackdropSurface(
                    shape = RoundedCornerShape(DeckRadii.Panel),
                    blurRadius = 28.dp,
                    tintTopColor = palette.surfaceElevated,
                    tintBottomColor = palette.surfaceRecessed,
                    tintAlpha = if (palette.isLight) 0.58f else 0.40f,
                    borderColor = safeAccent.copy(alpha = 0.72f),
                    borderWidth = 1.25.dp,
                    nearbyRimPrimary = safeAccent,
                    nearbyRimSecondary = nearbySecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(DeckRadii.Panel)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 8.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = safeAccent,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = deckSearchQuery,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.inkPrimary),
                                cursorBrush = SolidColor(safeAccent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (deckSearchQuery.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.search_tapes_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (palette.isLight) palette.inkSecondary else Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("deck_search_input")
                            )
                        }
                        IconButton(
                            onClick = {
                                if (deckSearchQuery.isNotEmpty()) {
                                    onQueryChange("")
                                }
                                onCollapseSearch()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("deck_search_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close search",
                                tint = palette.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Search suggestions dropdown directly below the search bar
                FrostedBackdropSurface(
                    shape = RoundedCornerShape(DeckRadii.Panel),
                    blurRadius = 28.dp,
                    tintTopColor = palette.surfaceElevated,
                    tintBottomColor = palette.surface,
                    tintAlpha = if (palette.isLight) 0.56f else 0.40f,
                    borderColor = safeAccent.copy(alpha = 0.42f),
                    borderWidth = 1.dp,
                    nearbyRimPrimary = safeAccent,
                    nearbyRimSecondary = nearbySecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(DeckRadii.Panel)
                        )
                ) {
                    Box(modifier = Modifier.padding(8.dp)) {
                        if (tracksToDisplay.isEmpty()) {
                            Text(
                                text = "No matching tapes in offline archive",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .testTag("deck_search_results_list"),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(tracksToDisplay, key = { it.id }) { result ->
                                    val spineColor = Color(result.cassetteColorHex)
                                    val readableSpineAccent = contrastSafeAccent(spineColor, palette.isLight)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .frostedPanelSurface(
                                                shape = RoundedCornerShape(DeckRadii.CardSmall),
                                                topColor = palette.surfaceElevated,
                                                bottomColor = palette.surface,
                                                alpha = 0.44f,
                                                borderColor = spineColor.copy(alpha = 0.36f),
                                                nearbyPrimaryColor = spineColor,
                                                nearbySecondaryColor = safeAccent
                                            )
                                            .clickable {
                                                onPlayResult(result)
                                            }
                                            .testTag("deck_search_result_${result.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(8.dp)
                                                .height(48.dp)
                                                .background(spineColor.copy(alpha = 0.93f))
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = result.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                                                color = palette.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${result.artist} • ${formatDurationMs(result.durationMs)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                                color = palette.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                onEnqueueResult(result)
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.QueueMusicRounded,
                                                contentDescription = "Queue ${result.title} next",
                                                tint = palette.inkSecondary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                onPlayResult(result)
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play ${result.title}",
                                                tint = readableSpineAccent,
                                                modifier = Modifier.size(19.dp)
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
    }
}
