package com.metrolist.android.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.metrolist.android.ui.LocalImmersiveContent
import com.metrolist.android.utils.shareText
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.quiz.SongQuizScreen
import org.koin.compose.koinInject

@Composable
fun AndroidSongQuizScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val immersiveContent = LocalImmersiveContent.current
    // The mini player would give the answer away when the quiz asks for the song in it.
    DisposableEffect(immersiveContent) {
        immersiveContent.value = true
        onDispose { immersiveContent.value = false }
    }
    SongQuizScreen(
        database = koinInject<MusicDatabase>(),
        playbackController = LocalPlaybackController.current,
        onBack = onBack,
        onShare = { context.shareText(it) },
    )
}
