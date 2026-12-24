/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.Playlist
import com.metrolist.shared.db.entities.toPlaylistItem
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.home_playlist_shortcuts
import com.metrolist.shared.generated.resources.home_playlist_shortcuts_description
import com.metrolist.shared.model.BuiltinPlaylist
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.UserPlaylist
import com.metrolist.shared.model.speedDialItemId
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.LocalPlaylistArtwork
import com.metrolist.shared.ui.components.PlaylistCoverImage
import com.metrolist.shared.ui.settings.SettingsHomeSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val HOME_SHORTCUTS_SECTION = "playlist_shortcuts"
private const val MAX_SHORTCUTS = 6
private const val MAX_RECENT_PLAYLISTS = 20
private val ShortcutHeight = 56.dp
private val ShortcutMinWidth = 160.dp

internal val showsHomeShortcuts: Boolean
    get() = Settings.shared.shouldShowHomeSection(HOME_SHORTCUTS_SECTION)

/** Moves the shortcut of a playlist that was just opened to the front. */
internal fun noteOpenedPlaylist(id: String) {
    val recent = listOf(speedDialItemId(id.removePrefix("VL"))) + recentPlaylistIds()
    Settings.shared.recentPlaylistIds = recent.distinct().take(MAX_RECENT_PLAYLISTS).joinToString(",")
}

private fun recentPlaylistIds(): List<String> =
    Settings.shared.recentPlaylistIds
        .split(",")
        .filter(String::isNotEmpty)

/** The user's playlists for the top of the home screen: the last opened ones first, then the newest. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun MusicDatabase.homeShortcuts(userPlaylists: Flow<List<UserPlaylist>>): Flow<List<PlaylistItem>> {
    val dao = dao()
    val builtins =
        combine(
            dao.likedSongsCount().map { it > 0 },
            dao.downloadedWidgetSong().map { it.isNotEmpty() },
            snapshotFlow { Settings.shared.showLikedPlaylist to Settings.shared.showDownloadedPlaylist },
        ) { hasLiked, hasDownloads, (showLiked, showDownloads) ->
            listOfNotNull(
                BuiltinPlaylist.LIKED.takeIf { hasLiked && showLiked },
                BuiltinPlaylist.DOWNLOADED.takeIf { hasDownloads && showDownloads },
            )
        }
    return combine(
        // Playlists of an account that is signed out are still in the database, but not among these.
        userPlaylists.map { playlists -> playlists.mapTo(mutableSetOf()) { it.id } }.distinctUntilChanged(),
        dao.playlistsByCreateDateAsc(),
        builtins,
        snapshotFlow { Settings.shared.recentPlaylistIds },
    ) { userPlaylistIds, playlists, shownBuiltins, _ ->
        val own = playlists.filter { it.remoteOrLocalId in userPlaylistIds }.asReversed()
        shownBuiltins to own
    }.mapLatest { (shownBuiltins, own) -> selectShortcuts(shownBuiltins, own) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
}

private val Playlist.remoteOrLocalId: String get() = playlist.browseId ?: playlist.id

private suspend fun MusicDatabase.selectShortcuts(
    builtins: List<BuiltinPlaylist>,
    playlists: List<Playlist>,
): List<PlaylistItem> {
    val recent = recentPlaylistIds()

    fun position(id: String): Int = recent.indexOf(id.removePrefix("VL")).takeIf { it >= 0 } ?: recent.size
    val own = playlists.sortedBy { position(it.remoteOrLocalId) }.take(MAX_SHORTCUTS).map { it.playlist.toPlaylistItem(it.songCount) }
    val items = (builtins.map { it.playlist(getString(it.title)) } + own).sortedBy { position(it.id) }.take(MAX_SHORTCUTS)
    // A single tile is no shortcut to choose from.
    if (items.size < 2) return emptyList()
    val covers = dao().playlistPreviewThumbnails(items.filter { it.isLocal }.map { it.id }).groupBy({ it.playlistId }, { it.thumbnailUrl })
    return items.map { if (it.isLocal) it.copy(artworkThumbnails = covers[it.id].orEmpty()) else it }
}

@Composable
internal fun HomeShortcuts(
    shortcuts: List<PlaylistItem>,
    onOpen: (PlaylistItem) -> Unit,
    onShowMenu: (PlaylistItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        val fittingColumns = (maxWidth / ShortcutMinWidth).toInt().coerceIn(2, shortcuts.size)
        val columns = (fittingColumns downTo 2).firstOrNull { shortcuts.size % it == 0 } ?: fittingColumns
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shortcuts.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { playlist ->
                        HomeShortcut(playlist, { onOpen(playlist) }, { onShowMenu(playlist) }, Modifier.weight(1f))
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun HomeShortcut(
    playlist: PlaylistItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .heightIn(min = ShortcutHeight)
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(onLongClick = onLongClick, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val coverModifier = Modifier.size(ShortcutHeight)
            if (playlist.isLocal && playlist.customThumbnail.isNullOrBlank()) {
                LocalPlaylistArtwork(playlist.artworkThumbnails, coverModifier, fallbackUrl = playlist.thumbnail)
            } else {
                PlaylistCoverImage(playlist, coverModifier)
            }
            Text(
                playlist.title,
                modifier = Modifier.padding(horizontal = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Lets the user hide the shortcuts together with the other sections of the home screen. */
@Composable
internal fun homeShortcutsSection(): SettingsHomeSection =
    SettingsHomeSection(
        id = HOME_SHORTCUTS_SECTION,
        preferenceKey = HOME_SHORTCUTS_SECTION,
        title = stringResource(Res.string.home_playlist_shortcuts),
        description = stringResource(Res.string.home_playlist_shortcuts_description),
        visible = showsHomeShortcuts,
    )
