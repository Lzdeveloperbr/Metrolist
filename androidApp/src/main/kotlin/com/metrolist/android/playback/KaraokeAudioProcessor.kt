package com.metrolist.android.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.metrolist.shared.playback.KaraokeMode
import com.metrolist.shared.playback.VocalReducer
import java.nio.ByteBuffer

private const val STEREO_FRAME_BYTES = 4

/** Runs stereo PCM16 through a [VocalReducer] while [KaraokeMode] is on, and passes everything else through. */
@OptIn(UnstableApi::class)
internal class KaraokeAudioProcessor : BaseAudioProcessor() {
    private var reducer: VocalReducer? = null
    private var hasPlayed = false
    private var samples = ShortArray(0)
    private var reduced = ShortArray(0)
    private var pendingInput = AudioProcessor.EMPTY_BUFFER
    private var pendingOutput = AudioProcessor.EMPTY_BUFFER
    private val passthrough = PassthroughView()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Without two channels there is no center to tell a voice by.
        val isStereoPcm16 = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2
        return if (isStereoPcm16) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (pendingOutput.hasRemaining()) return
        releasePassthrough()
        if (!inputBuffer.hasRemaining()) return
        val active = activeReducer()
        hasPlayed = true
        if (active == null) {
            pendingInput = inputBuffer
            pendingOutput = passthrough.of(inputBuffer)
            return
        }
        val frames = inputBuffer.remaining() / STEREO_FRAME_BYTES
        if (samples.size < frames * 2) samples = ShortArray(frames * 2)
        val capacity = (frames + VocalReducer.HOP + VocalReducer.SIZE) * 2
        if (reduced.size < capacity) reduced = ShortArray(capacity)
        // Media3 PCM buffers use native byte order, which the short views inherit.
        inputBuffer.asShortBuffer().get(samples, 0, frames * 2)
        inputBuffer.position(inputBuffer.limit())
        var written = active.process(samples, frames, reduced)
        if (active.isIdle) {
            written += active.drain(reduced, written)
            reducer = null
        }
        write(written)
    }

    /** Null while the PCM stays as it is. After the mode ends, the reducer still fades the voice back in. */
    private fun activeReducer(): VocalReducer? {
        val enabled = KaraokeMode.enabled.value
        if (reducer == null && enabled) reducer = VocalReducer(inputAudioFormat.sampleRate, fadesIn = hasPlayed)
        return reducer?.also { it.enabled = enabled }
    }

    private fun write(frames: Int) {
        if (frames == 0) return
        val output = replaceOutputBuffer(frames * STEREO_FRAME_BYTES)
        output.asShortBuffer().put(reduced, 0, frames * 2)
        output.position(frames * STEREO_FRAME_BYTES)
        output.flip()
    }

    override fun getOutput(): ByteBuffer {
        if (pendingInput !== AudioProcessor.EMPTY_BUFFER) {
            super.getOutput()
            return pendingOutput
        }
        // The frames that the reducer still holds follow once the last output was read.
        reducer?.takeIf { super.isEnded() && it.hasPendingFrames }?.let { write(it.drain(reduced)) }
        return super.getOutput()
    }

    override fun isEnded(): Boolean = super.isEnded() && !pendingOutput.hasRemaining() && reducer?.hasPendingFrames != true

    override fun onQueueEndOfStream() {
        if (!pendingOutput.hasRemaining()) releasePassthrough()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) = startOver()

    override fun onReset() {
        startOver()
        passthrough.reset()
        samples = ShortArray(0)
        reduced = ShortArray(0)
    }

    private fun startOver() {
        pendingInput = AudioProcessor.EMPTY_BUFFER
        pendingOutput = AudioProcessor.EMPTY_BUFFER
        reducer = null
        hasPlayed = false
    }

    private fun releasePassthrough() {
        if (pendingInput === AudioProcessor.EMPTY_BUFFER) return
        pendingInput.position(pendingInput.limit())
        pendingInput = AudioProcessor.EMPTY_BUFFER
        pendingOutput = AudioProcessor.EMPTY_BUFFER
    }
}
