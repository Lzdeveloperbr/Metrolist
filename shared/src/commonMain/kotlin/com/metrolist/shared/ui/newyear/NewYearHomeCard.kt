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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.new_year_card_left
import com.metrolist.shared.generated.resources.new_year_card_text
import com.metrolist.shared.generated.resources.new_year_countdown
import com.metrolist.shared.generated.resources.new_year_happy
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.screens.statisticsDuration
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Whether Home leads to the page about the New Year, from some days before midnight until January 2. */
fun isNewYearNear(): Boolean {
    val now = Clock.System.now()
    return newYearAt(now).isNear(now)
}

/** Bursts at rest, so that Home draws no frames for them. */
private val restingFireworks =
    listOf(
        Firework(x = 0.80f, y = 0.38f, radius = 0.46f, shape = FireworkShape.BALL, color = FireworkGold),
        Firework(x = 0.60f, y = 0.24f, radius = 0.26f, shape = FireworkShape.BALL, color = Color(0xFFFF5C8A)),
        Firework(x = 0.94f, y = 0.78f, radius = 0.30f, shape = FireworkShape.RING, color = Color(0xFF63B3FF), turn = 0.4f),
    )

@Composable
fun NewYearHomeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberClock(1.minutes)
    val newYear = remember(now) { newYearAt(now) }
    if (!newYear.isNear(now)) return
    val left = newYear.midnight - now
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
                                if (left > Duration.ZERO) Res.string.new_year_countdown else Res.string.new_year_happy,
                                newYear.year,
                            ),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            if (left > Duration.ZERO) {
                                stringResource(Res.string.new_year_card_left, statisticsDuration(left.inWholeMilliseconds))
                            } else {
                                stringResource(Res.string.new_year_card_text)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Icon(MetrolistIcons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}
