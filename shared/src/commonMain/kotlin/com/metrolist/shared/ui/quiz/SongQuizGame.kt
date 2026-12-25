package com.metrolist.shared.ui.quiz

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.BlockedContent
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.playback.PlaybackUiState
import com.metrolist.shared.youtube.playback.PlaybackNetworkStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal const val QUIZ_OPTIONS = 4
private const val QUIZ_ROUNDS = 10

/** Songs that take the place of those that YouTube Music refuses to play. */
private const val SPARE_ROUNDS = 5
private const val MAX_POINTS = 100
private const val MIN_POINTS = 10
private val ANSWER_TIME = 15.seconds

/** Leaves out jingles and hour-long mixes, which would take long to load. */
private const val MIN_SECONDS = 60L
private val SONG_SECONDS = MIN_SECONDS..720L

/** A [song] to recognize by its beginning, and the [options] to pick it from. */
internal class SongQuizRound(
    val song: SongItem,
    val options: List<SongItem>,
)

internal enum class SongQuizPhase {
    SETUP,
    LOADING,
    LISTENING,
    ANSWERED,
    PAUSED,
    RESULT,
}

/** The title without additions such as "(Ao Vivo)" or "- Remastered", which would let two versions of a song meet. */
private fun quizTitle(title: String): String {
    val name =
        title
            .substringBefore(" - ")
            .substringBefore(" (")
            .substringBefore(" [")
            .lowercase()
            .filter(Char::isLetterOrDigit)
    return name.ifEmpty { title }
}

/** Songs that the user knows: the liked ones and those played most. Without a connection only the downloaded ones play. */
internal suspend fun MusicDatabase.songQuizSongs(): List<SongItem> {
    val dao = dao()
    val songs =
        if (PlaybackNetworkStateStore.current.connected) {
            dao.mostPlayedSongs(fromTimeStamp = 0L, limit = 200).first() + dao.likedSongsByRowIdAsc().first()
        } else {
            dao.downloadedSongsByPlayTimeAsc().first()
        }
    return BlockedContent
        .filterItems(songs.map { it.toSongItem() })
        .filterIsInstance<SongItem>()
        .filter { !it.isUnavailable && it.podcastId == null && it.artists.isNotEmpty() && (it.duration ?: MIN_SECONDS) in SONG_SECONDS }
        .distinctBy { quizTitle(it.title) }
}

internal fun songQuizRounds(
    songs: List<SongItem>,
    random: Random = Random,
): List<SongQuizRound> {
    if (songs.size < QUIZ_OPTIONS) return emptyList()
    return songs.shuffled(random).take(QUIZ_ROUNDS + SPARE_ROUNDS).map { song ->
        val artists = song.artists.map { it.name }.toSet()
        val others = songs.filter { it.id != song.id }.shuffled(random)
        // With another song by the same artist, the voice alone does not give the answer away.
        val sameArtist = others.firstOrNull { other -> other.artists.any { it.name in artists } }
        val wrong = (listOfNotNull(sameArtist) + others).distinctBy { it.id }.take(QUIZ_OPTIONS - 1)
        SongQuizRound(song, (wrong + song).shuffled(random))
    }
}

/** One game: ten songs for one player, or five for each of two who take turns. */
@Stable
internal class SongQuizGame(
    controller: PlaybackController,
    private val scope: CoroutineScope,
) {
    var phase by mutableStateOf(SongQuizPhase.SETUP)
        private set
    var rounds by mutableStateOf(emptyList<SongQuizRound>())
        private set
    var index by mutableIntStateOf(0)
        private set
    var playerCount by mutableIntStateOf(1)
        private set

    /** The part of the answer time that is left, from 1 to 0. */
    var remaining by mutableFloatStateOf(1f)
        private set

    /** The option that the player picked, or null when the time ran out. */
    var answer by mutableStateOf<SongItem?>(null)
        private set
    var gained by mutableIntStateOf(0)
        private set
    var isRecord by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    val scores = mutableStateListOf(0, 0)

    /** Whether each question so far was answered correctly. */
    val hits = mutableStateListOf<Boolean>()

    val round: SongQuizRound? get() = rounds.getOrNull(index)
    val turn: Int get() = index % playerCount
    val isLastRound: Boolean get() = index == rounds.lastIndex

    private val audio = SongQuizAudio(controller, scope, onInterrupted = ::pause)
    private var spares = emptyList<SongQuizRound>()
    private var job: Job? = null

    fun onPlaybackChanged(state: PlaybackUiState) = audio.onPlaybackChanged(state)

    fun start(
        songs: List<SongItem>,
        players: Int,
    ) {
        val questions = songQuizRounds(songs)
        if (questions.isEmpty()) return
        // Both players answer the same number of questions.
        val count = minOf(QUIZ_ROUNDS, questions.size).let { it - it % players }
        rounds = questions.take(count)
        spares = questions.drop(count)
        playerCount = players
        scores[0] = 0
        scores[1] = 0
        hits.clear()
        isRecord = false
        failed = false
        index = 0
        load()
    }

    /** Plays the current song from the start, also after an interruption. */
    fun load() {
        job?.cancel()
        phase = SongQuizPhase.LOADING
        answer = null
        gained = 0
        remaining = 1f
        job =
            scope.launch {
                var refused = 0
                while (true) {
                    val song = round?.song ?: return@launch
                    val upcoming = rounds.getOrNull(index + 1)?.song
                    audio.prepare(song)
                    upcoming?.let(audio::prepare)
                    if (audio.play(song)) break
                    val spare = spares.firstOrNull()
                    if (spare == null || ++refused == MAX_REFUSED) {
                        failed = true
                        end(SongQuizPhase.SETUP)
                        return@launch
                    }
                    spares = spares.drop(1)
                    rounds = rounds.toMutableList().also { it[index] = spare }
                }
                phase = SongQuizPhase.LISTENING
                // Not an animation, because the clock must also run for those who turned animations off.
                val start = TimeSource.Monotonic.markNow()
                while (remaining > 0f) {
                    delay(33.milliseconds)
                    remaining = (1f - (start.elapsedNow() / ANSWER_TIME).toFloat()).coerceAtLeast(0f)
                }
                reveal(null)
            }
    }

    fun pick(option: SongItem) {
        if (phase != SongQuizPhase.LISTENING) return
        job?.cancel()
        reveal(option)
    }

    private fun reveal(option: SongItem?) {
        val isRight = option != null && option.id == round?.song?.id
        answer = option
        gained = if (isRight) MIN_POINTS + ((MAX_POINTS - MIN_POINTS) * remaining).roundToInt() else 0
        scores[turn] += gained
        hits += isRight
        phase = SongQuizPhase.ANSWERED
    }

    fun next() {
        if (phase != SongQuizPhase.ANSWERED) return
        if (!isLastRound) {
            index++
            load()
            return
        }
        // Two players share the questions, so only a game alone compares with earlier ones.
        if (playerCount == 1 && scores[0] > Settings.shared.songQuizRecord) {
            isRecord = true
            Settings.shared.songQuizRecord = scores[0]
        }
        end(SongQuizPhase.RESULT)
    }

    /** Stops the music. An open question starts again later, with all of its time. */
    fun pause() {
        audio.silence()
        if (phase != SongQuizPhase.LOADING && phase != SongQuizPhase.LISTENING) return
        job?.cancel()
        phase = SongQuizPhase.PAUSED
    }

    fun close() = audio.close()

    private fun end(next: SongQuizPhase) {
        phase = next
        audio.close()
        // Last, because it may be this very job.
        job?.cancel()
    }

    private companion object {
        const val MAX_REFUSED = 3
    }
}
