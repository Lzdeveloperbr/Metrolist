/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.playback

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import com.metrolist.android.utils.startActivitySafely
import timber.log.Timber

/** Battery saving on some phones closes the app while music plays. This notices it and asks for an exemption. */
internal object BackgroundPlayback {
    private const val TAG = "BackgroundPlayback"
    private val PLAYING = byteArrayOf(1)

    @Volatile
    private var interrupted: Boolean? = null

    /** Whether battery saving leaves the app alone. */
    fun isUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** Leaves a note with Android that outlives this process. */
    fun notePlaying(
        context: Context,
        playing: Boolean,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            context.getSystemService(ActivityManager::class.java).setProcessStateSummary(if (playing) PLAYING else null)
        } catch (e: RuntimeException) {
            // Android rejects calls that come too often.
            Timber.tag(TAG).w(e, "playback state was not noted")
        }
    }

    /** Whether battery saving most likely closed the app during playback the last time. */
    fun wasInterrupted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || isUnrestricted(context)) return false
        // Android keeps only a few exits, and the ones of the web view soon push out the one that counts.
        return interrupted ?: closedDuringPlayback(context).also { interrupted = it }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun closedDuringPlayback(context: Context): Boolean {
        val exits = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 0)
        val lastExit = exits.firstOrNull { it.processName == context.packageName } ?: return false
        if (!PLAYING.contentEquals(lastExit.processStateSummary)) return false
        // The other reasons are a crash, an update, a lack of memory or the user.
        return when (lastExit.reason) {
            ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
            ApplicationExitInfo.REASON_OTHER,
            ApplicationExitInfo.REASON_FREEZER,
            -> true

            else -> false
        }
    }

    /** Asks for the exemption, or opens the list where the user can take it back. */
    @SuppressLint("BatteryLife")
    fun openSettings(context: Context) {
        context.startActivitySafely(
            if (isUnrestricted(context)) {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            } else {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
            },
        )
    }
}
