package com.metrolist.android.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.metrolist.shared.playback.effects.SoundEffect
import com.metrolist.shared.playback.effects.SoundEffectFilter
import com.metrolist.shared.settings.Settings
import java.nio.ByteBuffer

/** Runs stereo PCM16 through a [SoundEffectFilter] while a [SoundEffect] changes the samples, and passes everything else through. */
@OptIn(UnstableApi::class)
internal class SoundEffectAudioProcessor(
    private val effect: () -> SoundEffect = { Settings.shared.soundEffect },
) : BaseAudioProcessor() {
    private var filter: SoundEffectFilter? = null
    private var hasPlayed = false
    private var samples = ShortArray(0)
    private var pendingInput = AudioProcessor.EMPTY_BUFFER
    private var pendingOutput = AudioProcessor.EMPTY_BUFFER
    private val passthrough = PassthroughView()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val isStereoPcm16 = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2
        return if (isStereoPcm16) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (pendingOutput.hasRemaining()) return
        releasePassthrough()
        if (!inputBuffer.hasRemaining()) return
        val active = activeFilter()
        hasPlayed = true
        if (active == null) {
            pendingInput = inputBuffer
            pendingOutput = passthrough.of(inputBuffer)
            return
        }
        val count = inputBuffer.remaining() / 2
        if (samples.size < count) samples = ShortArray(count)
        // Media3 PCM buffers use native byte order, which the short views inherit.
        inputBuffer.asShortBuffer().get(samples, 0, count)
        inputBuffer.position(inputBuffer.limit())
        active.process(samples, count / 2)
        val output = replaceOutputBuffer(count * 2)
        output.asShortBuffer().put(samples, 0, count)
        output.position(count * 2)
        output.flip()
    }

    /** Null while the PCM stays as it is. After an effect ends, its filter still fades it out. */
    private fun activeFilter(): SoundEffectFilter? {
        val wanted = effect()
        if (filter == null && wanted.changesSamples) filter = SoundEffectFilter(inputAudioFormat.sampleRate, fadesIn = hasPlayed)
        filter?.effect = wanted
        if (filter?.isIdle == true) filter = null
        return filter
    }

    override fun getOutput(): ByteBuffer {
        if (pendingInput === AudioProcessor.EMPTY_BUFFER) return super.getOutput()
        super.getOutput()
        return pendingOutput
    }

    override fun isEnded(): Boolean = super.isEnded() && !pendingOutput.hasRemaining()

    override fun onQueueEndOfStream() {
        if (!pendingOutput.hasRemaining()) releasePassthrough()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) = startOver()

    override fun onReset() {
        startOver()
        passthrough.reset()
        samples = ShortArray(0)
    }

    private fun startOver() {
        pendingInput = AudioProcessor.EMPTY_BUFFER
        pendingOutput = AudioProcessor.EMPTY_BUFFER
        filter = null
        hasPlayed = false
    }

    private fun releasePassthrough() {
        if (pendingInput === AudioProcessor.EMPTY_BUFFER) return
        pendingInput.position(pendingInput.limit())
        pendingInput = AudioProcessor.EMPTY_BUFFER
        pendingOutput = AudioProcessor.EMPTY_BUFFER
    }
}
