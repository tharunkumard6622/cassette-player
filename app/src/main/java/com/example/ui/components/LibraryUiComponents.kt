package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DeckBorderHighlight
import com.example.ui.theme.DeckBorderSubtle
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeckSurfaceElevated
import com.example.ui.theme.DeckSurfaceRecessed
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.deckPalette

/**
 * Miniature Braun / TE-inspired cassette illustration drawn in Compose Canvas for empty states.
 */
@Composable
fun EmptyCassetteIllustration(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    Canvas(modifier = modifier.size(width = 148.dp, height = 94.dp)) {
        val w = size.width
        val h = size.height
        val corner = 11.dp.toPx()

        // Outer shell body
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(palette.surfaceElevated, palette.surface, palette.surfaceRecessed)
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            color = palette.borderHighlight.copy(alpha = 0.80f),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Subtle top bevel highlight
        drawLine(
            color = Color.White.copy(alpha = 0.16f),
            start = Offset(corner, 1.dp.toPx()),
            end = Offset(w - corner, 1.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )

        // Corner screw dots
        val screwPad = 8.dp.toPx()
        val screwR = 2.dp.toPx()
        listOf(
            Offset(screwPad, screwPad),
            Offset(w - screwPad, screwPad),
            Offset(screwPad, h - screwPad),
            Offset(w - screwPad, h - screwPad)
        ).forEach { pt ->
            drawCircle(color = DeckBorderHighlight, radius = screwR, center = pt)
        }

        // Paper sticker label strip
        val labelX = 14.dp.toPx()
        val labelY = 12.dp.toPx()
        val labelW = w - 28.dp.toPx()
        val labelH = 22.dp.toPx()
        drawRoundRect(
            color = Color(0xFFECE7DC).copy(alpha = 0.90f),
            topLeft = Offset(labelX, labelY),
            size = Size(labelW, labelH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        // Accent stripe along bottom of label
        drawRect(
            color = accentColor,
            topLeft = Offset(labelX, labelY + labelH - 4.5.dp.toPx()),
            size = Size(labelW, 4.5.dp.toPx())
        )
        // Ruled line on sticker
        drawLine(
            color = Color(0xFF1A1C21).copy(alpha = 0.25f),
            start = Offset(labelX + 8.dp.toPx(), labelY + 9.dp.toPx()),
            end = Offset(labelX + labelW - 14.dp.toPx(), labelY + 9.dp.toPx()),
            strokeWidth = 1.2.dp.toPx()
        )

        // Recessed tape window
        val winX = 24.dp.toPx()
        val winY = 40.dp.toPx()
        val winW = w - 48.dp.toPx()
        val winH = 30.dp.toPx()
        drawRoundRect(
            color = DeckSurfaceRecessed,
            topLeft = Offset(winX, winY),
            size = Size(winW, winH),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        )
        drawRoundRect(
            color = DeckBorderSubtle,
            topLeft = Offset(winX, winY),
            size = Size(winW, winH),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )

        // Two miniature reels inside window
        val reelCenterY = winY + winH * 0.5f
        val leftReelX = winX + winW * 0.24f
        val rightReelX = winX + winW * 0.76f
        val hubR = 7.dp.toPx()
        listOf(leftReelX, rightReelX).forEach { rx ->
            drawCircle(
                color = Color(0xFF231C18),
                radius = hubR * 1.45f,
                center = Offset(rx, reelCenterY)
            )
            drawCircle(
                color = Color(0xFFDCD8CE),
                radius = hubR,
                center = Offset(rx, reelCenterY),
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.85f),
                radius = 2.4.dp.toPx(),
                center = Offset(rx, reelCenterY)
            )
        }

        // Bottom trapezoid bridge + capstan holes
        val bridgePath = Path().apply {
            moveTo(w * 0.24f, h)
            lineTo(w * 0.30f, h - 14.dp.toPx())
            lineTo(w * 0.70f, h - 14.dp.toPx())
            lineTo(w * 0.76f, h)
            close()
        }
        drawPath(path = bridgePath, color = DeckSurfaceRecessed)
        drawCircle(
            color = DeckBorderHighlight,
            radius = 2.4.dp.toPx(),
            center = Offset(w * 0.38f, h - 6.dp.toPx())
        )
        drawCircle(
            color = DeckBorderHighlight,
            radius = 2.4.dp.toPx(),
            center = Offset(w * 0.62f, h - 6.dp.toPx())
        )
    }
}

/**
 * Mini stack of cassette spines shown on Mixtape cards using colors from the playlist's tracks.
 */
@Composable
fun MixtapeSpineStack(
    trackColors: List<Color>,
    fallbackAccent: Color,
    modifier: Modifier = Modifier
) {
    val stackColors = remember(trackColors, fallbackAccent) {
        val distinct = trackColors.distinct()
        when {
            distinct.size >= 3 -> distinct.take(4)
            distinct.size == 2 -> listOf(distinct[0], distinct[1], lerp(distinct[0], fallbackAccent, 0.5f))
            distinct.size == 1 -> listOf(
                distinct[0],
                lerp(distinct[0], Color.White, 0.18f),
                lerp(distinct[0], Color.Black, 0.22f)
            )
            else -> listOf(
                fallbackAccent,
                lerp(fallbackAccent, Color.White, 0.22f),
                lerp(fallbackAccent, Color.Black, 0.25f)
            )
        }
    }

    Row(
        modifier = modifier
            .height(78.dp)
            .padding(vertical = 7.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        stackColors.forEachIndexed { idx, color ->
            val spineFraction = when (idx) {
                0 -> 1.0f
                1 -> 0.88f
                2 -> 0.94f
                else -> 0.82f
            }
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height((64f * spineFraction).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                lerp(color, Color.White, 0.16f),
                                color,
                                lerp(color, Color.Black, 0.18f)
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Skeleton loading placeholders matching the cassette spine list card geometry.
 * Shimmer pulse is read in the graphicsLayer phase without triggering composition.
 */
@Composable
fun CassetteListSkeleton(
    count: Int = 5,
    isMixtapeStyle: Boolean = false,
    bottomPadding: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val reduceMotion = LocalReduceMotion.current
    val pulseState = if (reduceMotion) {
        null
    } else {
        rememberInfiniteTransition(label = "cassetteSkeletonPulse").animateFloat(
            initialValue = 0.42f,
            targetValue = 0.82f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skeletonAlpha"
        )
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(if (isMixtapeStyle) 10.dp else 8.dp),
        contentPadding = PaddingValues(bottom = bottomPadding),
        userScrollEnabled = false,
        modifier = modifier.fillMaxSize()
    ) {
        items(count) { idx ->
            val cardHeight = if (isMixtapeStyle) 78.dp else 66.dp
            val corner = if (isMixtapeStyle) DeckRadii.CardLarge else DeckRadii.Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .graphicsLayer { alpha = pulseState?.value ?: 0.65f }
                    .clip(RoundedCornerShape(corner))
                    .background(palette.surface)
                    .border(
                        width = 1.dp,
                        color = palette.borderSubtle,
                        shape = RoundedCornerShape(corner)
                    )
                    .padding(end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isMixtapeStyle) 22.dp else 10.dp)
                        .height(cardHeight)
                        .background(palette.borderHighlight.copy(alpha = 0.5f))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.58f else 0.72f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.surfaceElevated)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.36f else 0.44f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.borderSubtle)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.surfaceElevated)
                )
            }
        }
    }
}
