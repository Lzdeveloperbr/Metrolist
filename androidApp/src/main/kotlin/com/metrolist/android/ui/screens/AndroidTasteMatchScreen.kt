package com.metrolist.android.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.metrolist.android.LocalMiniPlayerBottomInset
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.ui.components.LATEST_APK_URL
import com.metrolist.android.ui.menu.SongMenu
import com.metrolist.android.utils.shareText
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.tastematch.TasteMatchScreen
import org.koin.compose.koinInject

@Composable
fun AndroidTasteMatchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    var menuSong by remember { mutableStateOf<SongItem?>(null) }
    TasteMatchScreen(
        database = koinInject<MusicDatabase>(),
        playbackController = LocalPlaybackController.current,
        appUrl = LATEST_APK_URL,
        onBack = onBack,
        onShare = { context.shareText(it) },
        onSongMenu = { menuSong = it },
        bottomContentPadding = LocalMiniPlayerBottomInset.current,
    )
    menuSong?.let { song ->
        SongMenu(
            song = song,
            isLiked = SongLikeState.isLikedAsState(song.id),
            onDismiss = { menuSong = null },
            onStartRadio = { playerConnection?.startRadio(song) },
            onPlayNext = { playerConnection?.addToQueue(song, playNext = true) },
            onAddToQueue = { playerConnection?.addToQueue(song) },
            onLike = { SongLikeState.toggleLike(song) },
        )
    }
}
