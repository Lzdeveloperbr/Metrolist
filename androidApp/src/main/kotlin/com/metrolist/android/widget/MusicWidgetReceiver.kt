/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import com.metrolist.shared.widget.WidgetKind

class MusicWidgetReceiver : PlayerWidgetReceiver(WidgetKind.MUSIC) {
    companion object {
        const val ACTION_PLAY_PAUSE = "com.lzdeveloper.batuque.widget.PLAY_PAUSE"
        const val ACTION_LIKE = "com.lzdeveloper.batuque.widget.LIKE"
        const val ACTION_NEXT = "com.lzdeveloper.batuque.widget.NEXT"
        const val ACTION_PREVIOUS = "com.lzdeveloper.batuque.widget.PREVIOUS"
        const val ACTION_SHUFFLE = "com.lzdeveloper.batuque.widget.SHUFFLE"
        const val ACTION_REPEAT = "com.lzdeveloper.batuque.widget.REPEAT"
        const val ACTION_UPDATE_WIDGET = "com.lzdeveloper.batuque.widget.UPDATE_WIDGET"
    }
}
