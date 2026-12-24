package com.metrolist.shared.playlistimport

import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.import_error_empty_input
import com.metrolist.shared.generated.resources.import_error_empty_playlist
import com.metrolist.shared.generated.resources.import_error_file_read_failed
import com.metrolist.shared.generated.resources.import_error_generic
import com.metrolist.shared.generated.resources.import_error_incomplete_source
import com.metrolist.shared.generated.resources.import_error_local_files_require_local_playlist
import com.metrolist.shared.generated.resources.import_error_no_library_matches
import com.metrolist.shared.generated.resources.import_error_no_tracks_recognized
import com.metrolist.shared.generated.resources.import_error_no_tracks_to_import
import com.metrolist.shared.generated.resources.import_error_resolution_failed
import com.metrolist.shared.generated.resources.import_error_resolution_interrupted
import com.metrolist.shared.generated.resources.import_error_track_limit
import com.metrolist.shared.generated.resources.import_error_unsupported_link
import com.metrolist.shared.generated.resources.import_error_unsupported_playlist_entries
import com.metrolist.shared.generated.resources.import_error_youtube_dedicated_flow
import com.metrolist.shared.generated.resources.spotify_import_error_load_playlists
import com.metrolist.shared.generated.resources.spotify_import_error_sign_in_failed
import com.metrolist.shared.generated.resources.spotify_session_sign_in
import meow.nyx.spotlib.SpotifyAuthException
import meow.nyx.spotlib.SpotifyException
import meow.nyx.spotlib.SpotifySessionExpiredException
import org.jetbrains.compose.resources.getString

/** Message for a failed import in the Android and desktop backup settings. */
suspend fun importErrorMessage(throwable: Throwable?): String {
    val key = throwable?.importErrorKey()
    if (key == ImportErrorKey.ResolutionFailed && throwable is PlaylistImportManager.IncompleteImportException) {
        return getString(Res.string.import_error_resolution_interrupted, throwable.importedSongCount, throwable.failedSongCount)
    }
    return when (key) {
        ImportErrorKey.EmptyInput -> getString(Res.string.import_error_empty_input)
        ImportErrorKey.YouTubeDedicatedFlow -> getString(Res.string.import_error_youtube_dedicated_flow)
        ImportErrorKey.InvalidYouTubeUrl -> getString(Res.string.import_error_empty_playlist)
        ImportErrorKey.NoTracksRecognized -> getString(Res.string.import_error_no_tracks_recognized)
        ImportErrorKey.NoTracksToImport -> getString(Res.string.import_error_no_tracks_to_import)
        ImportErrorKey.ResolutionFailed -> getString(Res.string.import_error_resolution_failed)
        ImportErrorKey.IncompleteSource -> getString(Res.string.import_error_incomplete_source)
        ImportErrorKey.NoLibraryMatches -> getString(Res.string.import_error_no_library_matches)
        ImportErrorKey.UnsupportedPlaylistEntries -> getString(Res.string.import_error_unsupported_playlist_entries)
        ImportErrorKey.LocalFilesRequireLocalPlaylist -> getString(Res.string.import_error_local_files_require_local_playlist)
        ImportErrorKey.FileReadFailed -> getString(Res.string.import_error_file_read_failed)
        ImportErrorKey.TooManyTracks -> getString(Res.string.import_error_track_limit, PlaylistImportManager.MAX_PLAYLIST_TRACKS)
        ImportErrorKey.Generic -> getString(Res.string.import_error_generic)
        null -> spotifyErrorMessage(throwable) ?: throwable?.message ?: getString(Res.string.import_error_unsupported_link)
    }
}

private suspend fun spotifyErrorMessage(throwable: Throwable?): String? =
    when (throwable) {
        is SpotifySessionExpiredException -> getString(Res.string.spotify_session_sign_in)
        is SpotifyAuthException -> getString(Res.string.spotify_import_error_sign_in_failed)
        is SpotifyException -> getString(Res.string.spotify_import_error_load_playlists)
        else -> null
    }
