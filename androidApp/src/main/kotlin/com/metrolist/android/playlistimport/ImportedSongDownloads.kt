package com.metrolist.android.playlistimport

import com.metrolist.android.playback.SongDownloadManager
import com.metrolist.shared.db.entities.PlaylistEntity
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlistimport.PlaylistImportManager
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/** Queues the songs of an import for offline listening. With [wifiOnly], they wait while the phone is on mobile data. */
class ImportedSongDownloads(
    private val manager: SongDownloadManager,
    private val wifiOnly: Boolean,
) {
    internal suspend fun queue(
        playlist: PlaylistEntity,
        songs: List<SongItem>,
        destination: PlaylistImportManager.Destination,
    ) {
        // The liked songs or an existing playlist can hold many others, so only new playlists are kept downloaded as a whole.
        val createdPlaylist =
            destination == PlaylistImportManager.Destination.NewLocal || destination == PlaylistImportManager.Destination.NewSynced
        val playlistId = (playlist.browseId ?: playlist.id).takeIf { createdPlaylist }
        try {
            playlistId?.let { manager.trackPlaylist(it) }
            manager.downloadAll(songs, playlistId, wifiOnly)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // The songs are already in the library, so this must not report the import itself as failed.
            Timber.tag("PlaylistImport").w(error, "Imported songs could not be queued for download")
        }
    }
}
