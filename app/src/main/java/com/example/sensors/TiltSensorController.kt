package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Low-pass filtered phone tilt sensor using TYPE_GRAVITY (fallback TYPE_ACCELEROMETER).
 * Outputs normalized tiltX (left = -1f, right = +1f) and tiltY for pool sloshing & meteor curving.
 */
class TiltSensorController(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    var tiltX: Float = 0f
        private set

    @Volatile
    var tiltY: Float = 0f
        private set

    private var registered = false

    fun start() {
        if (registered || sensor == null) return
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        registered = true
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        // On Android portrait, event.values[0] is +9.8 when tilted left, -9.8 when tilted right.
        // Invert X so tilting right yields positive rightward acceleration on screen.
        val rawX = (-event.values[0] / 7.5f).coerceIn(-1f, 1f)
        val rawY = ((event.values[1] - 6.0f) / 7.5f).coerceIn(-1f, 1f)
        tiltX += (rawX - tiltX) * 0.18f
        tiltY += (rawY - tiltY) * 0.18f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
