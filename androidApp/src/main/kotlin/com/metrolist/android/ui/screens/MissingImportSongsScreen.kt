@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.android.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.metrolist.android.ui.component.AdaptiveModalBottomSheet
import com.metrolist.android.ui.screens.settings.SettingsSubScreen
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.added_song
import com.metrolist.shared.generated.resources.clear
import com.metrolist.shared.generated.resources.error_occurred
import com.metrolist.shared.generated.resources.import_missing_songs_empty
import com.metrolist.shared.generated.resources.import_missing_songs_hint
import com.metrolist.shared.generated.resources.import_missing_songs_title
import com.metrolist.shared.generated.resources.remove
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlist.addSongToStoredPlaylist
import com.metrolist.shared.playlistimport.MissingImportTrack
import com.metrolist.shared.playlistimport.MissingImportTracks
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.AddSongSheetContent
import com.metrolist.shared.ui.components.PopupContent
import com.metrolist.shared.ui.components.SongListItem
import com.metrolist.shared.ui.components.rememberModalSheetState
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import timber.log.Timber

/** The songs that imports did not find. A tap searches for one, and the song that the user picks joins its playlist. */
@Composable
fun MissingImportSongsScreen(onNavigateBack: () -> Unit) {
    val database: MusicDatabase = koinInject()
    val importManager = remember(database) { PlaylistImportManager(database, GlobalYouTubeRepository.instance) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = Settings.shared.missingImportTracksJson
    val tracksByPlaylist = remember(saved) { MissingImportTracks.decode(saved).groupBy { it.playlistId to it.playlistName } }
    var wanted by remember { mutableStateOf<MissingImportTrack?>(null) }

    SettingsSubScreen(
        title = stringResource(Res.string.import_missing_songs_title),
        onNavigateBack = onNavigateBack,
        contentScrollable = false,
        actions = {
            if (tracksByPlaylist.isNotEmpty()) {
                TextButton(onClick = MissingImportTracks::clear, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.clear))
                }
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp)) {
            item(key = "hint") {
                Text(
                    stringResource(
                        if (tracksByPlaylist.isEmpty()) Res.string.import_missing_songs_empty else Res.string.import_missing_songs_hint,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            tracksByPlaylist.forEach { (playlist, tracks) ->
                item(key = "playlist_$playlist") {
                    Text(
                        playlist.second,
                        modifier = Modifier.padding(start = 8.dp, top = 16.dp, end = 8.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(tracks) { track ->
                    MissingSongRow(track, onSearch = { wanted = track }, onRemove = { MissingImportTracks.remove(track) })
                }
            }
        }
    }

    PopupContent(wanted) { track ->
        AdaptiveModalBottomSheet(
            onDismissRequest = { wanted = null },
            // At half the height, a small screen would hide the results.
            sheetState = rememberModalSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            AddSongSheetContent(
                database = database,
                isLocalPlaylist = true,
                existingSongIds = emptySet(),
                onDismiss = { wanted = null },
                onAddSong = { song, _ ->
                    scope.launch {
                        val message =
                            try {
                                addFoundSong(database, importManager, track, song)
                                getString(Res.string.added_song, song.title)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Timber.w(e, "a song that was missing from an import could not be added")
                                getString(Res.string.error_occurred)
                            }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                initialQuery = "${track.title} ${track.artist}".trim(),
            )
        }
    }
}

@Composable
private fun MissingSongRow(
    track: MissingImportTrack,
    onSearch: () -> Unit,
    onRemove: () -> Unit,
) {
    SongListItem(
        song =
            SongItem(
                id = track.matchKey,
                title = track.title,
                thumbnail = null,
                artists = listOf(ArtistTiny(null, track.artist)),
                album = null,
                isLocal = true,
            ),
        onClick = onSearch,
        onShowMenu = onSearch,
        trailingContent = {
            IconButton(onClick = onRemove, shapes = IconButtonDefaults.shapes()) {
                Icon(MetrolistIcons.Default.Close, stringResource(Res.string.remove))
            }
        },
    )
}

private suspend fun addFoundSong(
    database: MusicDatabase,
    importManager: PlaylistImportManager,
    track: MissingImportTrack,
    song: SongItem,
) {
    val playlistId = track.playlistId
    if (playlistId == null) {
        SongLikeState.addLike(song)
    } else {
        addSongToStoredPlaylist(database, GlobalYouTubeRepository.instance, playlistId, song, allowDuplicate = true).getOrThrow()
        importManager.rememberChoice(track, song)
    }
    MissingImportTracks.remove(track)
}
