package com.metrolist.android.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.cast.CastState
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.announce_songs_text
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.coroutines.resume

/** Lets a song begin before the voice lowers it. */
private const val INTRO_MS = 1_500L

/** A song that goes on from further in was already playing before. */
private const val LATEST_START_MS = 20_000L
private const val ENGINE_START_MS = 10_000L

/** Additions such as "(Official Video)", which nobody says on the radio. */
private val titleAddition = Regex("""\s*[(\[][^)\]]*[)\]]""")

/** Says the name of each new song over its start, like a radio host. */
internal class SongAnnouncer(
    private val context: Context,
    private val player: AndroidPlaybackPlayer,
    private val castState: StateFlow<CastState>,
    private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            var justTurnedOn = false
            snapshotFlow { Settings.shared.announceSongs }.collectLatest { enabled ->
                if (enabled) announceSongs(sample = justTurnedOn)
                justTurnedOn = true
            }
        }
    }

    /** With [sample], the current song is said right away, so that the user hears what the setting does. */
    private suspend fun announceSongs(sample: Boolean) {
        val voice = openVoice() ?: return
        try {
            var saidSongId: String? = null
            var isSample = sample
            combine(player.currentSong, player.isPlaying) { song, playing -> song.takeIf { playing } }
                .distinctUntilChangedBy { it?.id }
                .collectLatest { song ->
                    if (song == null || song.id == saidSongId || song.podcastId != null || castState.value.isConnected) return@collectLatest
                    if (isSample) {
                        isSample = false
                    } else {
                        if (player.currentPosition.value > LATEST_START_MS) return@collectLatest
                        delay(INTRO_MS)
                    }
                    saidSongId = song.id
                    val title = song.title.replace(titleAddition, "").ifBlank { song.title }
                    voice.say(getString(Res.string.announce_songs_text, title, song.artists.joinToString { it.name }))
                }
        } finally {
            voice.close()
        }
    }

    /** Returns null when the device has no voice for the language of the app. */
    private suspend fun openVoice(): SongVoice? {
        val started = CompletableDeferred<Int>()
        val speech = TextToSpeech(context) { started.complete(it) }
        val isReady =
            try {
                withTimeoutOrNull(ENGINE_START_MS) { started.await() } == TextToSpeech.SUCCESS &&
                    withContext(Dispatchers.IO) { speech.setLanguage(Locale.getDefault()) } >= TextToSpeech.LANG_AVAILABLE
            } catch (error: Throwable) {
                speech.shutdown()
                throw error
            }
        if (!isReady) {
            speech.shutdown()
            return null
        }
        return SongVoice(speech, context.getSystemService(AudioManager::class.java))
    }
}

/** The music goes down while the voice speaks, because the voice takes the audio focus for a moment. */
private class SongVoice(
    private val speech: TextToSpeech,
    private val audio: AudioManager,
) {
    private val attributes =
        AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    private val focusListener = AudioManager.OnAudioFocusChangeListener {}
    private val focusRequest =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
        } else {
            null
        }

    init {
        speech.setAudioAttributes(attributes)
    }

    suspend fun say(text: String) {
        if (!requestFocus()) return
        try {
            suspendCancellableCoroutine { continuation ->
                speech.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String) = Unit

                        override fun onDone(utteranceId: String) = finish()

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String) = finish()

                        private fun finish() {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    },
                )
                if (speech.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle.EMPTY, text) != TextToSpeech.SUCCESS) continuation.resume(Unit)
            }
        } finally {
            speech.stop()
            abandonFocus()
        }
    }

    fun close() = speech.shutdown()

    @Suppress("DEPRECATION")
    private fun requestFocus(): Boolean {
        val result =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audio.requestAudioFocus(checkNotNull(focusRequest))
            } else {
                audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audio.abandonAudioFocusRequest(checkNotNull(focusRequest))
        } else {
            audio.abandonAudioFocus(focusListener)
        }
    }
}
