package com.metrolist.shared.ui.newyear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.new_year_playlists
import com.metrolist.shared.generated.resources.new_year_playlists_search
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.ui.components.YTGridItem
import com.metrolist.shared.youtube.playback.PlaybackNetworkStateStore
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.stringResource

private val CoverSize = 140.dp

/** Keeps the row, and where it was scrolled to, while the user looks into one of its playlists. */
private val playlistsSaver =
    Saver<List<PlaylistItem>, String>(
        save = { Json.encodeToString(it) },
        restore = { Json.decodeFromString<List<PlaylistItem>>(it) },
    )

/** Playlists that YouTube Music made for parties, to play until midnight. Without a connection, the row stays away. */
@Composable
internal fun PartyPlaylists(
    pagePadding: Dp,
    onOpen: (PlaylistItem) -> Unit,
) {
    val search = stringResource(Res.string.new_year_playlists_search)
    val network by PlaybackNetworkStateStore.state.collectAsState()
    var playlists by rememberSaveable(search, stateSaver = playlistsSaver) { mutableStateOf(emptyList()) }
    LaunchedEffect(search, network.connected) {
        if (network.connected && playlists.isEmpty()) playlists = findPlaylists(search)
    }
    if (playlists.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(Res.string.new_year_playlists),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        // The covers scroll to the edges of the page, past its padding.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            LazyRow(
                modifier = Modifier.requiredWidth(maxWidth + pagePadding * 2),
                contentPadding = PaddingValues(horizontal = pagePadding),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(playlists, key = PlaylistItem::id) { playlist ->
                    YTGridItem(
                        item = playlist,
                        onClick = { onOpen(playlist) },
                        // Otherwise a long description makes its cover stand apart.
                        modifier = Modifier.width(CoverSize),
                        imageSize = CoverSize,
                    )
                }
            }
        }
    }
}

private suspend fun findPlaylists(search: String): List<PlaylistItem> =
    try {
        GlobalYouTubeRepository.instance
            .searchFiltered(search, SearchFilter.FEATURED_PLAYLIST)
            .items
            .filterIsInstance<PlaylistItem>()
            .distinctBy(PlaylistItem::id)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        emptyList()
    }
