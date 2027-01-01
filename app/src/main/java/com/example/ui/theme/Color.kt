package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Industrial Minimalist Chassis Colors (Braun / Teenage Engineering inspired) — Dark (Default)
val DeckBackground = Color(0xFF0E0F12)
val DeckSurface = Color(0xFF16181C)
val DeckSurfaceElevated = Color(0xFF1F2228)
val DeckSurfaceRecessed = Color(0xFF090A0C)
val DeckBorderSubtle = Color(0xFF2B2F37)
val DeckBorderHighlight = Color(0xFF3A3F49)

val InkPrimary = Color(0xFFF3EFE6)
val InkSecondary = Color(0xFFB3B9C4)
val InkMuted = Color(0xFF8A929E)

val SignalOrange = Color(0xFFFF6229)
val PhosphorAmber = Color(0xFFFFB229)
val StudioTeal = Color(0xFF1CE0C3)
val PeakRed = Color(0xFFFF4557)

data class CassetteFinish(
    val name: String,
    val colorHex: Long,
    val isLightShell: Boolean = false
)

object CassetteFinishes {
    val Amber = CassetteFinish("Amber Type-I", 0xFFFF881A)
    val Cobalt = CassetteFinish("Cobalt Studio", 0xFF2B7BFF)
    val Olive = CassetteFinish("Sage Chrome", 0xFF2EC27E)
    val Crimson = CassetteFinish("Crimson Analog", 0xFFFF384C)
    val Ivory = CassetteFinish("Matte Ivory", 0xFFF4EDE0, isLightShell = true)
    val Ochre = CassetteFinish("Mustard Gold", 0xFFFFC11E, isLightShell = true)
    val Slate = CassetteFinish("Smoked Slate", 0xFF5D87DB)
    val Terracotta = CassetteFinish("Burnt Clay", 0xFFFF5E36)
    val Plum = CassetteFinish("Violet Ferric", 0xFFB84DFF)
    val Silver = CassetteFinish("Brushed Chrome", 0xFFC0CCDE, isLightShell = true)

    val all = listOf(Amber, Cobalt, Olive, Crimson, Ivory, Ochre, Slate, Terracotta, Plum, Silver)

    fun isLightColor(argb: Long): Boolean {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val luminance = 0.299f * r + 0.587f * g + 0.114f * b
        return luminance > 0.62f
    }
}
