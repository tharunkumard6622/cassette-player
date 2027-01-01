package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.TrackEntity
import com.example.ui.DeckTab
import com.example.ui.theme.AppIcons
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal val DockTintTopColor = Color(0xFF1F2228)
internal val DockTintBottomColor = Color(0xFF14161B)
internal val DockBlurRadius = 10.dp
internal const val DockTransparencyMultiplier = 0.50f
internal val DockRimWidth = 1.25.dp
internal const val DockRimAlpha = 0.52f

@Composable
fun TapeDeckBottomBar(
    selectedTab: DeckTab,
    onSelectTab: (DeckTab) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    miniTrack: TrackEntity? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onMiniBarClick: () -> Unit = {},
    showSearchButton: Boolean = false,
    hasSearchQuery: Boolean = false,
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val safeAccent = contrastSafeAccent(accentColor, palette.isLight)
    val nearbySecondary = if (nearby.secondary != Color.Unspecified) nearby.secondary else safeAccent
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dockShape = RoundedCornerShape(DeckRadii.Pill)
    val pillShape = RoundedCornerShape(DeckRadii.Pill)

    val tabs = DeckTab.entries
    val tabCount = tabs.size
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)

    var rowWidthPx by remember { mutableIntStateOf(0) }
    var isDraggingDock by remember { mutableStateOf(false) }
    var suppressClickUntilMs by remember { mutableStateOf(0L) }
    val pillIndexAnim = remember { Animatable(selectedTab.ordinal.toFloat()) }

    LaunchedEffect(selectedTab, isDraggingDock, reduceMotion) {
        if (!isDraggingDock) {
            val target = selectedTab.ordinal.toFloat()
            if (reduceMotion) {
                pillIndexAnim.snapTo(target)
            } else {
                pillIndexAnim.animateTo(
                    targetValue = target,
                    animationSpec = spring(
                        stiffness = Spring.StiffnessMediumLow,
                        dampingRatio = 0.76f
                    )
                )
            }
        }
    }

    val lensLiftScale by animateFloatAsState(
        targetValue = if (isDraggingDock && !reduceMotion) 1.08f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.70f),
        label = "liquidLensLift"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (miniTrack != null) {
            MiniCassetteBar(
                track = miniTrack,
                isPlaying = isPlaying,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext,
                onClick = onMiniBarClick,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .snowCapOverlay(
                        cornerRadius = DeckRadii.Card,
                        driftHeight = 7.dp,
                        insetHorizontal = 12.dp,
                        seed = 2
                    )
            )
        }

        // iPhone Duo-style floating capsule dock paired with a detached circular search orb
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedBackdropSurface(
                modifier = Modifier
                    .weight(1f)
                    .snowCapOverlay(
                        cornerRadius = DeckRadii.Pill,
                        driftHeight = 8.dp,
                        insetHorizontal = 18.dp,
                        seed = 3
                    )
                    .shadow(
                        elevation = 6.dp,
                        shape = dockShape,
                        ambientColor = Color.Black.copy(alpha = if (palette.isLight) 0.08f else 0.22f),
                        spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.10f else 0.28f)
                    ),
                shape = dockShape,
                blurRadius = DockBlurRadius,
                tintTopColor = DockTintTopColor,
                tintBottomColor = DockTintBottomColor,
                tintAlpha = if (palette.isLight) 0.62f else 0.42f,
                borderColor = safeAccent.copy(alpha = DockRimAlpha),
                borderWidth = DockRimWidth,
                nearbyRimPrimary = safeAccent,
                nearbyRimSecondary = nearbySecondary,
                transparencyMultiplier = DockTransparencyMultiplier
            ) {
                val slotGapPx = with(density) { 2.dp.toPx() }
                val slotWidthPx = if (rowWidthPx > 0) {
                    ((rowWidthPx - slotGapPx * (tabCount - 1)) / tabCount.toFloat()).coerceAtLeast(1f)
                } else {
                    1f
                }
                val currentSlotWidthPx by rememberUpdatedState(slotWidthPx)
                val currentSlotStepPx by rememberUpdatedState(slotWidthPx + slotGapPx)

                val lensFillBrush = rememberDockLensFillBrush(safeAccent, nearbySecondary, palette.isLight)
                val lensRimBrush = rememberDockLensRimBrush(safeAccent, nearbySecondary, palette.isLight)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                        .onSizeChanged { rowWidthPx = it.width }
                    .pointerInput(tabCount, reduceMotion) {
                        val velocityTracker = VelocityTracker()
                        fun xToTabFraction(posX: Float): Float {
                            val halfSlot = currentSlotWidthPx * 0.5f
                            val step = currentSlotStepPx.coerceAtLeast(1f)
                            return ((posX - halfSlot) / step).coerceIn(0f, (tabCount - 1).toFloat())
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (rowWidthPx <= 0) return@awaitEachGesture
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)
                            val startTab = currentSelectedTab.ordinal

                            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                                isDraggingDock = true
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                            }

                            if (drag != null) {
                                val initialFrac = xToTabFraction(drag.position.x)

                                coroutineScope.launch {
                                    pillIndexAnim.snapTo(initialFrac)
                                }

                                try {
                                    val completed = horizontalDrag(drag.id) { change ->
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val targetFrac = xToTabFraction(change.position.x)
                                        coroutineScope.launch {
                                            pillIndexAnim.snapTo(targetFrac)
                                        }
                                    }

                                    val vx = if (completed) velocityTracker.calculateVelocity().x else 0f
                                    val baseIdx = pillIndexAnim.value.roundToInt().coerceIn(0, tabCount - 1)
                                    val finalIdx = when {
                                        baseIdx == startTab && vx > 420f ->
                                            (startTab + 1).coerceAtMost(tabCount - 1)
                                        baseIdx == startTab && vx < -420f ->
                                            (startTab - 1).coerceAtLeast(0)
                                        else -> baseIdx
                                    }
                                    val targetTab = tabs[finalIdx]
                                    if (targetTab != currentSelectedTab) {
                                        currentOnSelectTab(targetTab)
                                    }
                                } finally {
                                    suppressClickUntilMs = android.os.SystemClock.uptimeMillis() + 140L
                                    isDraggingDock = false
                                }
                            }
                        }
                    }
            ) {
                // Continuous sliding & stretching Liquid Glass lens pill behind the dock tabs
                if (rowWidthPx > 0) {
                    val slotWidthDp = with(density) { slotWidthPx.toDp() }
                    Box(
                        modifier = Modifier
                            .width(slotWidthDp)
                            .fillMaxHeight()
                            .graphicsLayer {
                                translationX = pillIndexAnim.value * (slotWidthPx + slotGapPx)
                                scaleX = lensLiftScale
                                scaleY = lensLiftScale
                            }
                            .clip(pillShape)
                            .background(lensFillBrush)
                            .border(width = 1.25.dp, brush = lensRimBrush, shape = pillShape)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = selectedTab == tab
                        val proximity = (1f - abs(pillIndexAnim.value - index)).coerceIn(0f, 1f)
                        val isHighlighted = proximity > 0.5f || (isSelected && !isDraggingDock)
                        val labelText = stringResource(tab.labelRes())

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .minimumInteractiveComponentSize()
                                .clip(pillShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = safeAccent),
                                    onClick = {
                                        if (!isDraggingDock &&
                                            android.os.SystemClock.uptimeMillis() > suppressClickUntilMs
                                        ) {
                                            onSelectTab(tab)
                                        }
                                    }
                                )
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                }
                                .testTag("nav_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            DockTabItemContent(
                                tab = tab,
                                labelText = labelText,
                                isHighlighted = isHighlighted,
                                proximity = proximity,
                                safeAccent = safeAccent,
                                reduceMotion = reduceMotion
                            )
                        }
                    }
                }
            }
            }

            DockSearchOrb(
                visible = showSearchButton,
                orbSize = 62.dp,
                safeAccent = safeAccent,
                nearbySecondary = nearbySecondary,
                hasSearchQuery = hasSearchQuery,
                onSearchClick = onSearchClick,
                reduceMotion = reduceMotion
            )
        }
    }
}

@Composable
internal fun rememberDockLensFillBrush(
    safeAccent: Color,
    nearbySecondary: Color,
    isLight: Boolean
): Brush = remember(safeAccent, nearbySecondary, isLight) {
    if (isLight) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.21f),
            0.45f to lerp(Color.White, safeAccent, 0.20f).copy(alpha = 0.12f),
            1.0f to nearbySecondary.copy(alpha = 0.07f)
        )
    } else {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.08f),
            0.42f to lerp(Color.White, safeAccent, 0.32f).copy(alpha = 0.05f),
            1.0f to nearbySecondary.copy(alpha = 0.035f)
        )
    }
}

@Composable
internal fun rememberDockLensRimBrush(
    safeAccent: Color,
    nearbySecondary: Color,
    isLight: Boolean
): Brush = remember(safeAccent, nearbySecondary, isLight) {
    Brush.linearGradient(
        0.00f to Color.White.copy(alpha = if (isLight) 1.0f else 0.88f),
        0.30f to safeAccent.copy(alpha = 0.78f),
        0.72f to lerp(Color.White, nearbySecondary, 0.55f).copy(alpha = if (isLight) 0.80f else 0.62f),
        1.00f to Color.White.copy(alpha = if (isLight) 0.86f else 0.54f)
    )
}

@Composable
internal fun DockTabItemContent(
    tab: DeckTab,
    labelText: String,
    isHighlighted: Boolean,
    proximity: Float,
    safeAccent: Color,
    reduceMotion: Boolean
) {
    val palette = deckPalette
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .graphicsLayer {
                val s = if (reduceMotion) 1f else 1f + 0.08f * proximity
                scaleX = s
                scaleY = s
            }
    ) {
        Icon(
            imageVector = tab.icon(isHighlighted),
            contentDescription = labelText,
            tint = if (isHighlighted) safeAccent else palette.inkMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = labelText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (isHighlighted) palette.inkPrimary else palette.inkSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DockSearchOrb(
    visible: Boolean,
    orbSize: Dp,
    safeAccent: Color,
    nearbySecondary: Color,
    hasSearchQuery: Boolean,
    onSearchClick: () -> Unit,
    reduceMotion: Boolean
) {
    val palette = deckPalette
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(DeckMotionSpec.TabSwitchMs, easing = DeckMotionSpec.StandardEasing)) +
                scaleIn(
                    initialScale = 0.85f,
                    animationSpec = tween(DeckMotionSpec.TabSwitchMs, easing = DeckMotionSpec.StandardEasing)
                )
        },
        exit = if (reduceMotion) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing)) +
                scaleOut(
                    targetScale = 0.85f,
                    animationSpec = tween(DeckMotionSpec.TabExitMs, easing = DeckMotionSpec.StandardEasing)
                )
        }
    ) {
        FrostedBackdropSurface(
            shape = CircleShape,
            blurRadius = DockBlurRadius,
            tintTopColor = DockTintTopColor,
            tintBottomColor = DockTintBottomColor,
            tintAlpha = if (palette.isLight) 0.62f else 0.42f,
            borderColor = safeAccent.copy(alpha = DockRimAlpha),
            borderWidth = DockRimWidth,
            nearbyRimPrimary = safeAccent,
            nearbyRimSecondary = nearbySecondary,
            transparencyMultiplier = DockTransparencyMultiplier,
            modifier = Modifier
                .size(orbSize)
                .minimumInteractiveComponentSize()
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (palette.isLight) 0.08f else 0.22f),
                    spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.10f else 0.28f)
                )
                .clickable(onClick = onSearchClick)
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
                if (hasSearchQuery) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(13.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(safeAccent)
                    )
                }
            }
        }
    }
}

@Composable
fun MiniCassetteBar(
    track: TrackEntity,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val spineColor = Color(track.cassetteColorHex)
    val nearbySecondary = if (nearby.secondary != Color.Unspecified) nearby.secondary else spineColor
    FrostedBackdropSurface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("mini_cassette_bar"),
        shape = RoundedCornerShape(DeckRadii.Panel),
        blurRadius = 24.dp,
        tintTopColor = palette.surfaceElevated,
        tintBottomColor = palette.surface,
        tintAlpha = if (palette.isLight) 0.56f else 0.38f,
        borderColor = spineColor.copy(alpha = 0.48f),
        borderWidth = 1.dp,
        nearbyRimPrimary = spineColor,
        nearbyRimSecondary = nearbySecondary
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(52.dp)
                    .background(spineColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (isPlaying) AppIcons.PauseRounded else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = palette.inkPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
            IconButton(onClick = onSkipNext) {
                Icon(
                    imageVector = AppIcons.SkipNextRounded,
                    contentDescription = "Next track",
                    tint = palette.inkSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

internal fun DeckTab.icon(selected: Boolean) = when (this) {
    DeckTab.DECK -> if (selected) AppIcons.RadioFilled else AppIcons.RadioOutlined
    DeckTab.TAPES -> if (selected) AppIcons.AlbumFilled else AppIcons.AlbumOutlined
    DeckTab.MIXTAPES -> if (selected) AppIcons.LibraryMusicFilled else AppIcons.LibraryMusicOutlined
    DeckTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}

internal fun DeckTab.labelRes() = when (this) {
    DeckTab.DECK -> R.string.nav_deck
    DeckTab.TAPES -> R.string.nav_tapes
    DeckTab.MIXTAPES -> R.string.nav_mixtapes
    DeckTab.SETTINGS -> R.string.nav_settings
}
