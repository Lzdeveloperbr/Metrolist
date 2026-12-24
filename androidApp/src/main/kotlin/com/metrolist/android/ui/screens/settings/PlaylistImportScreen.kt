package com.metrolist.android.ui.screens.settings

import androidx.compose.runtime.Composable

@Composable
fun PlaylistImportScreen(
    openSpotify: Boolean,
    onNavigateBack: () -> Unit,
) {
    BackupRestoreScreen(onNavigateBack = onNavigateBack, importOnly = true, openSpotify = openSpotify)
}
