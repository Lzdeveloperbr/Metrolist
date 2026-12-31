package com.metrolist.shared.ui.newyear

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.playback.PlaybackController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The song that is playing when [year] begins. Its second [moment] falls on midnight. */
@Serializable
internal data class NewYearSong(
    val song: SongItem,
    val moment: Int,
    val year: Int,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(saved: String): NewYearSong? =
            try {
                saved.takeIf(String::isNotEmpty)?.let { json.decodeFromString<NewYearSong>(it) }
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        fun save(choice: NewYearSong) {
            Settings.shared.newYearSongJson = json.encodeToString(choice)
        }
    }
}

/** When the song has to start. At another speed, the way to its moment takes longer or shorter. */
internal fun NewYearSong.startsAt(
    midnight: Instant,
    speed: Float,
): Instant = midnight - (moment / speed.toDouble()).seconds

/** Loading a song takes about this long. */
private val HEAD_START = 1.seconds

/** A phone that slept in between wakes up late, so long waits check the clock again. */
private val LONGEST_WAIT = 20.seconds
private val LONGEST_LOAD = 20.seconds

/** Differences that nobody hears are not worth a jump. */
private val SMALLEST_JUMP = 150.milliseconds

/** Waits for the time to start [choice], plays it, and moves it so that its moment falls on [midnight]. */
internal suspend fun PlaybackController.playIntoNewYear(
    choice: NewYearSong,
    midnight: Instant,
    clock: Clock = Clock.System,
) {
    while (true) {
        val left = choice.startsAt(midnight, state.value.playbackSpeed) - clock.now() - HEAD_START
        if (left <= Duration.ZERO) break
        delay(minOf(left, LONGEST_WAIT))
    }
    if (clock.now() >= midnight) return
    playNow(choice.song)
    if (!isSoonPlaying(choice.song)) return
    // The player reports a steady position only a moment after it starts.
    delay(700.milliseconds)
    val target = choice.moment.seconds - (midnight - clock.now()) * state.value.playbackSpeed.toDouble()
    if (target > Duration.ZERO && (currentPositionMs().milliseconds - target).absoluteValue > SMALLEST_JUMP) {
        seekTo(target.inWholeMilliseconds)
    }
}

/** Plays [song] at once. What was in the queue goes on afterwards. */
private suspend fun PlaybackController.playNow(song: SongItem) {
    if (state.value.currentSong != null) {
        playNext(listOf(song))
        val isNext = withTimeoutOrNull(2.seconds) { state.first { it.queue.getOrNull(it.currentQueueIndex + 1)?.id == song.id } } != null
        if (isNext) {
            skipToNext()
            resumePlayback()
            return
        }
    }
    playQueue(listOf(song))
}

/** Plays [choice] from its moment, for the user to hear whether it fits. */
internal suspend fun PlaybackController.previewMoment(choice: NewYearSong) {
    if (state.value.currentSong?.id != choice.song.id) {
        playQueue(listOf(choice.song))
        if (!isSoonPlaying(choice.song)) return
    }
    seekTo(choice.moment * 1_000L)
    resumePlayback()
}

private suspend fun PlaybackController.isSoonPlaying(song: SongItem): Boolean =
    withTimeoutOrNull(LONGEST_LOAD) { state.first { it.currentSong?.id == song.id && it.isPlaying } } != null
