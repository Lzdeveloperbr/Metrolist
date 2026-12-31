@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.newyear

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.new_year_happy
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val SHOW_TIME = 14.seconds
private val LONGEST_WAIT = 20.seconds

/**
 * Lives at the root of each app around New Year. It starts the song that the user picked for midnight, wherever they are in the
 * app, and shows fireworks over the current page at midnight unless [isPageOpen], because that page has its own.
 */
@Composable
fun NewYearCelebration(
    playbackController: PlaybackController,
    isPageOpen: Boolean,
    modifier: Modifier = Modifier,
) {
    val newYear = remember { newYearAt(Clock.System.now()) }
    val saved = Settings.shared.newYearSongJson
    LaunchedEffect(newYear, saved, playbackController) {
        val choice = NewYearSong.decode(saved) ?: return@LaunchedEffect
        if (choice.year == newYear.year) playbackController.playIntoNewYear(choice, newYear.midnight)
    }

    var isShowing by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(newYear, lifecycle) {
        if (!newYear.isNear(Clock.System.now())) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (Clock.System.now() < newYear.midnight) {
                delay((newYear.midnight - Clock.System.now()).coerceIn(Duration.ZERO, LONGEST_WAIT))
            }
            val left = newYear.midnight + SHOW_TIME - Clock.System.now()
            isShowing = left > Duration.ZERO
            delay(left)
            isShowing = false
        }
    }
    // Touches go through to the page below.
    AnimatedVisibility(isShowing && !isPageOpen, modifier, enter = fadeIn(tween(400)), exit = fadeOut(tween(1_200))) {
        val sky = remember { FireworksState() }
        val reducedMotion = rememberReducedMotion()
        LaunchedEffect(sky, reducedMotion) {
            if (reducedMotion) return@LaunchedEffect
            sky.launch(x = 0.5f, y = 0.24f, shape = FireworkShape.HEART)
            while (true) {
                sky.launch()
                delay(Random.nextInt(160, 480).milliseconds)
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
            Fireworks(sky, Modifier.fillMaxSize())
            Text(
                text = stringResource(Res.string.new_year_happy, newYear.year),
                style =
                    MaterialTheme.typography.displayLargeEmphasized.copy(
                        brush = festiveBrush,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                    ),
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}
