package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "tapedeck_settings")

enum class FadeCurve(val label: String, val description: String) {
    SMOOTH("Smooth S-Curve", "Balanced studio cross-fade"),
    LINEAR("Linear", "Steady uniform volume ramp"),
    TAPE_WARM("Warm Tape", "Gentle analog roll-off")
}

enum class LibrarySortOrder(val label: String, val defaultAscending: Boolean) {
    RECENT("Recent", defaultAscending = false),
    TITLE("Title", defaultAscending = true),
    ARTIST("Artist", defaultAscending = true),
    DURATION("Duration", defaultAscending = true)
}

enum class LibraryTab(val label: String) {
    ALL("All"),
    MOST_PLAYED("Most Played"),
    FAVORITES("Favorites")
}

fun sortLibraryTracks(
    tracks: List<com.example.data.db.TrackEntity>,
    order: LibrarySortOrder,
    ascending: Boolean
): List<com.example.data.db.TrackEntity> {
    if (tracks.size <= 1) return tracks
    val comparator = when (order) {
        LibrarySortOrder.RECENT -> compareBy<com.example.data.db.TrackEntity> { it.addedAt }.thenBy { it.id }
        LibrarySortOrder.TITLE -> compareBy<com.example.data.db.TrackEntity> { it.title.lowercase() }
            .thenBy { it.artist.lowercase() }
            .thenBy { it.id }
        LibrarySortOrder.ARTIST -> compareBy<com.example.data.db.TrackEntity> { it.artist.lowercase() }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
        LibrarySortOrder.DURATION -> compareBy<com.example.data.db.TrackEntity> { it.durationMs }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
    }
    return tracks.sortedWith(if (ascending) comparator else comparator.reversed())
}

data class DeckSettings(
    val fadeEnabled: Boolean = true,
    val fadeDurationSec: Float = 2.0f,
    val fadeCurve: FadeCurve = FadeCurve.SMOOTH,
    val fadeOnPlayPause: Boolean = true,
    val crossfadeEnabled: Boolean = false,
    val shakeToSkipEnabled: Boolean = true,
    val shakeSensitivity: Float = 0.65f,
    val playbackVolume: Float = 1.0f,
    val isMuted: Boolean = false,
    val keepScreenOn: Boolean = false,
    val librarySortOrder: LibrarySortOrder = LibrarySortOrder.RECENT,
    val librarySortAscending: Boolean = LibrarySortOrder.RECENT.defaultAscending
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val FADE_ENABLED = booleanPreferencesKey("fade_enabled")
        val FADE_DURATION_SEC = floatPreferencesKey("fade_duration_sec")
        val FADE_CURVE = stringPreferencesKey("fade_curve")
        val FADE_ON_PLAY_PAUSE = booleanPreferencesKey("fade_on_play_pause")
        val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
        val SHAKE_TO_SKIP_ENABLED = booleanPreferencesKey("shake_to_skip_enabled")
        val SHAKE_SENSITIVITY_LEVEL = floatPreferencesKey("shake_sensitivity_level")
        val PLAYBACK_VOLUME = floatPreferencesKey("playback_volume")
        val IS_MUTED = booleanPreferencesKey("is_muted")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val LIBRARY_SORT_ORDER = stringPreferencesKey("library_sort_order")
        val LIBRARY_SORT_ASCENDING = booleanPreferencesKey("library_sort_ascending")
    }

    val settingsFlow: Flow<DeckSettings> = context.settingsDataStore.data.map { prefs ->
        val curve = prefs[Keys.FADE_CURVE]?.let { runCatching { FadeCurve.valueOf(it) }.getOrNull() }
            ?: FadeCurve.SMOOTH
        val sortOrder = prefs[Keys.LIBRARY_SORT_ORDER]
            ?.let { runCatching { LibrarySortOrder.valueOf(it) }.getOrNull() }
            ?: LibrarySortOrder.RECENT
        val sortAscending = prefs[Keys.LIBRARY_SORT_ASCENDING] ?: sortOrder.defaultAscending

        DeckSettings(
            fadeEnabled = prefs[Keys.FADE_ENABLED] ?: true,
            fadeDurationSec = (prefs[Keys.FADE_DURATION_SEC] ?: 2.0f).coerceIn(0.5f, 8.0f),
            fadeCurve = curve,
            fadeOnPlayPause = prefs[Keys.FADE_ON_PLAY_PAUSE] ?: true,
            crossfadeEnabled = prefs[Keys.CROSSFADE_ENABLED] ?: false,
            shakeToSkipEnabled = prefs[Keys.SHAKE_TO_SKIP_ENABLED] ?: true,
            shakeSensitivity = (prefs[Keys.SHAKE_SENSITIVITY_LEVEL] ?: 0.65f).coerceIn(0.1f, 1.0f),
            playbackVolume = (prefs[Keys.PLAYBACK_VOLUME] ?: 1.0f).coerceIn(0f, 1f),
            isMuted = prefs[Keys.IS_MUTED] ?: false,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            librarySortOrder = sortOrder,
            librarySortAscending = sortAscending
        )
    }

    suspend fun setFadeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.FADE_ENABLED] = enabled }
    }

    suspend fun setFadeDurationSec(seconds: Float) {
        context.settingsDataStore.edit { it[Keys.FADE_DURATION_SEC] = seconds.coerceIn(0.5f, 8.0f) }
    }

    suspend fun setFadeCurve(curve: FadeCurve) {
        context.settingsDataStore.edit { it[Keys.FADE_CURVE] = curve.name }
    }

    suspend fun setFadeOnPlayPause(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.FADE_ON_PLAY_PAUSE] = enabled }
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CROSSFADE_ENABLED] = enabled }
    }

    suspend fun setShakeToSkipEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHAKE_TO_SKIP_ENABLED] = enabled }
    }

    suspend fun setShakeSensitivity(sensitivity: Float) {
        context.settingsDataStore.edit { it[Keys.SHAKE_SENSITIVITY_LEVEL] = sensitivity.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setPlaybackVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        context.settingsDataStore.edit {
            it[Keys.PLAYBACK_VOLUME] = clamped
            if (clamped > 0.01f && (it[Keys.IS_MUTED] == true)) {
                it[Keys.IS_MUTED] = false
            }
        }
    }

    suspend fun setMuted(muted: Boolean) {
        context.settingsDataStore.edit { it[Keys.IS_MUTED] = muted }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setLibrarySort(order: LibrarySortOrder, ascending: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.LIBRARY_SORT_ORDER] = order.name
            it[Keys.LIBRARY_SORT_ASCENDING] = ascending
        }
    }
}
