package com.minikey.ime

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.view.Surface
import android.view.WindowManager
import kotlin.math.abs

/** Shared normalized tilt vector (-1..1) driving subtle single-edge glass rim light & directional shadow. */
class GlassTiltState(
    @Volatile var x: Float = 0f,
    @Volatile var y: Float = 0f
)

/**
 * Low-power gravity/accelerometer listener active ONLY while the glass keyboard is visible.
 * Uses exponential smoothing + deadband + ~35Hz throttle so steady holding incurs zero redraws.
 */
class GlassTiltSensor(
    private val context: Context,
    private val state: GlassTiltState,
    private val onChanged: () -> Unit
) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val sensor = gravitySensor ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val isGravity = gravitySensor != null
    private var running = false
    private var initialized = false
    private var smoothX = 0f
    private var smoothY = 0f
    private var lastNotifyMs = 0L

    fun start() {
        val mgr = manager ?: return
        val s = sensor ?: return
        if (running) return
        initialized = false
        running = runCatching {
            mgr.registerListener(this, s, SensorManager.SENSOR_DELAY_UI, 33_000)
        }.getOrDefault(false)
    }

    fun stop() {
        if (!running) return
        running = false
        initialized = false
        runCatching { manager?.unregisterListener(this) }
    }

    private fun displayRotation(): Int = runCatching {
        if (Build.VERSION.SDK_INT >= 30) {
            context.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }.getOrDefault(Surface.ROTATION_0)

    override fun onSensorChanged(event: SensorEvent?) {
        val values = event?.values ?: return
        if (values.size < 2 || !running) return
        val sx = values[0]
        val sy = values[1]
        val (dx, dy) = when (displayRotation()) {
            Surface.ROTATION_90 -> -sy to sx
            Surface.ROTATION_180 -> -sx to -sy
            Surface.ROTATION_270 -> sy to -sx
            else -> sx to sy
        }
        // Center pitch around natural handheld typing angle (~35–40°), gentle clamp to [-1, 1].
        val targetX = (-dx / 6.2f).coerceIn(-1f, 1f)
        val targetY = ((dy - 5.2f) / 6.2f).coerceIn(-1f, 1f)
        val alpha = if (isGravity) 0.16f else 0.10f
        if (!initialized) {
            smoothX = targetX
            smoothY = targetY
            initialized = true
        } else {
            smoothX += (targetX - smoothX) * alpha
            smoothY += (targetY - smoothY) * alpha
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastNotifyMs < 28L) return
        if (abs(smoothX - state.x) < 0.014f && abs(smoothY - state.y) < 0.014f) return
        state.x = smoothX
        state.y = smoothY
        lastNotifyMs = now
        onChanged()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
