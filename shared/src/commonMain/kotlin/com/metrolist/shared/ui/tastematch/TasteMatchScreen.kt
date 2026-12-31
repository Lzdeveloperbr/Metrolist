@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.tastematch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.taste_artists
import com.metrolist.shared.generated.resources.taste_common
import com.metrolist.shared.generated.resources.taste_description
import com.metrolist.shared.generated.resources.taste_failed
import com.metrolist.shared.generated.resources.taste_invite_message
import com.metrolist.shared.generated.resources.taste_level_different
import com.metrolist.shared.generated.resources.taste_level_good
import com.metrolist.shared.generated.resources.taste_level_great
import com.metrolist.shared.generated.resources.taste_level_same
import com.metrolist.shared.generated.resources.taste_listen
import com.metrolist.shared.generated.resources.taste_name
import com.metrolist.shared.generated.resources.taste_not_an_invite
import com.metrolist.shared.generated.resources.taste_own_invite
import com.metrolist.shared.generated.resources.taste_paste
import com.metrolist.shared.generated.resources.taste_percent
import com.metrolist.shared.generated.resources.taste_privacy
import com.metrolist.shared.generated.resources.taste_reply
import com.metrolist.shared.generated.resources.taste_save
import com.metrolist.shared.generated.resources.taste_saved
import com.metrolist.shared.generated.resources.taste_send
import com.metrolist.shared.generated.resources.taste_someone
import com.metrolist.shared.generated.resources.taste_title
import com.metrolist.shared.generated.resources.taste_too_few_songs
import com.metrolist.shared.generated.resources.taste_you
import com.metrolist.shared.generated.resources.try_again
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlist.PlaylistChanges
import com.metrolist.shared.playlist.appendPlaylistSongs
import com.metrolist.shared.playlist.createStoredLocalPlaylist
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.tastematch.TasteInvite
import com.metrolist.shared.tastematch.TasteMatch
import com.metrolist.shared.tastematch.matchTastes
import com.metrolist.shared.tastematch.tasteSongs
import com.metrolist.shared.ui.components.SongListItem
import com.metrolist.shared.ui.components.TurningBadge
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.utils.getText
import com.metrolist.shared.utils.ANDROID_APP_URL
import com.metrolist.shared.utils.IPHONE_APP_URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val MIN_SONGS = 5
private const val MAX_NAME_LENGTH = 24

/**
 * Compares the user's taste with that of someone who sent an invite, and mixes the songs of both. The invite travels as a text
 * in any messenger, so it needs neither an account nor a server.
 */
@Composable
fun TasteMatchScreen(
    database: MusicDatabase,
    playbackController: PlaybackController,
    onBack: () -> Unit,
    onShare: (String) -> Unit,
    onSongMenu: (SongItem) -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val snackbar = remember { SnackbarHostState() }
    val mine by produceState<List<SongItem>?>(null) { value = database.tasteSongs() }
    val invite = remember(Settings.shared.tasteInvite) { TasteInvite.find(Settings.shared.tasteInvite) }
    var theirs by remember(invite) { mutableStateOf<List<SongItem>?>(null) }
    var failed by remember(invite) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(invite, attempt) {
        if (invite == null || theirs != null) return@LaunchedEffect
        failed = false
        val songs =
            try {
                GlobalYouTubeRepository.instance.getSongsMetadata(invite.songIds)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
        if (songs.isEmpty()) failed = true else theirs = songs
    }
    val match =
        remember(mine, theirs) {
            val own = mine
            val other = theirs
            if (own == null || other == null) null else matchTastes(own, other)
        }
    val myName = Settings.shared.tasteName.ifBlank { stringResource(Res.string.taste_you) }
    val theirName = invite?.name?.ifBlank { null } ?: stringResource(Res.string.taste_someone)

    fun send() {
        val songs = mine ?: return
        val name = Settings.shared.tasteName
        scope.launch {
            onShare(
                getString(
                    Res.string.taste_invite_message,
                    name.ifBlank { getString(Res.string.taste_someone) },
                    TasteInvite(name, songs.map { it.id }).encode(),
                    ANDROID_APP_URL,
                    IPHONE_APP_URL,
                ),
            )
        }
    }

    fun paste() {
        scope.launch {
            val pasted = clipboard.getText()?.let(TasteInvite::find)
            when {
                pasted == null -> {
                    snackbar.showSnackbar(getString(Res.string.taste_not_an_invite))
                }

                pasted.songIds == mine?.map { it.id } -> {
                    snackbar.showSnackbar(getString(Res.string.taste_own_invite))
                }

                else -> {
                    Settings.shared.tasteInvite = pasted.encode()
                    attempt++
                }
            }
        }
    }

    fun save(match: TasteMatch) {
        val name = "$myName + $theirName"
        scope.launch {
            createStoredLocalPlaylist(database, name).onSuccess { playlist ->
                appendPlaylistSongs(database, playlist.id, match.mix, pendingAccountKey = null)
                PlaylistChanges.notifyChanged(playlist.id)
                snackbar.showSnackbar(getString(Res.string.taste_saved, name))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.taste_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = bottomContentPadding)) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 560.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (invite == null) {
                        TurningBadge(140.dp) {
                            Icon(MetrolistIcons.Default.Groups, contentDescription = null, modifier = Modifier.size(64.dp))
                        }
                        Text(
                            text = stringResource(Res.string.taste_description),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Result(match, myName, theirName, failed, onRetry = { attempt++ })
                    }
                    if (match != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { playbackController.playQueue(match.mix, 0) },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            ) {
                                Text(stringResource(Res.string.taste_listen), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = { save(match) },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            ) {
                                Text(stringResource(Res.string.taste_save), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text(
                            text = stringResource(Res.string.taste_reply, theirName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    InviteControls(
                        hasSongs = mine?.let { it.size >= MIN_SONGS },
                        isMain = invite == null,
                        onSend = ::send,
                        onPaste = ::paste,
                    )
                }
            }
            if (match != null) {
                itemsIndexed(match.mix) { index, song ->
                    SongListItem(
                        song = song,
                        onClick = { playbackController.playQueue(match.mix, index) },
                        onShowMenu = { onSongMenu(song) },
                        showThumbnail = true,
                        modifier = Modifier.widthIn(max = 560.dp).padding(horizontal = 8.dp),
                    )
                }
            }
            item { Box(Modifier.padding(bottom = bottomContentPadding + 16.dp)) }
        }
    }
}

@Composable
private fun Result(
    match: TasteMatch?,
    myName: String,
    theirName: String,
    failed: Boolean,
    onRetry: () -> Unit,
) {
    TurningBadge(168.dp) {
        if (match == null) {
            if (!failed) LoadingIndicator(Modifier.size(72.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
        } else {
            Text(
                text = stringResource(Res.string.taste_percent, match.percent),
                style = MaterialTheme.typography.displaySmallEmphasized,
                fontWeight = FontWeight.Bold,
            )
        }
    }
    Text(
        text = "$myName + $theirName",
        style = MaterialTheme.typography.headlineSmallEmphasized,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    if (failed) {
        Text(
            text = stringResource(Res.string.taste_failed),
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        FilledTonalButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.try_again)) }
    }
    if (match == null) return
    Text(
        text =
            stringResource(
                when {
                    match.percent >= 70 -> Res.string.taste_level_same
                    match.percent >= 45 -> Res.string.taste_level_great
                    match.percent >= 20 -> Res.string.taste_level_good
                    else -> Res.string.taste_level_different
                },
            ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
    )
    Text(
        text = stringResource(Res.string.taste_common, match.sharedArtists.size, match.sharedSongs.size),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
    )
    if (match.sharedArtists.isNotEmpty()) {
        Text(
            text = stringResource(Res.string.taste_artists, match.sharedArtists.take(6).joinToString()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** [hasSongs] is null until the songs are loaded. */
@Composable
private fun InviteControls(
    hasSongs: Boolean?,
    isMain: Boolean,
    onSend: () -> Unit,
    onPaste: () -> Unit,
) {
    OutlinedTextField(
        value = Settings.shared.tasteName,
        onValueChange = { Settings.shared.tasteName = it.replace("\n", "").take(MAX_NAME_LENGTH) },
        label = { Text(stringResource(Res.string.taste_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
    val send = @Composable { Text(stringResource(Res.string.taste_send), textAlign = TextAlign.Center) }
    val fullWidth = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    if (isMain) {
        Button(onClick = onSend, shapes = ButtonDefaults.shapes(), enabled = hasSongs == true, modifier = fullWidth) { send() }
    } else {
        FilledTonalButton(onClick = onSend, shapes = ButtonDefaults.shapes(), enabled = hasSongs == true, modifier = fullWidth) { send() }
    }
    FilledTonalButton(onClick = onPaste, shapes = ButtonDefaults.shapes(), modifier = fullWidth) {
        Text(stringResource(Res.string.taste_paste), textAlign = TextAlign.Center)
    }
    Text(
        text =
            if (hasSongs == false) {
                stringResource(Res.string.taste_too_few_songs, MIN_SONGS)
            } else {
                stringResource(Res.string.taste_privacy, TasteInvite.MAX_SONGS)
            },
        style = MaterialTheme.typography.bodySmall,
        color = if (hasSongs == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
