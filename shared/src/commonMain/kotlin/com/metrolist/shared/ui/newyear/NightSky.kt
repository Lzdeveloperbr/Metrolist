package com.metrolist.shared.ui.newyear

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import kotlin.random.Random

private val SkyTop = Color(0xFF040817)
private val SkyMiddle = Color(0xFF0A1734)
private val SkyBottom = Color(0xFF123F36)
private val FarHills = Color(0xFF071C1B)
private val NearHills = Color(0xFF020807)
private val TownLight = Color(0xFFFFC97A)

private class Star(
    val position: Offset,
    val radius: Float,
    val alpha: Float,
)

/** A clear night over hills with a few lights, the same one on every page about the New Year. */
internal class NightSky(
    size: Size,
    density: Density,
    /** How much of the height the hills take. */
    private val hillHeight: Float = 0.12f,
) {
    private val sky = Brush.verticalGradient(0f to SkyTop, 0.55f to SkyMiddle, 1f to SkyBottom)
    private val random = Random(2027)
    private val dp = density.density
    private val stars =
        List((size.width * size.height / (dp * dp) / 3_600).toInt().coerceIn(12, 110)) {
            Star(
                Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * 0.8f),
                (0.5f + random.nextFloat() * 0.9f) * dp,
                0.25f + random.nextFloat() * 0.6f,
            )
        }
    private val far = hills(size, 1 - hillHeight, floatArrayOf(0.35f, 0.9f, 0.3f, 0.75f, 0.45f))
    private val near = hills(size, 1 - hillHeight * 0.6f, floatArrayOf(0.8f, 0.25f, 0.7f, 0.2f, 0.6f))
    private val lights =
        List(16) {
            Star(
                Offset(random.nextFloat() * size.width, size.height * (1 - hillHeight * 0.32f * random.nextFloat())),
                (0.6f + random.nextFloat() * 0.6f) * dp,
                0.4f + random.nextFloat() * 0.5f,
            )
        }

    /** A line of hills whose tops lie at [heights], as parts of the band below [top]. */
    private fun hills(
        size: Size,
        top: Float,
        heights: FloatArray,
    ): Path {
        val band = size.height * (1 - top)
        val step = size.width / (heights.size - 1)

        fun y(index: Int) = size.height - band * heights[index]
        return Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, y(0))
            for (i in 1 until heights.size) {
                val middle = step * (i - 0.5f)
                cubicTo(middle, y(i - 1), middle, y(i), step * i, y(i))
            }
            lineTo(size.width, size.height)
            close()
        }
    }

    fun DrawScope.draw() {
        drawRect(sky)
        stars.forEach { drawCircle(Color.White, it.radius, it.position, alpha = it.alpha) }
        if (hillHeight == 0f) return
        drawPath(far, FarHills)
        drawPath(near, NearHills)
        lights.forEach { drawCircle(TownLight, it.radius, it.position, alpha = it.alpha) }
    }
}

internal fun Modifier.nightSky(hillHeight: Float = 0.12f): Modifier =
    drawWithCache {
        val sky = NightSky(size, this, hillHeight)
        onDrawBehind { with(sky) { draw() } }
    }
