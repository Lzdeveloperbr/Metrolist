package com.metrolist.shared.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SongItem

/** Holds the dialog above the menu that opened it, which closes first. */
object RepeatedSongs {
    var playlist by mutableStateOf<PlaylistItem?>(null)
        private set

    fun find(playlist: PlaylistItem) {
        this.playlist = playlist
    }

    fun dismiss() {
        playlist = null
    }
}

/**
 * The later copies of songs that appear more than once. Two releases with the same title and artist count as one song, while a
 * live version or a remix has another title and stays.
 */
internal fun repeatedSongs(songs: List<SongItem>): List<SongItem> {
    val ids = mutableSetOf<String>()
    val names = mutableSetOf<Pair<String, String>>()
    return songs.filterNot { song ->
        val title = song.title.lowercase().filter(Char::isLetterOrDigit)
        val artist =
            song.artists
                .firstOrNull()
                ?.name
                ?.lowercase()
                .orEmpty()
        val isNewId = ids.add(song.id)
        val isNewName = title.isEmpty() || artist.isEmpty() || names.add(title to artist)
        isNewId && isNewName
    }
}
