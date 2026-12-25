@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.quiz

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.quiz_again
import com.metrolist.shared.generated.resources.quiz_answer_right
import com.metrolist.shared.generated.resources.quiz_continue
import com.metrolist.shared.generated.resources.quiz_description
import com.metrolist.shared.generated.resources.quiz_draw
import com.metrolist.shared.generated.resources.quiz_duo
import com.metrolist.shared.generated.resources.quiz_failed
import com.metrolist.shared.generated.resources.quiz_hits
import com.metrolist.shared.generated.resources.quiz_listen
import com.metrolist.shared.generated.resources.quiz_loading
import com.metrolist.shared.generated.resources.quiz_new_record
import com.metrolist.shared.generated.resources.quiz_next
import com.metrolist.shared.generated.resources.quiz_paused
import com.metrolist.shared.generated.resources.quiz_play
import com.metrolist.shared.generated.resources.quiz_player
import com.metrolist.shared.generated.resources.quiz_points
import com.metrolist.shared.generated.resources.quiz_progress
import com.metrolist.shared.generated.resources.quiz_question
import com.metrolist.shared.generated.resources.quiz_record
import com.metrolist.shared.generated.resources.quiz_result
import com.metrolist.shared.generated.resources.quiz_right
import com.metrolist.shared.generated.resources.quiz_share_message
import com.metrolist.shared.generated.resources.quiz_solo
import com.metrolist.shared.generated.resources.quiz_songs_hint
import com.metrolist.shared.generated.resources.quiz_time_over
import com.metrolist.shared.generated.resources.quiz_title
import com.metrolist.shared.generated.resources.quiz_too_few_songs
import com.metrolist.shared.generated.resources.quiz_turn
import com.metrolist.shared.generated.resources.quiz_unavailable
import com.metrolist.shared.generated.resources.quiz_winner
import com.metrolist.shared.generated.resources.quiz_wrong
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.NowPlayingBars
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.components.rememberArtworkShapeRotation
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.theme.morphSafe
import com.metrolist.shared.ui.theme.rememberReducedMotion
import com.metrolist.shared.ui.utils.toPolygonShape
import com.metrolist.shared.ui.utils.turn
import org.jetbrains.compose.resources.stringResource

/** "Name that song": recognize the user's own songs by their beginning, alone or against someone else. */
@Composable
fun SongQuizScreen(
    database: MusicDatabase,
    playbackController: PlaybackController,
    onBack: () -> Unit,
    onShare: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val game = remember(playbackController) { SongQuizGame(playbackController, scope) }
    val songs by produceState<List<SongItem>?>(null) { value = database.songQuizSongs() }
    val isAllowed by playbackController.wrappedSoundtrackAllowed.collectAsState(true)
    LaunchedEffect(game) { playbackController.state.collect(game::onPlaybackChanged) }
    LaunchedEffect(game, isAllowed) { if (!isAllowed) game.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { game.pause() }
    DisposableEffect(game) { onDispose { game.close() } }

    val names = playerNames()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { contentPadding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when (game.phase) {
                SongQuizPhase.SETUP -> {
                    SetupPage(game, songs, isAllowed, contentPadding)
                }

                SongQuizPhase.RESULT -> {
                    val message =
                        stringResource(Res.string.quiz_share_message, game.hits.count { it }, game.rounds.size, game.scores[0])
                    ResultPage(
                        game = game,
                        names = names,
                        contentPadding = contentPadding,
                        onAgain = { game.start(songs.orEmpty(), game.playerCount) },
                        onShare = { onShare(message) },
                        onListen = { index -> playbackController.playQueue(game.rounds.map { it.song }, index) },
                    )
                }

                else -> {
                    RoundPage(game, names, contentPadding)
                }
            }
        }
    }
}

/** The names that the two players gave themselves, or numbers. */
@Composable
private fun playerNames(): List<String> {
    val saved = Settings.shared.songQuizPlayers.split('\n')
    return List(2) { saved.getOrNull(it)?.takeIf(String::isNotBlank) ?: stringResource(Res.string.quiz_player, it + 1) }
}

@Composable
private fun SetupPage(
    game: SongQuizGame,
    songs: List<SongItem>?,
    isAllowed: Boolean,
    contentPadding: PaddingValues,
) {
    var players by rememberSaveable { mutableIntStateOf(game.playerCount) }
    val hasSongs = songs == null || songs.size >= QUIZ_OPTIONS
    Column(
        modifier =
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        QuizBadge(150.dp) {
            Icon(MetrolistIcons.Default.QuestionMark, contentDescription = null, modifier = Modifier.size(72.dp))
        }
        Text(
            text = stringResource(Res.string.quiz_title),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.quiz_description),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            ToggleButton(
                checked = players == 1,
                onCheckedChange = { players = 1 },
                shapes = ButtonGroupDefaults.connectedLeadingButtonShapes().morphSafe(),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(Res.string.quiz_solo))
            }
            ToggleButton(
                checked = players == 2,
                onCheckedChange = { players = 2 },
                shapes = ButtonGroupDefaults.connectedTrailingButtonShapes().morphSafe(),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(Res.string.quiz_duo))
            }
        }
        if (players == 2) PlayerNameFields()
        val problem =
            when {
                !hasSongs -> stringResource(Res.string.quiz_too_few_songs, QUIZ_OPTIONS)
                !isAllowed -> stringResource(Res.string.quiz_unavailable)
                game.failed -> stringResource(Res.string.quiz_failed)
                else -> null
            }
        Text(
            text = problem ?: stringResource(Res.string.quiz_songs_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = if (problem == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(
            onClick = { game.start(songs.orEmpty(), players) },
            shapes = ButtonDefaults.shapes(),
            enabled = songs != null && hasSongs && isAllowed,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text(stringResource(Res.string.quiz_play), style = MaterialTheme.typography.titleMedium)
        }
        if (players == 1 && Settings.shared.songQuizRecord > 0) {
            Text(
                text = stringResource(Res.string.quiz_record, Settings.shared.songQuizRecord),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun PlayerNameFields() {
    val saved = Settings.shared.songQuizPlayers.split('\n')
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(2) { player ->
            OutlinedTextField(
                value = saved.getOrNull(player).orEmpty(),
                onValueChange = { name ->
                    val names = MutableList(2) { saved.getOrNull(it).orEmpty() }
                    names[player] = name.replace("\n", "").take(MAX_NAME_LENGTH)
                    Settings.shared.songQuizPlayers = names.joinToString("\n")
                },
                label = { Text(stringResource(Res.string.quiz_player, player + 1)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RoundPage(
    game: SongQuizGame,
    names: List<String>,
    contentPadding: PaddingValues,
) {
    val round = game.round ?: return
    val haptics = rememberMetrolistHaptics()
    val isAnswered = game.phase == SongQuizPhase.ANSWERED
    LaunchedEffect(isAnswered) {
        if (isAnswered) haptics.perform(if (game.gained > 0) HapticEvent.CONFIRM else HapticEvent.REJECT)
    }
    BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(contentPadding)) {
        // Everything else needs about this much, so small screens get a smaller picture instead of scrolling.
        val stage = (maxHeight - 480.dp).coerceIn(96.dp, 240.dp)
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScoreRow(game, names)
            Stage(game, round.song, stage)
            Headline(game, round.song, names)
            round.options.forEach { option ->
                OptionCard(
                    option = option,
                    isAnswered = isAnswered,
                    isRight = option.id == round.song.id,
                    isPicked = option.id == game.answer?.id,
                    enabled = game.phase == SongQuizPhase.LISTENING,
                    onClick = { game.pick(option) },
                )
            }
            // The button keeps its place, so nothing moves under a finger when the answer comes.
            Button(
                onClick = game::next,
                shapes = ButtonDefaults.shapes(),
                enabled = isAnswered,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .then(if (isAnswered) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}),
            ) {
                Text(stringResource(if (game.isLastRound) Res.string.quiz_result else Res.string.quiz_next))
            }
        }
    }
}

@Composable
private fun ScoreRow(
    game: SongQuizGame,
    names: List<String>,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val progress = stringResource(Res.string.quiz_progress, game.index + 1, game.rounds.size)
        if (game.playerCount == 1) {
            Text(progress, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(Res.string.quiz_points, game.scores[0]),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            repeat(2) { player ->
                val isTurn = game.turn == player
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isTurn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(names[player], style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(Res.string.quiz_points, game.scores[player]), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (player == 0) Text(progress, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The time that is left around what plays, and the cover once the answer is known. */
@Composable
private fun Stage(
    game: SongQuizGame,
    song: SongItem,
    size: Dp,
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val accent = MaterialTheme.colorScheme.primary
    val urgent = MaterialTheme.colorScheme.error
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val width = 8.dp.toPx()
            val stroke = Stroke(width, cap = StrokeCap.Round)
            val topLeft = Offset(width / 2, width / 2)
            val area = Size(this.size.width - width, this.size.height - width)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = area, style = stroke)
            val left = game.remaining
            if (left > 0f) {
                drawArc(
                    color = if (left < 0.3f) urgent else accent,
                    startAngle = -90f,
                    sweepAngle = 360f * left,
                    useCenter = false,
                    topLeft = topLeft,
                    size = area,
                    style = stroke,
                )
            }
        }
        when (game.phase) {
            SongQuizPhase.LOADING -> {
                LoadingIndicator(Modifier.size(size / 2))
            }

            SongQuizPhase.PAUSED -> {
                FilledIconButton(
                    onClick = game::load,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(size / 2),
                ) {
                    Icon(
                        MetrolistIcons.Default.PlayArrow,
                        contentDescription = stringResource(Res.string.quiz_continue),
                        modifier = Modifier.size(size / 4),
                    )
                }
            }

            SongQuizPhase.ANSWERED -> {
                AsyncImage(url = song.thumbnail, shape = CircleShape, modifier = Modifier.size(size - 32.dp).clip(CircleShape))
            }

            else -> {
                NowPlayingBars(isPlaying = true, color = accent, modifier = Modifier.size(size / 3))
            }
        }
    }
}

@Composable
private fun Headline(
    game: SongQuizGame,
    song: SongItem,
    names: List<String>,
) {
    val isAnswered = game.phase == SongQuizPhase.ANSWERED
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text =
                when (game.phase) {
                    SongQuizPhase.LOADING -> {
                        stringResource(Res.string.quiz_loading)
                    }

                    SongQuizPhase.PAUSED -> {
                        stringResource(Res.string.quiz_paused)
                    }

                    SongQuizPhase.ANSWERED -> {
                        when {
                            game.gained > 0 -> stringResource(Res.string.quiz_right, game.gained)
                            game.answer == null -> stringResource(Res.string.quiz_time_over)
                            else -> stringResource(Res.string.quiz_wrong)
                        }
                    }

                    else -> {
                        stringResource(Res.string.quiz_question)
                    }
                },
            style = MaterialTheme.typography.titleLargeEmphasized,
            color =
                when {
                    !isAnswered -> MaterialTheme.colorScheme.onSurface
                    game.gained > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.error
                },
            textAlign = TextAlign.Center,
        )
        val detail =
            when {
                isAnswered -> "${song.title} · ${song.artists.joinToString { it.name }}"
                game.playerCount == 2 -> stringResource(Res.string.quiz_turn, names[game.turn])
                else -> null
            }
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OptionCard(
    option: SongItem,
    isAnswered: Boolean,
    isRight: Boolean,
    isPicked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            isAnswered && isRight -> colors.primary
            isAnswered && isPicked -> colors.errorContainer
            else -> colors.surfaceContainerHigh
        },
    )
    val content by animateColorAsState(
        when {
            isAnswered && isRight -> colors.onPrimary
            isAnswered && isPicked -> colors.onErrorContainer
            else -> colors.onSurface
        },
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth().alpha(if (isAnswered && !isRight && !isPicked) 0.5f else 1f),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(option.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = option.artists.joinToString { it.name },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAnswered && isRight) {
                Icon(MetrolistIcons.Default.Check, contentDescription = null)
            } else if (isAnswered && isPicked) {
                Icon(MetrolistIcons.Default.Close, contentDescription = null)
            }
        }
    }
}

@Composable
private fun ResultPage(
    game: SongQuizGame,
    names: List<String>,
    contentPadding: PaddingValues,
    onAgain: () -> Unit,
    onShare: () -> Unit,
    onListen: (Int) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize(),
        contentPadding = contentPadding,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QuizBadge(168.dp) {
                    Text(
                        text = game.scores.max().toString(),
                        style = MaterialTheme.typography.displayMediumEmphasized,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text =
                        when {
                            game.playerCount == 1 && game.isRecord -> stringResource(Res.string.quiz_new_record)
                            game.playerCount == 1 -> stringResource(Res.string.quiz_points, game.scores[0])
                            game.scores[0] == game.scores[1] -> stringResource(Res.string.quiz_draw)
                            else -> stringResource(Res.string.quiz_winner, names[if (game.scores[0] > game.scores[1]) 0 else 1])
                        },
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    textAlign = TextAlign.Center,
                )
                if (game.playerCount == 1) {
                    Text(
                        text = stringResource(Res.string.quiz_hits, game.hits.count { it }, game.rounds.size),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        repeat(2) { player ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(names[player], style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = stringResource(Res.string.quiz_points, game.scores[player]),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
                Button(onClick = onAgain, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(Res.string.quiz_again))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (game.playerCount == 1) {
                        FilledTonalButton(onClick = onShare, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.share), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    FilledTonalButton(onClick = { onListen(0) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                        Text(stringResource(Res.string.quiz_listen), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        itemsIndexed(game.rounds) { index, round ->
            val isRight = game.hits.getOrNull(index) == true
            Surface(onClick = { onListen(index) }, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        url = round.song.thumbnail,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(round.song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = round.song.artists.joinToString { it.name },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = if (isRight) MetrolistIcons.Default.Check else MetrolistIcons.Default.Close,
                        contentDescription = stringResource(if (isRight) Res.string.quiz_answer_right else Res.string.quiz_wrong),
                        tint = if (isRight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** A slowly turning burst behind [content]. */
@Composable
internal fun QuizBadge(
    size: Dp,
    content: @Composable () -> Unit,
) {
    val turn = rememberArtworkShapeRotation(spinning = true, motionEnabled = !rememberReducedMotion())
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .matchParentSize()
                    .turn { turn.value }
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.SoftBurst.toPolygonShape()),
            )
            content()
        }
    }
}

private const val MAX_NAME_LENGTH = 20
