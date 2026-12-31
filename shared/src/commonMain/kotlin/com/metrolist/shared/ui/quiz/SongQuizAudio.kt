package com.metrolist.shared.ui.quiz

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.playback.PlaybackUiState
import com.metrolist.shared.ui.wrapped.WrappedAudioLibrary
import com.metrolist.shared.ui.wrapped.WrappedAudioPlayer
import com.metrolist.shared.ui.wrapped.createWrappedAudioLibrary
import com.metrolist.shared.ui.wrapped.createWrappedAudioPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Plays the songs of the quiz with the recap's player, so that they reach neither the queue nor the notification, which would
 * give the answer away, nor the listening history. The regular music pauses meanwhile and continues afterwards.
 */
internal class SongQuizAudio(
    private val controller: PlaybackController,
    private val scope: CoroutineScope,
    private val onInterrupted: () -> Unit,
) {
    private val downloadScope = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
    private val downloads = Semaphore(2)
    private val files = mutableMapOf<String, Deferred<String>>()
    private var library: WrappedAudioLibrary? = null
    private var player: WrappedAudioPlayer? = null
    private var ownsOutput = false
    private var playback = PlaybackUiState()
    private var pausedSong: SongItem? = null

    fun onPlaybackChanged(state: PlaybackUiState) {
        playback = state
    }

    /** Loads [song] ahead of its question. */
    fun prepare(song: SongItem) {
        val library = library ?: createWrappedAudioLibrary { scope.launch { interrupt() } }.also { library = it }
        if (files[song.id]?.isCancelled == true) files -= song.id
        files.getOrPut(song.id) { downloadScope.async { downloads.withPermit { library.prepare(song) } } }
    }

    /** Plays [song] from its beginning. Returns false when that is impossible. */
    suspend fun play(song: SongItem): Boolean {
        silence()
        return try {
            prepare(song)
            val path = withTimeoutOrNull(LOADING_TIMEOUT) { files.getValue(song.id).await() } ?: return false
            takeOutput()
            val next =
                createWrappedAudioPlayer(
                    onEnded = {},
                    onFailure = { scope.launch { interrupt() } },
                    onInterrupted = { scope.launch { interrupt() } },
                    volume = controller.playbackVolume?.value ?: 1f,
                )
            player = next
            next.prepare(path)
            next.play()
            true
        } catch (error: CancellationException) {
            // A failed download arrives as a cancellation of its own job.
            currentCoroutineContext().ensureActive()
            silence()
            false
        } catch (_: Exception) {
            silence()
            false
        }
    }

    fun silence() {
        player?.close()
        player = null
    }

    /** Ends the session. With [resume], the music that the quiz paused goes on. */
    fun close(resume: Boolean = true) {
        release()
        val paused = pausedSong
        pausedSong = null
        if (resume && paused != null && !playback.isPlaying && playback.currentSong?.id == paused.id) controller.togglePlayPause()
    }

    private suspend fun takeOutput() {
        if (ownsOutput) return
        if (playback.isPlaying) {
            pausedSong = playback.currentSong
            controller.togglePlayPause()
            val _ = withTimeoutOrNull(3.seconds) { controller.state.first { !it.isPlaying } }
        }
        library?.activate()
        ownsOutput = true
    }

    /** A call, unplugged headphones or other music. */
    private fun interrupt() {
        release()
        pausedSong = null
        onInterrupted()
    }

    private fun release() {
        silence()
        downloadScope.coroutineContext.job.cancelChildren()
        files.clear()
        library?.close()
        library = null
        ownsOutput = false
    }

    private companion object {
        val LOADING_TIMEOUT = 25.seconds
    }
}
