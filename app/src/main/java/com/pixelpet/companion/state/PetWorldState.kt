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

    private val _keyboardBounds = MutableStateFlow<KeyboardBounds?>(null)
    val keyboardBounds: StateFlow<KeyboardBounds?> = _keyboardBounds.asStateFlow()

    private val _isPasswordFieldFocused = MutableStateFlow(false)
    val isPasswordFieldFocused: StateFlow<Boolean> = _isPasswordFieldFocused.asStateFlow()

    private val _activeForegroundPackage = MutableStateFlow<String?>(null)
    val activeForegroundPackage: StateFlow<String?> = _activeForegroundPackage.asStateFlow()

    private val _settings = MutableStateFlow(PetSettings())
    val settings: StateFlow<PetSettings> = _settings.asStateFlow()

    private val _lastTypingEventUptimeMs = MutableStateFlow(0L)
    val lastTypingEventUptimeMs: StateFlow<Long> = _lastTypingEventUptimeMs.asStateFlow()

    private val _lastScrollEventUptimeMs = MutableStateFlow(0L)
    val lastScrollEventUptimeMs: StateFlow<Long> = _lastScrollEventUptimeMs.asStateFlow()

    private val _isSystemStatusBarHidden = MutableStateFlow(false)
    val isSystemStatusBarHidden: StateFlow<Boolean> = _isSystemStatusBarHidden.asStateFlow()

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
            _keyboardBounds.value = null
            _isPasswordFieldFocused.value = false
            _isSystemStatusBarHidden.value = false
        }
    }

    fun updateActiveLedge(ledge: LedgeBounds?) {
        val current = _activeLedge.value
        if (current == null && ledge == null) return
        if (current != null && current.isSimilarTo(ledge)) return
        _activeLedge.value = ledge
    }

    fun updateKeyboardBounds(bounds: KeyboardBounds?) {
        val current = _keyboardBounds.value
        if (current == null && bounds == null) return
        if (current != null && current.isSimilarTo(bounds)) return
        _keyboardBounds.value = bounds
    }

    fun setPasswordFieldFocused(focused: Boolean) {
        if (_isPasswordFieldFocused.value != focused) {
            _isPasswordFieldFocused.value = focused
        }
    }

    fun updateForegroundPackage(packageName: String?) {
        if (_activeForegroundPackage.value != packageName) {
            _activeForegroundPackage.value = packageName
        }
    }

    fun setSystemStatusBarHidden(hidden: Boolean) {
        if (_isSystemStatusBarHidden.value != hidden) {
            _isSystemStatusBarHidden.value = hidden
        }
    }

    fun updateSettings(settings: PetSettings) {
        val normalized = settings.normalized()
        if (_settings.value != normalized) {
            _settings.value = normalized
        }
    }

    fun notifyTypingActivity(uptimeMs: Long) {
        val next = maxOf(uptimeMs, _lastTypingEventUptimeMs.value + 1L)
        _lastTypingEventUptimeMs.value = next
    }

    fun notifyScrollActivity(uptimeMs: Long) {
        val next = maxOf(uptimeMs, _lastScrollEventUptimeMs.value + 1L)
        _lastScrollEventUptimeMs.value = next
    }

    fun resetOnServiceStop() {
        _isServiceRunning.value = false
        _isPetPaused.value = false
        _activeLedge.value = null
        _keyboardBounds.value = null
        _isPasswordFieldFocused.value = false
        _activeForegroundPackage.value = null
        _lastTypingEventUptimeMs.value = 0L
        _lastScrollEventUptimeMs.value = 0L
        _isSystemStatusBarHidden.value = false
    }
}
