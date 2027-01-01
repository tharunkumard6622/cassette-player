package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.TapeDeckApplication
import com.example.data.DeckSettings
import com.example.data.FadeCurve
import com.example.data.ImportProgress
import com.example.data.LibrarySortOrder
import com.example.data.LibraryTab
import com.example.data.db.PlaylistTrackEntry
import com.example.data.db.PlaylistWithTracks
import com.example.data.db.TrackEntity
import com.example.data.sortLibraryTracks
import com.example.playback.PlaybackProgress
import com.example.playback.PlaybackUiState
import com.example.playback.SleepTimerOption
import com.example.playback.SystemAudioVolumeController
import com.example.playback.SystemAudioVolumeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DeckTab {
    DECK,
    TAPES,
    MIXTAPES,
    SETTINGS
}

class TapeDeckViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TapeDeckApplication
    private val repository = app.repository
    private val settingsRepository = app.settingsRepository
    private val playbackController = app.playbackController
    private val systemAudioVolumeController = SystemAudioVolumeController(application)

    val systemVolumeState: StateFlow<SystemAudioVolumeState> = systemAudioVolumeController.state

    private val _selectedTab = MutableStateFlow(DeckTab.DECK)
    val selectedTab: StateFlow<DeckTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _libraryTab = MutableStateFlow(LibraryTab.ALL)
    val libraryTab: StateFlow<LibraryTab> = _libraryTab.asStateFlow()

    private val _deckSearchQuery = MutableStateFlow("")
    val deckSearchQuery: StateFlow<String> = _deckSearchQuery.asStateFlow()

    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId.asStateFlow()

    private val _importProgress = MutableStateFlow<ImportProgress?>(null)
    val importProgress: StateFlow<ImportProgress?> = _importProgress.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val settings: StateFlow<DeckSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeckSettings())

    val allTracks: StateFlow<List<TrackEntity>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isTracksLoading: StateFlow<Boolean> = repository.allTracks
        .map { false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val sortPreferenceFlow = settings
        .map { it.librarySortOrder to it.librarySortAscending }
        .distinctUntilChanged()

    val sortedTracks: StateFlow<List<TrackEntity>> = combine(allTracks, sortPreferenceFlow) { tracks, (order, asc) ->
        sortLibraryTracks(tracks, order, asc)
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayedCount: StateFlow<Int> = allTracks
        .map { tracks -> tracks.count { it.playCount > 0 }.coerceAtMost(MAX_MOST_PLAYED_TRACKS) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val favoriteCount: StateFlow<Int> = allTracks
        .map { tracks -> tracks.count { it.isFavorite } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val activeTabTracks: StateFlow<List<TrackEntity>> = combine(sortedTracks, _libraryTab) { tracks, tab ->
        when (tab) {
            LibraryTab.ALL -> tracks
            LibraryTab.MOST_PLAYED -> tracks
                .filter { it.playCount > 0 }
                .sortedWith(
                    compareByDescending<TrackEntity> { it.playCount }
                        .thenByDescending { it.lastPlayedAt }
                        .thenBy { it.title.lowercase() }
                        .thenBy { it.id }
                )
                .take(MAX_MOST_PLAYED_TRACKS)
            LibraryTab.FAVORITES -> tracks.filter { it.isFavorite }
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredTracks: StateFlow<List<TrackEntity>> = combine(activeTabTracks, _searchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) tracks
        else tracks.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deckSearchResults: StateFlow<List<TrackEntity>> = combine(allTracks, _deckSearchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else tracks.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithTracks>> = repository.playlistsWithTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isPlaylistsLoading: StateFlow<Boolean> = repository.playlistsWithTracks
        .map { false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedPlaylistTracks: StateFlow<List<TrackEntity>> = _selectedPlaylistId
        .flatMapLatest { playlistId ->
            if (playlistId == null) flowOf(emptyList())
            else repository.observePlaylistTracks(playlistId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedPlaylistEntries: StateFlow<List<PlaylistTrackEntry>> = _selectedPlaylistId
        .flatMapLatest { playlistId ->
            if (playlistId == null) flowOf(emptyList())
            else repository.observePlaylistEntries(playlistId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val playbackProgress: StateFlow<PlaybackProgress> = playbackController.progress

    init {
        systemAudioVolumeController.startObserving()
        playbackController.connect()
        viewModelScope.launch {
            allTracks.collect { tracks ->
                playbackController.updateTrackCache(tracks)
            }
        }
        viewModelScope.launch {
            settings.collect { currentSettings ->
                playbackController.updateSettings(currentSettings)
            }
        }
        viewModelScope.launch {
            playbackController.errorEvents.collect { errorMsg ->
                _snackbarEvents.tryEmit(errorMsg)
            }
        }
    }

    override fun onCleared() {
        systemAudioVolumeController.stopObserving()
        super.onCleared()
    }

    fun refreshSystemVolume() {
        systemAudioVolumeController.refresh()
    }

    fun selectTab(tab: DeckTab) {
        _selectedTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectLibraryTab(tab: LibraryTab) {
        _libraryTab.value = tab
    }

    fun updateDeckSearchQuery(query: String) {
        _deckSearchQuery.value = query
    }

    fun openPlaylistDetail(playlistId: Long) {
        _selectedPlaylistId.value = playlistId
    }

    fun closePlaylistDetail() {
        _selectedPlaylistId.value = null
    }

    fun dismissPlaybackError() {
        playbackController.clearError()
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                _importProgress.value = ImportProgress(processed = 0, total = uris.size)
                val result = repository.importAudioUrisBatched(uris) { progress ->
                    _importProgress.value = progress
                }
                val loadedCount = result.imported.size
                val skippedCount = result.skippedCount
                when {
                    loadedCount == 1 && skippedCount == 0 ->
                        _snackbarEvents.tryEmit("Loaded \"${result.imported.first().title}\"")
                    loadedCount > 0 && skippedCount == 0 ->
                        _snackbarEvents.tryEmit("Loaded $loadedCount offline tapes")
                    loadedCount > 0 && skippedCount > 0 ->
                        _snackbarEvents.tryEmit("Loaded $loadedCount tapes ($skippedCount unsupported skipped)")
                    skippedCount > 0 ->
                        _snackbarEvents.tryEmit("Skipped $skippedCount unsupported or unreadable audio file(s)")
                }
            } finally {
                _importProgress.value = null
            }
        }
    }

    fun playTrackFromLibrary(track: TrackEntity) {
        val list = activeTabTracks.value.takeIf { current -> current.any { it.id == track.id } }
            ?: sortedTracks.value.ifEmpty { allTracks.value.ifEmpty { listOf(track) } }
        playbackController.playSingleFromList(track, list)
        _deckSearchQuery.value = ""
        _selectedTab.value = DeckTab.DECK
    }

    fun playPlaylist(playlistId: Long, startTrack: TrackEntity? = null) {
        viewModelScope.launch {
            val tracks = repository.getPlaylistTracks(playlistId)
            if (tracks.isEmpty()) {
                _snackbarEvents.tryEmit("Mixtape is empty — add tracks first")
                return@launch
            }
            val startIdx = if (startTrack != null) {
                tracks.indexOfFirst { it.id == startTrack.id }.coerceAtLeast(0)
            } else 0
            playbackController.playQueue(tracks, startIdx)
            _selectedTab.value = DeckTab.DECK
        }
    }

    fun playPlaylistSide(playlistId: Long, side: Int, startTrack: TrackEntity? = null) {
        val sideLabel = if (side == 0) "Side A" else "Side B"
        viewModelScope.launch {
            val tracks = repository.getPlaylistTracksForSide(playlistId, side)
            if (tracks.isEmpty()) {
                _snackbarEvents.tryEmit("$sideLabel is empty — add or flip tracks first")
                return@launch
            }
            val startIdx = if (startTrack != null) {
                tracks.indexOfFirst { it.id == startTrack.id }.coerceAtLeast(0)
            } else 0
            playbackController.playQueue(tracks, startIdx)
            _selectedTab.value = DeckTab.DECK
        }
    }

    fun jumpToQueuedTrack(track: TrackEntity) = playbackController.jumpToQueueTrack(track)

    fun enqueueNext(track: TrackEntity) {
        playbackController.enqueueNext(track)
        _snackbarEvents.tryEmit("Stacked \"${track.title}\" next")
    }

    fun addToQueue(track: TrackEntity) {
        playbackController.addToQueue(track)
        _snackbarEvents.tryEmit("Added \"${track.title}\" to stack")
    }

    fun removeFromQueue(index: Int) = playbackController.removeFromQueue(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = playbackController.moveQueueItem(fromIndex, toIndex)
    fun moveQueueItemToNext(index: Int) = playbackController.moveQueueItemToNext(index)
    fun moveUpcomingTrack(fromUpcomingIndex: Int, toUpcomingIndex: Int) =
        playbackController.moveUpcomingTrack(fromUpcomingIndex, toUpcomingIndex)
    fun removeUpcomingTrackAt(upcomingIndex: Int) = playbackController.removeUpcomingTrackAt(upcomingIndex)
    fun shuffleUpcomingQueue() {
        playbackController.shuffleUpcomingQueue()
        _snackbarEvents.tryEmit("Shuffled upcoming stack")
    }
    fun clearUpcomingQueue() {
        playbackController.clearUpcomingQueue()
        _snackbarEvents.tryEmit("Cleared upcoming stack")
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious(forcePrevious: Boolean = false) = playbackController.skipPrevious(forcePrevious)
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun seekBy(deltaMs: Long) = playbackController.seekBy(deltaMs)
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun setSleepTimer(option: SleepTimerOption) = playbackController.setSleepTimer(option)

    fun updateTrackCassetteColor(track: TrackEntity, colorHex: Long) {
        viewModelScope.launch {
            repository.updateTrackColor(track.id, colorHex)
            playbackController.refreshTrackMetadataInPlayer(track.copy(cassetteColorHex = colorHex))
        }
    }

    fun updateTrackCassetteLabel(
        track: TrackEntity,
        customLabelText: String?,
        markerColorHex: Long?,
        labelFontStyle: String = "STUDIO",
        labelWearStyle: String = "CLEAN"
    ) {
        val cleaned = customLabelText?.trim()?.takeIf { it.isNotEmpty() }?.take(42)
        viewModelScope.launch {
            repository.updateTrackLabel(
                trackId = track.id,
                customLabelText = cleaned,
                markerColorHex = markerColorHex,
                labelFontStyle = labelFontStyle,
                labelWearStyle = labelWearStyle
            )
            playbackController.refreshTrackMetadataInPlayer(
                track.copy(
                    customLabelText = cleaned,
                    labelMarkerColorHex = markerColorHex,
                    labelFontStyle = labelFontStyle,
                    labelWearStyle = labelWearStyle
                )
            )
            val isReset = cleaned == null &&
                markerColorHex == null &&
                labelFontStyle == "STUDIO" &&
                labelWearStyle == "CLEAN"
            _snackbarEvents.tryEmit(
                if (isReset) {
                    "Cassette label reset to default"
                } else {
                    "Cassette label updated"
                }
            )
        }
    }

    fun toggleFavorite(track: TrackEntity) {
        val nextFavorite = !track.isFavorite
        viewModelScope.launch {
            repository.setTrackFavorite(track.id, nextFavorite)
            val msg = if (nextFavorite) {
                "Added \"${track.title}\" to Favorites"
            } else {
                "Removed \"${track.title}\" from Favorites"
            }
            _snackbarEvents.tryEmit(msg)
        }
    }

    fun deleteTrack(track: TrackEntity) {
        viewModelScope.launch {
            playbackController.removeTrackById(track.id)
            repository.deleteTrack(track.id)
            _snackbarEvents.tryEmit("Removed \"${track.title}\"")
        }
    }

    fun createPlaylist(name: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, colorHex)
            _snackbarEvents.tryEmit("Created mixtape \"${name.trim()}\"")
        }
    }

    fun updatePlaylist(playlistId: Long, name: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.updatePlaylist(playlistId, name, colorHex)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            if (_selectedPlaylistId.value == playlistId) {
                _selectedPlaylistId.value = null
            }
            _snackbarEvents.tryEmit("Deleted mixtape")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: TrackEntity, side: Int = 0) {
        val sideLabel = if (side == 0) "Side A" else "Side B"
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track.id, side)
            _snackbarEvents.tryEmit("Added \"${track.title}\" to $sideLabel")
        }
    }

    fun moveTrackToSide(playlistId: Long, trackId: Long, targetSide: Int) {
        val sideLabel = if (targetSide == 0) "Side A" else "Side B"
        viewModelScope.launch {
            repository.moveTrackToSide(playlistId, trackId, targetSide)
            _snackbarEvents.tryEmit("Moved to $sideLabel")
        }
    }

    fun autoSplitPlaylistSides(playlistId: Long) {
        viewModelScope.launch {
            repository.autoSplitPlaylistSides(playlistId)
            _snackbarEvents.tryEmit("Split mixtape across Side A & Side B")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun setFadeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setFadeEnabled(enabled) }
    }

    fun setFadeDurationSec(seconds: Float) {
        viewModelScope.launch { settingsRepository.setFadeDurationSec(seconds) }
    }

    fun setFadeCurve(curve: FadeCurve) {
        viewModelScope.launch { settingsRepository.setFadeCurve(curve) }
    }

    fun setFadeOnPlayPause(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setFadeOnPlayPause(enabled) }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCrossfadeEnabled(enabled) }
    }

    fun setShakeToSkipEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShakeToSkipEnabled(enabled) }
    }

    fun setShakeSensitivity(sensitivity: Float) {
        viewModelScope.launch { settingsRepository.setShakeSensitivity(sensitivity) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(enabled) }
    }

    fun toggleKeepScreenOn() {
        val next = !settings.value.keepScreenOn
        viewModelScope.launch { settingsRepository.setKeepScreenOn(next) }
    }

    fun selectLibrarySort(order: LibrarySortOrder) {
        val current = settings.value
        val nextAscending = if (current.librarySortOrder == order) {
            !current.librarySortAscending
        } else {
            order.defaultAscending
        }
        viewModelScope.launch {
            settingsRepository.setLibrarySort(order, nextAscending)
        }
    }

    fun setPlaybackVolume(volume: Float) {
        systemAudioVolumeController.setVolumeFraction(volume)
    }

    fun setMuted(muted: Boolean) {
        if (muted != systemVolumeState.value.isMuted) {
            systemAudioVolumeController.toggleMute()
        }
    }

    fun toggleMute() {
        systemAudioVolumeController.toggleMute()
    }

    private companion object {
        const val MAX_MOST_PLAYED_TRACKS = 100
    }
}
