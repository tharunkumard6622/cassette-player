package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.DeckSettings
import com.example.data.db.TrackEntity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.example.playback.PlaybackProgress
import com.example.playback.PlaybackUiState
import com.example.playback.TapeMotorBus
import com.example.playback.TransportScrubMode
import com.example.playback.TransportScrubState
import com.example.playback.computeCassetteWhirRate
import com.example.playback.rememberCassetteTransportSfx
import com.example.ui.components.CassetteDeckVisual
import com.example.ui.components.CassetteQueueStack
import com.example.ui.components.CassetteWaveOverlay
import com.example.ui.components.DeckScrubberWithSleepTimer
import com.example.ui.components.LocalNearbyGlassColors
import com.example.ui.components.TransportControls
import com.example.ui.components.audioReactiveDeckBackdrop
import com.example.ui.components.formatDurationMs
import com.example.ui.components.frostedPanelSurface
import com.example.ui.components.rememberAudioGlowState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.DeckSpacing
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import com.example.ui.theme.vibrantizeColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun DeckScreen(
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    settings: DeckSettings,
    systemVolume: Float = settings.playbackVolume,
    isSystemMuted: Boolean = settings.isMuted,
    showNotificationBanner: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onDismissPlaybackError: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit = {},
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onToggleKeepScreenOn: () -> Unit = {},
    onSelectStackedTrack: (TrackEntity) -> Unit,
    onManageQueueClick: (Boolean) -> Unit,
    onChangeColorClick: (TrackEntity) -> Unit,
    onEditLabelClick: (TrackEntity) -> Unit = onChangeColorClick,
    allTracks: List<TrackEntity> = emptyList(),
    onPlayLibraryTrack: (TrackEntity) -> Unit = {},
    onEnqueueNext: (TrackEntity) -> Unit = {},
    onAddToQueue: (TrackEntity) -> Unit = {},
    onAddToPlaylist: (TrackEntity) -> Unit = {},
    bottomContentPadding: Dp = 16.dp,
    endContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val transportSfx = rememberCassetteTransportSfx(isMuted = isSystemMuted)

    val activeTrack = playbackState.currentTrack
    val targetColor = Color(activeTrack?.cassetteColorHex ?: CassetteFinishes.Amber.colorHex)
    val ambientColor by animateColorAsState(
        targetValue = vibrantizeColor(targetColor),
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.AmbientGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "deckAmbientColor"
    )
    val safeAccent = contrastSafeAccent(ambientColor, palette.isLight)
    val audioGlowState = rememberAudioGlowState(
        isPlaying = playbackState.isPlaying,
        volumeFraction = systemVolume,
        isMuted = isSystemMuted
    )
    val glowSecondaryColor = if (nearby.secondary != Color.Unspecified) {
        nearby.secondary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val glowTertiaryColor = if (nearby.tertiary != Color.Unspecified) {
        nearby.tertiary
    } else {
        glowSecondaryColor
    }

    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var deckBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var draggedTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var isHoveringDeck by remember { mutableStateOf(false) }
    var scrubState by remember { mutableStateOf(TransportScrubState()) }
    var holdDirection by remember { mutableIntStateOf(0) }
    var burstJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            TapeMotorBus.reset()
        }
    }

    // Continuous mechanical audio + accelerating seek loop while holding Prev (REW) or Next (FF)
    LaunchedEffect(holdDirection) {
        val dir = holdDirection
        if (dir == 0) return@LaunchedEffect
        val isRewind = dir < 0
        val sign = dir.toLong()
        var elapsedHoldMs = 0L
        while (true) {
            val speedRamp = (1.28f + (elapsedHoldMs / 1800f) * 0.50f).coerceIn(1.28f, 1.78f)
            val stepMs = if (elapsedHoldMs > 900L) 2600L else 1500L
            scrubState = scrubState.copy(speedMultiplier = speedRamp)
            transportSfx.updateWhir(
                rate = computeCassetteWhirRate(speedRamp, isRewind = isRewind),
                volume = 0.36f
            )
            TapeMotorBus.applyTransportSeekFilter(
                active = true,
                isRewind = isRewind,
                speedMultiplier = speedRamp
            )
            onSeekBy(sign * stepMs)
            delay(135L)
            elapsedHoldMs += 135L
        }
    }

    val handleScrubStart: (Float) -> Unit = { fraction ->
        burstJob?.cancel()
        holdDirection = 0
        scrubState = TransportScrubState(
            mode = TransportScrubMode.SCRUB,
            direction = 0,
            speedMultiplier = 0.55f,
            previewFraction = fraction
        )
        transportSfx.startEngageAndWhir(
            rate = 0.90f,
            whirVolume = 0.20f,
            clickVolume = 0.38f
        )
        TapeMotorBus.applyTransportSeekFilter(
            active = true,
            isRewind = false,
            speedMultiplier = 0.65f
        )
    }
    val handleScrubUpdate: (Float, Int, Float) -> Unit = { fraction, direction, speed ->
        scrubState = TransportScrubState(
            mode = TransportScrubMode.SCRUB,
            direction = direction,
            speedMultiplier = speed,
            previewFraction = fraction
        )
        val whirVol = if (direction == 0) 0.10f else (0.20f + (speed - 0.5f).coerceAtLeast(0f) * 0.16f)
        transportSfx.updateWhir(
            rate = computeCassetteWhirRate(speed, isRewind = direction < 0),
            volume = whirVol
        )
        TapeMotorBus.applyTransportSeekFilter(
            active = true,
            isRewind = direction < 0,
            speedMultiplier = speed
        )
    }
    val handleScrubEnd: () -> Unit = {
        holdDirection = 0
        scrubState = TransportScrubState()
        TapeMotorBus.reset()
        transportSfx.stopWithLatch(clickVolume = 0.38f, coastDownMs = 200L)
    }
    val handleQuickSeekBurst: (Boolean) -> Unit = { isRewind ->
        burstJob?.cancel()
        holdDirection = 0
        scrubState = TransportScrubState(
            mode = if (isRewind) TransportScrubMode.REWIND else TransportScrubMode.FAST_FORWARD,
            direction = if (isRewind) -1 else 1,
            speedMultiplier = 1.45f
        )
        transportSfx.startEngageAndWhir(
            rate = computeCassetteWhirRate(1.45f, isRewind = isRewind),
            whirVolume = 0.30f,
            clickVolume = 0.36f
        )
        TapeMotorBus.applyTransportSeekFilter(
            active = true,
            isRewind = isRewind,
            speedMultiplier = 1.45f
        )
        burstJob = scope.launch {
            delay(360L)
            if (holdDirection == 0 &&
                (scrubState.mode == TransportScrubMode.REWIND || scrubState.mode == TransportScrubMode.FAST_FORWARD)
            ) {
                scrubState = TransportScrubState()
                TapeMotorBus.reset()
                transportSfx.stopWithLatch(clickVolume = 0.30f, coastDownMs = 220L)
            }
        }
    }
    val handleHoldStart: (Boolean) -> Unit = { isRewind ->
        burstJob?.cancel()
        holdDirection = if (isRewind) -1 else 1
        scrubState = TransportScrubState(
            mode = if (isRewind) TransportScrubMode.REWIND else TransportScrubMode.FAST_FORWARD,
            direction = if (isRewind) -1 else 1,
            speedMultiplier = 1.28f
        )
        transportSfx.startEngageAndWhir(
            rate = computeCassetteWhirRate(1.28f, isRewind = isRewind),
            whirVolume = 0.34f,
            clickVolume = 0.42f
        )
        TapeMotorBus.applyTransportSeekFilter(
            active = true,
            isRewind = isRewind,
            speedMultiplier = 1.28f
        )
    }
    val handleHoldEnd: () -> Unit = {
        holdDirection = 0
        scrubState = TransportScrubState()
        TapeMotorBus.reset()
        transportSfx.stopWithLatch(clickVolume = 0.42f, coastDownMs = 260L)
    }

    fun updateHoverState(pointerRoot: Offset) {
        dragPointerRoot = pointerRoot
        isHoveringDeck = deckBoundsInRoot?.inflate(24f)?.contains(pointerRoot) == true
    }

    val visualFadeMs = if (settings.fadeEnabled) {
        (settings.fadeDurationSec * 360f).roundToInt().coerceIn(480, 950)
    } else {
        480
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it },
        contentAlignment = Alignment.TopCenter
    ) {
        val isCompactPhone = maxWidth < 360.dp || maxHeight < 640.dp
        val isWideLayout = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 560.dp)
        val horizontalPad = if (isCompactPhone) DeckSpacing.ScreenHorizontalCompact else DeckSpacing.ScreenHorizontal
        val verticalGap = if (isCompactPhone) 10.dp else DeckSpacing.SectionGap
        val knobSize = if (maxWidth < 360.dp) 80.dp else 96.dp

        Box(
            modifier = Modifier
                .matchParentSize()
                .audioReactiveDeckBackdrop(
                    primaryColor = ambientColor,
                    secondaryColor = glowSecondaryColor,
                    tertiaryColor = glowTertiaryColor,
                    glowState = audioGlowState,
                    isWideLayout = isWideLayout
                )
        )

        val deckRectInRootBox = remember(deckBoundsInRoot, rootCoords) {
            val bounds = deckBoundsInRoot
            val containerCoords = rootCoords
            if (bounds != null && containerCoords != null && containerCoords.isAttached) {
                val origin = containerCoords.positionInRoot()
                bounds.translate(-origin.x, -origin.y)
            } else {
                null
            }
        }

        CassetteWaveOverlay(
            trackId = activeTrack?.id,
            cassetteColor = targetColor,
            originRectInOverlay = deckRectInRootBox,
            modifier = Modifier.zIndex(20f)
        )

        val queueStack: @Composable (Boolean, Modifier, ScrollState?) -> Unit = { fillHeight, stackMod, parentScroll ->
            CassetteQueueStack(
                upcomingTracks = playbackState.upcomingTracks,
                draggedTrackId = draggedTrack?.id,
                fillAvailableHeight = fillHeight,
                parentScrollState = parentScroll,
                onSelectStackedTrack = onSelectStackedTrack,
                onManageQueueClick = onManageQueueClick,
                onCassetteDragStart = { track, rootOffset ->
                    draggedTrack = track
                    updateHoverState(rootOffset)
                },
                onCassetteDragMove = { rootOffset -> updateHoverState(rootOffset) },
                onCassetteDragEnd = {
                    val droppedTrack = draggedTrack
                    val shouldPlay = isHoveringDeck && droppedTrack != null
                    draggedTrack = null
                    isHoveringDeck = false
                    if (shouldPlay && droppedTrack != null) {
                        onSelectStackedTrack(droppedTrack)
                    }
                },
                onCassetteDragCancel = {
                    draggedTrack = null
                    isHoveringDeck = false
                },
                modifier = stackMod
            )
        }

        if (isWideLayout) {
            val wideKnobSize = if (maxHeight < 460.dp) 80.dp else knobSize
            val wideScrubberGap = if (maxHeight < 460.dp) 6.dp else 10.dp
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 18.dp,
                        top = 10.dp,
                        end = 18.dp + endContentPadding,
                        bottom = bottomContentPadding
                    ),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.04f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState(), enabled = draggedTrack == null),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    playbackState.errorMessage?.let { err ->
                        OfflinePlaybackErrorBanner(err, onDismissPlaybackError)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (showNotificationBanner) {
                        NotificationPermissionBanner(onRequestNotificationPermission)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    CassetteDeckVisual(
                        track = activeTrack,
                        isPlaying = playbackState.isPlaying,
                        progressFlow = progressFlow,
                        isDraggingCassette = draggedTrack != null,
                        isDropTargetHovered = isHoveringDeck,
                        scrubState = scrubState,
                        fadeDurationMs = visualFadeMs,
                        onChangeColorClick = { activeTrack?.let(onChangeColorClick) },
                        onEditLabelClick = { activeTrack?.let(onEditLabelClick) },
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .onGloballyPositioned { deckBoundsInRoot = it.boundsInRoot() }
                            .testTag("hero_cassette_deck")
                    )
                    Spacer(modifier = Modifier.height(wideScrubberGap))
                    DeckScrubberWithSleepTimer(
                        progressFlow = progressFlow,
                        sleepTimer = playbackState.sleepTimer,
                        keepScreenOn = settings.keepScreenOn,
                        accentColor = ambientColor,
                        onSeekTo = onSeekTo,
                        onSleepTimerClick = onSleepTimerClick,
                        onToggleKeepScreenOn = onToggleKeepScreenOn,
                        onScrubStart = handleScrubStart,
                        onScrubUpdate = handleScrubUpdate,
                        onScrubEnd = handleScrubEnd,
                        onQuickSeekBurst = handleQuickSeekBurst,
                        modifier = Modifier.widthIn(max = 420.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.96f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TransportControls(
                        isPlaying = playbackState.isPlaying,
                        progressFlow = progressFlow,
                        repeatMode = playbackState.repeatMode,
                        shuffleEnabled = playbackState.shuffleEnabled,
                        sleepTimer = playbackState.sleepTimer,
                        keepScreenOn = settings.keepScreenOn,
                        playbackVolume = systemVolume,
                        isMuted = isSystemMuted,
                        accentColor = ambientColor,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                        onSeekTo = onSeekTo,
                        onCycleRepeat = onCycleRepeat,
                        onToggleShuffle = onToggleShuffle,
                        onSleepTimerClick = onSleepTimerClick,
                        onToggleKeepScreenOn = onToggleKeepScreenOn,
                        onVolumeChange = onVolumeChange,
                        onToggleMute = onToggleMute,
                        onScrubStart = handleScrubStart,
                        onScrubUpdate = handleScrubUpdate,
                        onScrubEnd = handleScrubEnd,
                        onQuickSeekBurst = handleQuickSeekBurst,
                        onRewindHoldStart = { handleHoldStart(true) },
                        onRewindHoldEnd = handleHoldEnd,
                        onFastForwardHoldStart = { handleHoldStart(false) },
                        onFastForwardHoldEnd = handleHoldEnd,
                        knobSize = wideKnobSize,
                        showScrubber = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    queueStack(true, Modifier.weight(1f), null)
                }
            }
        } else {
            val portraitScrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(portraitScrollState, enabled = draggedTrack == null)
                    .padding(
                        start = horizontalPad,
                        top = if (isCompactPhone) 10.dp else 14.dp,
                        end = horizontalPad + endContentPadding,
                        bottom = bottomContentPadding
                    ),
                verticalArrangement = Arrangement.spacedBy(verticalGap)
            ) {
                playbackState.errorMessage?.let { err ->
                    OfflinePlaybackErrorBanner(err, onDismissPlaybackError)
                }
                if (showNotificationBanner) {
                    NotificationPermissionBanner(onRequestNotificationPermission)
                }
                CassetteDeckVisual(
                    track = activeTrack,
                    isPlaying = playbackState.isPlaying,
                    progressFlow = progressFlow,
                    isDraggingCassette = draggedTrack != null,
                    isDropTargetHovered = isHoveringDeck,
                    scrubState = scrubState,
                    fadeDurationMs = visualFadeMs,
                    onChangeColorClick = { activeTrack?.let(onChangeColorClick) },
                    onEditLabelClick = { activeTrack?.let(onEditLabelClick) },
                    modifier = Modifier
                        .onGloballyPositioned { deckBoundsInRoot = it.boundsInRoot() }
                        .testTag("hero_cassette_deck")
                )
                TransportControls(
                    isPlaying = playbackState.isPlaying,
                    progressFlow = progressFlow,
                    repeatMode = playbackState.repeatMode,
                    shuffleEnabled = playbackState.shuffleEnabled,
                    sleepTimer = playbackState.sleepTimer,
                    keepScreenOn = settings.keepScreenOn,
                    playbackVolume = systemVolume,
                    isMuted = isSystemMuted,
                    accentColor = ambientColor,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipPrevious = onSkipPrevious,
                    onSkipNext = onSkipNext,
                    onSeekTo = onSeekTo,
                    onCycleRepeat = onCycleRepeat,
                    onToggleShuffle = onToggleShuffle,
                    onSleepTimerClick = onSleepTimerClick,
                    onToggleKeepScreenOn = onToggleKeepScreenOn,
                    onVolumeChange = onVolumeChange,
                    onToggleMute = onToggleMute,
                    onScrubStart = handleScrubStart,
                    onScrubUpdate = handleScrubUpdate,
                    onScrubEnd = handleScrubEnd,
                    onQuickSeekBurst = handleQuickSeekBurst,
                    onRewindHoldStart = { handleHoldStart(true) },
                    onRewindHoldEnd = handleHoldEnd,
                    onFastForwardHoldStart = { handleHoldStart(false) },
                    onFastForwardHoldEnd = handleHoldEnd,
                    knobSize = knobSize
                )
                queueStack(false, Modifier, portraitScrollState)
            }
        }

        val currentDragged = draggedTrack
        val containerCoords = rootCoords
        if (currentDragged != null && containerCoords != null) {
            val localPos = dragPointerRoot - containerCoords.positionInRoot()
            val cardWidthPx = with(density) { 260.dp.toPx() }
            val cardHeightPx = with(density) { 64.dp.toPx() }
            val spineColor = Color(currentDragged.cassetteColorHex)

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(100f)
                    .offset {
                        IntOffset(
                            x = (localPos.x - cardWidthPx / 2f).roundToInt(),
                            y = (localPos.y - cardHeightPx * 0.75f).roundToInt()
                        )
                    }
                    .rotate(if (isHoveringDeck) 0f else -2.5f)
                    .width(260.dp)
                    .height(64.dp)
                    .shadow(14.dp, RoundedCornerShape(DeckRadii.Card))
                    .frostedPanelSurface(
                        shape = RoundedCornerShape(DeckRadii.Card),
                        topColor = palette.surfaceElevated,
                        bottomColor = palette.surface,
                        alpha = 0.72f,
                        borderColor = if (isHoveringDeck) safeAccent else spineColor,
                        borderWidth = if (isHoveringDeck) 2.dp else 1.5.dp,
                        nearbyPrimaryColor = spineColor,
                        nearbySecondaryColor = if (isHoveringDeck) safeAccent else nearby.primary
                    )
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(64.dp)
                        .background(spineColor)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = AppIcons.AlbumRounded,
                    contentDescription = null,
                    tint = spineColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentDragged.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isHoveringDeck) "Release to play" else currentDragged.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHoveringDeck) safeAccent else palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflinePlaybackErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .frostedPanelSurface(
                shape = RoundedCornerShape(DeckRadii.Card),
                topColor = palette.surfaceElevated,
                bottomColor = palette.surface,
                alpha = 0.60f,
                borderColor = palette.danger.copy(alpha = 0.55f),
                borderWidth = 1.dp,
                nearbyPrimaryColor = palette.danger,
                nearbySecondaryColor = nearby.primary
            )
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)
            .testTag("offline_error_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.ErrorOutlineOutlined,
                contentDescription = null,
                tint = palette.danger,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss playback error",
                tint = palette.inkSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun NotificationPermissionBanner(
    onRequestNotificationPermission: () -> Unit
) {
    val palette = deckPalette
    val nearby = LocalNearbyGlassColors.current
    val primaryAccent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .frostedPanelSurface(
                shape = RoundedCornerShape(DeckRadii.Card),
                topColor = palette.surfaceElevated,
                bottomColor = palette.surface,
                alpha = 0.64f,
                borderColor = primaryAccent.copy(alpha = 0.48f),
                borderWidth = 1.dp,
                nearbyPrimaryColor = primaryAccent,
                nearbySecondaryColor = nearby.secondary
            )
            .clickable { onRequestNotificationPermission() }
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("notification_permission_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.NotificationsActiveOutlined,
                contentDescription = null,
                tint = primaryAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.lockscreen_notif_banner),
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkPrimary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.enable),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
            color = primaryAccent
        )
    }
}

