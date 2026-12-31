package com.metrolist.shared.playlistimport

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlistimport.PlaylistImportManager.CsvTrack
import kotlin.math.abs

private const val DURATION_TOLERANCE_SECONDS = 5L
private val featureCredit =
    Regex(
        """\s*[(\[](?:(?:feat\.?|ft\.?|featuring|with)\s|part\.\s(?!\d))[^)\]]*[)\]]|\s+(?:feat\.?|ft\.?|featuring)\s.*$""",
        RegexOption.IGNORE_CASE,
    )
private val remasterLabel =
    Regex(
        """\s*[-(\[]\s*(?:\d{4}[\s-]*)?(?:digital\s+)?""" +
            """(?:(?:re)?master(?:ed)?|remasterizad[ao])(?:\s+\d{4})?(?:\s+version)?[)\]]?$""",
        RegexOption.IGNORE_CASE,
    )
private val bracketed = Regex("""\s*[(\[（][^()\[\]（）]*[)\]）]""")
private val otherVersion = Regex("""\b(?:remix|mix|edit|version|live)\b""", RegexOption.IGNORE_CASE)
private val leadingArticle = Regex("""^\s*the\s+(?=\S)""", RegexOption.IGNORE_CASE)
private val artistCreditSeparator =
    Regex("""\s*(?:,|&|\+|/|;|\b(?:featuring|feat|ft|with|vs|and|x)\b\.?)\s*""", RegexOption.IGNORE_CASE)

private fun normalized(value: String): String = value.lowercase().filter(Char::isLetterOrDigit)

private fun normalizedName(value: String): String = normalized(value.replace(leadingArticle, ""))

private fun normalizedArtist(value: String): String = value.split(artistCreditSeparator).joinToString(",") { normalizedName(it) }

// YouTube Music titles credit guests ("Starboy (feat. Daft Punk)") that Spotify lists as co-artists.
private fun normalizedTitle(value: String): String = normalized(value.replace(featureCredit, ""))

// Services label remasters of the same recording differently.
private fun recordingTitle(value: String): String = normalized(value.replace(featureCredit, "").replace(remasterLabel, ""))

/**
 * The second try for tracks that [matchPlaylistTrack] leaves out, because YouTube Music credits fewer artists, or words a
 * guest credit in the content language. The title, one artist and the length must still agree.
 */
internal fun bestCreditMatch(
    track: CsvTrack,
    candidates: List<SongItem>,
): SongItem? {
    val title = normalizedTitle(track.title)
    if (title.isEmpty()) return null
    val artist = normalized(track.artist)
    val sourceNames = track.artist.split(',').map(::normalizedName)
    val sourceArtists = ",${normalizedArtist(track.artist)},"
    val album = normalized(track.album)
    val recording = recordingTitle(track.title)

    // The wording of a guest credit follows the content language ("part. Sia", "con Sia"), so the guest's name identifies it.
    fun titleWithoutGuests(song: SongItem): String {
        val guests = sourceNames.filter { name -> name.length >= 2 && song.artists.none { normalizedName(it.name) == name } }
        return song.title.replace(bracketed) { group ->
            val text = normalized(group.value)
            if (guests.any { it in text } && !otherVersion.containsMatchIn(group.value)) "" else group.value
        }
    }
    return candidates
        .filter { song ->
            !song.isUnavailable &&
                (normalizedTitle(song.title) == title || recordingTitle(titleWithoutGuests(song)) == recording) &&
                (
                    artist.isEmpty() || normalized(song.artists.joinToString { it.name }) == artist ||
                        song.artists.any { normalizedName(it.name) in sourceNames } ||
                        // Preserve commas within names without matching substrings of other artists.
                        song.artists.any { normalized(it.name).length >= 3 && ",${normalizedArtist(it.name)}," in sourceArtists }
                ) &&
                (
                    track.durationSeconds == null || song.duration == null ||
                        abs(track.durationSeconds - song.duration) <= DURATION_TOLERANCE_SECONDS
                )
        }.sortedWith(
            compareByDescending<SongItem> { album.isNotEmpty() && normalized(it.album?.name.orEmpty()) == album }
                .thenByDescending { track.isExplicit == null || it.isExplicit == track.isExplicit }
                .thenByDescending { normalizedTitle(it.title) == title }
                .thenBy { song -> track.durationSeconds?.let { duration -> song.duration?.let { abs(duration - it) } } ?: Long.MAX_VALUE },
        ).firstOrNull()
}
