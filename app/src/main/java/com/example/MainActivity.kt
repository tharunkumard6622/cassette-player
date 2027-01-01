package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.db.PlaylistEntity
import com.example.data.db.TrackEntity
import com.example.playback.AudioTelemetryBus
import com.example.playback.ShakeAction
import com.example.playback.ShakeDetector
import com.example.ui.DeckTab
import com.example.ui.TapeDeckViewModel
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.BackdropBlurState
import com.example.ui.components.CassetteColorPickerDialog
import com.example.ui.components.CassetteEditorTab
import com.example.ui.components.CreateOrEditPlaylistDialog
import com.example.ui.components.DeckSearchFloatingOverlay
import com.example.ui.components.LocalBackdropBlurState
import com.example.ui.components.LocalDeckSettings
import com.example.ui.components.LocalNearbyGlassColors
import com.example.ui.components.MiniCassetteBar
import com.example.ui.components.NearbyGlassColors
import com.example.ui.components.QueueManagerSheet
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.BindWinterSnowLifecycle
import com.example.ui.components.IdleSnowPrefs
import com.example.ui.components.LocalWinterSnowState
import com.example.ui.components.SeasonalEffect
import com.example.ui.components.SnowfallOverlay
import com.example.ui.components.TapeDeckBottomBar
import com.example.ui.components.TapeDeckNavRail
import com.example.ui.components.WinterSnowState
import com.example.ui.components.backdropBlurSource
import com.example.ui.components.seasonalDismissGestures
import com.example.ui.screens.DeckScreen
import com.example.ui.screens.MixtapesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TapesLibraryScreen
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckMotionSpec
import com.example.ui.theme.TapeDeckTheme
import com.example.ui.theme.deckPalette
import com.example.ui.theme.vibrantizeColor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            TapeDeckTheme {
                TapeDeckRootScreen()
            }
        }
    }
}

@Composable
fun TapeDeckRootScreen(
    viewModel: TapeDeckViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val isTracksLoading by viewModel.isTracksLoading.collectAsStateWithLifecycle()
    val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val libraryTab by viewModel.libraryTab.collectAsStateWithLifecycle()
    val mostPlayedCount by viewModel.mostPlayedCount.collectAsStateWithLifecycle()
    val favoriteCount by viewModel.favoriteCount.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val deckSearchQuery by viewModel.deckSearchQuery.collectAsStateWithLifecycle()
    val deckSearchResults by viewModel.deckSearchResults.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val isPlaylistsLoading by viewModel.isPlaylistsLoading.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val selectedPlaylistTracks by viewModel.selectedPlaylistTracks.collectAsStateWithLifecycle()
    val selectedPlaylistEntries by viewModel.selectedPlaylistEntries.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val systemVolumeState by viewModel.systemVolumeState.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()

    var showQueueSheet by remember { mutableStateOf(false) }
    var queueSheetInitialAddMode by remember { mutableStateOf(false) }
    var colorPickerTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var colorPickerInitialTab by remember { mutableStateOf(CassetteEditorTab.SHELL) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var deckSearchExpanded by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (selectedTab != DeckTab.DECK && selectedTab != DeckTab.TAPES) {
            deckSearchExpanded = false
        }
    }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    LaunchedEffect(playbackState.isPlaying, hasNotifPermission) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            playbackState.isPlaying &&
            !hasNotifPermission
        ) {
            val prefs = context.getSharedPreferences("tapedeck_seed_prefs", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("notif_permission_auto_prompted", false)) {
                prefs.edit().putBoolean("notif_permission_auto_prompted", true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAudioFiles(uris)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val winterSnowState = remember { WinterSnowState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    val showEasterEggSnackbar: (String) -> Unit = { message ->
        uiScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = (selectedTab == DeckTab.DECK || selectedTab == DeckTab.TAPES) && deckSearchExpanded) {
        deckSearchExpanded = false
    }

    BackHandler(enabled = selectedTab != DeckTab.DECK && selectedPlaylistId == null) {
        viewModel.selectTab(DeckTab.DECK)
    }

    val reduceMotion = rememberReduceMotion()
    val rawSongColor = Color(playbackState.currentTrack?.cassetteColorHex ?: CassetteFinishes.Amber.colorHex)
    val ambientColor by animateColorAsState(
        targetValue = vibrantizeColor(rawSongColor),
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.AmbientGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "rootAmbientColor"
    )
    val rawNextColor = playbackState.upcomingTracks.getOrNull(0)?.cassetteColorHex?.let { vibrantizeColor(Color(it)) }
        ?: ambientColor
    val nearbySecondaryColor by animateColorAsState(
        targetValue = rawNextColor,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.AmbientGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "nearbySecondaryColor"
    )
    val rawThirdColor = playbackState.upcomingTracks.getOrNull(1)?.cassetteColorHex?.let { vibrantizeColor(Color(it)) }
        ?: nearbySecondaryColor
    val nearbyTertiaryColor by animateColorAsState(
        targetValue = rawThirdColor,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else DeckMotionSpec.AmbientGlideMs,
            easing = DeckMotionSpec.StandardEasing
        ),
        label = "nearbyTertiaryColor"
    )

    val backdropLayer = rememberGraphicsLayer()
    val backdropBlurState = remember(backdropLayer) { BackdropBlurState(backdropLayer) }

    LaunchedEffect(
        selectedTab,
        ambientColor,
        nearbySecondaryColor,
        deckSearchExpanded,
        playbackState.currentTrack?.id
    ) {
        backdropBlurState.invalidate()
    }

    TapeDeckTheme(
        songColor = ambientColor,
        reduceMotion = reduceMotion
    ) {
        CompositionLocalProvider(
            LocalDeckSettings provides settings,
            LocalNearbyGlassColors provides NearbyGlassColors(
                primary = ambientColor,
                secondary = nearbySecondaryColor,
                tertiary = nearbyTertiaryColor
            ),
            LocalBackdropBlurState provides backdropBlurState,
            LocalWinterSnowState provides winterSnowState
        ) {
        BindWinterSnowLifecycle(winterSnowState)
        val lifecycleOwner = LocalLifecycleOwner.current
        val shakeDetector = remember(context) {
            ShakeDetector(context) { action ->
                when (winterSnowState.activeEffect) {
                    SeasonalEffect.SNOW -> {
                        winterSnowState.brushOffSnow()
                        showEasterEggSnackbar("Snow shaken off — warm deck restored")
                    }
                    SeasonalEffect.AUTUMN -> {
                        winterSnowState.scatterAutumnLeaves()
                        showEasterEggSnackbar("Autumn leaves blown away")
                    }
                    else -> {
                        when (action) {
                            ShakeAction.SINGLE_NEXT -> viewModel.skipNext()
                            ShakeAction.DOUBLE_PREVIOUS -> viewModel.skipPrevious(forcePrevious = true)
                        }
                    }
                }
            }
        }

        LaunchedEffect(settings.shakeToSkipEnabled, settings.shakeSensitivity, winterSnowState.activeEffect) {
            val activeShake = settings.shakeToSkipEnabled || winterSnowState.isShakeDismissibleActive()
            shakeDetector.updateConfig(activeShake, settings.shakeSensitivity)
        }

        DisposableEffect(lifecycleOwner, shakeDetector, context) {
            fun evaluateIdleSeasonOnOpen() {
                when (val season = IdleSnowPrefs.resolveIdleSeasonToTrigger(context)) {
                    SeasonalEffect.SNOW -> {
                        winterSnowState.triggerSeason(SeasonalEffect.SNOW, fromIdle = true)
                        showEasterEggSnackbar("It got chilly while you were away — swipe or shake to clear")
                    }
                    SeasonalEffect.AUTUMN -> {
                        winterSnowState.triggerSeason(SeasonalEffect.AUTUMN, fromIdle = true)
                        showEasterEggSnackbar("Autumn leaves settled while you were away — shake to clear")
                    }
                    SeasonalEffect.FIREFLIES -> {
                        winterSnowState.triggerSeason(SeasonalEffect.FIREFLIES, fromIdle = true)
                        showEasterEggSnackbar("Fireflies wandered in — tap the screen to let them fly away")
                    }
                    SeasonalEffect.NONE -> Unit
                }
                IdleSnowPrefs.recordOpenedNow(context)
            }

            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        AudioTelemetryBus.setUiVisible(true)
                        evaluateIdleSeasonOnOpen()
                        shakeDetector.start()
                        viewModel.refreshSystemVolume()
                    }
                    Lifecycle.Event.ON_RESUME -> viewModel.refreshSystemVolume()
                    Lifecycle.Event.ON_STOP -> {
                        AudioTelemetryBus.setUiVisible(false)
                        IdleSnowPrefs.recordClosedNow(context)
                        shakeDetector.stop()
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                AudioTelemetryBus.setUiVisible(true)
                evaluateIdleSeasonOnOpen()
                shakeDetector.start()
            }
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                shakeDetector.stop()
            }
        }

        val palette = deckPalette
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .seasonalDismissGestures(
                    snowState = winterSnowState,
                    onSnowSwipedAway = {
                        showEasterEggSnackbar("Snow brushed away")
                    },
                    onFirefliesScattered = {
                        showEasterEggSnackbar("Fireflies flew away")
                    }
                )
        ) {
            val isLandscape = maxWidth > maxHeight
            LandscapeStatusBarEffect(
                isLandscape = isLandscape
            )
            KeepScreenOnEffect(enabled = settings.keepScreenOn)

            val useRightMenuBar = isLandscape || maxWidth >= 600.dp
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val navBarsBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
            val safeEndDp = with(density) { WindowInsets.safeDrawing.getRight(density, layoutDirection).toDp() }

            val activeMiniTrack = if (selectedTab != DeckTab.DECK) playbackState.currentTrack else null
            val bottomMenuBarHeightDp = if (!useRightMenuBar) {
                72.dp + (if (activeMiniTrack != null) 66.dp else 0.dp) + navBarsBottomDp
            } else {
                navBarsBottomDp
            }
            val rightRailWidthDp = if (useRightMenuBar) 88.dp + safeEndDp else 0.dp
            val landscapeMiniBarTopPadding = if (useRightMenuBar && activeMiniTrack != null) 68.dp else 0.dp
            val deckBottomClearance = if (useRightMenuBar) navBarsBottomDp + 16.dp else bottomMenuBarHeightDp + 14.dp
            val listBottomClearance = if (useRightMenuBar) {
                navBarsBottomDp + 22.dp
            } else {
                bottomMenuBarHeightDp + 20.dp
            }

            // Main screen content layer (extends behind translucent frosted bars and feeds real backdrop blur)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .backdropBlurSource(backdropBlurState)
            ) {
                val safeAreaSides = if (useRightMenuBar) {
                    WindowInsetsSides.Top + WindowInsetsSides.Start
                } else {
                    WindowInsetsSides.Top + WindowInsetsSides.Start + WindowInsetsSides.End
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(safeAreaSides))
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            if (reduceMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                (fadeIn(
                                    animationSpec = tween(
                                        durationMillis = DeckMotionSpec.TabSwitchMs,
                                        easing = DeckMotionSpec.StandardEasing
                                    )
                                ) + slideInVertically(
                                    animationSpec = tween(
                                        durationMillis = DeckMotionSpec.TabSwitchMs,
                                        easing = DeckMotionSpec.StandardEasing
                                    ),
                                    initialOffsetY = { it / 32 }
                                )) togetherWith fadeOut(
                                    animationSpec = tween(
                                        durationMillis = DeckMotionSpec.TabExitMs,
                                        easing = DeckMotionSpec.StandardEasing
                                    )
                                )
                            }
                        },
                        label = "tabTransition",
                        modifier = Modifier.weight(1f)
                    ) { tab ->
                        when (tab) {
                            DeckTab.DECK -> DeckScreen(
                                playbackState = playbackState,
                                progressFlow = viewModel.playbackProgress,
                                settings = settings,
                                systemVolume = systemVolumeState.volumeFraction,
                                isSystemMuted = systemVolumeState.isMuted,
                                showNotificationBanner = !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onDismissPlaybackError = viewModel::dismissPlaybackError,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipPrevious = { viewModel.skipPrevious() },
                                onSkipNext = viewModel::skipNext,
                                onSeekTo = viewModel::seekTo,
                                onSeekBy = viewModel::seekBy,
                                onCycleRepeat = viewModel::cycleRepeatMode,
                                onToggleShuffle = viewModel::toggleShuffle,
                                onVolumeChange = viewModel::setPlaybackVolume,
                                onToggleMute = viewModel::toggleMute,
                                onSleepTimerClick = { showSleepTimerDialog = true },
                                onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                                onSelectStackedTrack = viewModel::jumpToQueuedTrack,
                                onManageQueueClick = { openAddMode ->
                                    queueSheetInitialAddMode = openAddMode
                                    showQueueSheet = true
                                },
                                onChangeColorClick = {
                                    colorPickerInitialTab = CassetteEditorTab.SHELL
                                    colorPickerTrack = it
                                },
                                onEditLabelClick = {
                                    colorPickerInitialTab = CassetteEditorTab.LABEL
                                    colorPickerTrack = it
                                },
                                allTracks = allTracks,
                                onPlayLibraryTrack = viewModel::playTrackFromLibrary,
                                onEnqueueNext = viewModel::enqueueNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                                bottomContentPadding = deckBottomClearance,
                                endContentPadding = rightRailWidthDp
                            )

                            DeckTab.TAPES -> TapesLibraryScreen(
                                tracks = filteredTracks,
                                searchQuery = searchQuery,
                                activeTrackId = playbackState.currentTrack?.id,
                                isPlaying = playbackState.isPlaying,
                                isLoading = isTracksLoading && searchQuery.isEmpty(),
                                importProgress = importProgress,
                                selectedTab = libraryTab,
                                mostPlayedCount = mostPlayedCount,
                                favoriteCount = favoriteCount,
                                onSelectTab = viewModel::selectLibraryTab,
                                sortOrder = settings.librarySortOrder,
                                sortAscending = settings.librarySortAscending,
                                onSelectSort = viewModel::selectLibrarySort,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onImportAudioClick = {
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onPlayTrack = viewModel::playTrackFromLibrary,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onEnqueueNext = viewModel::enqueueNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                                onChangeColor = {
                                    colorPickerInitialTab = CassetteEditorTab.SHELL
                                    colorPickerTrack = it
                                },
                                onDeleteTrack = viewModel::deleteTrack,
                                onEasterEggMessage = showEasterEggSnackbar,
                                topContentPadding = landscapeMiniBarTopPadding,
                                bottomContentPadding = listBottomClearance,
                                endContentPadding = rightRailWidthDp
                            )

                            DeckTab.MIXTAPES -> MixtapesScreen(
                                playlists = playlists,
                                selectedPlaylistId = selectedPlaylistId,
                                selectedPlaylistTracks = selectedPlaylistTracks,
                                selectedPlaylistEntries = selectedPlaylistEntries,
                                allTracks = allTracks,
                                isLoading = isPlaylistsLoading,
                                isSystemMuted = systemVolumeState.isMuted,
                                onCreatePlaylistClick = {
                                    editingPlaylist = null
                                    showCreatePlaylistDialog = true
                                },
                                onOpenPlaylist = viewModel::openPlaylistDetail,
                                onClosePlaylist = viewModel::closePlaylistDetail,
                                onPlayPlaylist = viewModel::playPlaylist,
                                onPlayPlaylistSide = viewModel::playPlaylistSide,
                                onEditPlaylist = {
                                    editingPlaylist = it
                                    showCreatePlaylistDialog = true
                                },
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onAddTrackToPlaylist = { playlistId, track ->
                                    viewModel.addTrackToPlaylist(playlistId, track)
                                },
                                onAddTrackToPlaylistSide = viewModel::addTrackToPlaylist,
                                onMoveTrackSide = viewModel::moveTrackToSide,
                                onAutoSplitSides = viewModel::autoSplitPlaylistSides,
                                onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                topContentPadding = landscapeMiniBarTopPadding,
                                bottomContentPadding = listBottomClearance,
                                endContentPadding = rightRailWidthDp
                            )

                            DeckTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                sleepTimer = playbackState.sleepTimer,
                                onFadeEnabledChange = viewModel::setFadeEnabled,
                                onFadeDurationChange = viewModel::setFadeDurationSec,
                                onFadeCurveChange = viewModel::setFadeCurve,
                                onFadeOnPlayPauseChange = viewModel::setFadeOnPlayPause,
                                onCrossfadeEnabledChange = viewModel::setCrossfadeEnabled,
                                onSleepTimerSelect = viewModel::setSleepTimer,
                                onShakeToSkipEnabledChange = viewModel::setShakeToSkipEnabled,
                                onShakeSensitivityChange = viewModel::setShakeSensitivity,
                                onEasterEggMessage = showEasterEggSnackbar,
                                topContentPadding = landscapeMiniBarTopPadding,
                                bottomContentPadding = listBottomClearance,
                                endContentPadding = rightRailWidthDp
                            )
                        }
                    }
                }
            }

            if (useRightMenuBar && activeMiniTrack != null) {
                MiniCassetteBar(
                    track = activeMiniTrack,
                    isPlaying = playbackState.isPlaying,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onClick = { viewModel.selectTab(DeckTab.DECK) },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                        .padding(start = 12.dp, top = 6.dp, end = rightRailWidthDp + 12.dp)
                )
            }

            val canShowSearch = selectedTab == DeckTab.DECK || selectedTab == DeckTab.TAPES
            val activeSearchQuery = if (selectedTab == DeckTab.DECK) deckSearchQuery else searchQuery

            // Frosted navigation chrome: floating capsule dock + detached search orb (horizontal in portrait, vertical on right edge in landscape)
            if (useRightMenuBar) {
                TapeDeckNavRail(
                    selectedTab = selectedTab,
                    onSelectTab = viewModel::selectTab,
                    accentColor = ambientColor,
                    showSearchButton = canShowSearch && !deckSearchExpanded,
                    hasSearchQuery = activeSearchQuery.isNotBlank(),
                    onSearchClick = { deckSearchExpanded = true },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            } else {
                TapeDeckBottomBar(
                    selectedTab = selectedTab,
                    onSelectTab = viewModel::selectTab,
                    accentColor = ambientColor,
                    miniTrack = activeMiniTrack,
                    isPlaying = playbackState.isPlaying,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onMiniBarClick = { viewModel.selectTab(DeckTab.DECK) },
                    showSearchButton = canShowSearch && !deckSearchExpanded,
                    hasSearchQuery = activeSearchQuery.isNotBlank(),
                    onSearchClick = { deckSearchExpanded = true },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Frosted search overlay (expanded dropdown in both orientations; detached search orb lives in the dock)
            if (canShowSearch) {
                val isDeckTab = selectedTab == DeckTab.DECK
                val dropdownTracks = if (isDeckTab) {
                    if (deckSearchQuery.isBlank()) allTracks else deckSearchResults
                } else {
                    filteredTracks
                }
                DeckSearchFloatingOverlay(
                    isExpanded = deckSearchExpanded,
                    deckSearchQuery = activeSearchQuery,
                    tracksToDisplay = dropdownTracks,
                    ambientColor = ambientColor,
                    onOpenSearch = { deckSearchExpanded = true },
                    onCollapseSearch = { deckSearchExpanded = false },
                    onQueryChange = if (isDeckTab) viewModel::updateDeckSearchQuery else viewModel::updateSearchQuery,
                    onPlayResult = { track ->
                        deckSearchExpanded = false
                        viewModel.playTrackFromLibrary(track)
                    },
                    onEnqueueResult = viewModel::enqueueNext,
                    showCollapsedButton = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            bottom = bottomMenuBarHeightDp,
                            end = rightRailWidthDp
                        )
                        .consumeWindowInsets(
                            PaddingValues(
                                bottom = bottomMenuBarHeightDp,
                                end = rightRailWidthDp
                            )
                        )
                )
            }

            SnowfallOverlay(
                snowState = winterSnowState,
                modifier = Modifier.zIndex(90f)
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(95f)
                    .padding(
                        bottom = bottomMenuBarHeightDp + 8.dp,
                        end = rightRailWidthDp
                    )
            )

            if (showSleepTimerDialog) {
                SleepTimerDialog(
                    sleepTimer = playbackState.sleepTimer,
                    onSelectOption = viewModel::setSleepTimer,
                    onDismiss = { showSleepTimerDialog = false }
                )
            }

            if (showQueueSheet) {
                QueueManagerSheet(
                    queue = playbackState.queue,
                    currentIndex = playbackState.currentIndex,
                    allTracks = allTracks,
                    initialShowAddTracks = queueSheetInitialAddMode,
                    onJumpToTrack = { track ->
                        viewModel.jumpToQueuedTrack(track)
                        showQueueSheet = false
                    },
                    onMoveItem = viewModel::moveQueueItem,
                    onMoveToNext = viewModel::moveQueueItemToNext,
                    onRemoveItem = viewModel::removeFromQueue,
                    onEnqueueNext = viewModel::enqueueNext,
                    onAddToQueue = viewModel::addToQueue,
                    onShuffleUpcoming = viewModel::shuffleUpcomingQueue,
                    onClearUpcoming = viewModel::clearUpcomingQueue,
                    onDismiss = { showQueueSheet = false }
                )
            }

            colorPickerTrack?.let { selectedTrack ->
                val liveTrack = allTracks.find { it.id == selectedTrack.id } ?: selectedTrack
                CassetteColorPickerDialog(
                    track = liveTrack,
                    initialTab = colorPickerInitialTab,
                    onSelectColor = { hex -> viewModel.updateTrackCassetteColor(liveTrack, hex) },
                    onSaveLabel = { labelText, markerColorHex, labelFontStyle, labelWearStyle ->
                        viewModel.updateTrackCassetteLabel(
                            track = liveTrack,
                            customLabelText = labelText,
                            markerColorHex = markerColorHex,
                            labelFontStyle = labelFontStyle,
                            labelWearStyle = labelWearStyle
                        )
                    },
                    onDismiss = { colorPickerTrack = null }
                )
            }

            if (showCreatePlaylistDialog) {
                CreateOrEditPlaylistDialog(
                    existing = editingPlaylist,
                    onConfirm = { name, colorHex ->
                        val target = editingPlaylist
                        if (target == null) {
                            viewModel.createPlaylist(name, colorHex)
                        } else {
                            viewModel.updatePlaylist(target.id, name, colorHex)
                        }
                    },
                    onDismiss = { showCreatePlaylistDialog = false }
                )
            }

            addToPlaylistTrack?.let { track ->
                AddToPlaylistSheet(
                    track = track,
                    playlists = playlists,
                    onSelectPlaylist = { playlistId ->
                        viewModel.addTrackToPlaylist(playlistId, track)
                    },
                    onCreateNewPlaylist = {
                        editingPlaylist = null
                        showCreatePlaylistDialog = true
                    },
                    onDismiss = { addToPlaylistTrack = null }
                )
            }
        }
        }
    }
}

@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun readScaleZero(): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    var reduceMotion by remember { mutableStateOf(readScaleZero()) }

    DisposableEffect(context, lifecycleOwner) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduceMotion = readScaleZero()
            }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        if (uri != null) {
            resolver.registerContentObserver(uri, false, observer)
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduceMotion = readScaleZero()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            resolver.unregisterContentObserver(observer)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    return reduceMotion
}

@Composable
private fun KeepScreenOnEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val window = view.context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
private fun LandscapeStatusBarEffect(
    isLandscape: Boolean
) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun applyStatusBarVisibility() {
        view.post {
            val window = view.context.findActivity()?.window ?: return@post
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isLandscape) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    DisposableEffect(view, lifecycleOwner, isLandscape) {
        applyStatusBarVisibility()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                applyStatusBarVisibility()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isLandscape) {
                view.post {
                    val window = view.context.findActivity()?.window
                    if (window != null) {
                        WindowCompat.getInsetsController(window, view)
                            .show(WindowInsetsCompat.Type.statusBars())
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
