@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.newyear

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.app_name
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.logo_foreground
import com.metrolist.shared.generated.resources.new_year_card_failed
import com.metrolist.shared.generated.resources.new_year_card_from
import com.metrolist.shared.generated.resources.new_year_card_greeting
import com.metrolist.shared.generated.resources.new_year_card_message
import com.metrolist.shared.generated.resources.new_year_card_song
import com.metrolist.shared.generated.resources.preview
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.generated.resources.taste_name
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.AlertDialog
import com.metrolist.shared.ui.components.ContainedLoadingIndicator
import com.metrolist.shared.ui.utils.configurePreparedArtwork
import com.metrolist.shared.ui.utils.toImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The shape of a story, so that the picture fills a phone. */
private const val CARD_WIDTH = 1080
private const val CARD_HEIGHT = 1920
private const val CARD_DENSITY = 3f
private const val MAX_NAME_LENGTH = 24

/** The words on the card. */
private class CardTexts(
    val greeting: String,
    val year: String,
    val message: String,
    val from: String?,
    val songLabel: String,
    val appName: String,
)

/** A New Year greeting as a picture, with the midnight song if there is one, to send to friends or to post. */
@Composable
internal fun NewYearCardDialog(
    year: Int,
    song: SongItem?,
    onShare: suspend (ImageBitmap) -> Boolean,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val direction = LocalLayoutDirection.current
    val typography = MaterialTheme.typography
    val logo = painterResource(Res.drawable.logo_foreground)
    val context = LocalPlatformContext.current
    val name = Settings.shared.tasteName.trim()
    val texts =
        CardTexts(
            greeting = stringResource(Res.string.new_year_card_greeting),
            year = year.toString(),
            message = stringResource(Res.string.new_year_card_message),
            from = if (name.isEmpty()) null else stringResource(Res.string.new_year_card_from, name),
            songLabel = stringResource(Res.string.new_year_card_song),
            appName = stringResource(Res.string.app_name),
        )
    // Null while it loads, and an empty list without a picture.
    val cover by produceState<List<ImageBitmap>?>(null, song?.thumbnail) {
        val url = song?.thumbnail
        value =
            try {
                val image =
                    url?.let {
                        withTimeoutOrNull(10.seconds) {
                            SingletonImageLoader
                                .get(context)
                                .execute(
                                    ImageRequest
                                        .Builder(context)
                                        .data(it)
                                        .size(300)
                                        .configurePreparedArtwork()
                                        .build(),
                                ).image
                                ?.toImageBitmap()
                        }
                    }
                listOfNotNull(image)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
    }
    var card by remember { mutableStateOf<ImageBitmap?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(cover, name, direction) {
        val loaded = cover ?: return@LaunchedEffect
        // Typing a name should not draw a card for every letter.
        if (card != null) delay(400.milliseconds)
        card = withContext(Dispatchers.Default) { drawCard(texts, song, loaded.firstOrNull(), logo, typography, measurer, direction) }
    }
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("${texts.greeting} ${texts.year}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = Settings.shared.tasteName,
                    onValueChange = { Settings.shared.tasteName = it.replace("\n", "").take(MAX_NAME_LENGTH) },
                    label = { Text(stringResource(Res.string.taste_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                val image = card
                if (image == null) {
                    ContainedLoadingIndicator()
                } else {
                    Image(
                        bitmap = image,
                        contentDescription = stringResource(Res.string.preview),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
                if (failed) Text(stringResource(Res.string.new_year_card_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = card != null && !isBusy,
                shapes = ButtonDefaults.shapes(),
                onClick = {
                    val image = card ?: return@Button
                    isBusy = true
                    failed = false
                    scope.launch {
                        try {
                            if (onShare(image)) onDismiss()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            isBusy = false
                        }
                    }
                },
            ) {
                Text(stringResource(Res.string.share))
            }
        },
    )
}

/** Bursts behind the greeting. */
private val cardFireworks =
    listOf(
        Firework(x = 0.24f, y = 0.13f, radius = 0.30f, shape = FireworkShape.BALL, color = FireworkGold),
        Firework(x = 0.80f, y = 0.10f, radius = 0.24f, shape = FireworkShape.RING, color = Color(0xFF63B3FF), turn = 0.4f),
        Firework(x = 0.52f, y = 0.21f, radius = 0.20f, shape = FireworkShape.HEART, color = Color(0xFFFF5C8A)),
        Firework(x = 0.88f, y = 0.27f, radius = 0.28f, shape = FireworkShape.BALL, color = Color(0xFF1ED760)),
        Firework(x = 0.10f, y = 0.29f, radius = 0.20f, shape = FireworkShape.STAR, color = Color(0xFFC792FF)),
    )

private fun drawCard(
    texts: CardTexts,
    song: SongItem?,
    cover: ImageBitmap?,
    logo: Painter,
    typography: Typography,
    measurer: TextMeasurer,
    direction: LayoutDirection,
): ImageBitmap {
    val density = Density(CARD_DENSITY)
    val bitmap = ImageBitmap(CARD_WIDTH, CARD_HEIGHT)
    val size = Size(CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat())
    val margin = 72f

    fun measure(
        text: String,
        style: TextStyle,
        maxWidth: Float = size.width - 2 * margin,
        lines: Int = 1,
    ) = measurer.measure(
        text = text,
        style = style,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = maxWidth.toInt()),
        density = density,
        layoutDirection = direction,
    )

    fun DrawScope.centered(
        text: TextLayoutResult,
        top: Float,
        brush: Brush? = null,
    ) {
        val topLeft = Offset((size.width - text.size.width) / 2, top)
        if (brush == null) drawText(text, Color.White, topLeft) else drawText(text, brush, topLeft)
    }

    CanvasDrawScope().draw(density, direction, Canvas(bitmap), size) {
        with(NightSky(size, density)) { draw() }
        cardFireworks.forEach { drawFirework(it, seconds = 1.6f) }

        val greeting = measure(texts.greeting, typography.displayMediumEmphasized.copy(fontWeight = FontWeight.Bold))
        val yearStyle = typography.displayLargeEmphasized.copy(fontSize = 124.sp, lineHeight = 128.sp, fontWeight = FontWeight.Black)
        val year = measure(texts.year, yearStyle)
        val message = measure(texts.message, typography.headlineSmall.copy(textAlign = TextAlign.Center), lines = 3)
        val from = texts.from?.let { measure(it, typography.titleLarge.copy(textAlign = TextAlign.Center)) }
        var top = size.height * 0.36f
        centered(greeting, top)
        top += greeting.size.height * 0.92f
        centered(year, top, festiveBrush)
        top += year.size.height + 12f
        centered(message, top)
        top += message.size.height + 24f
        from?.let {
            centered(it, top)
            top += it.size.height
        }

        if (song != null) {
            val coverSize = 216f
            val padding = 36f
            val block = Size(size.width - 2 * margin, coverSize + 2 * padding)
            val origin = Offset(margin, maxOf(top + 48f, size.height * 0.71f))
            drawRoundRect(Color.Black.copy(alpha = 0.45f), origin, block, CornerRadius(72f))
            drawCover(cover, origin + Offset(padding, padding), coverSize)
            val textLeft = origin.x + padding + coverSize + padding
            val textWidth = block.width - coverSize - 3 * padding
            val label = measure(texts.songLabel, typography.titleMedium.copy(color = FireworkGold), textWidth)
            val title = measure(song.title, typography.titleLarge.copy(fontWeight = FontWeight.Bold), textWidth, lines = 2)
            val artist = measure(song.artists.joinToString { it.name }, typography.bodyLarge, textWidth)
            val height = label.size.height + title.size.height + artist.size.height
            var line = origin.y + (block.height - height) / 2
            drawText(label, topLeft = Offset(textLeft, line))
            line += label.size.height
            drawText(title, Color.White, Offset(textLeft, line))
            line += title.size.height
            drawText(artist, Color.White, Offset(textLeft, line), alpha = 0.8f)
        }
        drawBrand(measure(texts.appName, typography.headlineSmall.copy(fontWeight = FontWeight.Bold)), logo)
    }
    return bitmap
}

private fun DrawScope.drawCover(
    cover: ImageBitmap?,
    topLeft: Offset,
    side: Float,
) {
    if (cover == null) {
        drawRoundRect(Color.White.copy(alpha = 0.15f), topLeft, Size(side, side), CornerRadius(36f))
        return
    }
    val frame = Path().apply { addRoundRect(RoundRect(topLeft.x, topLeft.y, topLeft.x + side, topLeft.y + side, CornerRadius(36f))) }
    // Covers of videos are wide, so only their middle fits.
    val visible = minOf(cover.width, cover.height)
    clipPath(frame) {
        drawImage(
            image = cover,
            srcOffset = IntOffset((cover.width - visible) / 2, (cover.height - visible) / 2),
            srcSize = IntSize(visible, visible),
            dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
            dstSize = IntSize(side.roundToInt(), side.roundToInt()),
        )
    }
}

private fun DrawScope.drawBrand(
    name: TextLayoutResult,
    logo: Painter,
) {
    val logoSize = 96f
    val left = (size.width - logoSize - 18f - name.size.width) / 2
    val top = size.height - 180f
    translate(left, top) { with(logo) { draw(Size(logoSize, logoSize), colorFilter = ColorFilter.tint(Color(0xFF1ED760))) } }
    drawText(name, Color.White, Offset(left + logoSize + 18f, top + (logoSize - name.size.height) / 2))
}
