package com.pixelpet.companion.triggers

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

enum class LightSignal {
    SHADOW_START,
    PEEKABOO_REVEAL,
    DARK_EXPLORE,
    BRIGHT_SUN
}

/**
 * Pure-Kotlin ambient light classifier (JVM-testable):
 * - Sudden drop from ambient room light (>= 25 lx) to < 5 lx -> SHADOW_START
 * - Restore to >= 20 lx within 0.7s..8.5s -> PEEKABOO_REVEAL ("Kuckuck!")
 * - Prolonged darkness (< 5 lx for >= 45s) in evening/night -> DARK_EXPLORE
 * - Intense sunlight (> 15,000 lx) -> BRIGHT_SUN
 */
class LightSensorClassifier {
    private var recentNormalLux: Float = 0f
    private var darkSinceMs: Long = 0L
    private var inSuddenShadow: Boolean = false
    private var lastShadowTriggerMs: Long = Long.MIN_VALUE / 2
    private var lastDarkExploreMs: Long = Long.MIN_VALUE / 2
    private var lastBrightSunMs: Long = Long.MIN_VALUE / 2

    fun onLuxSample(lux: Float, uptimeMs: Long, isEveningOrNight: Boolean): LightSignal? {
        if (lux < 0f || lux.isNaN()) return null

        if (lux > BRIGHT_SUN_LUX && (uptimeMs - lastBrightSunMs) >= BRIGHT_SUN_COOLDOWN_MS) {
            lastBrightSunMs = uptimeMs
            inSuddenShadow = false
            darkSinceMs = 0L
            recentNormalLux = lux
            return LightSignal.BRIGHT_SUN
        }

        if (lux < DARK_LUX) {
            if (darkSinceMs == 0L) {
                darkSinceMs = uptimeMs
            }
            if (!inSuddenShadow &&
                recentNormalLux >= NORMAL_LIGHT_LUX &&
                (uptimeMs - lastShadowTriggerMs) >= SHADOW_COOLDOWN_MS
            ) {
                inSuddenShadow = true
                lastShadowTriggerMs = uptimeMs
                return LightSignal.SHADOW_START
            }
            if (isEveningOrNight &&
                (uptimeMs - darkSinceMs) >= PROLONGED_DARK_MS &&
                (uptimeMs - lastDarkExploreMs) >= DARK_EXPLORE_COOLDOWN_MS
            ) {
                lastDarkExploreMs = uptimeMs
                return LightSignal.DARK_EXPLORE
            }
            return null
        }

        if (inSuddenShadow && lux >= RESTORED_LIGHT_LUX) {
            val elapsedShadow = uptimeMs - lastShadowTriggerMs
            inSuddenShadow = false
            darkSinceMs = 0L
            recentNormalLux = lux
            if (elapsedShadow in PEEKABOO_MIN_MS..PEEKABOO_MAX_MS) {
                return LightSignal.PEEKABOO_REVEAL
            }
            return null
        }

        darkSinceMs = 0L
        if (lux >= RESTORED_LIGHT_LUX) {
            inSuddenShadow = false
        }
        if (lux >= NORMAL_LIGHT_LUX) {
            recentNormalLux = lux
        }
        return null
    }

    fun reset() {
        recentNormalLux = 0f
        darkSinceMs = 0L
        inSuddenShadow = false
    }

    companion object {
        const val DARK_LUX = 5f
        const val RESTORED_LIGHT_LUX = 20f
        const val NORMAL_LIGHT_LUX = 25f
        const val BRIGHT_SUN_LUX = 15_000f
        const val PEEKABOO_MIN_MS = 700L
        const val PEEKABOO_MAX_MS = 8_500L
        const val SHADOW_COOLDOWN_MS = 12_000L
        const val PROLONGED_DARK_MS = 45_000L
        const val DARK_EXPLORE_COOLDOWN_MS = 180_000L
        const val BRIGHT_SUN_COOLDOWN_MS = 180_000L
    }
}

/**
 * Battery-friendly Sensor.TYPE_LIGHT monitor using SENSOR_DELAY_NORMAL,
 * paused completely on ACTION_SCREEN_OFF or overlay pause.
 */
class LightTriggerMonitor(
    context: Context,
    private val isEveningOrNightProvider: () -> Boolean,
    private val onTrigger: (TriggerEvent) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val classifier = LightSensorClassifier()
    private var registered = false

    fun updateActive(shouldListen: Boolean) {
        if (shouldListen == registered) return
        if (shouldListen) start() else stop()
    }

    private fun start() {
        val sensor = lightSensor ?: return
        classifier.reset()
        registered = sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL) == true
    }

    fun stop() {
        if (!registered) return
        registered = false
        sensorManager?.unregisterListener(this)
        classifier.reset()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_LIGHT || event.values.isEmpty()) return
        val lux = event.values[0]
        val now = SystemClock.uptimeMillis()
        val signal = classifier.onLuxSample(
            lux = lux,
            uptimeMs = now,
            isEveningOrNight = isEveningOrNightProvider()
        ) ?: return
        when (signal) {
            LightSignal.SHADOW_START -> onTrigger(TriggerEvent.LightShadowStart)
            LightSignal.PEEKABOO_REVEAL -> onTrigger(TriggerEvent.LightPeekabooReveal)
            LightSignal.DARK_EXPLORE -> onTrigger(TriggerEvent.LightDarkExplore)
            LightSignal.BRIGHT_SUN -> onTrigger(TriggerEvent.LightBrightSun)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
