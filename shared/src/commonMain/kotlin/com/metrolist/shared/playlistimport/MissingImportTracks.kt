package com.metrolist.shared.playlistimport

import com.metrolist.shared.settings.Settings
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A song that an import did not find. */
@Serializable
data class MissingImportTrack(
    val title: String,
    val artist: String,
    val playlistName: String,
    /** The playlist in the database, or null for the liked songs. */
    val playlistId: String?,
    val provider: String?,
    /** Tells later imports which song this is. */
    val matchKey: String,
)

/** The songs that imports did not find, until the user looks for them or drops them. */
object MissingImportTracks {
    private const val MAX_TRACKS = 1_000
    private val lock = SynchronizedObject()
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(saved: String): List<MissingImportTrack> =
        if (saved.isEmpty()) {
            emptyList()
        } else {
            try {
                json.decodeFromString<List<MissingImportTrack>>(saved)
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        }

    /** Replaces what an earlier import of the same playlist did not find. */
    fun record(
        playlistId: String?,
        playlistName: String,
        provider: ImportSourceType?,
        tracks: List<PlaylistImportManager.CsvTrack>,
    ) = change { earlier ->
        tracks.map {
            MissingImportTrack(it.title, it.artist, playlistName, playlistId, provider?.name, it.matchKey())
        } + earlier.filterNot { it.playlistId == playlistId && it.provider == provider?.name }
    }

    fun remove(track: MissingImportTrack) = change { it - track }

    fun clear() = change { emptyList() }

    private fun change(transform: (List<MissingImportTrack>) -> List<MissingImportTrack>) =
        synchronized(lock) {
            val tracks = transform(decode(Settings.shared.missingImportTracksJson)).take(MAX_TRACKS)
            Settings.shared.missingImportTracksJson = if (tracks.isEmpty()) "" else json.encodeToString(tracks)
        }
}
