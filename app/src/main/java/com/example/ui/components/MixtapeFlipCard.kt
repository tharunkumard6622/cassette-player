package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.deckPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 3D flippable cassette case header for Mixtapes supporting Side A / Side B.
 * Flips smoothly around the Y axis with realistic mid-turn scale lift and sheen.
 */
@Composable
fun MixtapeFlipCard(
    mixtapeName: String,
    accentColor: Color,
    readableAccent: Color,
    activeSide: Int,
    sideATrackCount: Int,
    sideADurationMs: Long,
    sideBTrackCount: Int,
    sideBDurationMs: Long,
    onFlipSide: () -> Unit,
    onSelectSide: (Int) -> Unit,
    onPlayCurrentSide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = deckPalette
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current.density

    val rotationDeg by animateFloatAsState(
        targetValue = if (activeSide == 1) 180f else 0f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(durationMillis = 520, easing = FastOutSlowInEasing)
        },
        label = "mixtapeFlipRotation"
    )

    val showingBack = rotationDeg > 90f
    val turnProgress = sin((rotationDeg / 180f) * PI).toFloat().coerceIn(0f, 1f)
    val liftScale = 1f + 0.045f * turnProgress
    val sheenAlpha = turnProgress * 0.22f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationY = rotationDeg
                    scaleX = liftScale
                    scaleY = liftScale
                    cameraDistance = 12f * density
                }
                .testTag("mixtape_flip_card")
        ) {
            val isSideB = showingBack
            val faceTrackCount = if (isSideB) sideBTrackCount else sideATrackCount
            val faceDurationMs = if (isSideB) sideBDurationMs else sideADurationMs
            val sideAccent = if (isSideB) {
                lerp(accentColor, Color(0xFFFFB229), 0.30f)
            } else {
                accentColor
            }
            val sideReadableAccent = if (isSideB) {
                lerp(readableAccent, Color(0xFFFFC95A), 0.26f)
            } else {
                readableAccent
            }
            val nearby = LocalNearbyGlassColors.current
            val cardShape = RoundedCornerShape(DeckRadii.CardLarge)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (isSideB) rotationY = 180f
                    }
                    .frostedPanelSurface(
                        shape = cardShape,
                        topColor = if (isSideB) lerp(palette.surfaceElevated, sideAccent, 0.14f) else palette.surfaceElevated,
                        bottomColor = palette.surface,
                        alpha = 0.66f,
                        borderColor = sideReadableAccent.copy(alpha = 0.58f),
                        nearbyPrimaryColor = sideReadableAccent,
                        nearbySecondaryColor = nearby.primary
                    )
                    .clickable(onClick = onFlipSide)
            ) {
                // Subtle diagonal metallic cassette-shell sheen during the 3D flip
                Canvas(modifier = Modifier.matchParentSize()) {
                    val accentTopY = size.height * 0.18f
                    drawLine(
                        color = sideAccent.copy(alpha = 0.42f),
                        start = Offset(16.dp.toPx(), 1.5f),
                        end = Offset(size.width - 16.dp.toPx(), 1.5f),
                        strokeWidth = 2.4f
                    )
                    if (sheenAlpha > 0.01f) {
                        val bandX = size.width * (if (isSideB) 0.25f else 0.75f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = sheenAlpha),
                                1.0f to Color.Transparent,
                                startX = bandX - size.width * 0.35f,
                                endX = bandX + size.width * 0.35f
                            )
                        )
                    }
                    // Tiny tape guide notches on corners
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = 2.2.dp.toPx(),
                        center = Offset(10.dp.toPx(), accentTopY)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(sideAccent.copy(alpha = 0.24f))
                                    .border(
                                        width = 1.dp,
                                        color = sideReadableAccent.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(5.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (isSideB) "SIDE B" else "SIDE A",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.1.sp
                                    ),
                                    color = sideReadableAccent
                                )
                            }
                            Text(
                                text = "CUSTOM MIXTAPE",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = palette.inkMuted
                            )
                        }

                        // Mechanical flip pill button
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(DeckRadii.Pill))
                                .background(palette.surfaceRecessed.copy(alpha = 0.72f))
                                .border(
                                    width = 1.dp,
                                    color = sideReadableAccent.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(DeckRadii.Pill)
                                )
                                .clickable(onClick = onFlipSide)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("mixtape_flip_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Flip cassette side",
                                tint = sideReadableAccent,
                                modifier = Modifier
                                    .size(14.dp)
                                    .graphicsLayer {
                                        rotationZ = if (isSideB) -180f else 0f
                                    }
                            )
                            Text(
                                text = "FLIP",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.inkPrimary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = mixtapeName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$faceTrackCount ${if (faceTrackCount == 1) "track" else "tracks"} • ${formatDurationMs(faceDurationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary
                            )
                        }

                        Button(
                            onClick = onPlayCurrentSide,
                            enabled = faceTrackCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = sideAccent,
                                contentColor = if (sideAccent.luminance() > 0.44f) Color(0xFF14161A) else Color.White
                            ),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(38.dp)
                                .testTag("play_mixtape_detail_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isSideB) "Play B" else "Play A",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize * 0.9f
                                )
                            )
                        }
                    }
                }
            }
        }

        // Compact Side A / Side B selector bar showing track counts on each face
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DeckRadii.Pill))
                .background(palette.surfaceRecessed.copy(alpha = 0.72f))
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(DeckRadii.Pill))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                Triple(0, "Side A", sideATrackCount),
                Triple(1, "Side B", sideBTrackCount)
            ).forEach { (sideIndex, label, count) ->
                val selected = activeSide == sideIndex
                val pillAccent = if (sideIndex == 1) lerp(readableAccent, Color(0xFFFFC95A), 0.26f) else readableAccent
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(DeckRadii.Pill))
                        .background(
                            if (selected) pillAccent.copy(alpha = 0.22f) else Color.Transparent
                        )
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) pillAccent.copy(alpha = 0.68f) else Color.Transparent,
                            shape = RoundedCornerShape(DeckRadii.Pill)
                        )
                        .clickable {
                            if (abs(activeSide - sideIndex) > 0) {
                                onSelectSide(sideIndex)
                            }
                        }
                        .padding(vertical = 8.dp)
                        .testTag("mixtape_side_${if (sideIndex == 0) "a" else "b"}_tab"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$label  •  $count",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) palette.inkPrimary else palette.inkSecondary
                    )
                }
            }
        }
    }
}
