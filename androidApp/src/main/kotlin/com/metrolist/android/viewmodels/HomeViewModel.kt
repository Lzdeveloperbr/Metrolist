package com.metrolist.android.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.android.ui.screens.homeShortcuts
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.model.PlaylistItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.metrolist.shared.viewmodels.HomeViewModel as SharedHomeViewModel

class HomeViewModel(
    database: MusicDatabase,
    likedSongsName: String,
) : ViewModel() {
    val shared = SharedHomeViewModel(database, viewModelScope, likedSongsName = likedSongsName)

    val shortcuts: StateFlow<List<PlaylistItem>> =
        database
            .homeShortcuts(shared.uiState.map { it.userPlaylists })
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}
