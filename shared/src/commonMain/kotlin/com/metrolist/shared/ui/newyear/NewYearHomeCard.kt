@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.newyear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.new_year_card_chosen
import com.metrolist.shared.generated.resources.new_year_card_left
import com.metrolist.shared.generated.resources.new_year_card_text
import com.metrolist.shared.generated.resources.new_year_countdown
import com.metrolist.shared.generated.resources.new_year_happy
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.screens.statisticsDuration
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

/** Whether Home leads to the page about the New Year, from some days before midnight until January 2. */
fun isNewYearNear(): Boolean {
    val now = Clock.System.now()
    return newYearAt(now).isNear(now)
}

/** Bursts at rest, so that Home draws no frames for them. They stay away from the text on the left. */
private val restingFireworks =
    listOf(
        Firework(x = 0.86f, y = 0.42f, radius = 0.42f, shape = FireworkShape.BALL, color = FireworkGold),
        Firework(x = 0.70f, y = 0.02f, radius = 0.25f, shape = FireworkShape.BALL, color = Color(0xFFFF5C8A)),
        Firework(x = 0.96f, y = 0.90f, radius = 0.28f, shape = FireworkShape.RING, color = Color(0xFF63B3FF), turn = 0.4f),
    )

/** Keeps the text readable where a burst still reaches it. */
private val textShadow = Shadow(Color.Black, blurRadius = 12f)

@Composable
fun NewYearHomeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberClock(1.minutes)
    val newYear = remember(now) { newYearAt(now) }
    if (!newYear.isNear(now)) return
    val minutesLeft = ceil((newYear.midnight - now).toDouble(DurationUnit.MINUTES)).toLong()
    val saved = Settings.shared.newYearSongJson
    val choice = remember(saved) { NewYearSong.decode(saved) }?.takeIf { it.year == newYear.year }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        contentColor = Color.White,
    ) {
        Box(Modifier.nightSky(hillHeight = 0f)) {
            Canvas(Modifier.matchParentSize()) { restingFireworks.forEach { drawFirework(it, seconds = 1.65f) } }
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text =
                            stringResource(
                                if (minutesLeft > 0) Res.string.new_year_countdown else Res.string.new_year_happy,
                                newYear.year,
                            ),
                        style = MaterialTheme.typography.titleLargeEmphasized.copy(shadow = textShadow),
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            if (minutesLeft > 0) {
                                val left = statisticsDuration(minutesLeft.minutes.inWholeMilliseconds)
                                if (choice == null) {
                                    stringResource(Res.string.new_year_card_left, left)
                                } else {
                                    stringResource(Res.string.new_year_card_chosen, left, choice.song.title)
                                }
                            } else {
                                stringResource(Res.string.new_year_card_text)
                            },
                        style = MaterialTheme.typography.bodyMedium.copy(shadow = textShadow),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(MetrolistIcons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}
