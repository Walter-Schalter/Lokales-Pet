package com.pixelpet.companion.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Listens for Samsung Galaxy S-Pen dock/undock broadcasts (`com.samsung.pen.INSERT`).
 * `penInsert == false` indicates the S-Pen was pulled out; `true` means docked back in.
 */
class SPenTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private var registered = false
    private var lastKnownOut = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            handleIntent(intent, changedNow = true)
        }
    }

    fun start() {
        if (registered) return
        registered = true
        val filter = IntentFilter(ACTION_SAMSUNG_PEN_INSERT)
        val sticky = ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        handleIntent(sticky, changedNow = false)
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    private fun handleIntent(intent: Intent?, changedNow: Boolean) {
        if (intent == null) return
        val hasExtra = intent.hasExtra(EXTRA_PEN_INSERT)
        val penInsert = intent.getBooleanExtra(EXTRA_PEN_INSERT, true)
        val isOut = parsePenOut(intent.action, hasExtra, penInsert) ?: return
        if (changedNow && isOut == lastKnownOut) return
        lastKnownOut = isOut
        onTrigger(TriggerEvent.SPenStateChanged(isOut = isOut, changedNow = changedNow))
    }

    companion object {
        const val ACTION_SAMSUNG_PEN_INSERT = "com.samsung.pen.INSERT"
        const val EXTRA_PEN_INSERT = "penInsert"

        fun parsePenOut(action: String?, hasExtra: Boolean, penInsert: Boolean): Boolean? {
            if (action != ACTION_SAMSUNG_PEN_INSERT || !hasExtra) return null
            return !penInsert
        }
    }
}
