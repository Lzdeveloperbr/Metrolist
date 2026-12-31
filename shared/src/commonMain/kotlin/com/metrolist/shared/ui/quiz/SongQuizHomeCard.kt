@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.quiz_card_dismissed
import com.metrolist.shared.generated.resources.quiz_card_text
import com.metrolist.shared.generated.resources.quiz_title
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.TurningBadge
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource

/**
 * Leads from Home to the quiz as soon as there are songs to ask for. Swiping the card away removes it for good, and
 * [onDismissed] tells where the quiz stays.
 */
@Composable
fun SongQuizHomeCard(
    database: MusicDatabase,
    onClick: () -> Unit,
    onDismissed: (message: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (Settings.shared.songQuizCardDismissed) return
    val hasSongs by remember(database) {
        val dao = database.dao()
        combine(dao.likedSongsCount(), dao.mostPlayedSongs(fromTimeStamp = 0L, limit = QUIZ_OPTIONS)) { liked, played ->
            liked >= QUIZ_OPTIONS || played.size >= QUIZ_OPTIONS
        }.distinctUntilChanged()
    }.collectAsState(false)
    if (!hasSongs) return
    val message = stringResource(Res.string.quiz_card_dismissed)
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold = { it * 0.4f }) }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {},
        onDismiss = {
            Settings.shared.songQuizCardDismissed = true
            onDismissed(message)
        },
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TurningBadge(56.dp) {
                    Icon(MetrolistIcons.Default.QuestionMark, contentDescription = null, modifier = Modifier.size(28.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.quiz_title),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(stringResource(Res.string.quiz_card_text), style = MaterialTheme.typography.bodyMedium)
                }
                Icon(MetrolistIcons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}
