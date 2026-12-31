package com.metrolist.android.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.metrolist.android.ui.LocalImmersiveContent
import com.metrolist.android.ui.theme.SystemBarAppearance
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.ui.car.CarModeScreen
import com.metrolist.shared.ui.playback.LocalPlaybackController
import org.koin.compose.koinInject

@Composable
fun AndroidCarModeScreen(onBack: () -> Unit) {
    val immersiveContent = LocalImmersiveContent.current
    DisposableEffect(immersiveContent) {
        immersiveContent.value = true
        SystemBarAppearance.imageOwners++
        onDispose {
            immersiveContent.value = false
            SystemBarAppearance.imageOwners--
        }
    }
    CarModeScreen(
        database = koinInject<MusicDatabase>(),
        playbackController = LocalPlaybackController.current,
        canAnnounceSongs = true,
        onBack = onBack,
    )
}
