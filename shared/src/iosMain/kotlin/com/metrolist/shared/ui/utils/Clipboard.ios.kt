package com.metrolist.shared.ui.utils

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import platform.UIKit.UIPasteboard

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun textClipEntry(text: String): ClipEntry = ClipEntry.withPlainText(text)

internal actual suspend fun Clipboard.getText(): String? = UIPasteboard.generalPasteboard.string
