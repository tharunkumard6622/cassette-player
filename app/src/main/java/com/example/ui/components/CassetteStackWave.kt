package com.example.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DeckRadii
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Tracks continuous scroll velocity, traveling phase, and damped energy for the
 * cassette stack rolling elevation wave. Backed by Snapshot float state so all
 * elevation, shadow, scale, and sheen updates happen inside draw/graphicsLayer
 * phases with zero recomposition overhead.
 */
@Stable
class CassetteStackWaveState {
    /** Signed normalized scroll velocity in [-1f, 1f]. */
    var velocity by mutableFloatStateOf(0f)
        internal set

    /** Normalized scroll energy / amplitude in [0f, 1f], smoothly settling at rest. */
    var energy by mutableFloatStateOf(0f)
        internal set

    /** Continuous wave phase in radians driven by cumulative scroll travel. */
    var phase by mutableFloatStateOf(0.8f)
        internal set
}

@Immutable
internal data class StackScrollSample(
    val listIndex: Int,
    val listOffset: Int,
    val parentOffset: Int
)

/**
 * Observes [listState] and optional [parentScrollState] to drive a tactile
 * elevation wave across the cassette stack that stays permanently elevated
 * in its resting wave contour and gains subtle extra lift while scrolling.
 */
@Composable
fun rememberCassetteStackWaveState(
    listState: LazyListState,
    parentScrollState: ScrollState?,
    isDisabled: Boolean
): CassetteStackWaveState {
    val waveState = remember { CassetteStackWaveState() }
    val density = LocalDensity.current
    val itemStridePx = with(density) { 49.dp.toPx().coerceAtLeast(24f) }

    LaunchedEffect(listState, parentScrollState, isDisabled, itemStridePx) {
        if (isDisabled) {
            waveState.velocity = 0f
            waveState.energy = 0f
            return@LaunchedEffect
        }

        var lastTotalPx: Float? = null
        var lastSampleTimeNs = 0L

        snapshotFlow {
            StackScrollSample(
                listIndex = listState.firstVisibleItemIndex,
                listOffset = listState.firstVisibleItemScrollOffset,
                parentOffset = parentScrollState?.value ?: 0
            )
        }.collectLatest { sample ->
            val currentTotalPx = sample.listIndex * itemStridePx + sample.listOffset + sample.parentOffset
            val nowNs = System.nanoTime()
            val prevPx = lastTotalPx
            lastTotalPx = currentTotalPx

            if (prevPx != null) {
                val deltaPx = currentTotalPx - prevPx
                if (abs(deltaPx) > 0.2f) {
                    val dtSec = ((nowNs - lastSampleTimeNs).coerceAtLeast(1_000_000L) / 1_000_000_000f)
                        .coerceIn(0.004f, 0.08f)
                    val normalized = ((deltaPx / dtSec) / 1700f).coerceIn(-1f, 1f)
                    // Advance phase with scroll travel so the elevated crest rolls smoothly across the stack
                    waveState.phase += deltaPx * 0.0175f
                    waveState.velocity = waveState.velocity * 0.40f + normalized * 0.60f
                    waveState.energy = maxOf(
                        waveState.energy,
                        abs(normalized).coerceIn(0.38f, 1f)
                    )
                }
            }
            lastSampleTimeNs = nowNs

            // Smoothly settle scroll momentum while keeping the wave permanently elevated
            var prevFrameNs = withFrameNanos { it }
            while (isActive && (waveState.energy > 0.004f || abs(waveState.velocity) > 0.004f)) {
                val frameNs = withFrameNanos { it }
                val dt = ((frameNs - prevFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                prevFrameNs = frameNs

                waveState.velocity *= exp(-dt * 6.5f)
                waveState.energy *= exp(-dt * 3.8f)
                waveState.phase += dt * (1.8f * waveState.energy)
            }
            waveState.velocity = 0f
            waveState.energy = 0f
        }
    }

    return waveState
}

private val CassetteElevationShape = RoundedCornerShape(DeckRadii.CardSmall)

/**
 * Applies a GPU-accelerated center-elevated carousel wave to a stacked cassette card:
 * whichever cassette sits at the vertical center of the visible stack rises prominently
 * with deeper shadow, forward scale, and crisp flat framing, while cards above and below
 * smoothly taper down and tilt gently inward like a rolling deck drum.
 */
fun Modifier.cassetteStackWaveItem(
    index: Int,
    listState: LazyListState,
    waveState: CassetteStackWaveState,
    isLightTheme: Boolean,
    isDisabled: Boolean
): Modifier = this
    .graphicsLayer {
        if (isDisabled) {
            translationY = 0f
            rotationX = 0f
            scaleX = 1f
            scaleY = 1f
            shadowElevation = 0f
            return@graphicsLayer
        }

        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
        val viewportSpan = (viewportEnd - viewportStart).coerceAtLeast(1f)
        val viewportCenter = viewportStart + viewportSpan * 0.5f

        // Signed normalized position relative to stack center: -1 (top edge), 0 (center), +1 (bottom edge)
        val signedDist = if (itemInfo != null) {
            val itemCenter = itemInfo.offset + itemInfo.size * 0.5f
            ((itemCenter - viewportCenter) / (viewportSpan * 0.5f)).coerceIn(-1.25f, 1.25f)
        } else {
            0f
        }
        val absDist = abs(signedDist).coerceIn(0f, 1f)

        // Smooth bell curve peaking cleanly at the center of the visible stack (never fully flat at edges)
        val centerBell = (1f - absDist * absDist).coerceIn(0f, 1f).pow(1.35f)
        val energy = waveState.energy

        // Subtle traveling wave boost while actively scrolling
        val scrollWave = if (energy > 0.01f) {
            val waveArg = index * 0.85f - waveState.phase
            ((0.5f + 0.5f * sin(waveArg)) * 0.18f * energy)
        } else {
            0f
        }
        val elevation = (centerBell * (0.86f + 0.14f * energy) + scrollWave).coerceIn(0f, 1f)

        // Persistent baseline shadow at the edges rising prominently up to 22.dp at center
        shadowElevation = 2.5.dp.toPx() + elevation * 19.5.dp.toPx()
        shape = CassetteElevationShape
        clip = false
        val shadowTint = if (isLightTheme) {
            Color.Black.copy(alpha = 0.55f)
        } else {
            Color.Black.copy(alpha = 0.90f)
        }
        ambientShadowColor = shadowTint
        spotShadowColor = shadowTint

        // Forward zoom & gentle vertical lift centered around the middle card
        val scaleBoost = 0.965f + elevation * 0.091f
        scaleX = scaleBoost
        scaleY = scaleBoost
        translationY = -elevation * 3.5.dp.toPx()

        // Smooth drum-like tilt: top cards angle slightly down, bottom cards angle slightly up, center sits flat
        cameraDistance = 15f * density
        rotationX = (-signedDist * 5.2f * (1f + 0.25f * energy)).coerceIn(-8f, 8f)
    }
