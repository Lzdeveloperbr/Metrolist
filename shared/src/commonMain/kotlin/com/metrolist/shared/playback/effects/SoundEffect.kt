package com.metrolist.shared.playback.effects

import com.metrolist.shared.settings.Settings

/**
 * Ready-made sounds for everything that plays. [speed] changes tempo and pitch together, as on a record player. Settings store the
 * position in this list, so new effects go at the end.
 */
enum class SoundEffect(
    val speed: Float,
    /** Whether [SoundEffectFilter] has work to do, beyond the speed of the player. */
    val changesSamples: Boolean,
) {
    NONE(speed = 1f, changesSamples = false),
    SLOWED(speed = 0.85f, changesSamples = true),
    SPED_UP(speed = 1.25f, changesSamples = false),
    ORBIT(speed = 1f, changesSamples = true),
    BASS(speed = 1f, changesSamples = true),
    CONCERT(speed = 1f, changesSamples = true),
}

/** Tempo and pitch stay as the user set them, unless the old or the new effect brings its own. */
fun selectSoundEffect(
    effect: SoundEffect,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
) {
    val previous = Settings.shared.soundEffect
    Settings.shared.soundEffect = effect
    if (previous.speed == 1f && effect.speed == 1f) return
    onSpeedChange(effect.speed)
    onPitchChange(effect.speed)
}
