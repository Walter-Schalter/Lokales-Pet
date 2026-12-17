package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.DeviceThermalState

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat

import kotlin.math.abs

/**
 * Pure-Kotlin fast-charging power estimator (handles both OEM uA and mA scaling safely).
 */
object FastChargeDetector {
    fun isFastCharging(plugged: Int, voltageMv: Int, currentNowRaw: Int): Boolean {
        if (plugged != BatteryManager.BATTERY_PLUGGED_AC) return false
        val absRaw = abs(currentNowRaw.toFloat())
        if (absRaw <= 0f) return false
        val currentMa = if (absRaw > 25_000f) absRaw / 1_000f else absRaw
        val volts = if (voltageMv in 2_500..15_000) voltageMv / 1_000f else 5.0f
        val watts = volts * (currentMa / 1_000f)
        return watts >= FAST_CHARGE_WATTS_THRESHOLD || currentMa >= FAST_CHARGE_CURRENT_MA_THRESHOLD
    }

    const val FAST_CHARGE_WATTS_THRESHOLD = 14.5f
    const val FAST_CHARGE_CURRENT_MA_THRESHOLD = 3_200f
}

/**
 * Monitors screen power, unlock presence (ACTION_USER_PRESENT), charger connection,
 * battery level, fast charging, and single-per-cycle 100% full charge celebration.
 */
/**
 * Pure helper detecting sustained warm (> 41 C) or cold (< 10 C) device temperatures with
 * hysteresis and a reaction cooldown to avoid notification spam.
 */
class DeviceTemperatureDetector(
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var currentState: DeviceThermalState = DeviceThermalState.NORMAL
    private var lastReactionEmitUptimeMs: Long = -cooldownMs

    data class ThermalDecision(
        val state: DeviceThermalState,
        val temperatureCelsius: Float,
        val shouldTriggerReaction: Boolean
    )

    fun evaluate(tempTenthsCelsius: Int, nowUptimeMs: Long): ThermalDecision? {
        if (tempTenthsCelsius == Int.MIN_VALUE || tempTenthsCelsius < -400 || tempTenthsCelsius > 1200) {
            return null
        }

        val nextState = when {
            tempTenthsCelsius > WARM_ENTER_TENTHS_C -> DeviceThermalState.WARM
            tempTenthsCelsius < COLD_ENTER_TENTHS_C -> DeviceThermalState.COLD
            currentState == DeviceThermalState.WARM && tempTenthsCelsius > WARM_EXIT_TENTHS_C -> DeviceThermalState.WARM
            currentState == DeviceThermalState.COLD && tempTenthsCelsius < COLD_EXIT_TENTHS_C -> DeviceThermalState.COLD
            else -> DeviceThermalState.NORMAL
        }

        val stateChanged = nextState != currentState
        currentState = nextState

        val canReact = (nextState == DeviceThermalState.WARM || nextState == DeviceThermalState.COLD) &&
            (stateChanged || nowUptimeMs - lastReactionEmitUptimeMs >= cooldownMs) &&
            (nowUptimeMs - lastReactionEmitUptimeMs >= MIN_SAME_REACTION_GAP_MS)

        if (canReact) {
            lastReactionEmitUptimeMs = nowUptimeMs
        }

        if (!stateChanged && !canReact) {
            return null
        }

        return ThermalDecision(
            state = nextState,
            temperatureCelsius = tempTenthsCelsius / 10f,
            shouldTriggerReaction = canReact
        )
    }

    fun reset() {
        currentState = DeviceThermalState.NORMAL
        lastReactionEmitUptimeMs = -cooldownMs
    }

    companion object {
        const val WARM_ENTER_TENTHS_C = 410 // > 41.0 C
        const val WARM_EXIT_TENTHS_C = 385  // <= 38.5 C returns to NORMAL
        const val COLD_ENTER_TENTHS_C = 100 // < 10.0 C
        const val COLD_EXIT_TENTHS_C = 130  // >= 13.0 C returns to NORMAL
        const val DEFAULT_COOLDOWN_MS = 180_000L
        private const val MIN_SAME_REACTION_GAP_MS = 45_000L
    }
}

class BatteryAndScreenTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val temperatureDetector = DeviceTemperatureDetector()
    private var registered = false
    private var notifiedFullThisCycle = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onTrigger(TriggerEvent.ScreenPowerChanged(false))
                Intent.ACTION_SCREEN_ON -> onTrigger(TriggerEvent.ScreenPowerChanged(true))
                Intent.ACTION_USER_PRESENT -> onTrigger(TriggerEvent.UnlockPresent)
                Intent.ACTION_POWER_CONNECTED -> onTrigger(TriggerEvent.PowerConnected)
                Intent.ACTION_POWER_DISCONNECTED -> {
                    notifiedFullThisCycle = false
                    emitBatteryIntent(intent, forceCharging = false, initialSticky = false)
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    emitBatteryIntent(intent, forceCharging = null, initialSticky = false)
                }
            }
        }
    }

    fun start() {
        if (registered) return
        registered = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        val stickyBattery = ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        if (stickyBattery != null) {
            emitBatteryIntent(stickyBattery, forceCharging = null, initialSticky = true)
        }
    }

    fun stop() {
        if (!registered) return
        registered = false
        temperatureDetector.reset()
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    private fun emitBatteryIntent(
        intent: Intent,
        forceCharging: Boolean?,
        initialSticky: Boolean
    ) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val currentNowRaw = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        }.getOrDefault(0)
        val isCharging = forceCharging ?: (
            plugged != 0 ||
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            )
        val isFastCharging = isCharging && FastChargeDetector.isFastCharging(
            plugged = plugged,
            voltageMv = voltageMv,
            currentNowRaw = currentNowRaw
        )

        if (!isCharging || percent <= RESET_HYSTERESIS_PERCENT) {
            notifiedFullThisCycle = false
        } else if (percent >= 100) {
            if (initialSticky) {
                notifiedFullThisCycle = true
            } else if (!notifiedFullThisCycle) {
                notifiedFullThisCycle = true
                onTrigger(TriggerEvent.BatteryFullReached)
            }
        }

        onTrigger(
            TriggerEvent.BatteryLevelChanged(
                percent = percent,
                isCharging = isCharging,
                isFastCharging = isFastCharging
            )
        )

        temperatureDetector.evaluate(
            tempTenthsCelsius = tempTenths,
            nowUptimeMs = android.os.SystemClock.uptimeMillis()
        )?.let { decision ->
            onTrigger(
                TriggerEvent.DeviceTemperatureChanged(
                    state = decision.state,
                    temperatureCelsius = decision.temperatureCelsius,
                    react = !initialSticky && decision.shouldTriggerReaction
                )
            )
        }
    }

    companion object {
        private const val RESET_HYSTERESIS_PERCENT = 97
    }
}
