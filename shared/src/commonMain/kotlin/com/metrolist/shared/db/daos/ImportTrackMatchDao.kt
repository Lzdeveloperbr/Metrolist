package com.metrolist.shared.db.daos

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.metrolist.shared.db.entities.ImportTrackMatch
import com.metrolist.shared.db.entities.PlaylistEntity

@Dao
interface ImportTrackMatchDao {
    @Query(
        "SELECT DISTINCT import_track_match.* FROM import_track_match JOIN playlist_song_map ON playlist_song_map.playlistId = import_track_match.playlistId AND playlist_song_map.songId = import_track_match.songId WHERE import_track_match.playlistId = :playlistId AND provider = :provider",
    )
    suspend fun importTrackMatches(
        playlistId: String,
        provider: String,
    ): List<ImportTrackMatch>

    @Query("SELECT * FROM import_track_match WHERE provider = :provider")
    suspend fun importTrackMatches(provider: String): List<ImportTrackMatch>

    @Query(
        "SELECT * FROM playlist WHERE name = :name COLLATE NOCASE AND isEditable = 1 AND id IN (SELECT playlistId FROM import_track_match WHERE provider = :provider)",
    )
    suspend fun importedPlaylists(
        name: String,
        provider: String,
    ): List<PlaylistEntity>

    @Query(
        "SELECT name FROM playlist WHERE isEditable = 1 AND id IN (SELECT playlistId FROM import_track_match WHERE provider = :provider)",
    )
    suspend fun importedPlaylistNames(provider: String): List<String>

    @Upsert
    suspend fun upsert(matches: List<ImportTrackMatch>)
}
