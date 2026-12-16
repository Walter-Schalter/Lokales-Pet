package com.pixelpet.companion.triggers

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Monitors front/back camera usage and flashlight/torch state via CameraManager
 * without requiring CAMERA permission. Stops callbacks on pause or screen-off.
 */
class CameraAndTorchTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val facingByCameraId = mutableMapOf<String, Int>()
    private val activeFrontIds = mutableSetOf<String>()
    private val activeBackIds = mutableSetOf<String>()
    private val activeTorchIds = mutableSetOf<String>()

    private var started = false
    private var startedAtMs = 0L
    private var lastFrontActive = false
    private var lastBackActive = false
    private var lastTorchActive = false

    private val availabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) {
            val facing = resolveLensFacing(cameraId) ?: return
            when (facing) {
                CameraCharacteristics.LENS_FACING_FRONT -> activeFrontIds.add(cameraId)
                CameraCharacteristics.LENS_FACING_BACK -> activeBackIds.add(cameraId)
            }
            emitCameraStateIfChanged()
        }

        override fun onCameraAvailable(cameraId: String) {
            activeFrontIds.remove(cameraId)
            activeBackIds.remove(cameraId)
            emitCameraStateIfChanged()
        }
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (enabled) {
                activeTorchIds.add(cameraId)
            } else {
                activeTorchIds.remove(cameraId)
            }
            val nowTorch = activeTorchIds.isNotEmpty()
            val suppressInitial = (SystemClock.uptimeMillis() - startedAtMs) < INITIAL_SETTLE_MS && !nowTorch
            if (nowTorch != lastTorchActive) {
                lastTorchActive = nowTorch
                if (!suppressInitial) {
                    onTrigger(TriggerEvent.TorchChanged(nowTorch))
                }
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            activeTorchIds.remove(cameraId)
            val nowTorch = activeTorchIds.isNotEmpty()
            if (nowTorch != lastTorchActive) {
                lastTorchActive = nowTorch
                onTrigger(TriggerEvent.TorchChanged(nowTorch))
            }
        }
    }

    fun updateActive(shouldListen: Boolean) {
        if (shouldListen == started) return
        if (shouldListen) start() else stop()
    }

    private fun start() {
        val manager = cameraManager ?: return
        started = true
        startedAtMs = SystemClock.uptimeMillis()
        facingByCameraId.clear()
        runCatching {
            for (id in manager.cameraIdList) {
                resolveLensFacing(id)
            }
        }
        runCatching { manager.registerAvailabilityCallback(availabilityCallback, mainHandler) }
        runCatching { manager.registerTorchCallback(torchCallback, mainHandler) }
    }

    fun stop() {
        if (!started) return
        started = false
        val manager = cameraManager
        if (manager != null) {
            runCatching { manager.unregisterAvailabilityCallback(availabilityCallback) }
            runCatching { manager.unregisterTorchCallback(torchCallback) }
        }
        activeFrontIds.clear()
        activeBackIds.clear()
        activeTorchIds.clear()
        if (lastFrontActive) {
            lastFrontActive = false
            onTrigger(TriggerEvent.FrontCameraActiveChanged(false))
        }
        if (lastBackActive) {
            lastBackActive = false
            onTrigger(TriggerEvent.BackCameraActiveChanged(false))
        }
        if (lastTorchActive) {
            lastTorchActive = false
            onTrigger(TriggerEvent.TorchChanged(false))
        }
    }

    private fun resolveLensFacing(cameraId: String): Int? {
        facingByCameraId[cameraId]?.let { return it }
        val manager = cameraManager ?: return null
        val facing = runCatching {
            manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.LENS_FACING)
        }.getOrNull()
        if (facing != null) {
            facingByCameraId[cameraId] = facing
        }
        return facing
    }

    private fun emitCameraStateIfChanged() {
        val frontActive = activeFrontIds.isNotEmpty()
        val backActive = activeBackIds.isNotEmpty()
        val initialWindow = (SystemClock.uptimeMillis() - startedAtMs) < INITIAL_SETTLE_MS

        if (frontActive != lastFrontActive) {
            lastFrontActive = frontActive
            if (!(initialWindow && !frontActive)) {
                onTrigger(TriggerEvent.FrontCameraActiveChanged(frontActive))
            }
        }
        if (backActive != lastBackActive) {
            lastBackActive = backActive
            if (!(initialWindow && !backActive)) {
                onTrigger(TriggerEvent.BackCameraActiveChanged(backActive))
            }
        }
    }

    companion object {
        private const val INITIAL_SETTLE_MS = 400L
    }
}
