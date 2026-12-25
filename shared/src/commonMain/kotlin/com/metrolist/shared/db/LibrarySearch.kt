package com.metrolist.shared.db

import com.metrolist.shared.db.daos.SongSearchRow
import com.metrolist.shared.db.entities.toPlaylistItem
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.utils.normalizeForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val MAX_PLAYLIST_MATCHES = 3
private const val MAX_SONG_MATCHES = 4
private const val MIN_FOLDED_LENGTH = 3

/** The playlists and songs that the user keeps, for [query], the best matches first. */
suspend fun MusicDatabase.searchLibrary(
    query: String,
    withAccountPlaylists: Boolean,
): List<YTItem> {
    val folded = query.trim().foldedForSearch()
    // "aaa" does not stand for every title with an "a".
    val normalized = folded.takeIf { it.length >= MIN_FOLDED_LENGTH } ?: query.trim().normalizeForSearch()
    if (normalized.isEmpty()) return emptyList()
    return withContext(Dispatchers.Default) {
        val dao = dao()
        val playlists =
            dao
                .playlistsByCreateDateAsc()
                .first()
                .asReversed()
                .filter { withAccountPlaylists || it.playlist.isLocal }
                .bestMatches(MAX_PLAYLIST_MATCHES) { titleRank(it.playlist.name.foldedForSearch(), normalized) }
                .map { it.playlist.toPlaylistItem(it.songCount) }
        val covers =
            dao
                .playlistPreviewThumbnails(playlists.filter { it.isLocal }.map { it.id })
                .groupBy({ it.playlistId }, { it.thumbnailUrl })
        val words = normalized.split(' ').filter(String::isNotEmpty)
        val songIds = dao.savedSongSearchRows().bestMatches(MAX_SONG_MATCHES) { it.rank(normalized, words) }.map { it.id }
        val songs = dao.getSongsByIds(songIds).associateBy { it.id }
        playlists.map { it.copy(artworkThumbnails = covers[it.id].orEmpty()) } + songIds.mapNotNull { songs[it]?.toSongItem() }
    }
}

/** Drops doubled letters as well, because people write "dilema" when they look for "Dilemma". */
private fun String.foldedForSearch(): String {
    val normalized = normalizeForSearch()
    return normalized.filterIndexed { index, char -> index == 0 || !char.isLetter() || char != normalized[index - 1] }
}

private inline fun <T> List<T>.bestMatches(
    limit: Int,
    rank: (T) -> Int?,
): List<T> =
    mapNotNull { item -> rank(item)?.let { item to it } }
        .sortedBy { it.second }
        .take(limit)
        .map { it.first }

private fun titleRank(
    title: String,
    query: String,
): Int? =
    when {
        title.startsWith(query) -> 0
        " $query" in title -> 1
        query in title -> 2
        else -> null
    }

/** The words of the query may also name the artist or the album, as in "evidencias chitaozinho". */
private fun SongSearchRow.rank(
    query: String,
    words: List<String>,
): Int? {
    titleRank((customTitle ?: title).foldedForSearch(), query)?.let { return it }
    val details = listOfNotNull(customTitle, title, customArtist, artistNames, albumName).joinToString(" ").foldedForSearch()
    return if (words.all { it in details }) 3 else null
}
