/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The default app palette: neutral grays with green kept for accents. Generated palettes tint every surface with the
 * seed color, so the default theme sets the roles itself and keeps [base] only for the roles it does not name.
 */
internal fun batuqueColorScheme(
    base: ColorScheme,
    isDark: Boolean,
    contrastLevel: Double,
): ColorScheme {
    val scheme = if (isDark) darkBatuqueColorScheme(base, contrastLevel) else lightBatuqueColorScheme(base, contrastLevel)
    return scheme.copy(
        primaryFixed = Color(0xFFB4F8CB),
        primaryFixedDim = DefaultThemeColor,
        onPrimaryFixed = Color(0xFF00210B),
        onPrimaryFixedVariant = Color(0xFF0A4A22),
        secondaryFixed = Color(0xFFE6E6E6),
        secondaryFixedDim = Color(0xFFC8C8C8),
        onSecondaryFixed = Color(0xFF121212),
        onSecondaryFixedVariant = Color(0xFF3E3E3E),
        tertiaryFixed = Color(0xFFBFF5DE),
        tertiaryFixedDim = Color(0xFF8BE9C0),
        onTertiaryFixed = Color(0xFF002116),
        onTertiaryFixedVariant = Color(0xFF0B4A35),
    )
}

private fun darkBatuqueColorScheme(
    base: ColorScheme,
    contrastLevel: Double,
): ColorScheme =
    base.copy(
        primary = DefaultThemeColor,
        onPrimary = Color.Black,
        primaryContainer = Color(0xFF14532D),
        onPrimaryContainer = Color(0xFFB4F8CB),
        inversePrimary = Color(0xFF0E7A36),
        secondary = Color(0xFFE6E6E6),
        onSecondary = Color(0xFF121212),
        secondaryContainer = Color(0xFF3E3E3E),
        onSecondaryContainer = Color.White,
        tertiary = Color(0xFF8BE9C0),
        onTertiary = Color(0xFF00391F),
        tertiaryContainer = Color(0xFF1D3D33),
        onTertiaryContainer = Color(0xFFBFF5DE),
        background = Color(0xFF121212),
        onBackground = Color.White,
        surface = Color(0xFF121212),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF2A2A2A),
        onSurfaceVariant = if (contrastLevel > 0.0) Color(0xFFDADADA) else Color(0xFFB3B3B3),
        surfaceTint = Color.White,
        inverseSurface = Color(0xFFF2F2F2),
        inverseOnSurface = Color(0xFF121212),
        error = Color(0xFFFF7A85),
        onError = Color(0xFF3A0007),
        errorContainer = Color(0xFF6B1820),
        onErrorContainer = Color(0xFFFFDADC),
        outline = if (contrastLevel > 0.0) Color(0xFFBDBDBD) else Color(0xFF8A8A8A),
        outlineVariant = if (contrastLevel > 0.0) Color(0xFF6A6A6A) else Color(0xFF404040),
        surfaceBright = Color(0xFF3A3A3A),
        surfaceDim = Color(0xFF121212),
        surfaceContainerLowest = Color(0xFF0A0A0A),
        surfaceContainerLow = Color(0xFF181818),
        surfaceContainer = Color(0xFF1F1F1F),
        surfaceContainerHigh = Color(0xFF282828),
        surfaceContainerHighest = Color(0xFF333333),
    )

private fun lightBatuqueColorScheme(
    base: ColorScheme,
    contrastLevel: Double,
): ColorScheme =
    base.copy(
        primary = if (contrastLevel > 0.0) Color(0xFF0B5C29) else Color(0xFF117A37),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFC9F5D7),
        onPrimaryContainer = Color(0xFF063D1B),
        inversePrimary = DefaultThemeColor,
        secondary = Color(0xFF3A3A3A),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE0E0E0),
        onSecondaryContainer = Color(0xFF121212),
        tertiary = Color(0xFF1F6B4F),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFD0F2E3),
        onTertiaryContainer = Color(0xFF0B3B2A),
        background = Color.White,
        onBackground = Color(0xFF121212),
        surface = Color.White,
        onSurface = Color(0xFF121212),
        surfaceVariant = Color(0xFFEBEBEB),
        onSurfaceVariant = if (contrastLevel > 0.0) Color(0xFF3A3A3A) else Color(0xFF5E5E5E),
        surfaceTint = Color.Black,
        inverseSurface = Color(0xFF282828),
        inverseOnSurface = Color.White,
        error = Color(0xFFC4162A),
        onError = Color.White,
        errorContainer = Color(0xFFFFDADC),
        onErrorContainer = Color(0xFF5C0A14),
        outline = if (contrastLevel > 0.0) Color(0xFF4A4A4A) else Color(0xFF767676),
        outlineVariant = if (contrastLevel > 0.0) Color(0xFF8A8A8A) else Color(0xFFD0D0D0),
        surfaceBright = Color.White,
        surfaceDim = Color(0xFFDCDCDC),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F7F7),
        surfaceContainer = Color(0xFFF2F2F2),
        surfaceContainerHigh = Color(0xFFEBEBEB),
        surfaceContainerHighest = Color(0xFFE3E3E3),
    )
