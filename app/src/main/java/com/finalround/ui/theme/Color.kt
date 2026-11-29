package com.finalround.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ---- Brand palette ----------------------------------------------------------------------------

/** Primary background. */
val BrandBackground = Color(0xFFECE5E6)

/** Body text. */
val BrandText = Color(0xFF000000)

/** Buttons and calls to action. */
val BrandAction = Color(0xFF084653)

/** Emphasis (winner, in-progress highlight). */
val BrandEmphasis = Color(0xFFEEBA4C)

/** Supplementary accent. */
val BrandSupplementary = Color(0xFFD4C2FA)

// ---- Light scheme -----------------------------------------------------------------------------
//
// Material role mapping: background/surface = BrandBackground, on* = BrandText,
// primary = BrandAction, secondary = BrandEmphasis, tertiary = BrandSupplementary.
// The remaining tones are derived from those so every Material component has a sensible color.
// Text/background pairs below are at least 4.5:1 contrast.

internal val LightColors = lightColorScheme(
    primary = BrandAction,
    onPrimary = Color.White,
    // Floating action buttons (New game, New profile) use primaryContainer, so it is the
    // action color too rather than a pale tint of it.
    primaryContainer = BrandAction,
    onPrimaryContainer = Color.White,
    inversePrimary = Color(0xFF8BD0DE),

    secondary = BrandEmphasis,
    onSecondary = BrandText,
    secondaryContainer = BrandEmphasis,
    onSecondaryContainer = BrandText,

    tertiary = BrandSupplementary,
    onTertiary = BrandText,
    tertiaryContainer = BrandSupplementary,
    onTertiaryContainer = BrandText,

    background = BrandBackground,
    onBackground = BrandText,
    surface = BrandBackground,
    onSurface = BrandText,
    surfaceVariant = Color(0xFFDDD3D5),
    onSurfaceVariant = Color(0xFF3F3A3B),
    surfaceTint = BrandAction,

    // Container tones step away from the background: lighter for fields/cards, darker for bars.
    surfaceBright = Color(0xFFF7F2F3),
    surfaceDim = Color(0xFFD8CFD1),
    surfaceContainerLowest = Color(0xFFFAF7F7),
    surfaceContainerLow = Color(0xFFF3EEEF),
    surfaceContainer = Color(0xFFE6DEDF),
    surfaceContainerHigh = Color(0xFFE0D8D9),
    surfaceContainerHighest = Color(0xFFDAD1D3),

    inverseSurface = Color(0xFF322F30),
    inverseOnSurface = Color(0xFFF5EFF0),

    outline = Color(0xFF6F6769),
    outlineVariant = Color(0xFFC9BFC1),
)

// ---- Dark scheme ------------------------------------------------------------------------------
//
// Derived, not part of the brand brief: a warm near-black background with the same accents.
// BrandAction is too dark to read on a dark background, so primary uses a lighter teal of the
// same hue; the gold and lilac already have strong contrast on dark.

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF8BD0DE),
    onPrimary = Color(0xFF00363F),
    primaryContainer = BrandAction,
    onPrimaryContainer = Color(0xFFD6F4FA),
    inversePrimary = BrandAction,

    secondary = BrandEmphasis,
    onSecondary = BrandText,
    secondaryContainer = Color(0xFF5C4400),
    onSecondaryContainer = Color(0xFFFFE0A3),

    tertiary = BrandSupplementary,
    onTertiary = BrandText,
    tertiaryContainer = Color(0xFF4B3D72),
    onTertiaryContainer = Color(0xFFEDE3FF),

    background = Color(0xFF1A1718),
    onBackground = BrandBackground,
    surface = Color(0xFF1A1718),
    onSurface = BrandBackground,
    surfaceVariant = Color(0xFF4A4446),
    onSurfaceVariant = Color(0xFFCFC5C7),
    surfaceTint = Color(0xFF8BD0DE),

    surfaceBright = Color(0xFF403C3D),
    surfaceDim = Color(0xFF1A1718),
    surfaceContainerLowest = Color(0xFF141112),
    surfaceContainerLow = Color(0xFF221F20),
    surfaceContainer = Color(0xFF262324),
    surfaceContainerHigh = Color(0xFF312D2E),
    surfaceContainerHighest = Color(0xFF3C3839),

    inverseSurface = BrandBackground,
    inverseOnSurface = Color(0xFF322F30),

    outline = Color(0xFF988E90),
    outlineVariant = Color(0xFF4A4446),
)
