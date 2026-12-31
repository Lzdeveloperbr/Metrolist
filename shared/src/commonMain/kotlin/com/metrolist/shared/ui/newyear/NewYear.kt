package com.metrolist.shared.ui.newyear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** How long before and after midnight the New Year shows up in the app. */
private val DAYS_BEFORE = 6.days
private val DAYS_AFTER = 2.days

/** The turn to [year], which happens at [midnight] on the user's clock. */
internal data class NewYear(
    val year: Int,
    val midnight: Instant,
) {
    fun isNear(now: Instant): Boolean = now in midnight - DAYS_BEFORE..midnight + DAYS_AFTER
}

/** The New Year that is being celebrated, or else the next one. */
internal fun newYearAt(
    now: Instant,
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): NewYear {
    val thisYear = now.toLocalDateTime(timeZone).year
    val started = LocalDate(thisYear, Month.JANUARY, 1).atStartOfDayIn(timeZone)
    return if (now < started + DAYS_AFTER) {
        NewYear(thisYear, started)
    } else {
        NewYear(thisYear + 1, LocalDate(thisYear + 1, Month.JANUARY, 1).atStartOfDayIn(timeZone))
    }
}

/** The current time while the app is visible, updated at every full [step] of the clock. */
@Composable
internal fun rememberClock(step: Duration): State<Instant> {
    val now = remember { mutableStateOf(Clock.System.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, step) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now.value = Clock.System.now()
                val sinceStep = now.value.toEpochMilliseconds() % step.inWholeMilliseconds
                delay(step - sinceStep.milliseconds)
            }
        }
    }
    return now
}
