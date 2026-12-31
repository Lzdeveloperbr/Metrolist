@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.car

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.action_like
import com.metrolist.shared.generated.resources.announce_songs
import com.metrolist.shared.generated.resources.car_mode_play_liked
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.next
import com.metrolist.shared.generated.resources.not_playing
import com.metrolist.shared.generated.resources.pause
import com.metrolist.shared.generated.resources.play
import com.metrolist.shared.generated.resources.previous
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.theme.LocalPlayerDarkThemeColorScheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Large controls for a phone in a car mount. The page is always black, so that it does not dazzle at night. */
@Composable
fun CarModeScreen(
    database: MusicDatabase,
    playbackController: PlaybackController,
    canAnnounceSongs: Boolean,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state by playbackController.presentationState.collectAsState(playbackController.state.value)
    val song = state.currentSong
    MaterialTheme(colorScheme = LocalPlayerDarkThemeColorScheme.current ?: MaterialTheme.colorScheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
                val info = @Composable { modifier: Modifier ->
                    SongInfo(
                        song = song,
                        onPlayLiked = {
                            scope.launch {
                                val liked = database.dao().likedSongsByRowIdAsc().first()
                                playbackController.playQueue(liked.map { it.toSongItem() }.shuffled())
                            }
                        },
                        modifier = modifier,
                    )
                }
                val controls = @Composable { modifier: Modifier ->
                    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        PlaybackButtons(playbackController, isPlaying = state.isPlaying, isEnabled = song != null)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (song != null) {
                                val isLiked = SongLikeState.isLikedAsState(song.id)
                                CarToggle(
                                    icon = if (isLiked) MetrolistIcons.Rounded.Favorite else MetrolistIcons.Rounded.FavoriteBorder,
                                    label = stringResource(Res.string.action_like),
                                    isOn = isLiked,
                                    onToggle = { SongLikeState.toggleLike(song) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (canAnnounceSongs) {
                                CarToggle(
                                    icon = MetrolistIcons.Rounded.Mic,
                                    label = stringResource(Res.string.announce_songs),
                                    isOn = Settings.shared.announceSongs,
                                    onToggle = { Settings.shared.announceSongs = !Settings.shared.announceSongs },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                if (maxWidth > maxHeight) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            CloseButton(onBack)
                            info(Modifier.weight(1f))
                        }
                        controls(Modifier.weight(1.2f))
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CloseButton(onBack)
                        info(Modifier.weight(1f))
                        controls(Modifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(64.dp)) {
        Icon(MetrolistIcons.Default.Close, contentDescription = stringResource(Res.string.close), modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun SongInfo(
    song: SongItem?,
    onPlayLiked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        if (song == null) {
            Text(stringResource(Res.string.not_playing), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Button(onClick = onPlayLiked, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(72.dp)) {
                Text(stringResource(Res.string.car_mode_play_liked), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            }
            return@Column
        }
        AsyncImage(
            url = song.thumbnail,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = true),
        )
        Text(
            text = song.title,
            style = MaterialTheme.typography.displaySmallEmphasized,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = song.artists.joinToString { it.name },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaybackButtons(
    playbackController: PlaybackController,
    isPlaying: Boolean,
    isEnabled: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SkipButton(MetrolistIcons.Rounded.SkipPrevious, stringResource(Res.string.previous), isEnabled, playbackController::skipToPrevious)
        FilledIconButton(
            onClick = { if (isPlaying) playbackController.pausePlayback() else playbackController.resumePlayback() },
            shapes = IconButtonDefaults.shapes(shape = MaterialTheme.shapes.extraLarge),
            enabled = isEnabled,
            modifier = Modifier.weight(1.3f).height(128.dp),
        ) {
            Icon(
                imageVector = if (isPlaying) MetrolistIcons.Rounded.Pause else MetrolistIcons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) Res.string.pause else Res.string.play),
                modifier = Modifier.size(80.dp),
            )
        }
        SkipButton(MetrolistIcons.Rounded.SkipNext, stringResource(Res.string.next), isEnabled, playbackController::skipToNext)
    }
}

@Composable
private fun RowScope.SkipButton(
    icon: ImageVector,
    label: String,
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(shape = MaterialTheme.shapes.extraLarge),
        enabled = isEnabled,
        modifier = Modifier.weight(1f).height(128.dp),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(64.dp))
    }
}

@Composable
private fun CarToggle(
    icon: ImageVector,
    label: String,
    isOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ToggleButton(checked = isOn, onCheckedChange = { onToggle() }, modifier = modifier.height(72.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
