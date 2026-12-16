package com.pixelpet.companion.triggers

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat

/**
 * Monitors Silent / Vibrate ringer mode and Do Not Disturb (DND) interruption filters.
 * Quietly syncs initial state on startup without triggering animation until transitioning to quiet.
 */
class RingerAndDndTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var started = false
    private var lastQuiet = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION,
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    val nowQuiet = readIsQuietNow()
                    if (nowQuiet != lastQuiet) {
                        val justActivated = nowQuiet && !lastQuiet
                        lastQuiet = nowQuiet
                        onTrigger(TriggerEvent.QuietModeChanged(isQuiet = nowQuiet, triggeredNow = justActivated))
                    }
                }
            }
        }
    }

    fun updateActive(shouldListen: Boolean) {
        if (shouldListen == started) return
        if (shouldListen) start() else stop()
    }

    private fun start() {
        started = true
        lastQuiet = readIsQuietNow()
        onTrigger(TriggerEvent.QuietModeChanged(isQuiet = lastQuiet, triggeredNow = false))

        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    private fun readIsQuietNow(): Boolean {
        val ringerQuiet = runCatching {
            val mode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            mode != AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)

        val dndActive = runCatching {
            val filter = notificationManager?.currentInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_ALL
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
                filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
        }.getOrDefault(false)

        return ringerQuiet || dndActive
    }
}
