package com.metrolist.android.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.metrolist.android.ui.LocalImmersiveContent
import com.metrolist.android.ui.theme.SystemBarAppearance
import com.metrolist.android.utils.shareImage
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.new_year_share
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.ui.newyear.NewYearScreen
import com.metrolist.shared.ui.playback.LocalPlaybackController
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun AndroidNewYearScreen(
    onBack: () -> Unit,
    onOpenPlaylist: (PlaylistItem) -> Unit,
) {
    val context = LocalContext.current
    val shareLabel = stringResource(Res.string.new_year_share)
    val immersiveContent = LocalImmersiveContent.current
    DisposableEffect(immersiveContent) {
        immersiveContent.value = true
        SystemBarAppearance.imageOwners++
        onDispose {
            immersiveContent.value = false
            SystemBarAppearance.imageOwners--
        }
    }
    NewYearScreen(
        database = koinInject<MusicDatabase>(),
        playbackController = LocalPlaybackController.current,
        onBack = onBack,
        onOpenPlaylist = onOpenPlaylist,
        onShareImage = { shareImage(context, it, shareLabel) },
    )
}
