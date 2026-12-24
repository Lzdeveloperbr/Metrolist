package com.metrolist.android.ui.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.metrolist.android.playback.DownloadQueueState
import com.metrolist.android.playback.SongDownloadManager
import com.metrolist.android.playback.isRunnable
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.ui.components.CollectionDownload
import com.metrolist.shared.ui.menu.MediaDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.koin.compose.koinInject

/**
 * The download button of a playlist or an album: it downloads the songs, opens the queue while they download and
 * offers to remove them afterwards. The dialog for that is shown from here.
 */
@Composable
internal fun rememberCollectionDownload(
    item: YTItem,
    songs: List<SongItem>,
    downloadedSongIds: Set<String>,
    onOpenQueue: () -> Unit,
    onDownload: (() -> Unit)? = null,
): CollectionDownload {
    val manager: SongDownloadManager = koinInject()
    val songIds = remember(songs) { songs.mapTo(mutableSetOf()) { it.id } }
    // Of a built-in playlist, the database only knows the single songs, so the action has to start over with other songs.
    val action =
        key(songIds.takeIf { item.id.startsWith("auto:") }) {
            rememberMediaDownloadAction(item, onDismiss = {}, onDownload = onDownload, loadSongs = { songs })
        }
    action.confirmationDialog {}
    // The queue changes with every progress update, but the page only needs to know whether these songs are in it.
    val isDownloading by
        remember(manager, songIds) {
            manager.requests
                .map { requests ->
                    requests.any { it.song.id in songIds && (it.state.isRunnable || it.state == DownloadQueueState.PAUSED) }
                }.distinctUntilChanged()
                .flowOn(Dispatchers.Default)
        }.collectAsState(false)
    val downloaded = remember(songIds, downloadedSongIds) { songIds.count { it in downloadedSongIds } }
    return CollectionDownload(
        state =
            when {
                action.isDownloaded -> MediaDownloadState.DOWNLOADED
                isDownloading -> MediaDownloadState.DOWNLOADING
                else -> MediaDownloadState.NOT_DOWNLOADED
            },
        progress = if (songIds.isEmpty()) 0f else downloaded.toFloat() / songIds.size,
        onClick = if (isDownloading && !action.isDownloaded) onOpenQueue else action.invoke,
    )
}
