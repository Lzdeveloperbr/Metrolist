package com.metrolist.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.youtube.playback.PlaybackNetworkStateStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.time.Duration.Companion.seconds

private val ConnectionGap = 2.seconds

/** The songs that play without a connection, or null while there is one. Song lists dim the others. */
val LocalOfflineSongIds = staticCompositionLocalOf<State<Set<String>?>> { mutableStateOf(null) }

/** Follows the connection. A short gap in it does not change anything. */
@Composable
fun rememberOfflineSongIds(database: MusicDatabase): State<Set<String>?> =
    produceState<Set<String>?>(null, database) {
        PlaybackNetworkStateStore.state
            .map { it.connected }
            .distinctUntilChanged()
            .collectLatest { connected ->
                if (connected) {
                    value = null
                } else {
                    delay(ConnectionGap)
                    database
                        .dao()
                        .cachedAudioIds()
                        .distinctUntilChanged()
                        .collect { value = it.toSet() }
                }
            }
    }
