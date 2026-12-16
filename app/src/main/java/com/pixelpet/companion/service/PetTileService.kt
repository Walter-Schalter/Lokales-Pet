package com.pixelpet.companion.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pixelpet.companion.R
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.ui.MainActivity

/**
 * Quick Settings tile for one-tap pause/resume without restarting the foreground service.
 * When stopped, opens [MainActivity] via PendingIntent (API 34+ safe) instead of calling
 * startForegroundService() from the background.
 */
class PetTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileState()
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val intent = if (PetWorldState.isServiceRunning.value) {
            Intent(this, com.pixelpet.companion.ui.ActionBarTrampolineActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
        } else {
            MainActivity.createTileStartIntent(this).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val requestCode = if (PetWorldState.isServiceRunning.value) {
            REQUEST_CODE_TILE_LAUNCH + 1
        } else {
            REQUEST_CODE_TILE_LAUNCH
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val running = PetWorldState.isServiceRunning.value
        val paused = PetWorldState.isPetPaused.value

        tile.state = if (running && !paused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !running -> getString(R.string.tile_state_stopped)
                paused -> getString(R.string.tile_state_paused)
                else -> getString(R.string.tile_state_active)
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_TILE_LAUNCH = 2001

        fun requestTileUpdate(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, PetTileService::class.java),
                )
            } catch (_: Exception) {
            }
        }
    }
}
