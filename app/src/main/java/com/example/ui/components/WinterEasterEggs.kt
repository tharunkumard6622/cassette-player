package com.example.ui.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalReduceMotion
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Duration the app must remain closed/unopened before the seasonal easter egg appears.
 */
const val IDLE_SNOW_THRESHOLD_MS: Long = 15L * 60L * 1000L

private const val EASTER_EGG_PREFS = "tapedeck_easter_egg_prefs"
private const val KEY_LAST_CLOSED_MS = "last_closed_at_ms"

enum class SeasonalEffect {
    NONE,
    SNOW,
    FIREFLIES,
    AUTUMN
}

/**
 * Resolves the active easter egg season using the phone's current local date:
 * - May & June -> Fireflies
 * - September to November -> Autumn leaves
 * - December to January -> Snow
 * - Other months -> None
 */
fun currentPhoneSeason(calendar: Calendar = Calendar.getInstance()): SeasonalEffect {
    return when (calendar.get(Calendar.MONTH)) {
        Calendar.MAY, Calendar.JUNE -> SeasonalEffect.FIREFLIES
        Calendar.SEPTEMBER, Calendar.OCTOBER, Calendar.NOVEMBER -> SeasonalEffect.AUTUMN
        Calendar.DECEMBER, Calendar.JANUARY -> SeasonalEffect.SNOW
        else -> SeasonalEffect.NONE
    }
}

object IdleSnowPrefs {
    fun getLastClosedAtMs(context: Context): Long {
        return context.getSharedPreferences(EASTER_EGG_PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CLOSED_MS, 0L)
    }

    fun recordClosedNow(context: Context) {
        context.getSharedPreferences(EASTER_EGG_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CLOSED_MS, System.currentTimeMillis())
            .apply()
    }

    fun recordOpenedNow(context: Context) {
        context.getSharedPreferences(EASTER_EGG_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CLOSED_MS, System.currentTimeMillis())
            .apply()
    }

    /**
     * Returns the seasonal effect to trigger if the app was unopened for 15+ minutes
     * during an active season according to the phone's local clock.
     */
    fun resolveIdleSeasonToTrigger(context: Context): SeasonalEffect {
        val lastClosed = getLastClosedAtMs(context)
        if (lastClosed <= 0L) return SeasonalEffect.NONE
        val elapsed = System.currentTimeMillis() - lastClosed
        if (elapsed < IDLE_SNOW_THRESHOLD_MS) return SeasonalEffect.NONE
        return currentPhoneSeason()
    }
}

val TapeArchiveFortunes = listOf(
    "Side B holds the songs you weren't ready for yet.",
    "Rewound with a trusty #2 pencil for extra warmth.",
    "Bias set to Chrome Type II — enjoy the hiss.",
    "Flip the tape before the auto-stop clicks.",
    "Recorded off late-night FM radio, commercial-free.",
    "Handle by the edges — mind the leader tape.",
    "90 minutes of pure static nostalgia.",
    "Secret liner note: you found the hidden tape deck egg."
)

@Stable
class WinterSnowState {
    var activeEffect by mutableStateOf(SeasonalEffect.NONE)
        internal set
    var displayedEffect by mutableStateOf(SeasonalEffect.NONE)
        internal set
    var isSnowing by mutableStateOf(false)
        internal set
    var snowAmount by mutableFloatStateOf(0f)
        internal set
    var fallAlpha by mutableFloatStateOf(0f)
        internal set
    var shakeOffToken by mutableIntStateOf(0)
        internal set
    var flyAwayToken by mutableIntStateOf(0)
        internal set
    var flyAwayOrigin by mutableStateOf(Offset(0.5f, 0.5f))
        internal set
    var triggeredFromIdle by mutableStateOf(false)
        internal set

    fun triggerSeason(effect: SeasonalEffect, fromIdle: Boolean) {
        if (effect == SeasonalEffect.NONE) {
            clearActiveEffect()
            return
        }
        triggeredFromIdle = fromIdle
        activeEffect = effect
        displayedEffect = effect
        isSnowing = effect == SeasonalEffect.SNOW
    }

    fun triggerSnow(fromIdle: Boolean) = triggerSeason(SeasonalEffect.SNOW, fromIdle)

    fun clearActiveEffect() {
        activeEffect = SeasonalEffect.NONE
        isSnowing = false
        triggeredFromIdle = false
    }

    fun brushOffSnow() {
        if (activeEffect != SeasonalEffect.SNOW && (displayedEffect != SeasonalEffect.SNOW || snowAmount <= 0.01f)) {
            return
        }
        shakeOffToken++
        clearActiveEffect()
    }

    fun scatterAutumnLeaves() {
        if (activeEffect != SeasonalEffect.AUTUMN && (displayedEffect != SeasonalEffect.AUTUMN || snowAmount <= 0.01f)) {
            return
        }
        shakeOffToken++
        clearActiveEffect()
    }

    fun scatterFirefliesFrom(normalizedOrigin: Offset) {
        if (activeEffect != SeasonalEffect.FIREFLIES) return
        flyAwayOrigin = normalizedOrigin
        flyAwayToken++
        clearActiveEffect()
    }

    fun isShakeDismissibleActive(): Boolean {
        return activeEffect == SeasonalEffect.SNOW || activeEffect == SeasonalEffect.AUTUMN
    }

    fun isVisible(): Boolean {
        return activeEffect != SeasonalEffect.NONE || fallAlpha > 0.01f || snowAmount > 0.01f
    }
}

val LocalWinterSnowState = compositionLocalOf { WinterSnowState() }

/**
 * Animates ambient seasonal particles and resting UI element accents smoothly in and out.
 */
@Composable
fun BindWinterSnowLifecycle(state: WinterSnowState) {
    val reduceMotion = LocalReduceMotion.current
    val capAnim = remember { Animatable(0f) }
    val fallAnim = remember { Animatable(0f) }

    LaunchedEffect(state.activeEffect, reduceMotion) {
        val effect = state.activeEffect
        if (effect != SeasonalEffect.NONE) {
            state.displayedEffect = effect
            fallAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 0 else 820,
                    easing = FastOutSlowInEasing
                )
            ) {
                state.fallAlpha = value
            }
            val capDuration = when {
                reduceMotion -> 0
                effect == SeasonalEffect.SNOW -> 3000
                effect == SeasonalEffect.AUTUMN -> 2200
                else -> 1400
            }
            capAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = capDuration,
                    easing = FastOutSlowInEasing
                )
            ) {
                state.snowAmount = value
            }
        } else {
            val isFleeingFireflies = state.displayedEffect == SeasonalEffect.FIREFLIES
            val fadeMs = when {
                reduceMotion -> 0
                isFleeingFireflies -> 1050
                else -> 760
            }
            capAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = (fadeMs * 0.8f).toInt(),
                    easing = FastOutSlowInEasing
                )
            ) {
                state.snowAmount = value
            }
            fallAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = fadeMs,
                    easing = FastOutSlowInEasing
                )
            ) {
                state.fallAlpha = value
            }
            if (state.activeEffect == SeasonalEffect.NONE) {
                state.displayedEffect = SeasonalEffect.NONE
            }
        }
    }
}

/**
 * Non-consuming gesture observer placed on the root app container:
 * - Swiping anywhere clears SNOW (without blocking scrolling or scrubbing)
 * - Tapping anywhere causes FIREFLIES to scatter and fly away (without blocking buttons)
 */
fun Modifier.seasonalDismissGestures(
    snowState: WinterSnowState,
    onSnowSwipedAway: () -> Unit,
    onFirefliesScattered: () -> Unit
): Modifier = this.pointerInput(snowState) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val downPos = down.position
        val downTime = down.uptimeMillis
        val swipeThresholdPx = 30.dp.toPx()
        var maxDist = 0f
        var lastPos = downPos

        while (true) {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            lastPos = change.position
            val dist = hypot(lastPos.x - downPos.x, lastPos.y - downPos.y)
            if (dist > maxDist) maxDist = dist

            if (snowState.activeEffect == SeasonalEffect.SNOW && maxDist >= swipeThresholdPx) {
                snowState.brushOffSnow()
                onSnowSwipedAway()
                // Wait for pointer up silently without consuming any events
                while (event.changes.any { it.pressed }) {
                    val next = awaitPointerEvent(pass = PointerEventPass.Initial)
                    if (next.changes.none { it.pressed }) break
                }
                break
            }

            if (!change.pressed) {
                val tapDuration = change.uptimeMillis - downTime
                if (snowState.activeEffect == SeasonalEffect.FIREFLIES &&
                    maxDist < 18.dp.toPx() &&
                    tapDuration < 600L
                ) {
                    val w = size.width.coerceAtLeast(1)
                    val h = size.height.coerceAtLeast(1)
                    snowState.scatterFirefliesFrom(
                        Offset(
                            x = (downPos.x / w).coerceIn(0f, 1f),
                            y = (downPos.y / h).coerceIn(0f, 1f)
                        )
                    )
                    onFirefliesScattered()
                }
                break
            }
        }
    }
}

private data class Snowflake(
    var x: Float,
    var y: Float,
    val radiusDp: Float,
    val fallSpeed: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val swayPhase: Float,
    val alpha: Float,
    val isCrystal: Boolean,
    val spinSpeed: Float,
    var angle: Float
)

private data class AutumnLeaf(
    var x: Float,
    var y: Float,
    val sizeDp: Float,
    val fallSpeed: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val swayPhase: Float,
    val spinSpeed: Float,
    var angle: Float,
    val color: Color,
    val veinColor: Color
)

private data class Firefly(
    var x: Float,
    var y: Float,
    val baseVx: Float,
    val baseVy: Float,
    val glowRadiusDp: Float,
    val pulseFreq: Float,
    val pulsePhase: Float,
    val wobbleFreq: Float,
    val wobblePhase: Float,
    val hueColor: Color,
    var escapeVx: Float = 0f,
    var escapeVy: Float = 0f
)

private val AutumnPalette = listOf(
    Color(0xFFD9642B) to Color(0xFF8C3210), // Burnt orange
    Color(0xFFC83E2B) to Color(0xFF7D1E14), // Crimson maple
    Color(0xFFE09A2B) to Color(0xFF915B0E), // Golden amber
    Color(0xFFB8522A) to Color(0xFF6B2810), // Russet brown
    Color(0xFFD47B28) to Color(0xFF85430D)  // Warm sienna
)

private val FireflyColors = listOf(
    Color(0xFFE8FF70),
    Color(0xFFFFE57F),
    Color(0xFFC8F77A)
)

/**
 * Full-screen touch-pass-through seasonal overlay rendering snow (Dec–Jan),
 * autumn leaves (Sep–Nov), or softly glowing fireflies (May–Jun) in the draw phase.
 */
@Composable
fun SnowfallOverlay(
    snowState: WinterSnowState,
    modifier: Modifier = Modifier
) {
    val isInspection = LocalInspectionMode.current
    val reduceMotion = LocalReduceMotion.current

    val flakes = remember {
        val rng = Random(20261225)
        List(46) { i ->
            val isCrystal = i % 7 == 0
            val radius = when {
                isCrystal -> 3.0f + rng.nextFloat() * 2.2f
                i % 3 == 0 -> 2.1f + rng.nextFloat() * 1.4f
                else -> 1.1f + rng.nextFloat() * 1.1f
            }
            Snowflake(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                radiusDp = radius,
                fallSpeed = 0.040f + rng.nextFloat() * 0.058f,
                swayAmp = 0.012f + rng.nextFloat() * 0.022f,
                swayFreq = 0.7f + rng.nextFloat() * 1.1f,
                swayPhase = rng.nextFloat() * (PI * 2.0).toFloat(),
                alpha = if (isCrystal) 0.58f + rng.nextFloat() * 0.30f else 0.42f + rng.nextFloat() * 0.44f,
                isCrystal = isCrystal,
                spinSpeed = (if (rng.nextBoolean()) 1f else -1f) * (18f + rng.nextFloat() * 34f),
                angle = rng.nextFloat() * 360f
            )
        }
    }

    val leaves = remember {
        val rng = Random(20261015)
        List(26) { i ->
            val (fill, vein) = AutumnPalette[i % AutumnPalette.size]
            AutumnLeaf(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                sizeDp = 7.5f + rng.nextFloat() * 6.5f,
                fallSpeed = 0.046f + rng.nextFloat() * 0.052f,
                swayAmp = 0.022f + rng.nextFloat() * 0.036f,
                swayFreq = 0.8f + rng.nextFloat() * 0.9f,
                swayPhase = rng.nextFloat() * (PI * 2.0).toFloat(),
                spinSpeed = (if (rng.nextBoolean()) 1f else -1f) * (34f + rng.nextFloat() * 62f),
                angle = rng.nextFloat() * 360f,
                color = fill,
                veinColor = vein
            )
        }
    }

    val fireflies = remember {
        val rng = Random(20260601)
        List(28) { i ->
            Firefly(
                x = 0.05f + rng.nextFloat() * 0.90f,
                y = 0.06f + rng.nextFloat() * 0.88f,
                baseVx = (rng.nextFloat() - 0.5f) * 0.045f,
                baseVy = (rng.nextFloat() - 0.5f) * 0.038f,
                glowRadiusDp = 11f + rng.nextFloat() * 12f,
                pulseFreq = 1.1f + rng.nextFloat() * 1.9f,
                pulsePhase = rng.nextFloat() * (PI * 2.0).toFloat(),
                wobbleFreq = 0.6f + rng.nextFloat() * 1.2f,
                wobblePhase = rng.nextFloat() * (PI * 2.0).toFloat(),
                hueColor = FireflyColors[i % FireflyColors.size]
            )
        }
    }

    val leafPath = remember { Path() }
    var simTime by remember { mutableFloatStateOf(0f) }
    var shakeBoost by remember { mutableFloatStateOf(0f) }
    var fleeingFireflies by remember { mutableStateOf(false) }
    var lastShakeToken by remember { mutableIntStateOf(snowState.shakeOffToken) }
    var lastFlyAwayToken by remember { mutableIntStateOf(snowState.flyAwayToken) }

    LaunchedEffect(snowState.shakeOffToken) {
        if (snowState.shakeOffToken != lastShakeToken) {
            lastShakeToken = snowState.shakeOffToken
            shakeBoost = 1f
        }
    }

    LaunchedEffect(snowState.flyAwayToken) {
        if (snowState.flyAwayToken != lastFlyAwayToken) {
            lastFlyAwayToken = snowState.flyAwayToken
            val origin = snowState.flyAwayOrigin
            fleeingFireflies = true
            for (f in fireflies) {
                val dx = f.x - origin.x
                val dy = f.y - origin.y
                val len = hypot(dx, dy).coerceAtLeast(0.05f)
                val jitter = ((f.pulsePhase % 1f) - 0.5f) * 0.45f
                f.escapeVx = (dx / len) * 1.05f + jitter
                f.escapeVy = (dy / len) * 1.05f - 0.42f
            }
        }
    }

    LaunchedEffect(snowState.activeEffect) {
        if (snowState.activeEffect == SeasonalEffect.FIREFLIES) {
            fleeingFireflies = false
            val rng = Random(System.nanoTime())
            for (f in fireflies) {
                f.escapeVx = 0f
                f.escapeVy = 0f
                f.x = 0.05f + rng.nextFloat() * 0.90f
                f.y = 0.06f + rng.nextFloat() * 0.88f
            }
        }
    }

    LaunchedEffect(snowState.activeEffect, snowState.fallAlpha > 0.01f, reduceMotion, isInspection) {
        if (isInspection || reduceMotion) return@LaunchedEffect
        if (!snowState.isVisible()) return@LaunchedEffect

        var lastNanos = 0L
        while (true) {
            val active = withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
                }
                lastNanos = frameNanos
                simTime += dt

                val speedMult = 1f + shakeBoost * 3.8f
                shakeBoost = (shakeBoost - dt * 1.5f).coerceAtLeast(0f)

                when (snowState.displayedEffect) {
                    SeasonalEffect.SNOW -> {
                        for (f in flakes) {
                            f.y += f.fallSpeed * speedMult * dt
                            f.angle = (f.angle + f.spinSpeed * speedMult * dt) % 360f
                            if (f.y > 1.05f) {
                                f.y = -0.05f
                                f.x = (f.x + 0.37f) % 1f
                            }
                        }
                    }
                    SeasonalEffect.AUTUMN -> {
                        for (leaf in leaves) {
                            leaf.y += leaf.fallSpeed * speedMult * dt
                            leaf.x += shakeBoost * 0.25f * dt * (if (leaf.spinSpeed > 0f) 1f else -1f)
                            leaf.angle = (leaf.angle + leaf.spinSpeed * speedMult * dt) % 360f
                            if (leaf.y > 1.08f) {
                                leaf.y = -0.08f
                                leaf.x = (leaf.x + 0.29f + 1f) % 1f
                            }
                        }
                    }
                    SeasonalEffect.FIREFLIES -> {
                        for (f in fireflies) {
                            if (fleeingFireflies) {
                                f.x += f.escapeVx * dt
                                f.y += f.escapeVy * dt
                            } else {
                                f.x += (f.baseVx + sin(simTime * f.wobbleFreq + f.wobblePhase) * 0.024f) * dt
                                f.y += (f.baseVy + cos(simTime * f.wobbleFreq * 0.85f + f.wobblePhase) * 0.020f) * dt
                                if (f.x < -0.04f) f.x = 1.04f
                                if (f.x > 1.04f) f.x = -0.04f
                                if (f.y < -0.04f) f.y = 1.04f
                                if (f.y > 1.04f) f.y = -0.04f
                            }
                        }
                    }
                    SeasonalEffect.NONE -> Unit
                }

                snowState.isVisible()
            }
            if (!active) break
        }
    }

    val effect = snowState.displayedEffect
    if (effect == SeasonalEffect.NONE || snowState.fallAlpha <= 0.01f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val globalAlpha = snowState.fallAlpha.coerceIn(0f, 1f)
        val t = simTime

        when (effect) {
            SeasonalEffect.SNOW -> {
                for (f in flakes) {
                    val sway = if (reduceMotion) 0f else sin(t * f.swayFreq + f.swayPhase) * f.swayAmp
                    val px = (f.x + sway) * w
                    val py = f.y * h
                    val r = f.radiusDp.dp.toPx()
                    val a = (f.alpha * globalAlpha).coerceIn(0f, 1f)

                    if (f.isCrystal) {
                        withTransform({
                            translate(left = px, top = py)
                            rotate(degrees = f.angle, pivot = Offset.Zero)
                        }) {
                            val stroke = 0.9.dp.toPx().coerceAtLeast(1f)
                            val color = Color.White.copy(alpha = a)
                            for (arm in 0 until 3) {
                                val theta = (arm * PI / 3.0).toFloat()
                                val dx = cos(theta) * r
                                val dy = sin(theta) * r
                                drawLine(
                                    color = color,
                                    start = Offset(-dx, -dy),
                                    end = Offset(dx, dy),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    } else {
                        drawCircle(
                            color = Color.White.copy(alpha = a),
                            radius = r,
                            center = Offset(px, py)
                        )
                    }
                }
            }

            SeasonalEffect.AUTUMN -> {
                for (leaf in leaves) {
                    val sway = if (reduceMotion) 0f else sin(t * leaf.swayFreq + leaf.swayPhase) * leaf.swayAmp
                    val px = (leaf.x + sway) * w
                    val py = leaf.y * h
                    val sz = leaf.sizeDp.dp.toPx()
                    val flutter = if (reduceMotion) 1f else (0.55f + 0.45f * absFloat(cos(t * leaf.swayFreq * 1.4f + leaf.swayPhase)))
                    val a = (0.86f * globalAlpha).coerceIn(0f, 1f)

                    withTransform({
                        translate(left = px, top = py)
                        rotate(degrees = leaf.angle, pivot = Offset.Zero)
                        scale(scaleX = 1f, scaleY = flutter, pivot = Offset.Zero)
                    }) {
                        leafPath.reset()
                        leafPath.moveTo(0f, -sz)
                        leafPath.cubicTo(sz * 0.85f, -sz * 0.35f, sz * 0.72f, sz * 0.55f, 0f, sz * 0.95f)
                        leafPath.cubicTo(-sz * 0.72f, sz * 0.55f, -sz * 0.85f, -sz * 0.35f, 0f, -sz)
                        leafPath.close()

                        drawPath(path = leafPath, color = leaf.color.copy(alpha = a))
                        drawLine(
                            color = leaf.veinColor.copy(alpha = a * 0.75f),
                            start = Offset(0f, -sz * 0.72f),
                            end = Offset(0f, sz * 1.18f),
                            strokeWidth = 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            SeasonalEffect.FIREFLIES -> {
                for (f in fireflies) {
                    val px = f.x * w
                    val py = f.y * h
                    val pulse = if (reduceMotion) {
                        0.75f
                    } else if (fleeingFireflies) {
                        1f
                    } else {
                        0.18f + 0.82f * (0.5f + 0.5f * sin(t * f.pulseFreq + f.pulsePhase))
                    }
                    val a = (pulse * globalAlpha).coerceIn(0f, 1f)
                    val haloR = f.glowRadiusDp.dp.toPx() * (0.75f + 0.35f * pulse)

                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to f.hueColor.copy(alpha = a * 0.58f),
                            0.35f to f.hueColor.copy(alpha = a * 0.24f),
                            1.0f to Color.Transparent,
                            center = Offset(px, py),
                            radius = haloR
                        ),
                        radius = haloR,
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = (a * 0.96f).coerceIn(0f, 1f)),
                        radius = (2.1.dp.toPx() * (0.75f + 0.35f * pulse)),
                        center = Offset(px, py)
                    )
                }
            }

            SeasonalEffect.NONE -> Unit
        }
    }
}

private fun absFloat(v: Float): Float = if (v < 0f) -v else v

/**
 * Draws resting seasonal accents along the top edge of UI elements:
 * - Dec–Jan (SNOW): sculpted fluffy white snow drift cap
 * - Sep–Nov (AUTUMN): 2–3 tiny colorful fallen leaves perched along the edge
 * - May–Jun (FIREFLIES): soft warm glowing edge firefly glints
 */
fun Modifier.snowCapOverlay(
    cornerRadius: Dp = 14.dp,
    driftHeight: Dp = 9.dp,
    insetHorizontal: Dp = 6.dp,
    seed: Int = 1
): Modifier = composed {
    val snowState = LocalWinterSnowState.current
    val snowPath = remember { Path() }
    val shadowPath = remember { Path() }

    this.drawWithContent {
        drawContent()
        val amount = snowState.snowAmount.coerceIn(0f, 1f)
        val effect = snowState.displayedEffect
        if (amount <= 0.01f || effect == SeasonalEffect.NONE) return@drawWithContent

        val w = size.width
        if (w < 24.dp.toPx()) return@drawWithContent

        val inset = insetHorizontal.toPx().coerceAtMost(w * 0.12f)
        val startX = inset
        val endX = w - inset
        val span = (endX - startX).coerceAtLeast(1f)

        when (effect) {
            SeasonalEffect.SNOW -> {
                val peakH = driftHeight.toPx() * amount
                val overhangH = (cornerRadius.toPx() * 0.24f).coerceAtMost(5.dp.toPx()) * amount

                val bump1 = if (seed % 2 == 0) 0.95f else 1.22f
                val bump2 = if (seed % 3 == 0) 1.18f else 0.88f
                val bump3 = if (seed % 2 == 0) 1.15f else 0.98f

                snowPath.reset()
                snowPath.moveTo(startX, overhangH * 0.85f)
                snowPath.cubicTo(
                    startX + span * 0.08f, -peakH * 0.90f * bump1,
                    startX + span * 0.24f, -peakH * 1.15f * bump1,
                    startX + span * 0.36f, -peakH * 0.22f
                )
                snowPath.cubicTo(
                    startX + span * 0.48f, -peakH * 1.05f * bump2,
                    startX + span * 0.62f, -peakH * 0.92f * bump2,
                    startX + span * 0.72f, -peakH * 0.18f
                )
                snowPath.cubicTo(
                    startX + span * 0.82f, -peakH * 1.08f * bump3,
                    startX + span * 0.94f, -peakH * 0.78f * bump3,
                    endX, overhangH * 0.85f
                )
                snowPath.cubicTo(
                    endX - span * 0.10f, overhangH * 1.95f,
                    startX + span * 0.78f, overhangH * 0.65f,
                    startX + span * 0.64f, overhangH * 1.65f
                )
                snowPath.cubicTo(
                    startX + span * 0.48f, overhangH * 2.15f,
                    startX + span * 0.30f, overhangH * 0.72f,
                    startX + span * 0.16f, overhangH * 1.60f
                )
                snowPath.cubicTo(
                    startX + span * 0.06f, overhangH * 1.90f,
                    startX + span * 0.02f, overhangH * 1.20f,
                    startX, overhangH * 0.85f
                )
                snowPath.close()

                shadowPath.reset()
                shadowPath.addPath(snowPath, Offset(0f, 1.8.dp.toPx()))

                drawPath(
                    path = shadowPath,
                    color = Color(0xFF8AA4C2).copy(alpha = 0.28f * amount)
                )
                drawPath(
                    path = snowPath,
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.97f * amount),
                        0.65f to Color(0xFFF3F8FE).copy(alpha = 0.95f * amount),
                        1.0f to Color(0xFFD6E6F6).copy(alpha = 0.90f * amount),
                        startY = -peakH * 1.2f,
                        endY = overhangH * 2.2f
                    )
                )

                val sparkColor = Color.White.copy(alpha = 0.92f * amount)
                val dotR = (1.3.dp.toPx() * amount).coerceAtLeast(0.5f)
                drawCircle(sparkColor, dotR, Offset(startX + span * 0.22f, -peakH * 0.42f))
                drawCircle(sparkColor, dotR * 0.85f, Offset(startX + span * 0.56f, -peakH * 0.38f))
                drawCircle(sparkColor, dotR * 0.9f, Offset(startX + span * 0.86f, -peakH * 0.32f))
            }

            SeasonalEffect.AUTUMN -> {
                val leafCount = if (span > 160.dp.toPx()) 3 else 2
                val sz = (driftHeight.toPx() * 0.72f).coerceIn(5.dp.toPx(), 8.dp.toPx()) * amount
                for (i in 0 until leafCount) {
                    val frac = when (leafCount) {
                        2 -> if (i == 0) 0.20f else 0.78f
                        else -> when (i) {
                            0 -> 0.16f
                            1 -> 0.54f
                            else -> 0.86f
                        }
                    }
                    val lx = startX + span * frac
                    val angle = ((seed * 37 + i * 67) % 120) - 60f
                    val (fill, vein) = AutumnPalette[(kotlin.math.abs(seed) + i) % AutumnPalette.size]
                    withTransform({
                        translate(left = lx, top = 0f)
                        rotate(degrees = angle, pivot = Offset.Zero)
                    }) {
                        snowPath.reset()
                        snowPath.moveTo(0f, -sz)
                        snowPath.cubicTo(sz * 0.8f, -sz * 0.3f, sz * 0.7f, sz * 0.5f, 0f, sz * 0.9f)
                        snowPath.cubicTo(-sz * 0.7f, sz * 0.5f, -sz * 0.8f, -sz * 0.3f, 0f, -sz)
                        snowPath.close()
                        drawPath(path = snowPath, color = fill.copy(alpha = 0.92f * amount))
                        drawLine(
                            color = vein.copy(alpha = 0.70f * amount),
                            start = Offset(0f, -sz * 0.65f),
                            end = Offset(0f, sz * 1.1f),
                            strokeWidth = 0.9.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            SeasonalEffect.FIREFLIES -> {
                val glowColor = FireflyColors[kotlin.math.abs(seed) % FireflyColors.size]
                val haloR = 14.dp.toPx() * amount
                val positions = if (span > 160.dp.toPx()) listOf(0.18f, 0.82f) else listOf(0.50f)
                for (frac in positions) {
                    val fx = startX + span * frac
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to glowColor.copy(alpha = 0.44f * amount),
                            0.5f to glowColor.copy(alpha = 0.14f * amount),
                            1.0f to Color.Transparent,
                            center = Offset(fx, 0f),
                            radius = haloR
                        ),
                        radius = haloR,
                        center = Offset(fx, 0f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f * amount),
                        radius = (1.6.dp.toPx() * amount).coerceAtLeast(0.5f),
                        center = Offset(fx, 0f)
                    )
                }
            }

            SeasonalEffect.NONE -> Unit
        }
    }
}
