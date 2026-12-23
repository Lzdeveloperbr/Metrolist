package com.metrolist.shared.playback

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.jetbrains.compose.resources.StringResource

object PlaybackSnackbarEvents {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _resourceMessages = MutableSharedFlow<StringResource>(extraBufferCapacity = 8)
    val resourceMessages = _resourceMessages.asSharedFlow()

    private val _signInMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Playback errors that signing in to YouTube Music can solve. */
    val signInMessages = _signInMessages.asSharedFlow()

    fun emitSignInRequired(message: String) {
        _signInMessages.tryEmit(message)
    }

    fun emit(message: String) {
        _messages.tryEmit(message)
    }

    fun emit(resource: StringResource) {
        _resourceMessages.tryEmit(resource)
    }
}
