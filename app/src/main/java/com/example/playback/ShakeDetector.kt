package com.example.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import kotlin.math.sqrt

enum class ShakeAction {
    SINGLE_NEXT,
    DOUBLE_PREVIOUS
}

class ShakeGestureTracker(
    private val minInterShakeGapMs: Long = DEFAULT_INTER_SHAKE_GAP_MS,
    private val doubleShakeWindowMs: Long = DEFAULT_DOUBLE_SHAKE_WINDOW_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var pendingFirstShakeMs: Long? = null
    private var cooldownUntilMs: Long = 0L

    fun onLinearAcceleration(
        linX: Float,
        linY: Float,
        linZ: Float,
        thresholdLinearG: Float,
        timestampMs: Long
    ): ShakeAction? {
        if (timestampMs < cooldownUntilMs) return null

        val linearG = ShakeDetector.computeGForce(linX, linY, linZ)
        if (linearG < thresholdLinearG) return null

        val firstMs = pendingFirstShakeMs
        if (firstMs == null) {
            pendingFirstShakeMs = timestampMs
            return null
        }

        val elapsed = timestampMs - firstMs
        if (elapsed < minInterShakeGapMs) {
            // Rebound deceleration spike from the same single shake — ignore
            return null
        }

        if (elapsed <= doubleShakeWindowMs) {
            pendingFirstShakeMs = null
            cooldownUntilMs = timestampMs + cooldownMs
            return ShakeAction.DOUBLE_PREVIOUS
        }

        // Previous shake expired; start tracking this one as a new first shake
        pendingFirstShakeMs = timestampMs
        return null
    }

    fun evaluatePendingTimeout(timestampMs: Long): ShakeAction? {
        val firstMs = pendingFirstShakeMs ?: return null
        if (timestampMs - firstMs >= doubleShakeWindowMs) {
            pendingFirstShakeMs = null
            cooldownUntilMs = timestampMs + cooldownMs
            return ShakeAction.SINGLE_NEXT
        }
        return null
    }

    fun reset() {
        pendingFirstShakeMs = null
        cooldownUntilMs = 0L
    }

    companion object {
        const val DEFAULT_INTER_SHAKE_GAP_MS = 220L
        const val DEFAULT_DOUBLE_SHAKE_WINDOW_MS = 620L
        const val DEFAULT_COOLDOWN_MS = 850L
    }
}

class ShakeDetector(
    context: Context,
    private val onShakeAction: (ShakeAction) -> Unit
) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val gestureTracker = ShakeGestureTracker()

    private var isRegistered = false
    private var enabled = true
    private var linearThresholdG = sensitivityToLinearThresholdG(0.65f)

    private var hasGravitySample = false
    private val gravity = FloatArray(3)

    private val singleShakeTimeoutRunnable = Runnable {
        val action = gestureTracker.evaluatePendingTimeout(System.currentTimeMillis())
        if (action != null && enabled) {
            onShakeAction(action)
        }
    }

    fun updateConfig(enabled: Boolean, sensitivity: Float) {
        this.enabled = enabled
        this.linearThresholdG = sensitivityToLinearThresholdG(sensitivity)
        if (!enabled) {
            mainHandler.removeCallbacks(singleShakeTimeoutRunnable)
            gestureTracker.reset()
        }
    }

    fun start() {
        if (isRegistered || accelerometer == null) return
        hasGravitySample = false
        gestureTracker.reset()
        isRegistered = sensorManager?.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_GAME
        ) == true
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        mainHandler.removeCallbacks(singleShakeTimeoutRunnable)
        gestureTracker.reset()
        isRegistered = false
        hasGravitySample = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!enabled || event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val rawX = event.values[0]
        val rawY = event.values[1]
        val rawZ = event.values[2]

        if (!hasGravitySample) {
            gravity[0] = rawX
            gravity[1] = rawY
            gravity[2] = rawZ
            hasGravitySample = true
            return
        }

        // Low-pass filter isolates gravity; difference gives crisp linear impulse
        gravity[0] = GRAVITY_ALPHA * gravity[0] + (1f - GRAVITY_ALPHA) * rawX
        gravity[1] = GRAVITY_ALPHA * gravity[1] + (1f - GRAVITY_ALPHA) * rawY
        gravity[2] = GRAVITY_ALPHA * gravity[2] + (1f - GRAVITY_ALPHA) * rawZ

        val linX = rawX - gravity[0]
        val linY = rawY - gravity[1]
        val linZ = rawZ - gravity[2]

        val now = System.currentTimeMillis()
        val hadPending = gestureTracker.evaluatePendingTimeout(now)
        if (hadPending != null) {
            mainHandler.removeCallbacks(singleShakeTimeoutRunnable)
            onShakeAction(hadPending)
            return
        }

        val immediateAction = gestureTracker.onLinearAcceleration(
            linX = linX,
            linY = linY,
            linZ = linZ,
            thresholdLinearG = linearThresholdG,
            timestampMs = now
        )

        if (immediateAction == ShakeAction.DOUBLE_PREVIOUS) {
            mainHandler.removeCallbacks(singleShakeTimeoutRunnable)
            onShakeAction(ShakeAction.DOUBLE_PREVIOUS)
        } else {
            // Schedule pending single-shake timeout if this impulse started a new single shake
            mainHandler.removeCallbacks(singleShakeTimeoutRunnable)
            mainHandler.postDelayed(
                singleShakeTimeoutRunnable,
                ShakeGestureTracker.DEFAULT_DOUBLE_SHAKE_WINDOW_MS + 10L
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val GRAVITY_ALPHA = 0.85f

        fun sensitivityToLinearThresholdG(sensitivity: Float): Float {
            val clamped = sensitivity.coerceIn(0.1f, 1.0f)
            // 1.0f (Highest sensitivity) -> 0.55g (effortless wrist flick)
            // 0.65f (Default)            -> 1.13g (responsive casual flick)
            // 0.1f (Lowest sensitivity)  -> 2.05g (firm shake required)
            return 2.05f - (clamped - 0.1f) * (1.50f / 0.9f)
        }

        fun computeGForce(ax: Float, ay: Float, az: Float): Float {
            val gx = ax / SensorManager.GRAVITY_EARTH
            val gy = ay / SensorManager.GRAVITY_EARTH
            val gz = az / SensorManager.GRAVITY_EARTH
            return sqrt(gx * gx + gy * gy + gz * gz)
        }
    }
}
