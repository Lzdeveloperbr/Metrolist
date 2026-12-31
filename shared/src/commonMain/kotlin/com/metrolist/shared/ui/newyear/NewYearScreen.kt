@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.newyear

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.new_year_countdown
import com.metrolist.shared.generated.resources.new_year_days
import com.metrolist.shared.generated.resources.new_year_happy
import com.metrolist.shared.generated.resources.new_year_hours
import com.metrolist.shared.generated.resources.new_year_minutes
import com.metrolist.shared.generated.resources.new_year_moment
import com.metrolist.shared.generated.resources.new_year_play_song
import com.metrolist.shared.generated.resources.new_year_preview
import com.metrolist.shared.generated.resources.new_year_seconds
import com.metrolist.shared.generated.resources.new_year_share
import com.metrolist.shared.generated.resources.new_year_song
import com.metrolist.shared.generated.resources.new_year_song_change
import com.metrolist.shared.generated.resources.new_year_song_description
import com.metrolist.shared.generated.resources.new_year_song_pick
import com.metrolist.shared.generated.resources.new_year_starts_at
import com.metrolist.shared.generated.resources.new_year_tap_hint
import com.metrolist.shared.generated.resources.new_year_wish
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.AddSongSheetContent
import com.metrolist.shared.ui.components.ModalBottomSheet
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.components.rememberModalSheetState
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.theme.LocalPlayerDarkThemeColorScheme
import com.metrolist.shared.ui.theme.rememberReducedMotion
import com.metrolist.shared.utils.formatDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/** The last seconds take the whole page. */
private const val FINAL_SECONDS = 10

/** Many first refrains come after about a minute. */
private const val DEFAULT_MOMENT = 60
private const val DEFAULT_SONG_SECONDS = 240L
private val PagePadding = 24.dp

internal val festiveBrush = Brush.linearGradient(listOf(FireworkGold, Color(0xFFFF8FB1), Color(0xFF7CF5A8)))

/**
 * Counts down to the New Year and celebrates it with fireworks, which a tap on the sky sets off as well. The user can pick a song
 * whose best moment then falls on midnight, see [NewYearCelebration].
 */
@Composable
fun NewYearScreen(
    database: MusicDatabase,
    playbackController: PlaybackController,
    onBack: () -> Unit,
    onOpenPlaylist: (PlaylistItem) -> Unit,
    onShareImage: suspend (ImageBitmap) -> Boolean,
) {
    val newYear = remember { newYearAt(Clock.System.now()) }
    val now by rememberClock(1.seconds)
    val secondsLeft = ceil((newYear.midnight - now).toDouble(DurationUnit.SECONDS)).toLong()
    val saved = Settings.shared.newYearSongJson
    val choice = remember(saved) { NewYearSong.decode(saved)?.takeIf { it.year == newYear.year } }
    val sky = remember { FireworksState() }
    var isPicking by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }

    CelebrationEffect(sky, isNewYear = secondsLeft <= 0, isFinal = secondsLeft in 1..FINAL_SECONDS)
    FinalHaptics(secondsLeft)

    MaterialTheme(colorScheme = LocalPlayerDarkThemeColorScheme.current ?: MaterialTheme.colorScheme) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(
                Modifier
                    .fillMaxSize()
                    .nightSky()
                    .pointerInput(sky) {
                        detectTapGestures { sky.launch(x = it.x / size.width, y = (it.y / size.height).coerceAtMost(0.8f)) }
                    },
            ) {
                Fireworks(sky, Modifier.fillMaxSize())
                if (secondsLeft in 1..FINAL_SECONDS) {
                    FinalCountdown(secondsLeft)
                } else {
                    PageColumn {
                        if (secondsLeft > 0) {
                            Text(stringResource(Res.string.new_year_countdown, newYear.year), style = MaterialTheme.typography.titleLarge)
                            Countdown(secondsLeft.seconds)
                            SongChoice(
                                choice = choice,
                                startsAt = choice?.let { clockTime(it, newYear, playbackController) }.orEmpty(),
                                playbackController = playbackController,
                                onPick = { isPicking = true },
                            )
                        } else {
                            HappyNewYear(newYear.year)
                            choice?.let { NewYearSongButton(it, playbackController) }
                        }
                        PartyPlaylists(PagePadding, onOpenPlaylist)
                        Button(
                            onClick = { isSharing = true },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) {
                            Text(stringResource(Res.string.new_year_share), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = stringResource(Res.string.new_year_tap_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                IconButton(
                    onClick = onBack,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp),
                ) {
                    Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                }
            }
        }
    }
    if (isPicking) {
        ModalBottomSheet(
            onDismissRequest = { isPicking = false },
            // At half the height, a small screen would hide the results.
            sheetState = rememberModalSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        ) {
            AddSongSheetContent(
                database = database,
                isLocalPlaylist = true,
                existingSongIds = emptySet(),
                onDismiss = { isPicking = false },
                onAddSong = { song, _ ->
                    val moment = minOf(DEFAULT_MOMENT, ((song.duration ?: DEFAULT_SONG_SECONDS) / 2).toInt())
                    NewYearSong.save(NewYearSong(song, moment, newYear.year))
                },
                title = stringResource(Res.string.new_year_song),
                startWithLikedSongs = true,
            )
        }
    }
    if (isSharing) NewYearCardDialog(newYear.year, choice?.song, onShareImage, onDismiss = { isSharing = false })
}

private fun clockTime(
    choice: NewYearSong,
    newYear: NewYear,
    playbackController: PlaybackController,
): String {
    val time =
        choice
            .startsAt(newYear.midnight, playbackController.state.value.playbackSpeed)
            .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
    return listOf(time.hour, time.minute, time.second).joinToString(":") { it.toString().padStart(2, '0') }
}

/** Lonely fireworks while the page waits, one for every last second, and a full sky once the year has turned. */
@Composable
private fun CelebrationEffect(
    sky: FireworksState,
    isNewYear: Boolean,
    isFinal: Boolean,
) {
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(isNewYear, isFinal, reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        if (isNewYear) {
            sky.launch(x = 0.5f, y = 0.28f, shape = FireworkShape.HEART)
            val end = Clock.System.now() + 1.minutes
            while (Clock.System.now() < end) {
                sky.launch()
                delay(Random.nextInt(140, 420).milliseconds)
            }
        }
        while (true) {
            sky.launch()
            delay(if (isFinal) 1.seconds else Random.nextInt(2_500, 6_000).milliseconds)
        }
    }
}

@Composable
private fun FinalHaptics(secondsLeft: Long) {
    val haptics = rememberMetrolistHaptics()
    var last by remember { mutableIntStateOf(Int.MAX_VALUE) }
    LaunchedEffect(secondsLeft) {
        val seconds = secondsLeft.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        when {
            seconds in 1..FINAL_SECONDS -> haptics.perform(HapticEvent.SEGMENT_TICK)
            seconds <= 0 && last in 1..FINAL_SECONDS -> haptics.perform(HapticEvent.CONFIRM)
        }
        last = seconds
    }
}

@Composable
private fun PageColumn(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(start = PagePadding, top = 64.dp, end = PagePadding, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            content()
        }
    }
}

@Composable
private fun Countdown(left: Duration) {
    val spoken =
        left.toComponents { days, hours, minutes, _, _ ->
            listOf(
                "$days ${stringResource(Res.string.new_year_days)}",
                "$hours ${stringResource(Res.string.new_year_hours)}",
                "$minutes ${stringResource(Res.string.new_year_minutes)}",
            ).joinToString()
        }
    Row(
        // A screen reader would otherwise read every second.
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.Center,
    ) {
        left.toComponents { days, hours, minutes, seconds, _ ->
            if (days > 0) CountdownPart(days.toString(), stringResource(Res.string.new_year_days))
            CountdownPart(hours.toString().padStart(2, '0'), stringResource(Res.string.new_year_hours))
            CountdownPart(minutes.toString().padStart(2, '0'), stringResource(Res.string.new_year_minutes))
            CountdownPart(seconds.toString().padStart(2, '0'), stringResource(Res.string.new_year_seconds))
        }
    }
}

@Composable
private fun CountdownPart(
    number: String,
    label: String,
) {
    Column(Modifier.padding(horizontal = 8.dp).widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(number, style = numberStyle(MaterialTheme.typography.displayMediumEmphasized), maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
    }
}

/** Digits of the same width keep the numbers in their place. */
private fun numberStyle(style: TextStyle) = style.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

@Composable
private fun FinalCountdown(secondsLeft: Long) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The number fills any screen, whatever text size the user chose.
        val fontSize = with(LocalDensity.current) { minOf(maxWidth * 0.6f, maxHeight * 0.7f).toSp() }
        AnimatedContent(
            targetState = secondsLeft,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { (scaleIn(tween(260), initialScale = 2.2f) + fadeIn(tween(160))) togetherWith fadeOut(tween(160)) },
            contentAlignment = Alignment.Center,
            label = "newYearFinalCountdown",
        ) { seconds ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = seconds.toString(),
                    style = numberStyle(MaterialTheme.typography.displayLargeEmphasized).copy(fontSize = fontSize, lineHeight = fontSize),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
        }
    }
}

@Composable
private fun HappyNewYear(year: Int) {
    Text(
        text = stringResource(Res.string.new_year_happy, year),
        style =
            MaterialTheme.typography.displayLargeEmphasized.copy(
                brush = festiveBrush,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            ),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(stringResource(Res.string.new_year_wish), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
}

@Composable
private fun NewYearSongButton(
    choice: NewYearSong,
    playbackController: PlaybackController,
) {
    FilledTonalButton(
        onClick = { playbackController.playQueue(listOf(choice.song)) },
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Text(stringResource(Res.string.new_year_play_song), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SongChoice(
    choice: NewYearSong?,
    startsAt: String,
    playbackController: PlaybackController,
    onPick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.White.copy(alpha = 0.1f),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.new_year_song), style = MaterialTheme.typography.labelLarge, color = FireworkGold)
            if (choice == null) {
                Text(stringResource(Res.string.new_year_song_description), style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(onClick = onPick, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.new_year_song_pick), textAlign = TextAlign.Center)
                }
            } else {
                ChosenSong(choice, startsAt, playbackController, onPick)
            }
        }
    }
}

@Composable
private fun ChosenSong(
    choice: NewYearSong,
    startsAt: String,
    playbackController: PlaybackController,
    onPick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val song = choice.song
    val length = (song.duration ?: DEFAULT_SONG_SECONDS).coerceAtLeast(1L)
    var moment by remember(choice) { mutableIntStateOf(choice.moment) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(url = song.thumbnail, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = song.artists.joinToString { it.name },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onPick, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.new_year_song_change)) }
    }
    Text(stringResource(Res.string.new_year_moment, formatDuration(moment * 1_000L)), style = MaterialTheme.typography.titleSmall)
    Slider(
        value = moment.toFloat(),
        onValueChange = { moment = it.toInt() },
        onValueChangeFinished = { NewYearSong.save(choice.copy(moment = moment)) },
        valueRange = 0f..(length - 1).coerceAtLeast(1L).toFloat(),
    )
    FilledTonalButton(
        onClick = { scope.launch { playbackController.previewMoment(choice.copy(moment = moment)) } },
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.new_year_preview))
    }
    Text(
        text = stringResource(Res.string.new_year_starts_at, startsAt),
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.75f),
    )
}
