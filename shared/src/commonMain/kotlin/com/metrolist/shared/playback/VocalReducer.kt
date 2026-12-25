package com.metrolist.shared.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Takes the lead voice out of stereo PCM16, to sing along with. Mixes keep it in the center, so every frequency within reach
 * of a voice loses what both channels have in common. Instruments to the sides stay, and so do the bass and the kick drum.
 *
 * The output lags behind the input by less than a window. [drain] returns the frames that are still missing, so both have the
 * same length in the end.
 */
class VocalReducer(
    sampleRate: Int,
    fadesIn: Boolean = true,
) {
    /** Turning it on or off fades within about a tenth of a second. */
    var enabled = true

    private val cosines = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
    private val sines = FloatArray(SIZE / 2) { sin(2 * PI * it / SIZE).toFloat() }
    private val window = FloatArray(SIZE) { sqrt(0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
    private val reach =
        FloatArray(SIZE / 2 + 1) { bin ->
            val hz = bin.toFloat() * sampleRate / SIZE
            smoothStep(hz, 110f, 220f) * (1f - 0.6f * smoothStep(hz, 9_000f, 14_000f))
        }
    private val monoHops = MONO_SECONDS * sampleRate / HOP

    private val leftInput = FloatArray(SIZE)
    private val rightInput = FloatArray(SIZE)
    private val leftOutput = FloatArray(SIZE)
    private val rightOutput = FloatArray(SIZE)
    private val real = FloatArray(SIZE)
    private val imaginary = FloatArray(SIZE)
    private val leftPower = FloatArray(SIZE / 2 + 1)
    private val rightPower = FloatArray(SIZE / 2 + 1)
    private val commonPower = FloatArray(SIZE / 2 + 1)

    private var collected = 0
    private var skipped = 0
    private var pendingFrames = 0
    private var strength = if (fadesIn) 0f else 1f
    private var hopsWithoutSides = 0

    /** Whether the voice is back at its full level, so that the caller can [drain] and leave the PCM alone. */
    val isIdle: Boolean get() = !enabled && strength == 0f

    val hasPendingFrames: Boolean get() = pendingFrames > 0

    /** Reads [frames] of interleaved stereo and returns how many frames it wrote. That can be up to [HOP] more. */
    fun process(
        input: ShortArray,
        frames: Int,
        output: ShortArray,
    ): Int {
        var written = 0
        for (frame in 0 until frames) {
            pendingFrames++
            if (collect(input[2 * frame].toFloat(), input[2 * frame + 1].toFloat())) written += emit(output, written)
        }
        return written
    }

    /** Writes the frames that are still missing after [offset] and starts over. There are fewer than [SIZE]. */
    fun drain(
        output: ShortArray,
        offset: Int = 0,
    ): Int {
        var written = 0
        while (pendingFrames > 0) {
            if (collect(0f, 0f)) written += emit(output, offset + written)
        }
        reset()
        return written
    }

    fun reset() {
        for (buffer in arrayOf(leftInput, rightInput, leftOutput, rightOutput, leftPower, rightPower, commonPower)) buffer.fill(0f)
        collected = 0
        skipped = 0
        pendingFrames = 0
        strength = 0f
        hopsWithoutSides = 0
    }

    private fun collect(
        left: Float,
        right: Float,
    ): Boolean {
        leftInput[SIZE - HOP + collected] = left
        rightInput[SIZE - HOP + collected] = right
        collected++
        if (collected < HOP) return false
        collected = 0
        transform()
        return true
    }

    private fun emit(
        output: ShortArray,
        offset: Int,
    ): Int {
        // The first windows start before the first frame.
        val from = min(SIZE - HOP - skipped, HOP)
        skipped += from
        val count = min(HOP - from, pendingFrames)
        for (index in 0 until count) {
            output[2 * (offset + index)] = leftOutput[from + index].toPcm16()
            output[2 * (offset + index) + 1] = rightOutput[from + index].toPcm16()
        }
        pendingFrames -= count
        for (buffer in arrayOf(leftOutput, rightOutput)) {
            buffer.copyInto(buffer, 0, HOP, SIZE)
            buffer.fill(0f, SIZE - HOP, SIZE)
        }
        return count
    }

    private fun transform() {
        for (index in 0 until SIZE) {
            real[index] = leftInput[index] * window[index]
            imaginary[index] = rightInput[index] * window[index]
        }
        for (buffer in arrayOf(leftInput, rightInput)) buffer.copyInto(buffer, 0, HOP, SIZE)
        fourier(real, imaginary)
        // A mono recording has nothing but a center, and would lose everything.
        val target = if (enabled && hopsWithoutSides <= monoHops) 1f else 0f
        strength = if (target > strength) min(target, strength + FADE_STEP) else maxOf(target, strength - FADE_STEP)
        removeCenter()
        fourier(imaginary, real)
        val scale = 1f / (2f * SIZE)
        for (index in 0 until SIZE) {
            leftOutput[index] += real[index] * window[index] * scale
            rightOutput[index] += imaginary[index] * window[index] * scale
        }
    }

    private fun removeCenter() {
        var center = 0.0
        var sides = 0.0
        for (bin in 0..SIZE / 2) {
            // One transform holds the left channel as its real input and the right one as its imaginary input.
            val mirror = (SIZE - bin) and (SIZE - 1)
            var leftReal = (real[bin] + real[mirror]) / 2
            var leftImaginary = (imaginary[bin] - imaginary[mirror]) / 2
            var rightReal = (imaginary[bin] + imaginary[mirror]) / 2
            var rightImaginary = (real[mirror] - real[bin]) / 2
            val leftNow = leftReal * leftReal + leftImaginary * leftImaginary
            val rightNow = rightReal * rightReal + rightImaginary * rightImaginary
            val commonNow = leftReal * rightReal + leftImaginary * rightImaginary
            center += leftNow + rightNow + 2 * commonNow
            sides += leftNow + rightNow - 2 * commonNow
            leftPower[bin] += (leftNow - leftPower[bin]) * SMOOTHING
            rightPower[bin] += (rightNow - rightPower[bin]) * SMOOTHING
            commonPower[bin] += (commonNow - commonPower[bin]) * SMOOTHING
            val sum = leftPower[bin] + rightPower[bin]
            val common = commonPower[bin]
            if (common > 0f && strength > 0f) {
                // How much of the sum of both channels is in the center, less for what leans to one side.
                val share = min(1f, 4 * common / (sum + 2 * common))
                val balance = 4 * leftPower[bin] * rightPower[bin] / (sum * sum)
                val amount = share * balance * balance * reach[bin] * strength / 2
                val centerReal = amount * (leftReal + rightReal)
                val centerImaginary = amount * (leftImaginary + rightImaginary)
                leftReal -= centerReal
                leftImaginary -= centerImaginary
                rightReal -= centerReal
                rightImaginary -= centerImaginary
            }
            real[bin] = leftReal - rightImaginary
            imaginary[bin] = leftImaginary + rightReal
            if (mirror != bin) {
                real[mirror] = leftReal + rightImaginary
                imaginary[mirror] = rightReal - leftImaginary
            }
        }
        if (center > SILENCE) hopsWithoutSides = if (sides < center * MONO_RATIO) hopsWithoutSides + 1 else 0
    }

    /** An in-place radix-2 transform. With the arguments swapped it is the inverse one, without its scale. */
    private fun fourier(
        real: FloatArray,
        imaginary: FloatArray,
    ) {
        var reversed = 0
        for (index in 1 until SIZE) {
            var bit = SIZE shr 1
            while (reversed and bit != 0) {
                reversed = reversed xor bit
                bit = bit shr 1
            }
            reversed = reversed or bit
            if (index < reversed) {
                val keptReal = real[index]
                real[index] = real[reversed]
                real[reversed] = keptReal
                val keptImaginary = imaginary[index]
                imaginary[index] = imaginary[reversed]
                imaginary[reversed] = keptImaginary
            }
        }
        var half = 1
        while (half < SIZE) {
            val stride = SIZE / 2 / half
            for (start in 0 until SIZE step 2 * half) {
                for (offset in 0 until half) {
                    val cosine = cosines[offset * stride]
                    val sine = sines[offset * stride]
                    val upper = start + offset
                    val lower = upper + half
                    val turnedReal = real[lower] * cosine + imaginary[lower] * sine
                    val turnedImaginary = imaginary[lower] * cosine - real[lower] * sine
                    real[lower] = real[upper] - turnedReal
                    imaginary[lower] = imaginary[upper] - turnedImaginary
                    real[upper] += turnedReal
                    imaginary[upper] += turnedImaginary
                }
            }
            half *= 2
        }
    }

    companion object {
        const val SIZE = 4096
        const val HOP = SIZE / 4
        private const val SMOOTHING = 0.6f
        private const val FADE_STEP = 0.2f
        private const val MONO_SECONDS = 4
        private const val MONO_RATIO = 3e-5
        private const val SILENCE = 1e9

        private fun smoothStep(
            value: Float,
            from: Float,
            to: Float,
        ): Float {
            val position = ((value - from) / (to - from)).coerceIn(0f, 1f)
            return position * position * (3 - 2 * position)
        }

        private fun Float.toPcm16(): Short = roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}
