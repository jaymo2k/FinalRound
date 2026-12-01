package com.finalround.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.finalround.R

/**
 * Downloadable Google Fonts, fetched through Google Play services.
 *
 * Until a font has downloaded (first launch, offline, or devices without Play services) Compose
 * renders the system font in its place, then swaps in the font once it arrives. Fonts are
 * cached by Play services and shared with other apps that use them.
 */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private val fredoka = GoogleFont("Fredoka")
private val nunito = GoogleFont("Nunito")

/** Headings: chunky and rounded, like game box art. */
val HeadingFontFamily = FontFamily(
    Font(googleFont = fredoka, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = fredoka, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = fredoka, fontProvider = provider, weight = FontWeight.SemiBold),
    Font(googleFont = fredoka, fontProvider = provider, weight = FontWeight.Bold),
)

/** Body, labels, and numbers: soft but very readable at small sizes. */
val BodyFontFamily = FontFamily(
    Font(googleFont = nunito, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = nunito, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = nunito, fontProvider = provider, weight = FontWeight.SemiBold),
    Font(googleFont = nunito, fontProvider = provider, weight = FontWeight.Bold),
)

/**
 * Tabular figures: every digit has the same width, so score columns line up and totals don't
 * shift as values change. Fonts that lack the feature ignore it.
 */
private const val TABULAR_NUMBERS = "tnum"

private val base = Typography()

private fun TextStyle.heading() =
    copy(fontFamily = HeadingFontFamily, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR_NUMBERS)

private fun TextStyle.body() = copy(fontFamily = BodyFontFamily, fontFeatureSettings = TABULAR_NUMBERS)

/**
 * Display, headline, and titleLarge (top app bars) use Fredoka; everything else (titleMedium
 * and smaller, body, labels) uses Nunito. Sizes and line heights stay at Material defaults.
 */
val AppTypography = Typography(
    displayLarge = base.displayLarge.heading(),
    displayMedium = base.displayMedium.heading(),
    displaySmall = base.displaySmall.heading(),
    headlineLarge = base.headlineLarge.heading(),
    headlineMedium = base.headlineMedium.heading(),
    headlineSmall = base.headlineSmall.heading(),
    titleLarge = base.titleLarge.heading(),
    titleMedium = base.titleMedium.body().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.body().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.body(),
    bodyMedium = base.bodyMedium.body(),
    bodySmall = base.bodySmall.body(),
    labelLarge = base.labelLarge.body().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.body().copy(fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall.body().copy(fontWeight = FontWeight.SemiBold),
)
