package com.metrolist.shared.ui.newyear

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val RISE_SECONDS = 0.9f
private const val TAU = 2 * PI.toFloat()

/** How fast sparks lose their speed. */
private const val DRAG = 3.2f

/** Enough at once for a full sky, while old phones still draw every frame. */
private const val MAX_FIREWORKS = 14

internal val FireworkGold = Color(0xFFFFD166)
private val FireworkColors =
    listOf(
        FireworkGold,
        Color(0xFF1ED760),
        Color(0xFFFF5C8A),
        Color(0xFF63B3FF),
        Color(0xFFC792FF),
        Color(0xFFFFFFFF),
        Color(0xFFFF9F45),
    )

/** The directions that the sparks take, with lengths up to 1. */
internal enum class FireworkShape(
    val lifeSeconds: Float,
    /** How far the tail of a spark lags behind its head. */
    val trailSeconds: Float,
    /** How far the sparks fall within the first second, as a part of the shorter side of the screen. */
    val fall: Float,
    val sparks: List<Offset>,
) {
    BALL(lifeSeconds = 1.9f, trailSeconds = 0.09f, fall = 0.035f, sparks = ball(64)),
    RING(lifeSeconds = 1.8f, trailSeconds = 0.06f, fall = 0.03f, sparks = ring(34) + ball(16).map { it * 0.4f }),
    WILLOW(lifeSeconds = 2.8f, trailSeconds = 0.3f, fall = 0.06f, sparks = ball(52)),
    HEART(lifeSeconds = 2.2f, trailSeconds = 0.05f, fall = 0.02f, sparks = heart(46)),
    STAR(lifeSeconds = 2f, trailSeconds = 0.05f, fall = 0.02f, sparks = star(50)),
}

/** Points spread evenly over a sphere, seen from the front. */
private fun ball(count: Int) =
    List(count) { i ->
        val height = 1 - 2 * (i + 0.5f) / count
        val angle = i * 2.399963f
        Offset(cos(angle) * sqrt(1 - height * height), height)
    }

private fun ring(count: Int) = List(count) { i -> Offset(cos(TAU * i / count), 0.45f * sin(TAU * i / count)) }

private fun heart(count: Int) =
    List(count) { i ->
        val t = TAU * i / count
        val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
        Offset(16 * sin(t).pow(3), -y) / 17f
    }

private fun star(count: Int) =
    List(count) { i ->
        val corner = 10f * i / count
        val from = corner.toInt()

        fun corner(index: Int): Offset {
            val angle = TAU * index / 10 - PI.toFloat() / 2
            return Offset(cos(angle), sin(angle)) * if (index % 2 == 0) 1f else 0.42f
        }
        lerp(corner(from), corner(from + 1), corner - from)
    }

/** One rocket and its burst. [x] and [y] are parts of the width and the height; [radius] is a part of the shorter side. */
internal class Firework(
    val x: Float,
    val y: Float,
    val radius: Float,
    val shape: FireworkShape,
    val color: Color,
    val secondColor: Color = color,
    val turn: Float = 0f,
    val start: Long = 0L,
) {
    val seconds: Float get() = RISE_SECONDS + shape.lifeSeconds
}

/** The fireworks in the sky. It draws frames only while something is up there. */
@Stable
internal class FireworksState(
    private val random: Random = Random,
) {
    private val fireworks = ArrayDeque<Firework>()
    private var count by mutableIntStateOf(0)
    private var frame by mutableLongStateOf(0L)

    /** Sends one up. Without a target it goes somewhere into the upper part of the sky. */
    fun launch(
        x: Float = 0.12f + random.nextFloat() * 0.76f,
        y: Float = 0.1f + random.nextFloat() * 0.36f,
        shape: FireworkShape = randomShape(),
    ) {
        if (fireworks.size >= MAX_FIREWORKS) return
        val color = if (shape == FireworkShape.WILLOW) FireworkGold else FireworkColors.random(random)
        fireworks +=
            Firework(
                x = x,
                y = y,
                radius = 0.2f + random.nextFloat() * 0.18f,
                shape = shape,
                color = color,
                secondColor = if (random.nextInt(3) == 0) FireworkColors.random(random) else color,
                turn = (random.nextFloat() - 0.5f) * if (shape == FireworkShape.HEART || shape == FireworkShape.STAR) 0.5f else TAU,
                start = frame,
            )
        count = fireworks.size
    }

    private fun randomShape(): FireworkShape =
        when (random.nextInt(10)) {
            0 -> FireworkShape.HEART
            1 -> FireworkShape.STAR
            2, 3 -> FireworkShape.RING
            4, 5 -> FireworkShape.WILLOW
            else -> FireworkShape.BALL
        }

    val isEmpty by derivedStateOf { count == 0 }

    suspend fun run() {
        while (!isEmpty) {
            withFrameNanos { now ->
                // The first frame after a pause must not count the time in between.
                val resumed = frame == 0L || now - frame > 1_000_000_000L
                if (resumed) {
                    val waiting = fireworks.map { Firework(it.x, it.y, it.radius, it.shape, it.color, it.secondColor, it.turn, now) }
                    fireworks.clear()
                    fireworks += waiting
                }
                frame = now
                fireworks.removeAll { (now - it.start) / 1e9f > it.seconds }
                count = fireworks.size
            }
        }
    }

    fun DrawScope.draw() {
        val now = frame
        fireworks.forEach { drawFirework(it, (now - it.start) / 1e9f) }
    }
}

@Composable
internal fun Fireworks(
    state: FireworksState,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(state, state.isEmpty) { state.run() }
    Canvas(modifier) { with(state) { draw() } }
}

/** Draws [firework] as it looks [seconds] after its launch. */
internal fun DrawScope.drawFirework(
    firework: Firework,
    seconds: Float,
) {
    val center = Offset(firework.x * size.width, firework.y * size.height)
    if (seconds < RISE_SECONDS) {
        drawRocket(center, seconds / RISE_SECONDS)
        return
    }
    val shape = firework.shape
    val age = seconds - RISE_SECONDS
    val left = 1 - age / shape.lifeSeconds
    if (left <= 0) return
    val radius = firework.radius * size.minDimension
    if (age < FLASH_SECONDS) {
        val flash = 1 - age / FLASH_SECONDS
        drawCircle(Color.White, radius * 0.5f * (1 - flash * 0.5f), center, alpha = 0.35f * flash)
    }
    val tailAge = (age - shape.trailSeconds).coerceAtLeast(0f)
    val reach = radius * (1 - exp(-DRAG * age))
    val tailReach = radius * (1 - exp(-DRAG * tailAge))
    val fall = shape.fall * size.minDimension
    val headFall = Offset(0f, fall * age * age)
    val tailFall = Offset(0f, fall * tailAge * tailAge)
    val alpha = (left / 0.6f).coerceAtMost(1f)
    val width = 2.4.dp.toPx() * (0.4f + 0.6f * left)
    val turnCos = cos(firework.turn)
    val turnSin = sin(firework.turn)
    shape.sparks.forEachIndexed { index, spark ->
        val direction = Offset(spark.x * turnCos - spark.y * turnSin, spark.x * turnSin + spark.y * turnCos)
        // Late sparks flicker, each at its own pace.
        val twinkle = if (left < 0.45f) 0.35f + 0.65f * abs(sin(age * (17 + index % 7) + index)) else 1f
        drawLine(
            color = if (index % 2 == 0) firework.color else firework.secondColor,
            start = center + direction * tailReach + tailFall,
            end = center + direction * reach + headFall,
            strokeWidth = width,
            cap = StrokeCap.Round,
            alpha = alpha * twinkle,
        )
    }
}

private const val FLASH_SECONDS = 0.16f

private fun DrawScope.drawRocket(
    target: Offset,
    progress: Float,
) {
    fun height(at: Float) = 1 - (1 - at.coerceIn(0f, 1f)).pow(2)
    val ground = Offset(target.x + (size.width / 2 - target.x) * 0.25f, size.height)
    drawLine(
        color = FireworkGold,
        start = lerp(ground, target, height(progress - 0.1f)),
        end = lerp(ground, target, height(progress)),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round,
        alpha = 0.9f - 0.5f * progress,
    )
}
