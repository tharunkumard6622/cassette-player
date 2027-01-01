package com.example.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

@Immutable
data class DeckPalette(
    val isLight: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceRecessed: Color,
    val borderSubtle: Color,
    val borderHighlight: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val danger: Color
)

val DarkDeckPalette = DeckPalette(
    isLight = false,
    background = DeckBackground,
    surface = DeckSurface,
    surfaceElevated = DeckSurfaceElevated,
    surfaceRecessed = DeckSurfaceRecessed,
    borderSubtle = DeckBorderSubtle,
    borderHighlight = DeckBorderHighlight,
    inkPrimary = InkPrimary,
    inkSecondary = InkSecondary,
    inkMuted = InkMuted,
    danger = PeakRed
)

val LocalDeckPalette = staticCompositionLocalOf { DarkDeckPalette }
val LocalReduceMotion = staticCompositionLocalOf { false }

val deckPalette: DeckPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalDeckPalette.current

fun vibrantizeColor(
    color: Color,
    minSaturation: Float = 0.80f,
    minValue: Float = 0.88f,
    hueShiftDeg: Float = 0f
): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(color.toArgb(), hsv)
    hsv[0] = ((hsv[0] + hueShiftDeg) % 360f + 360f) % 360f
    if (hsv[1] > 0.14f) {
        hsv[1] = maxOf(hsv[1], minSaturation).coerceIn(0f, 0.96f)
    }
    hsv[2] = maxOf(hsv[2], minValue).coerceIn(0f, 1f)
    return Color(AndroidColor.HSVToColor(hsv))
}

/**
 * Ensures accent colors remain WCAG-AA readable when used as foreground ink/icons against
 * dark charcoal surfaces.
 */
fun contrastSafeAccent(accent: Color, @Suppress("UNUSED_PARAMETER") isLightTheme: Boolean = false): Color {
    return if (accent.luminance() < 0.16f) lerp(accent, Color.White, 0.18f) else accent
}

fun buildSongColorScheme(
    songColor: Color
): ColorScheme {
    val vibrantPrimary = vibrantizeColor(songColor, minSaturation = 0.82f, minValue = 0.90f)
    val readablePrimary = contrastSafeAccent(vibrantPrimary)
    val onPrimaryInk = if (readablePrimary.luminance() > 0.44f) Color(0xFF14161A) else Color.White

    val secondaryRaw = vibrantizeColor(
        color = vibrantPrimary,
        minSaturation = 0.78f,
        minValue = 0.92f,
        hueShiftDeg = 28f
    )
    val secondaryTone = contrastSafeAccent(secondaryRaw)
    val onSecondaryInk = if (secondaryTone.luminance() > 0.44f) Color(0xFF14161A) else Color.White

    val tertiaryRaw = vibrantizeColor(
        color = vibrantPrimary,
        minSaturation = 0.76f,
        minValue = 0.92f,
        hueShiftDeg = -36f
    )
    val tertiaryTone = contrastSafeAccent(tertiaryRaw)
    val onTertiaryInk = if (tertiaryTone.luminance() > 0.44f) Color(0xFF14161A) else Color.White

    return darkColorScheme(
        primary = readablePrimary,
        onPrimary = onPrimaryInk,
        primaryContainer = lerp(DeckSurface, vibrantPrimary, 0.40f),
        onPrimaryContainer = InkPrimary,
        secondary = secondaryTone,
        onSecondary = onSecondaryInk,
        secondaryContainer = lerp(DeckSurfaceElevated, secondaryTone, 0.28f),
        onSecondaryContainer = InkPrimary,
        tertiary = tertiaryTone,
        onTertiary = onTertiaryInk,
        background = lerp(DeckBackground, vibrantPrimary, 0.05f),
        onBackground = InkPrimary,
        surface = lerp(DeckSurface, vibrantPrimary, 0.08f),
        onSurface = InkPrimary,
        surfaceVariant = lerp(DeckSurfaceElevated, vibrantPrimary, 0.11f),
        onSurfaceVariant = InkSecondary,
        surfaceContainerLowest = DeckSurfaceRecessed,
        surfaceContainerLow = lerp(DeckSurface, vibrantPrimary, 0.06f),
        surfaceContainer = lerp(DeckSurfaceElevated, vibrantPrimary, 0.10f),
        surfaceContainerHigh = lerp(Color(0xFF272B33), vibrantPrimary, 0.14f),
        outline = lerp(DeckBorderHighlight, readablePrimary, 0.42f),
        outlineVariant = lerp(DeckBorderSubtle, readablePrimary, 0.24f),
        error = PeakRed,
        onError = Color.White
    )
}

@Composable
fun TapeDeckTheme(
    songColor: Color = SignalOrange,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = DarkDeckPalette
    val colorScheme = remember(songColor) {
        buildSongColorScheme(songColor)
    }
    CompositionLocalProvider(
        LocalDeckPalette provides palette,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TapeDeckTypography,
            content = content
        )
    }
}
