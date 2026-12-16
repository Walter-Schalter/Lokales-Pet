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
    private var listenStillness = false
    private var currentDelay = -1

    private var hasMotionBaseline = false
    private var prevMotionX = 0f
    private var prevMotionY = 0f
    private var prevMotionZ = 0f
    private var lastMotionEmitMs = 0L

    fun updateActive(
        listenShake: Boolean,
        listenTilt: Boolean = false,
        listenStillness: Boolean = false
    ) {
        this.listenShake = listenShake
        this.listenTilt = listenTilt
        this.listenStillness = listenStillness
        val shouldListen = listenShake || listenTilt || listenStillness
        val desiredDelay = if (listenShake || listenTilt) {
            SensorManager.SENSOR_DELAY_UI
        } else {
            SensorManager.SENSOR_DELAY_NORMAL
        }
        if (!shouldListen) {
            stop()
            return
        }
        if (registered && desiredDelay == currentDelay) return
        if (registered) {
            stop()
        }
        val sensor = accelerometer ?: return
        shakeDetector.reset()
        tiltDetector.reset()
        hasMotionBaseline = false
        currentDelay = desiredDelay
        registered = sensorManager?.registerListener(this, sensor, desiredDelay) == true
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        currentDelay = -1
        hasMotionBaseline = false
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
            lastMotionEmitMs = now
            onTrigger(TriggerEvent.ShakeDetected)
            return
        }
        if (listenTilt) {
            tiltDetector.onSample(x, y, z, now)?.let { dir ->
                lastMotionEmitMs = now
                onTrigger(TriggerEvent.TiltDetected(dir))
            }
        }
        if (listenStillness) {
            if (!hasMotionBaseline) {
                prevMotionX = x
                prevMotionY = y
                prevMotionZ = z
                hasMotionBaseline = true
            } else {
                val dx = x - prevMotionX
                val dy = y - prevMotionY
                val dz = z - prevMotionZ
                prevMotionX = x
                prevMotionY = y
                prevMotionZ = z
                val deltaSq = dx * dx + dy * dy + dz * dz
                val threshold = HydrationMovementTracker.DEFAULT_MOVEMENT_DELTA_THRESHOLD
                if (deltaSq >= threshold * threshold && now - lastMotionEmitMs >= 5_000L) {
                    lastMotionEmitMs = now
                    onTrigger(TriggerEvent.DeviceMotionDetected)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
