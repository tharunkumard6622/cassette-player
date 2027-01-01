package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.R
import com.example.data.db.PlaylistEntity
import com.example.data.db.PlaylistTrackCrossRef
import com.example.data.db.PlaylistTrackEntry
import com.example.data.db.PlaylistWithTracks
import com.example.data.db.QueueEntryWithTrack
import com.example.data.db.TapeDao
import com.example.data.db.TrackEntity
import com.example.ui.theme.CassetteFinishes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class TapeRepository(
    private val context: Context,
    private val dao: TapeDao,
    private val useSeedGuard: Boolean = true
) {
    val allTracks: Flow<List<TrackEntity>> = dao.observeAllTracks()
    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = dao.observePlaylistsWithTracks()
    val queueEntries: Flow<List<QueueEntryWithTrack>> = dao.observeQueue()

    fun observePlaylistTracks(playlistId: Long): Flow<List<TrackEntity>> =
        dao.observeOrderedTracksForPlaylist(playlistId)

    fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistTrackEntry>> =
        dao.observeOrderedTrackEntriesForPlaylist(playlistId)

    suspend fun getPlaylistTracks(playlistId: Long): List<TrackEntity> =
        dao.getOrderedTracksForPlaylist(playlistId)

    suspend fun getPlaylistTracksForSide(playlistId: Long, side: Int): List<TrackEntity> =
        dao.getOrderedTracksForPlaylistSide(playlistId, side)

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val seedPrefs = if (useSeedGuard) {
            context.getSharedPreferences("tapedeck_seed_prefs", Context.MODE_PRIVATE)
        } else null
        if (seedPrefs?.getBoolean("initial_seed_done", false) == true) return@withContext

        if (dao.getTrackCount() == 0) {
            val pkg = context.packageName
            val bundledTracks = listOf(
                TrackEntity(
                    uriString = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$pkg/${R.raw.tape_amber_lofi}",
                    title = "Velvet Midnight",
                    artist = "Kaito Sato",
                    album = "Late Night Sessions",
                    durationMs = 24_000L,
                    cassetteColorHex = CassetteFinishes.Amber.colorHex,
                    tapeTypeLabel = "TYPE I // FERRIC",
                    isBundled = true,
                    addedAt = 1000L
                ),
                TrackEntity(
                    uriString = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$pkg/${R.raw.tape_cobalt_synth}",
                    title = "Neon Horizon",
                    artist = "Mina Vance",
                    album = "Analog Telemetry",
                    durationMs = 22_000L,
                    cassetteColorHex = CassetteFinishes.Cobalt.colorHex,
                    tapeTypeLabel = "TYPE II // CHROME",
                    isBundled = true,
                    addedAt = 900L
                ),
                TrackEntity(
                    uriString = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$pkg/${R.raw.tape_olive_ambient}",
                    title = "Forest Drift",
                    artist = "Soren Lind",
                    album = "Magnetic Loops",
                    durationMs = 26_000L,
                    cassetteColorHex = CassetteFinishes.Olive.colorHex,
                    tapeTypeLabel = "TYPE II // CHROME",
                    isBundled = true,
                    addedAt = 800L
                ),
                TrackEntity(
                    uriString = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$pkg/${R.raw.tape_crimson_funk}",
                    title = "Side B Groove",
                    artist = "The Analog Trio",
                    album = "Studio B",
                    durationMs = 22_000L,
                    cassetteColorHex = CassetteFinishes.Crimson.colorHex,
                    tapeTypeLabel = "TYPE IV // METAL",
                    isBundled = true,
                    addedAt = 700L
                ),
                TrackEntity(
                    uriString = "${ContentResolver.SCHEME_ANDROID_RESOURCE}://$pkg/${R.raw.tape_ivory_piano}",
                    title = "Paper Rain",
                    artist = "Elena Rostova",
                    album = "Felt & Tape",
                    durationMs = 24_000L,
                    cassetteColorHex = CassetteFinishes.Ivory.colorHex,
                    tapeTypeLabel = "TYPE I // FERRIC",
                    isBundled = true,
                    addedAt = 600L
                )
            )
            val ids = dao.insertTracks(bundledTracks)
            dao.replaceQueue(ids)

            // Seed one starter custom playlist so users can see & customize immediately
            val starterPlaylistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = "Night Drive Mix",
                    accentColorHex = CassetteFinishes.Amber.colorHex
                )
            )
            ids.take(3).forEachIndexed { idx, trackId ->
                dao.insertPlaylistTrack(
                    PlaylistTrackCrossRef(
                        playlistId = starterPlaylistId,
                        trackId = trackId,
                        position = idx
                    )
                )
            }
            seedPrefs?.edit()?.putBoolean("initial_seed_done", true)?.apply()
        } else {
            seedPrefs?.edit()?.putBoolean("initial_seed_done", true)?.apply()
        }
    }

    private val metadataExtractor = AudioMetadataExtractor(context)

    suspend fun importAudioUris(uris: List<Uri>): List<TrackEntity> =
        importAudioUrisBatched(uris).imported

    suspend fun importAudioUrisBatched(
        uris: List<Uri>,
        batchSize: Int = 12,
        onProgress: (ImportProgress) -> Unit = {}
    ): ImportResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext ImportResult(emptyList(), 0)

        val imported = mutableListOf<TrackEntity>()
        var skippedCount = 0
        val total = uris.size
        var processed = 0
        val chunks = uris.chunked(batchSize.coerceAtLeast(1))

        for (chunk in chunks) {
            val uriStrings = chunk.map { it.toString() }
            val existingByUri = dao.getTracksByUris(uriStrings).associateBy { it.uriString }
            val newTracks = mutableListOf<TrackEntity>()

            for (uri in chunk) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Some document providers issue temporary grants; proceed gracefully.
                }

                val uriStr = uri.toString()
                val existing = existingByUri[uriStr]
                if (existing != null) {
                    imported.add(existing)
                    processed++
                    continue
                }

                when (val outcome = metadataExtractor.extract(uri)) {
                    is MetadataExtractionOutcome.Success -> newTracks.add(outcome.track)
                    is MetadataExtractionOutcome.Skipped -> skippedCount++
                }
                processed++
            }

            if (newTracks.isNotEmpty()) {
                val insertedIds = dao.insertTracks(newTracks)
                newTracks.forEachIndexed { idx, track ->
                    val id = insertedIds.getOrNull(idx) ?: 0L
                    imported.add(track.copy(id = id))
                }
            }

            onProgress(ImportProgress(processed = processed, total = total))
            kotlinx.coroutines.yield()
        }

        ImportResult(imported = imported, skippedCount = skippedCount)
    }

    suspend fun updateTrackColor(trackId: Long, colorHex: Long) {
        dao.updateTrackColor(trackId, colorHex)
    }

    suspend fun updateTrackLabel(
        trackId: Long,
        customLabelText: String?,
        markerColorHex: Long?,
        labelFontStyle: String = "STUDIO",
        labelWearStyle: String = "CLEAN"
    ) {
        val cleaned = customLabelText?.trim()?.takeIf { it.isNotEmpty() }?.take(42)
        dao.updateTrackLabel(trackId, cleaned, markerColorHex, labelFontStyle, labelWearStyle)
    }

    suspend fun setTrackFavorite(trackId: Long, isFavorite: Boolean) {
        dao.setTrackFavorite(trackId, isFavorite)
    }

    suspend fun recordTrackPlay(trackId: Long) {
        dao.incrementPlayCount(trackId, System.currentTimeMillis())
    }

    suspend fun deleteTrack(trackId: Long) {
        dao.deleteTrackById(trackId)
    }

    suspend fun createPlaylist(name: String, colorHex: Long): Long {
        return dao.insertPlaylist(PlaylistEntity(name = name.trim(), accentColorHex = colorHex))
    }

    suspend fun updatePlaylist(playlistId: Long, name: String, colorHex: Long) {
        dao.updatePlaylist(playlistId, name.trim(), colorHex)
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long, side: Int = 0) {
        val safeSide = side.coerceIn(0, 1)
        val nextPos = dao.getMaxPlaylistSidePosition(playlistId, safeSide) + 1
        dao.insertPlaylistTrack(PlaylistTrackCrossRef(playlistId, trackId, nextPos, safeSide))
    }

    suspend fun moveTrackToSide(playlistId: Long, trackId: Long, targetSide: Int) {
        val safeSide = targetSide.coerceIn(0, 1)
        val nextPos = dao.getMaxPlaylistSidePosition(playlistId, safeSide) + 1
        dao.updatePlaylistTrackSide(playlistId, trackId, safeSide, nextPos)
    }

    suspend fun autoSplitPlaylistSides(playlistId: Long) = withContext(Dispatchers.IO) {
        val entries = dao.getOrderedTrackEntriesForPlaylist(playlistId)
        if (entries.size < 2) return@withContext
        val splitIndex = (entries.size + 1) / 2
        entries.forEachIndexed { idx, entry ->
            val targetSide = if (idx < splitIndex) 0 else 1
            val targetPos = if (idx < splitIndex) idx else idx - splitIndex
            dao.updatePlaylistTrackSide(playlistId, entry.track.id, targetSide, targetPos)
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun saveQueue(trackIds: List<Long>) {
        dao.replaceQueue(trackIds)
    }

    suspend fun getQueueTracksSnapshot(): List<TrackEntity> {
        return dao.getQueueSnapshot().map { it.track }
    }
}
