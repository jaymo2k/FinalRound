package com.finalround.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text/background role pairs in both schemes meet WCAG AA contrast (4.5:1 text, 3:1 outlines). */
class ColorContrastTest {

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun textPairs(s: ColorScheme) = mapOf(
        "onBackground/background" to (s.onBackground to s.background),
        "onSurface/surface" to (s.onSurface to s.surface),
        "onSurfaceVariant/surface" to (s.onSurfaceVariant to s.surface),
        "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
        "onPrimary/primary" to (s.onPrimary to s.primary),
        "primary/surface" to (s.primary to s.surface), // Text buttons.
        "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
        "onSecondary/secondary" to (s.onSecondary to s.secondary),
        "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
        "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
        "onTertiaryContainer/tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
        "inverseOnSurface/inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
        "error/surface" to (s.error to s.surface),
        "onSurface/surfaceContainerHighest" to (s.onSurface to s.surfaceContainerHighest),
    )

    private fun check(name: String, scheme: ColorScheme) {
        textPairs(scheme).forEach { (pair, colors) ->
            val ratio = contrast(colors.first, colors.second)
            assertTrue("$name $pair is ${"%.2f".format(ratio)}:1", ratio >= 4.5)
        }
        val outline = contrast(scheme.outline, scheme.surface)
        assertTrue("$name outline/surface is ${"%.2f".format(outline)}:1", outline >= 3.0)
    }

    @Test fun lightSchemeMeetsContrast() = check("light", LightColors)

    @Test fun darkSchemeMeetsContrast() = check("dark", DarkColors)
}
