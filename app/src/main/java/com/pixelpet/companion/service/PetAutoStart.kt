package com.pixelpet.companion.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetWorldState

/** Brings the pet back by itself after a reboot, an app update or when the accessibility service (re)connects. */
object PetAutoStart {

    /**
     * Only if the pet was on before ([wanted] is cleared by "stop") and is not paused. [canShow] must hold because
     * a foreground service that finds no window host could not call startForeground in time and would crash.
     */
    fun shouldStart(wanted: Boolean, paused: Boolean, running: Boolean, canShow: Boolean): Boolean =
        wanted && !paused && !running && canShow

    fun startIfWanted(context: Context) {
        val app = context.applicationContext
        val preferences = PetPreferences(app)
        val start = shouldStart(
            wanted = preferences.isOverlayDesiredActive(),
            paused = preferences.isPetPaused(),
            running = PetWorldState.overlayRunning.value,
            canShow = Settings.canDrawOverlays(app) || PetAccessibilityService.currentWindowManager() != null
        )
        if (!start) return
        // Android may refuse a start from the background; then the next trigger or the app itself starts it.
        runCatching { ContextCompat.startForegroundService(app, PetOverlayService.createStartIntent(app)) }
    }
}

/** Reboot and app update (both allow starting a foreground service from the background). */
class PetAutoStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> PetAutoStart.startIfWanted(context)
        }
    }
}
