package com.pixelpet.companion.triggers

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

/**
 * Battery-conscious accelerometer monitor for Shake & Portrait Tilt reactions.
 * Registers ONLY while screen is ON, service is unpaused, and at least one mode is enabled.
 */
class ShakeTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val shakeDetector = ShakeDetector()
    private val tiltDetector = TiltDetector()

    private var registered = false
    private var listenShake = false
    private var listenTilt = false

    fun updateActive(listenShake: Boolean, listenTilt: Boolean = false) {
        this.listenShake = listenShake
        this.listenTilt = listenTilt
        val shouldListen = listenShake || listenTilt
        if (shouldListen == registered) return
        if (shouldListen) {
            val sensor = accelerometer ?: return
            shakeDetector.reset()
            tiltDetector.reset()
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
        shakeDetector.reset()
        tiltDetector.reset()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || event.values.size < 3) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val now = SystemClock.uptimeMillis()

        if (listenShake && shakeDetector.onSample(x, y, z, now)) {
            onTrigger(TriggerEvent.ShakeDetected)
            return
        }
        if (listenTilt) {
            tiltDetector.onSample(x, y, z, now)?.let { dir ->
                onTrigger(TriggerEvent.TiltDetected(dir))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
