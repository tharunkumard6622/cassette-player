package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PermanentMarkerFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SpecialEliteFontFamily
import kotlin.random.Random

enum class CassetteLabelFont(
    val storageKey: String,
    val label: String,
    val sampleGlyph: String
) {
    STUDIO("STUDIO", "Studio", "Aa"),
    MARKER("MARKER", "Marker", "Aa"),
    TYPEWRITER("TYPEWRITER", "Typewriter", "Aa");

    val fontFamily: FontFamily
        get() = when (this) {
            STUDIO -> SpaceGroteskFontFamily
            MARKER -> PermanentMarkerFontFamily
            TYPEWRITER -> SpecialEliteFontFamily
        }

    companion object {
        fun fromKey(key: String?): CassetteLabelFont =
            entries.find { it.storageKey.equals(key, ignoreCase = true) } ?: STUDIO
    }
}

enum class CassetteLabelWear(
    val storageKey: String,
    val label: String
) {
    CLEAN("CLEAN", "Clean"),
    VINTAGE("VINTAGE", "Vintage"),
    SCUFFED("SCUFFED", "Road-Worn");

    companion object {
        fun fromKey(key: String?): CassetteLabelWear =
            entries.find { it.storageKey.equals(key, ignoreCase = true) } ?: CLEAN
    }
}

/**
 * Draws lightweight procedural paper aging, subtle creases, edge scuffs, and grain
 * directly on the cassette sticker Canvas so no bitmap assets or allocations are needed.
 */
fun DrawScope.drawStickerWearOverlay(
    wear: CassetteLabelWear,
    isLightShell: Boolean,
    seed: Int
) {
    if (wear == CassetteLabelWear.CLEAN) return

    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) return

    val rng = Random(seed * 31 + wear.ordinal * 997)
    val stainColor = if (isLightShell) Color.White else Color(0xFF6B5335)
    val scuffColor = if (isLightShell) Color.White else Color(0xFF2B241C)

    // Warm edge yellowing / thumb-patina vignette
    val edgeAlpha = if (wear == CassetteLabelWear.SCUFFED) 0.14f else 0.08f
    drawRect(
        brush = Brush.horizontalGradient(
            0.00f to stainColor.copy(alpha = edgeAlpha),
            0.14f to Color.Transparent,
            0.84f to Color.Transparent,
            1.00f to stainColor.copy(alpha = edgeAlpha * 1.15f)
        )
    )
    drawRect(
        brush = Brush.verticalGradient(
            0.00f to stainColor.copy(alpha = edgeAlpha * 0.8f),
            0.22f to Color.Transparent,
            0.78f to Color.Transparent,
            1.00f to stainColor.copy(alpha = edgeAlpha * 0.9f)
        )
    )

    // Faint archival fold crease lines
    val creaseAlpha = if (wear == CassetteLabelWear.SCUFFED) 0.12f else 0.065f
    val creaseCount = if (wear == CassetteLabelWear.SCUFFED) 3 else 2
    for (i in 0 until creaseCount) {
        val xStart = w * (0.12f + rng.nextFloat() * 0.72f)
        val xEnd = (xStart + (rng.nextFloat() - 0.5f) * w * 0.12f).coerceIn(4f, w - 4f)
        drawLine(
            color = scuffColor.copy(alpha = creaseAlpha),
            start = Offset(xStart, 0f),
            end = Offset(xEnd, h),
            strokeWidth = 1.0f
        )
        drawLine(
            color = Color.White.copy(alpha = if (isLightShell) 0.04f else 0.18f),
            start = Offset(xStart + 1.1f, 0f),
            end = Offset(xEnd + 1.1f, h),
            strokeWidth = 0.7f
        )
    }

    // Paper fiber / ink flecks
    val speckCount = if (wear == CassetteLabelWear.SCUFFED) 26 else 12
    val speckBaseAlpha = if (isLightShell) 0.12f else 0.10f
    for (i in 0 until speckCount) {
        val sx = rng.nextFloat() * w
        val sy = rng.nextFloat() * h
        val sr = (0.5f + rng.nextFloat() * (if (wear == CassetteLabelWear.SCUFFED) 1.3f else 0.8f)).dp.toPx() * 0.45f
        drawCircle(
            color = scuffColor.copy(alpha = speckBaseAlpha * (0.45f + rng.nextFloat() * 0.85f)),
            radius = sr,
            center = Offset(sx, sy)
        )
    }

    if (wear == CassetteLabelWear.SCUFFED) {
        // Fine diagonal scuff marks along corners & sticker body
        for (i in 0 until 5) {
            val sx = w * (0.04f + rng.nextFloat() * 0.88f)
            val sy = h * (0.08f + rng.nextFloat() * 0.82f)
            val dx = (rng.nextFloat() - 0.5f) * 26.dp.toPx()
            val dy = (rng.nextFloat() - 0.5f) * 10.dp.toPx()
            drawLine(
                color = if (isLightShell) {
                    Color.Black.copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.42f)
                },
                start = Offset(sx, sy),
                end = Offset(sx + dx, sy + dy),
                strokeWidth = 1.1f
            )
        }
        // Soft worn thumb smudge on top-right corner
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to stainColor.copy(alpha = 0.13f),
                1.0f to Color.Transparent,
                center = Offset(w * 0.82f, h * 0.30f),
                radius = h * 0.85f
            ),
            radius = h * 0.85f,
            center = Offset(w * 0.82f, h * 0.30f)
        )
    }
}
