package com.pixelpet.companion.triggers

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

import com.pixelpet.companion.state.PetWorldState

/**
 * Monitors Bluetooth audio headphones/earbuds/speakers via AudioManager.AudioDeviceCallback.
 * Holds live connection state in [PetWorldState.bluetoothAudioConnected] and emits
 * connect/disconnect events so the companion wears live pixel headphones seamlessly.
 */
class BluetoothAudioTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val knownBtDeviceIds = mutableSetOf<Int>()
    private var started = false
    private var lastTriggerMs = Long.MIN_VALUE / 2

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val devices = addedDevices ?: return
            val wasConnected = knownBtDeviceIds.isNotEmpty()
            var newBtConnected = false
            for (device in devices) {
                if (device.isSink && isBluetoothAudioType(device.type)) {
                    if (knownBtDeviceIds.add(device.id)) {
                        newBtConnected = true
                    }
                }
            }
            val nowConnected = knownBtDeviceIds.isNotEmpty()
            PetWorldState.setBluetoothAudioConnected(nowConnected)
            if (newBtConnected) {
                onTrigger(TriggerEvent.BluetoothAudioStateChanged(connected = true, changedNow = !wasConnected))
                val now = SystemClock.uptimeMillis()
                if (now - lastTriggerMs >= COOLDOWN_MS) {
                    lastTriggerMs = now
                    onTrigger(TriggerEvent.BluetoothAudioConnected)
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val devices = removedDevices ?: return
            val wasConnected = knownBtDeviceIds.isNotEmpty()
            for (device in devices) {
                knownBtDeviceIds.remove(device.id)
            }
            val nowConnected = knownBtDeviceIds.isNotEmpty()
            PetWorldState.setBluetoothAudioConnected(nowConnected)
            if (wasConnected && !nowConnected) {
                onTrigger(TriggerEvent.BluetoothAudioStateChanged(connected = false, changedNow = true))
            }
        }
    }

    fun updateActive(shouldListen: Boolean) {
        if (shouldListen == started) return
        if (shouldListen) start() else stop()
    }

    private fun start() {
        val manager = audioManager ?: return
        started = true
        knownBtDeviceIds.clear()
        runCatching {
            val currentOutputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            for (d in currentOutputs) {
                if (d.isSink && isBluetoothAudioType(d.type)) {
                    knownBtDeviceIds.add(d.id)
                }
            }
        }
        val isConnected = knownBtDeviceIds.isNotEmpty()
        PetWorldState.setBluetoothAudioConnected(isConnected)
        onTrigger(TriggerEvent.BluetoothAudioStateChanged(connected = isConnected, changedNow = false))
        runCatching { manager.registerAudioDeviceCallback(deviceCallback, mainHandler) }
    }

    fun stop() {
        if (!started) return
        started = false
        knownBtDeviceIds.clear()
        PetWorldState.setBluetoothAudioConnected(false)
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
    }

    private fun isBluetoothAudioType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            ) {
                return true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (type == AudioDeviceInfo.TYPE_BLE_BROADCAST) {
                return true
            }
        }
        return false
    }

    companion object {
        private const val COOLDOWN_MS = 15_000L
    }
}
