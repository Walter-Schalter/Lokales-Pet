package com.pixelpet.companion.triggers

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
class BatteryAndScreenTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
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
    }

    companion object {
        private const val RESET_HYSTERESIS_PERCENT = 97
    }
}
