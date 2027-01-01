package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.dp
import com.example.ui.DeckTab
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating vertical Liquid Glass capsule dock for landscape and wide-screen layouts,
 * matching the portrait iPhone Duo-style dock with a vertically swipeable rim-lit lens pill
 * and a detached circular search orb positioned directly underneath.
 */
@Composable
fun TapeDeckNavRail(
    selectedTab: DeckTab,
    onSelectTab: (DeckTab) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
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

    var columnHeightPx by remember { mutableIntStateOf(0) }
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
        targetValue = if (isDraggingDock && !reduceMotion) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.70f),
        label = "verticalLiquidLensLift"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
                )
            )
            .padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        val dockGap = 10.dp
        val innerPad = 5.dp
        val slotGap = 2.dp
        val orbSize = if (maxHeight < 340.dp) 52.dp else 58.dp
        val availableForCapsule = (maxHeight - orbSize - dockGap - innerPad * 2 - slotGap * (tabCount - 1))
        val slotHeight = if (maxHeight < 340.dp) {
            (availableForCapsule / tabCount).coerceIn(48.dp, 58.dp)
        } else {
            58.dp
        }
        val capsuleHeight = slotHeight * tabCount + slotGap * (tabCount - 1) + innerPad * 2

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dockGap, Alignment.CenterVertically)
        ) {
            FrostedBackdropSurface(
                modifier = Modifier
                    .width(68.dp)
                    .height(capsuleHeight)
                    .snowCapOverlay(
                        cornerRadius = DeckRadii.Pill,
                        driftHeight = 8.dp,
                        insetHorizontal = 12.dp,
                        seed = 5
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
                val slotGapPx = with(density) { slotGap.toPx() }
                val slotHeightPx = if (columnHeightPx > 0) {
                    ((columnHeightPx - slotGapPx * (tabCount - 1)) / tabCount.toFloat()).coerceAtLeast(1f)
                } else {
                    1f
                }
                val currentSlotHeightPx by rememberUpdatedState(slotHeightPx)
                val currentSlotStepPx by rememberUpdatedState(slotHeightPx + slotGapPx)

                val lensFillBrush = rememberDockLensFillBrush(safeAccent, nearbySecondary, palette.isLight)
                val lensRimBrush = rememberDockLensRimBrush(safeAccent, nearbySecondary, palette.isLight)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPad)
                        .onSizeChanged { columnHeightPx = it.height }
                        .pointerInput(tabCount, reduceMotion) {
                            val velocityTracker = VelocityTracker()
                            fun yToTabFraction(posY: Float): Float {
                                val halfSlot = currentSlotHeightPx * 0.5f
                                val step = currentSlotStepPx.coerceAtLeast(1f)
                                return ((posY - halfSlot) / step).coerceIn(0f, (tabCount - 1).toFloat())
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (columnHeightPx <= 0) return@awaitEachGesture
                                velocityTracker.resetTracking()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)
                                val startTab = currentSelectedTab.ordinal

                                val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                    change.consume()
                                    isDraggingDock = true
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                }

                                if (drag != null) {
                                    val initialFrac = yToTabFraction(drag.position.y)
                                    coroutineScope.launch {
                                        pillIndexAnim.snapTo(initialFrac)
                                    }

                                    try {
                                        val completed = verticalDrag(drag.id) { change ->
                                            change.consume()
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            val targetFrac = yToTabFraction(change.position.y)
                                            coroutineScope.launch {
                                                pillIndexAnim.snapTo(targetFrac)
                                            }
                                        }

                                        val vy = if (completed) velocityTracker.calculateVelocity().y else 0f
                                        val baseIdx = pillIndexAnim.value.roundToInt().coerceIn(0, tabCount - 1)
                                        val finalIdx = when {
                                            baseIdx == startTab && vy > 420f ->
                                                (startTab + 1).coerceAtMost(tabCount - 1)
                                            baseIdx == startTab && vy < -420f ->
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
                    if (columnHeightPx > 0) {
                        val slotHeightDp = with(density) { slotHeightPx.toDp() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(slotHeightDp)
                                .graphicsLayer {
                                    translationY = pillIndexAnim.value * (slotHeightPx + slotGapPx)
                                    scaleX = lensLiftScale
                                    scaleY = lensLiftScale
                                }
                                .clip(pillShape)
                                .background(lensFillBrush)
                                .border(width = DockRimWidth, brush = lensRimBrush, shape = pillShape)
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(slotGap),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            val isSelected = selectedTab == tab
                            val proximity = (1f - abs(pillIndexAnim.value - index)).coerceIn(0f, 1f)
                            val isHighlighted = proximity > 0.5f || (isSelected && !isDraggingDock)
                            val labelText = stringResource(tab.labelRes())

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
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
                orbSize = orbSize,
                safeAccent = safeAccent,
                nearbySecondary = nearbySecondary,
                hasSearchQuery = hasSearchQuery,
                onSearchClick = onSearchClick,
                reduceMotion = reduceMotion
            )
        }
    }
}
