@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.ok
import com.metrolist.shared.generated.resources.playlist_update_failed
import com.metrolist.shared.generated.resources.remove
import com.metrolist.shared.generated.resources.repeated_songs
import com.metrolist.shared.generated.resources.repeated_songs_message
import com.metrolist.shared.generated.resources.repeated_songs_none
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlist.RepeatedSongs
import com.metrolist.shared.playlist.removeSongsFromStoredPlaylist
import com.metrolist.shared.playlist.repeatedSongs
import com.metrolist.shared.state.GlobalYouTubeRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Mount once at the root of each app, because playlist menus open it from anywhere. */
@Composable
fun RepeatedSongsDialog(database: MusicDatabase) {
    PopupContent(RepeatedSongs.playlist) { RepeatedSongsDialog(it, database) }
}

@Composable
private fun RepeatedSongsDialog(
    playlist: PlaylistItem,
    database: MusicDatabase,
) {
    val scope = rememberCoroutineScope()
    var isRemoving by remember(playlist.id) { mutableStateOf(false) }
    var failed by remember(playlist.id) { mutableStateOf(false) }
    val songs by produceState<List<SongItem>?>(null, playlist.id) {
        val all =
            database
                .dao()
                .playlistSongs(playlist.id)
                .first()
                .map { it.toSongItem() }
        value = repeatedSongs(all)
    }
    val repeated = songs

    fun remove(songs: List<SongItem>) {
        isRemoving = true
        failed = false
        scope.launch {
            removeSongsFromStoredPlaylist(database, GlobalYouTubeRepository.instance, playlist.id, songs)
                .onSuccess { RepeatedSongs.dismiss() }
                .onFailure { failed = true }
            isRemoving = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isRemoving) RepeatedSongs.dismiss() },
        title = { Text(stringResource(Res.string.repeated_songs)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    repeated == null -> {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    }

                    repeated.isEmpty() -> {
                        Text(stringResource(Res.string.repeated_songs_none))
                    }

                    else -> {
                        Text(pluralStringResource(Res.plurals.repeated_songs_message, repeated.size, repeated.size))
                        LazyColumn(Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(repeated) { song ->
                                Column {
                                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = song.artists.joinToString { it.name },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                if (isRemoving) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                if (failed) Text(stringResource(Res.string.playlist_update_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            if (repeated.isNullOrEmpty()) {
                TextButton(onClick = RepeatedSongs::dismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.ok)) }
            } else {
                TextButton(onClick = { remove(repeated) }, enabled = !isRemoving, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.remove), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            if (!repeated.isNullOrEmpty()) {
                TextButton(onClick = RepeatedSongs::dismiss, enabled = !isRemoving, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.cancel))
                }
            }
        },
    )
}
