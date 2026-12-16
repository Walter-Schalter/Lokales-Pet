package com.pixelpet.companion.triggers

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

/**
 * Battery-conscious accelerometer monitor.
 * Registers ONLY while screen is ON, service is unpaused, and shake reactions are enabled.
 */
class ShakeTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val detector = ShakeDetector()

    private var registered = false

    fun updateActive(shouldListen: Boolean) {
        if (shouldListen == registered) return
        if (shouldListen) {
            val sensor = accelerometer ?: return
            detector.reset()
            registered = sensorManager?.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_UI
            ) == true
        } else {
            stop()
        }
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        detector.reset()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || event.values.size < 3) return
        val triggered = detector.onSample(
            event.values[0],
            event.values[1],
            event.values[2],
            SystemClock.uptimeMillis()
        )
        if (triggered) {
            onTrigger(TriggerEvent.ShakeDetected)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
