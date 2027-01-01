package com.example.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.DeckSettings

val LocalDeckSettings = compositionLocalOf { DeckSettings() }

/**
 * Ambient colors from neighboring UI elements (active cassette, up-next cassette, secondary deck tint)
 * so nearby Liquid Glass elements subtly reflect those hues along their refractive rim edges.
 */
@Immutable
data class NearbyGlassColors(
    val primary: Color = Color.Unspecified,
    val secondary: Color = Color.Unspecified,
    val tertiary: Color = Color.Unspecified
)

val LocalNearbyGlassColors = compositionLocalOf { NearbyGlassColors() }
