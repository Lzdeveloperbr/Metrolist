package com.metrolist.shared.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Plays the music without its lead voice. It ends with the app, so nobody wonders days later why the singers are gone. */
object KaraokeMode {
    private val _enabled = MutableStateFlow(false)
    val enabled = _enabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
    }
}
