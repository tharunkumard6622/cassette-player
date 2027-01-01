package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TapeDao {
    @Query("SELECT * FROM tracks ORDER BY isBundled ASC, addedAt DESC, id ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun getTrackCount(): Int

    @Query("SELECT * FROM tracks WHERE uriString = :uriString LIMIT 1")
    suspend fun getTrackByUri(uriString: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE uriString IN (:uriStrings)")
    suspend fun getTracksByUris(uriStrings: List<String>): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: Long): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>): List<Long>

    @Query("UPDATE tracks SET cassetteColorHex = :colorHex WHERE id = :trackId")
    suspend fun updateTrackColor(trackId: Long, colorHex: Long)

    @Query("UPDATE tracks SET customLabelText = :customLabelText, labelMarkerColorHex = :markerColorHex, labelFontStyle = :labelFontStyle, labelWearStyle = :labelWearStyle WHERE id = :trackId")
    suspend fun updateTrackLabel(
        trackId: Long,
        customLabelText: String?,
        markerColorHex: Long?,
        labelFontStyle: String,
        labelWearStyle: String
    )

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :trackId")
    suspend fun setTrackFavorite(trackId: Long, isFavorite: Boolean)

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :trackId")
    suspend fun incrementPlayCount(trackId: Long, playedAt: Long)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: Long)

    // Playlists
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylistsWithTracks(): Flow<List<PlaylistWithTracks>>

    @Query("SELECT t.* FROM tracks t INNER JOIN playlist_tracks pt ON t.id = pt.trackId WHERE pt.playlistId = :playlistId ORDER BY pt.side ASC, pt.position ASC")
    fun observeOrderedTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT t.* FROM tracks t INNER JOIN playlist_tracks pt ON t.id = pt.trackId WHERE pt.playlistId = :playlistId ORDER BY pt.side ASC, pt.position ASC")
    suspend fun getOrderedTracksForPlaylist(playlistId: Long): List<TrackEntity>

    @Query("SELECT t.*, pt.side AS side, pt.position AS position FROM tracks t INNER JOIN playlist_tracks pt ON t.id = pt.trackId WHERE pt.playlistId = :playlistId ORDER BY pt.side ASC, pt.position ASC")
    fun observeOrderedTrackEntriesForPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntry>>

    @Query("SELECT t.*, pt.side AS side, pt.position AS position FROM tracks t INNER JOIN playlist_tracks pt ON t.id = pt.trackId WHERE pt.playlistId = :playlistId AND pt.side = :side ORDER BY pt.position ASC")
    suspend fun getOrderedTracksForPlaylistSide(playlistId: Long, side: Int): List<TrackEntity>

    @Query("SELECT t.*, pt.side AS side, pt.position AS position FROM tracks t INNER JOIN playlist_tracks pt ON t.id = pt.trackId WHERE pt.playlistId = :playlistId ORDER BY pt.side ASC, pt.position ASC")
    suspend fun getOrderedTrackEntriesForPlaylist(playlistId: Long): List<PlaylistTrackEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, accentColorHex = :colorHex WHERE id = :playlistId")
    suspend fun updatePlaylist(playlistId: Long, name: String, colorHex: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId AND side = :side")
    suspend fun getMaxPlaylistSidePosition(playlistId: Long, side: Int): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrack(crossRef: PlaylistTrackCrossRef)

    @Query("UPDATE playlist_tracks SET side = :side, position = :position WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun updatePlaylistTrackSide(playlistId: Long, trackId: Long, side: Int, position: Int)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    // Queue
    @Transaction
    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    fun observeQueue(): Flow<List<QueueEntryWithTrack>>

    @Transaction
    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    suspend fun getQueueSnapshot(): List<QueueEntryWithTrack>

    @Query("DELETE FROM queue_items")
    suspend fun clearQueue()

    @Insert
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Transaction
    suspend fun replaceQueue(trackIds: List<Long>) {
        clearQueue()
        if (trackIds.isNotEmpty()) {
            insertQueueItems(
                trackIds.mapIndexed { index, trackId ->
                    QueueItemEntity(trackId = trackId, position = index)
                }
            )
        }
    }
}
