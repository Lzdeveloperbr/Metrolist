/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.playback

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.KIND_DOWNLOAD
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.isPodcast
import com.metrolist.shared.repository.LyricsRepository
import com.metrolist.shared.youtube.playback.PlaybackNetworkStateStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

/** Looks up the lyrics of downloaded songs, so that they also show without a connection. */
internal class DownloadedLyrics(
    private val scope: CoroutineScope,
    private val database: MusicDatabase,
    private val lyrics: LyricsRepository,
) {
    private val oneAtATime = Mutex()

    /** Saves the lyrics of a new download without holding up the next one. */
    fun saveSoon(song: SongItem) {
        scope.launch { save(song) }
    }

    /** The downloaded songs without saved lyrics. */
    suspend fun missingSongIds(): List<String> {
        val dao = database.dao()
        val downloaded = dao.cachedAudioByLastAccessed(KIND_DOWNLOAD).map { it.songId }
        val withLyrics = downloaded.chunked(IDS_PER_QUERY).flatMapTo(mutableSetOf()) { dao.cachedLyricsIds(it) }
        return downloaded.filterNot(withLyrics::contains)
    }

    /** Catches up with older downloads. The lyrics services are free ones, so a large library takes several days. */
    suspend fun saveMissing(songIds: List<String>) {
        // In a random order, the songs whose search keeps failing do not hold up the others.
        for (songId in songIds.shuffled().take(SONGS_PER_CATCH_UP)) {
            val network = PlaybackNetworkStateStore.current
            if (!network.connected || network.isCellular) return
            database.dao().getSongById(songId)?.let { save(it.toSongItem()) }
            delay(PAUSE_BETWEEN_SONGS)
        }
    }

    private suspend fun save(song: SongItem) {
        if (song.isPodcast) return
        try {
            oneAtATime.withLock { lyrics.saveForOffline(song) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "lyrics were not saved songId=%s", song.id)
        }
    }

    private companion object {
        const val TAG = "DownloadedLyrics"
        const val IDS_PER_QUERY = 500
        const val SONGS_PER_CATCH_UP = 150
        val PAUSE_BETWEEN_SONGS = 1.seconds
    }
}
