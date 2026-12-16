package com.pixelpet.companion.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet

/**
 * Process-wide reactive bridge between [PetOverlayService], [PetAccessibilityService],
 * [PetTileService], and [com.pixelpet.companion.ui.MainActivity].
 */
object PetWorldState {

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isPetPaused = MutableStateFlow(false)
    val isPetPaused: StateFlow<Boolean> = _isPetPaused.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _activeLedge = MutableStateFlow<LedgeBounds?>(null)
    val activeLedge: StateFlow<LedgeBounds?> = _activeLedge.asStateFlow()

    // Phase 2 hook: allows PetEngine mood / context triggers per active foreground app.
    private val _activeForegroundPackage = MutableStateFlow<String?>(null)
    val activeForegroundPackage: StateFlow<String?> = _activeForegroundPackage.asStateFlow()

    private val _settings = MutableStateFlow(PetSettings())
    val settings: StateFlow<PetSettings> = _settings.asStateFlow()

    private val _lastTypingEventUptimeMs = MutableStateFlow(0L)
    val lastTypingEventUptimeMs: StateFlow<Long> = _lastTypingEventUptimeMs.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun setPaused(paused: Boolean) {
        _isPetPaused.value = paused
    }

    fun togglePaused(): Boolean {
        return _isPetPaused.updateAndGet { !it }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
        if (!connected) {
            _activeLedge.value = null
        }
    }

    fun updateActiveLedge(ledge: LedgeBounds?) {
        val current = _activeLedge.value
        if (current == null && ledge == null) return
        if (current != null && current.isSimilarTo(ledge)) return
        _activeLedge.value = ledge
    }

    fun updateForegroundPackage(packageName: String?) {
        if (_activeForegroundPackage.value != packageName) {
            _activeForegroundPackage.value = packageName
        }
    }

    fun updateSettings(settings: PetSettings) {
        val clamped = PetSettings(
            sizeDp = settings.clampedSizeDp,
            opacityPercent = settings.clampedOpacityPercent,
            autoGhostEnabled = settings.autoGhostEnabled,
            parkMode = settings.parkMode,
        )
        if (_settings.value != clamped) {
            _settings.value = clamped
        }
    }

    fun notifyTypingActivity(uptimeMs: Long) {
        val next = maxOf(uptimeMs, _lastTypingEventUptimeMs.value + 1L)
        _lastTypingEventUptimeMs.value = next
    }

    fun resetOnServiceStop() {
        _isServiceRunning.value = false
        _isPetPaused.value = false
        _activeLedge.value = null
        _activeForegroundPackage.value = null
        _lastTypingEventUptimeMs.value = 0L
    }
}
