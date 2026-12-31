/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import com.metrolist.shared.widget.WidgetKind

class TurntableWidgetReceiver : PlayerWidgetReceiver(WidgetKind.TURNTABLE) {
    companion object {
        const val ACTION_TURNTABLE_PLAY_PAUSE = "com.lzdeveloper.batuque.widget.TURNTABLE_PLAY_PAUSE"
        const val ACTION_TURNTABLE_NEXT = "com.lzdeveloper.batuque.widget.TURNTABLE_NEXT"
        const val ACTION_TURNTABLE_PREVIOUS = "com.lzdeveloper.batuque.widget.TURNTABLE_PREVIOUS"
        const val ACTION_UPDATE_TURNTABLE_WIDGET = "com.lzdeveloper.batuque.widget.UPDATE_TURNTABLE_WIDGET"
    }
}
