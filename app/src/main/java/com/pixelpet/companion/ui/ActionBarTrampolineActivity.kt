package com.pixelpet.companion.ui

import android.app.Activity
import android.os.Build
import android.os.Bundle
import com.pixelpet.companion.state.PetWorldState

/**
 * Transparent zero-history trampoline used solely to cleanly collapse Quick Settings
 * via `startActivityAndCollapse(PendingIntent)` on Android 14+ / API 37 and immediately
 * open the floating Pixel-Pet Action Bar overlay.
 */
class ActionBarTrampolineActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PetWorldState.requestOpenActionBar()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        finish()
    }
}
