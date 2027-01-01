package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Shared geometric, spacing, and motion tokens across all TapeDeck surfaces and hardware controls.
 */
object DeckRadii {
    val Small = 8.dp
    val CardSmall = 10.dp
    val Card = 12.dp
    val CardLarge = 14.dp
    val Panel = 16.dp
    val Shell = 18.dp
    val BottomMenu = 32.dp
    val Pill = 999.dp
}

object DeckShapes {
    val Small = RoundedCornerShape(DeckRadii.Small)
    val CardSmall = RoundedCornerShape(DeckRadii.CardSmall)
    val Card = RoundedCornerShape(DeckRadii.Card)
    val CardLarge = RoundedCornerShape(DeckRadii.CardLarge)
    val Panel = RoundedCornerShape(DeckRadii.Panel)
    val Shell = RoundedCornerShape(DeckRadii.Shell)
    val Pill = RoundedCornerShape(DeckRadii.Pill)
}

object DeckSpacing {
    val ScreenHorizontal = 20.dp
    val ScreenHorizontalCompact = 14.dp
    val SectionGap = 14.dp
    val CardGap = 8.dp
    val PanelPadding = 16.dp
}

object DeckMotionSpec {
    /** Shared Braun/TE mechanical damping curve used across keys, tabs, and cassette swaps. */
    val StandardEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    const val KeyPressMs = 160
    const val TabSwitchMs = 210
    const val TabExitMs = 150
    const val CassetteInsertMs = 300
    const val CassetteEjectMs = 240
    const val ColorGlideMs = 340
    const val AmbientGlideMs = 2200
}
