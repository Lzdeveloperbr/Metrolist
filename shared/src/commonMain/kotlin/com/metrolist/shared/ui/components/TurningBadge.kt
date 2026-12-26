@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.metrolist.shared.ui.theme.rememberReducedMotion
import com.metrolist.shared.ui.utils.toPolygonShape
import com.metrolist.shared.ui.utils.turn

/** A slowly turning burst behind [content]. */
@Composable
internal fun TurningBadge(
    size: Dp,
    content: @Composable () -> Unit,
) {
    val turn = rememberArtworkShapeRotation(spinning = true, motionEnabled = !rememberReducedMotion())
    Surface(
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .matchParentSize()
                    .turn { turn.value }
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.SoftBurst.toPolygonShape()),
            )
            content()
        }
    }
}
