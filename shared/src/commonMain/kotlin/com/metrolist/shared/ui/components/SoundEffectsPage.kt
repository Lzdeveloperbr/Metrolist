package com.metrolist.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.sound_effect_bass
import com.metrolist.shared.generated.resources.sound_effect_bass_description
import com.metrolist.shared.generated.resources.sound_effect_concert
import com.metrolist.shared.generated.resources.sound_effect_concert_description
import com.metrolist.shared.generated.resources.sound_effect_none
import com.metrolist.shared.generated.resources.sound_effect_none_description
import com.metrolist.shared.generated.resources.sound_effect_orbit
import com.metrolist.shared.generated.resources.sound_effect_orbit_description
import com.metrolist.shared.generated.resources.sound_effect_slowed
import com.metrolist.shared.generated.resources.sound_effect_slowed_description
import com.metrolist.shared.generated.resources.sound_effect_sped_up
import com.metrolist.shared.generated.resources.sound_effect_sped_up_description
import com.metrolist.shared.generated.resources.sound_effects
import com.metrolist.shared.playback.effects.SoundEffect
import com.metrolist.shared.ui.icons.MetrolistIcons
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

val SoundEffect.title: StringResource
    get() =
        when (this) {
            SoundEffect.NONE -> Res.string.sound_effect_none
            SoundEffect.SLOWED -> Res.string.sound_effect_slowed
            SoundEffect.SPED_UP -> Res.string.sound_effect_sped_up
            SoundEffect.ORBIT -> Res.string.sound_effect_orbit
            SoundEffect.BASS -> Res.string.sound_effect_bass
            SoundEffect.CONCERT -> Res.string.sound_effect_concert
        }

private val SoundEffect.description: StringResource
    get() =
        when (this) {
            SoundEffect.NONE -> Res.string.sound_effect_none_description
            SoundEffect.SLOWED -> Res.string.sound_effect_slowed_description
            SoundEffect.SPED_UP -> Res.string.sound_effect_sped_up_description
            SoundEffect.ORBIT -> Res.string.sound_effect_orbit_description
            SoundEffect.BASS -> Res.string.sound_effect_bass_description
            SoundEffect.CONCERT -> Res.string.sound_effect_concert_description
        }

private val SoundEffect.icon: ImageVector
    get() =
        when (this) {
            SoundEffect.NONE -> MetrolistIcons.Outlined.MusicNote
            SoundEffect.SLOWED -> MetrolistIcons.Outlined.Bedtime
            SoundEffect.SPED_UP -> MetrolistIcons.Outlined.FastForward
            SoundEffect.ORBIT -> MetrolistIcons.Outlined.Headphones
            SoundEffect.BASS -> MetrolistIcons.Outlined.Equalizer
            SoundEffect.CONCERT -> MetrolistIcons.Outlined.Group
        }

/** The page stays open after a choice, so that the user can compare the effects by ear. */
@Composable
fun SoundEffectsPage(
    selected: SoundEffect,
    canChangeSpeed: Boolean,
    onSelect: (SoundEffect) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(Res.string.sound_effects),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SoundEffect.entries.forEachIndexed { index, effect ->
                val top = if (index == 0) 28.dp else 6.dp
                val bottom = if (index == SoundEffect.entries.lastIndex) 28.dp else 6.dp
                SoundEffectRow(
                    effect = effect,
                    isSelected = effect == selected,
                    isEnabled = canChangeSpeed || effect.speed == 1f,
                    shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                    onClick = { onSelect(effect) },
                )
            }
        }
    }
}

@Composable
private fun SoundEffectRow(
    effect: SoundEffect,
    isSelected: Boolean,
    isEnabled: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (isEnabled) 1f else 0.6f)
                .clip(shape)
                .selectable(selected = isSelected, enabled = isEnabled, role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(effect.icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(effect.title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(effect.description), style = MaterialTheme.typography.bodyMedium)
            }
            if (isSelected) Icon(MetrolistIcons.Filled.Check, contentDescription = null, modifier = Modifier.size(24.dp))
        }
    }
}
