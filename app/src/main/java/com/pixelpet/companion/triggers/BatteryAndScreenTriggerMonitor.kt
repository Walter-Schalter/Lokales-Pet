package com.pixelpet.companion.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat

/**
 * Monitors screen power, unlock presence (ACTION_USER_PRESENT), charger connection,
 * battery level, and single-per-cycle 100% full charge celebration.
 */
class BatteryAndScreenTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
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
        val isCharging = forceCharging ?: (
            plugged != 0 ||
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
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

        onTrigger(TriggerEvent.BatteryLevelChanged(percent = percent, isCharging = isCharging))
    }

    companion object {
        private const val RESET_HYSTERESIS_PERCENT = 97
    }
}
