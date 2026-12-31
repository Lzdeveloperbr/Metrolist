package com.metrolist.shared.playback.effects

import com.metrolist.shared.equalizer.EqualizerProfile
import com.metrolist.shared.equalizer.FilterType
import com.metrolist.shared.equalizer.ParametricEqBand
import com.metrolist.shared.equalizer.ParametricEqualizer
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FADE_SECONDS = 0.04f
private const val FULL_SCALE = 32768f
private const val LOW_CUT_HZ = 150f

/** A low shelf takes the kick and the bass up. The preamp makes room for it, and the limiter of the equalizer catches the rest. */
private val bassProfile =
    EqualizerProfile(
        id = "bass_effect",
        name = "",
        bands = listOf(ParametricEqBand(frequency = 90.0, gain = 8.0, q = 0.7, filterType = FilterType.LSC)),
        preamp = -2.5,
    )

private class ReverbShape(
    /** How much of the echo returns, from 0 to 1. More makes the room larger. */
    val feedback: Float,
    /** How much of the treble every echo loses. */
    val damping: Float,
    val wet: Float,
    val dry: Float,
)

private val slowedReverb = ReverbShape(feedback = 0.89f, damping = 0.35f, wet = 0.45f, dry = 0.8f)
private val orbitReverb = ReverbShape(feedback = 0.72f, damping = 0.4f, wet = 0.35f, dry = 0.9f)
private val concertReverb = ReverbShape(feedback = 0.9f, damping = 0.25f, wet = 0.65f, dry = 0.7f)

/**
 * Applies [effect] to interleaved stereo PCM16 in place, without changing the number of frames. A new effect takes over with a
 * short fade through the original sound. With [fadesIn], the first effect does so too.
 */
class SoundEffectFilter(
    private val sampleRate: Int,
    fadesIn: Boolean,
) {
    var effect = SoundEffect.NONE
    private var current: SoundEffect? = null
    private var level = 0f
    private var startsAtOnce = !fadesIn
    private val fadeStep = 1f / (FADE_SECONDS * sampleRate)
    private var output = FloatArray(0)
    private var limiter = ParametricEqualizer(sampleRate, channelCount = 2)
    private var orbit = StereoOrbit(sampleRate)
    private var reverb = StereoReverb(sampleRate)

    /** Whether the samples pass unchanged from here on. */
    val isIdle: Boolean get() = level == 0f && !effect.changesSamples

    fun process(
        samples: ShortArray,
        frames: Int,
    ) {
        var start = 0
        while (start < frames) {
            if (current != effect && level == 0f) switchEffect()
            if (isIdle) return
            val isLeaving = current != effect
            val left = frames - start
            val count = if (isLeaving) minOf(left, ceil(level / fadeStep).toInt().coerceAtLeast(1)) else left
            render(samples, start, count)
            mix(samples, start, count, target = if (isLeaving) 0f else 1f)
            start += count
        }
    }

    private fun switchEffect() {
        current = effect
        limiter = ParametricEqualizer(sampleRate, channelCount = 2).apply { if (effect == SoundEffect.BASS) update(bassProfile) }
        orbit = StereoOrbit(sampleRate)
        reverb = StereoReverb(sampleRate)
        if (startsAtOnce && effect.changesSamples) level = 1f
        startsAtOnce = false
    }

    private fun render(
        samples: ShortArray,
        start: Int,
        count: Int,
    ) {
        if (output.size < count * 2) output = FloatArray(count * 2)
        for (i in 0 until count * 2) output[i] = samples[start * 2 + i] / FULL_SCALE
        when (current) {
            SoundEffect.SLOWED -> {
                reverb.process(output, count, slowedReverb)
            }

            SoundEffect.CONCERT -> {
                reverb.process(output, count, concertReverb)
            }

            SoundEffect.ORBIT -> {
                orbit.process(output, count)
                reverb.process(output, count, orbitReverb)
            }

            else -> {}
        }
        limiter.processPcmFloat(output, count * 2)
    }

    private fun mix(
        samples: ShortArray,
        start: Int,
        count: Int,
        target: Float,
    ) {
        for (i in 0 until count) {
            if (level != target) level = if (target > level) minOf(target, level + fadeStep) else maxOf(target, level - fadeStep)
            for (channel in 0..1) {
                val at = (start + i) * 2 + channel
                val original = samples[at].toFloat()
                val changed = output[i * 2 + channel] * FULL_SCALE
                samples[at] = (original + (changed - original) * level).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
    }
}

/** Freeverb, the public domain design by Jezar at Dreampoint, with less bass in the echo. */
private class StereoReverb(
    sampleRate: Int,
) {
    private val left = ReverbSide(sampleRate, spread = 0)
    private val right = ReverbSide(sampleRate, spread = 23)
    private val lowCut = (2 * PI * LOW_CUT_HZ / sampleRate).toFloat()
    private var low = 0f
    private var input = FloatArray(0)
    private var echo = FloatArray(0)

    fun process(
        samples: FloatArray,
        frames: Int,
        shape: ReverbShape,
    ) {
        if (input.size < frames) {
            input = FloatArray(frames)
            echo = FloatArray(frames)
        }
        for (i in 0 until frames) {
            val sum = (samples[i * 2] + samples[i * 2 + 1]) * 0.015f
            low += lowCut * (sum - low)
            input[i] = sum - low
        }
        for (i in 0 until frames * 2) samples[i] *= shape.dry
        left.process(input, echo, frames, shape)
        for (i in 0 until frames) samples[i * 2] += echo[i] * shape.wet
        right.process(input, echo, frames, shape)
        for (i in 0 until frames) samples[i * 2 + 1] += echo[i] * shape.wet
    }
}

private class ReverbSide(
    sampleRate: Int,
    spread: Int,
) {
    private val combs = arrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617).map { EchoLine((it + spread) * sampleRate / 44_100) }
    private val allPasses = arrayOf(556, 441, 341, 225).map { EchoLine((it + spread) * sampleRate / 44_100) }

    fun process(
        input: FloatArray,
        output: FloatArray,
        frames: Int,
        shape: ReverbShape,
    ) {
        output.fill(0f, 0, frames)
        combs.forEach { it.addComb(input, output, frames, shape.feedback, shape.damping) }
        allPasses.forEach { it.applyAllPass(output, frames) }
    }
}

private class EchoLine(
    size: Int,
) {
    private val line = FloatArray(size)
    private var at = 0
    private var damped = 0f

    fun addComb(
        input: FloatArray,
        output: FloatArray,
        frames: Int,
        feedback: Float,
        damping: Float,
    ) {
        for (i in 0 until frames) {
            val echo = line[at]
            damped = echo + (damped - echo) * damping
            line[at] = input[i] + damped * feedback
            if (++at == line.size) at = 0
            output[i] += echo
        }
    }

    fun applyAllPass(
        samples: FloatArray,
        frames: Int,
    ) {
        for (i in 0 until frames) {
            val echo = line[at]
            val sample = samples[i]
            line[at] = sample + echo * 0.5f
            if (++at == line.size) at = 0
            samples[i] = echo - sample
        }
    }
}

private const val ORBIT_SECONDS = 10
private const val AIM_FRAMES = 64

/** Moves the music around the head. The far ear gets it quieter, darker and up to 0.6 ms later. */
private class StereoOrbit(
    sampleRate: Int,
) {
    private val left = Ear(side = -1f, sampleRate)
    private val right = Ear(side = 1f, sampleRate)
    private val turnFrames = sampleRate / AIM_FRAMES * AIM_FRAMES * ORBIT_SECONDS
    private var frame = 0

    fun process(
        samples: FloatArray,
        frames: Int,
    ) {
        for (i in 0 until frames) {
            if (frame % AIM_FRAMES == 0) {
                val angle = 2 * PI * (frame + AIM_FRAMES) / turnFrames
                val pan = sin(angle).toFloat()
                val front = cos(angle).toFloat()
                left.aim(pan, front)
                right.aim(pan, front)
            }
            val middle = (samples[i * 2] + samples[i * 2 + 1]) / 2
            // A narrower image is easier to follow around.
            val side = (samples[i * 2] - samples[i * 2 + 1]) * 0.175f
            samples[i * 2] = left.hear(middle + side)
            samples[i * 2 + 1] = right.hear(middle - side)
            if (++frame == turnFrames) frame = 0
        }
    }
}

/** The values glide to where [aim] points within [AIM_FRAMES], so that the movement makes no noise. */
private class Ear(
    private val side: Float,
    sampleRate: Int,
) {
    private val longestDelay = 0.0006f * sampleRate
    private val line = FloatArray(longestDelay.toInt() + 2)
    private var at = 0
    private var low = 0f
    private var gain = gainFor(0f)
    private var delay = 0f
    private var openness = 1f
    private var gainStep = 0f
    private var delayStep = 0f
    private var opennessStep = 0f

    private fun gainFor(facing: Float) = 0.25f + 0.75f * sin((1 + facing) * PI / 4).toFloat()

    fun aim(
        pan: Float,
        front: Float,
    ) {
        val facing = pan * side
        val far = maxOf(0f, -facing)
        val behind = maxOf(0f, -front)
        gainStep = (gainFor(facing) - gain) / AIM_FRAMES
        delayStep = (far * longestDelay - delay) / AIM_FRAMES
        opennessStep = (1 - 0.65f * far - 0.2f * behind - openness) / AIM_FRAMES
    }

    fun hear(sample: Float): Float {
        gain += gainStep
        delay = (delay + delayStep).coerceIn(0f, longestDelay)
        openness += opennessStep
        line[at] = sample
        val whole = delay.toInt()
        val newer = line[wrap(at - whole)]
        val older = line[wrap(at - whole - 1)]
        if (++at == line.size) at = 0
        low += openness * (newer + (older - newer) * (delay - whole) - low)
        return low * gain
    }

    private fun wrap(index: Int) = if (index < 0) index + line.size else index
}
