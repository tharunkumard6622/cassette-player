package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.TapeRepository
import com.example.data.db.TapeDatabase
import com.example.ui.theme.CassetteFinishes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: TapeDatabase
    private lateinit var repository: TapeRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TapeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TapeRepository(context, db.tapeDao(), useSeedGuard = false)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appName_matchesTapeDeck() {
        assertEquals("TapeDeck", context.getString(R.string.app_name))
    }

    @Test
    fun repository_seedsBundledCassettesAndCustomMixtape() = runTest {
        repository.ensureSeeded()

        val tracks = repository.allTracks.first()
        assertEquals(5, tracks.size)
        assertTrue(tracks.map { it.cassetteColorHex }.distinct().size >= 5)

        val queue = repository.getQueueTracksSnapshot()
        assertEquals(5, queue.size)

        val playlists = repository.playlistsWithTracks.first()
        assertEquals(1, playlists.size)
        assertEquals("Night Drive Mix", playlists.first().playlist.name)
    }

    @Test
    fun repository_createsCustomPlaylistAndUpdatesTrackColor() = runTest {
        repository.ensureSeeded()
        val tracks = repository.allTracks.first()
        val target = tracks.first()

        val playlistId = repository.createPlaylist("Focus Tape", CassetteFinishes.Cobalt.colorHex)
        repository.addTrackToPlaylist(playlistId, target.id)
        repository.updateTrackColor(target.id, CassetteFinishes.Crimson.colorHex)

        val playlistTracks = repository.getPlaylistTracks(playlistId)
        assertEquals(1, playlistTracks.size)
        assertEquals(CassetteFinishes.Crimson.colorHex, playlistTracks.first().cassetteColorHex)
    }

    @Test
    fun repository_allowsRemovingBundledDefaultTracksAndRespectsSeedGuard() = runTest {
        context.getSharedPreferences("tapedeck_seed_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        val guardedRepo = TapeRepository(context, db.tapeDao(), useSeedGuard = true)
        guardedRepo.ensureSeeded()

        val initial = guardedRepo.allTracks.first()
        assertEquals(5, initial.size)

        // Delete all default bundled tracks
        initial.forEach { guardedRepo.deleteTrack(it.id) }
        assertEquals(0, guardedRepo.allTracks.first().size)

        // Re-running ensureSeeded() should NOT re-insert deleted defaults
        guardedRepo.ensureSeeded()
        assertEquals(0, guardedRepo.allTracks.first().size)
    }

    @Test
    fun settingsRepository_persistsFadeAndDeckPreferences() = runTest {
        val settingsRepo = com.example.data.SettingsRepository(context)
        settingsRepo.setFadeEnabled(true)
        settingsRepo.setFadeDurationSec(4.5f)
        settingsRepo.setFadeCurve(com.example.data.FadeCurve.TAPE_WARM)
        settingsRepo.setShakeToSkipEnabled(false)
        settingsRepo.setShakeSensitivity(0.85f)
        settingsRepo.setPlaybackVolume(0.62f)
        settingsRepo.setMuted(true)

        val loaded = settingsRepo.settingsFlow.first()
        assertEquals(true, loaded.fadeEnabled)
        assertEquals(4.5f, loaded.fadeDurationSec)
        assertEquals(com.example.data.FadeCurve.TAPE_WARM, loaded.fadeCurve)
        assertEquals(false, loaded.shakeToSkipEnabled)
        assertEquals(0.85f, loaded.shakeSensitivity, 0.01f)
        assertEquals(0.62f, loaded.playbackVolume, 0.01f)
        assertEquals(true, loaded.isMuted)
    }

    @Test
    fun cassetteArtworkGenerator_generatesTopToBottomCassetteGradient() {
        val pngBytes = com.example.playback.CassetteArtworkGenerator.generateCassetteGradientPng(
            cassetteColorHex = CassetteFinishes.Amber.colorHex,
            size = 256
        )
        assertTrue("Generated gradient PNG bytes should be non-empty", pngBytes.size > 128)
        val decoded = android.graphics.BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
        assertEquals(256, decoded.width)
        assertEquals(256, decoded.height)
        val topPixel = decoded.getPixel(128, 8)
        val bottomPixel = decoded.getPixel(128, 248)
        assertTrue("Top-to-bottom gradient should vary vertically", topPixel != bottomPixel)
    }

    @Test
    fun cassetteArtworkCache_fallsBackToGradientAndCachesResult() {
        com.example.playback.CassetteArtworkCache.clear()
        val first = com.example.playback.CassetteArtworkCache.getOrResolveNotificationArtwork(
            context = context,
            uriString = "android.resource://com.example/raw/tape_amber_lofi",
            cassetteColorHex = CassetteFinishes.Cobalt.colorHex
        )
        val second = com.example.playback.CassetteArtworkCache.getOrResolveNotificationArtwork(
            context = context,
            uriString = "android.resource://com.example/raw/tape_amber_lofi",
            cassetteColorHex = CassetteFinishes.Cobalt.colorHex
        )
        assertTrue("Expected cache hit returning identical byte array", first === second)
        assertTrue(first.size > 128)
    }

    @Test
    fun repository_importAudioUrisBatched_skipsUnreadableUrisCleanly() = runTest {
        val badUris = listOf(
            android.net.Uri.parse("content://nonexistent.provider/audio/1.mp3"),
            android.net.Uri.parse("content://nonexistent.provider/audio/2.flac")
        )
        var lastProgress: com.example.data.ImportProgress? = null
        val result = repository.importAudioUrisBatched(badUris, batchSize = 1) { progress ->
            lastProgress = progress
        }
        assertEquals(0, result.imported.size)
        assertEquals(2, result.skippedCount)
        assertEquals(2, lastProgress?.processed)
        assertEquals(2, lastProgress?.total)
    }

    @Test
    fun playbackProgress_fractionClampsSafely() {
        assertEquals(0f, com.example.playback.PlaybackProgress(500L, 0L).fraction, 0.001f)
        assertEquals(0.5f, com.example.playback.PlaybackProgress(5000L, 10000L).fraction, 0.001f)
        assertEquals(1f, com.example.playback.PlaybackProgress(12000L, 10000L).fraction, 0.001f)
    }
}
