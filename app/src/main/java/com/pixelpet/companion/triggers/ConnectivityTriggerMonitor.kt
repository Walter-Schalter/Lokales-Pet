package com.pixelpet.companion.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Monitors Airplane Mode toggle and debounced network loss via ConnectivityManager.NetworkCallback.
 * Uses a 1.5s offline debounce so smooth Wi-Fi <-> Cellular handoffs do not flicker false alarms.
 */
class ConnectivityTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var started = false
    private var networkCallbackRegistered = false
    private var lastAirplaneEnabled = false
    private var lastOfflineState = false

    private val offlineDebounceRunnable = Runnable {
        val cm = connectivityManager
        val stillOffline = cm == null || runCatching { cm.activeNetwork == null }.getOrDefault(true)
        if (stillOffline && !lastOfflineState && !lastAirplaneEnabled) {
            lastOfflineState = true
            onTrigger(TriggerEvent.ConnectivityChanged(isOffline = true))
        }
    }

    private val airplaneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) {
                val enabled = readAirplaneModeEnabled()
                if (enabled != lastAirplaneEnabled) {
                    lastAirplaneEnabled = enabled
                    if (enabled) {
                        mainHandler.removeCallbacks(offlineDebounceRunnable)
                    }
                    onTrigger(TriggerEvent.AirplaneModeChanged(enabled))
                }
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.removeCallbacks(offlineDebounceRunnable)
            if (lastOfflineState) {
                lastOfflineState = false
                onTrigger(TriggerEvent.ConnectivityChanged(isOffline = false))
            }
        }

        override fun onLost(network: Network) {
            mainHandler.removeCallbacks(offlineDebounceRunnable)
            mainHandler.postDelayed(offlineDebounceRunnable, OFFLINE_DEBOUNCE_MS)
        }
    }

    fun updateActive(shouldListen: Boolean) {
        if (shouldListen == started) return
        if (shouldListen) start() else stop()
    }

    private fun start() {
        started = true
        lastAirplaneEnabled = readAirplaneModeEnabled()
        val cm = connectivityManager
        lastOfflineState = cm != null && runCatching { cm.activeNetwork == null }.getOrDefault(false)

        ContextCompat.registerReceiver(
            appContext,
            airplaneReceiver,
            IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )

        networkCallbackRegistered = runCatching {
            cm?.registerDefaultNetworkCallback(networkCallback, mainHandler)
            cm != null
        }.getOrDefault(false)
    }

    fun stop() {
        if (!started) return
        started = false
        mainHandler.removeCallbacks(offlineDebounceRunnable)
        runCatching { appContext.unregisterReceiver(airplaneReceiver) }
        if (networkCallbackRegistered) {
            networkCallbackRegistered = false
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        }
    }

    private fun readAirplaneModeEnabled(): Boolean = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    }.getOrDefault(false)

    companion object {
        private const val OFFLINE_DEBOUNCE_MS = 1_500L
    }
}
