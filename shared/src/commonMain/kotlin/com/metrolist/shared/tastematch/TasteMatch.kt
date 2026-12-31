package com.metrolist.shared.tastematch

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.songName
import com.metrolist.shared.settings.BlockedContent
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the taste of two people has in common, and a mix of the songs of both. */
class TasteMatch(
    val percent: Int,
    val sharedSongs: List<SongItem>,
    val sharedArtists: List<String>,
    val mix: List<SongItem>,
)

/** The songs that stand for the user's taste: those played most and those liked last, in turns. */
suspend fun MusicDatabase.tasteSongs(): List<SongItem> {
    val dao = dao()
    val played = dao.mostPlayedSongs(fromTimeStamp = 0L, limit = 2 * TasteInvite.MAX_SONGS).first()
    val liked = dao.likedSongsByRowIdAsc().first().asReversed()
    return BlockedContent
        .filterItems(inTurns(played, liked).map { it.toSongItem() })
        .filterIsInstance<SongItem>()
        .filter { !it.isUnavailable && it.podcastId == null && it.artists.isNotEmpty() && TasteInvite.isShareable(it.id) }
        .distinctBy { it.id }
        .take(TasteInvite.MAX_SONGS)
}

/** Both people get the same percentage, because it only depends on the songs of the two invites. */
fun matchTastes(
    mine: List<SongItem>,
    theirs: List<SongItem>,
): TasteMatch {
    val theirKeys = theirs.mapTo(mutableSetOf()) { it.recording }
    val myKeys = mine.mapTo(mutableSetOf()) { it.recording }
    val sharedSongs = mine.filter { it.recording in theirKeys }
    val myArtists = mine.artistNames()
    val theirArtists = theirs.artistNames()
    val sharedArtists = myArtists.filterKeys { it in theirArtists }
    val artistShare = share(sharedArtists.size, myArtists.size, theirArtists.size)
    val songShare = share(sharedSongs.size, mine.size, theirs.size)

    // Songs by artists that both like come first, because either person is likely to know them.
    fun SongItem.isFamiliar() = artists.any { it.name.lowercase() in sharedArtists }
    val myOwn = mine.filter { it.recording !in theirKeys }.sortedByDescending { it.isFamiliar() }
    val theirOwn = theirs.filter { it.recording !in myKeys }.sortedByDescending { it.isFamiliar() }
    return TasteMatch(
        percent = (100 * sqrt(0.7 * artistShare + 0.3 * songShare)).roundToInt(),
        sharedSongs = sharedSongs,
        sharedArtists = sharedArtists.values.toList(),
        mix = sharedSongs + inTurns(myOwn, theirOwn),
    )
}

private val SongItem.recording: String
    get() = songName(title) + "|" + artists.firstOrNull()?.name?.lowercase()

private fun List<SongItem>.artistNames(): Map<String, String> = flatMap { it.artists }.associate { it.name.lowercase() to it.name }

/** The Dice coefficient: 1 when both have the same things, and 0 when they have none in common. */
private fun share(
    common: Int,
    first: Int,
    second: Int,
): Double = if (first + second == 0) 0.0 else 2.0 * common / (first + second)

private fun <T> inTurns(
    first: List<T>,
    second: List<T>,
): List<T> =
    buildList {
        for (index in 0 until maxOf(first.size, second.size)) {
            first.getOrNull(index)?.let(::add)
            second.getOrNull(index)?.let(::add)
        }
    }
