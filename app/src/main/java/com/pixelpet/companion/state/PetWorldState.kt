package com.pixelpet.companion.state

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Snapshot of observed UI / Accessibility state shared across services.
 * Strictly avoids storing any text content, URLs, or notification messages.
 */
data class AccessibilityWorldSnapshot(
    val activePackageName: String = "",
    val appCategory: AppCategory = AppCategory.GENERAL,
    val keyboardBounds: KeyboardBounds? = null,
    val focusedLedge: LedgeBounds? = null,
    val isPasswordFieldFocused: Boolean = false,
    val isFullscreenApp: Boolean = false,
    val isPortraitVideoApp: Boolean = false,
    /** Notification shade or quick settings pulled down (never on the lock screen). */
    val isShadeOpen: Boolean = false,
    val isAccessibilityConnected: Boolean = false
)

/**
 * Live state of the status-bar calibration (roadmap point 2): which line the user is editing and the
 * values being previewed, so the overlay can draw the colored guide lines before prefs round-trip.
 */
data class ZoneCalibrationState(
    val isDragging: Boolean = false,
    val activeLine: com.pixelpet.companion.engine.CalibrationLine? = null,
    val settings: PetSettings? = null,
    val lastInteractionUptimeMs: Long = 0L
)

/**
 * Neutral signal pulses emitted from AccessibilityService or sensors.
 */
sealed interface WorldSignal {
    data class TypingImpulse(val uptimeMs: Long) : WorldSignal
    data class ScrollImpulse(val uptimeMs: Long, val deltaYPx: Int = 0) : WorldSignal
    data class TypingRhythmPulse(val kind: com.pixelpet.companion.triggers.TypingRhythmKind) : WorldSignal
    /** [iconPackage] is the posting package when the notification leaves a status-bar icon (no toasts). */
    data class NotificationPulse(
        val uptimeMs: Long,
        val burstCount: Int,
        val iconPackage: String? = null,
        /** Set when the notification is an ongoing timer/navigation that shows a live chip. */
        val liveChipKind: com.pixelpet.companion.triggers.LiveChipKind? = null
    ) : WorldSignal
    data object ScreenshotPulse : WorldSignal
    data object MediaTrackPulse : WorldSignal
    data class ClipboardPulse(val isPaste: Boolean) : WorldSignal
    data object AlarmDismissedPulse : WorldSignal
    /** The clock app's alarm alert window just appeared (point 6: "Wecker sofort aus"). */
    data object AlarmAlertPulse : WorldSignal
}

/**
 * Process-wide reactive bridge between PetAccessibilityService, PetOverlayService,
 * PetTileService, and MainActivity.
 */
object PetWorldState {

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()
    val isServiceRunning: StateFlow<Boolean> get() = overlayRunning

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()
    val isPetPaused: StateFlow<Boolean> get() = paused

    private val _settings = MutableStateFlow(PetSettings())
    val settings: StateFlow<PetSettings> = _settings.asStateFlow()

    private val _accessibilityWorld = MutableStateFlow(AccessibilityWorldSnapshot())
    val accessibilityWorld: StateFlow<AccessibilityWorldSnapshot> = _accessibilityWorld.asStateFlow()

    private val _zoneCalibration = MutableStateFlow(ZoneCalibrationState())
    val zoneCalibration: StateFlow<ZoneCalibrationState> = _zoneCalibration.asStateFlow()

    private val _bluetoothAudioConnected = MutableStateFlow(false)
    val bluetoothAudioConnected: StateFlow<Boolean> = _bluetoothAudioConnected.asStateFlow()

    private val _signals = MutableSharedFlow<WorldSignal>(extraBufferCapacity = 64)
    val signals: SharedFlow<WorldSignal> = _signals.asSharedFlow()

    private val _liveStatus = MutableStateFlow(com.pixelpet.companion.engine.PetLiveStatus())
    val liveStatus: StateFlow<com.pixelpet.companion.engine.PetLiveStatus> = _liveStatus.asStateFlow()

    private val _quickCommands = MutableSharedFlow<com.pixelpet.companion.engine.PetQuickCommand>(
        extraBufferCapacity = 32
    )
    val quickCommands: SharedFlow<com.pixelpet.companion.engine.PetQuickCommand> =
        _quickCommands.asSharedFlow()

    private val _openActionBarRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val openActionBarRequests: SharedFlow<Unit> = _openActionBarRequests.asSharedFlow()

    private val _forgetRoutineRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val forgetRoutineRequests: SharedFlow<Unit> = _forgetRoutineRequests.asSharedFlow()

    fun requestForgetRoutine() {
        _forgetRoutineRequests.tryEmit(Unit)
    }

    fun setBluetoothAudioConnected(connected: Boolean) {
        _bluetoothAudioConnected.value = connected
    }

    /** Live-chip notifications from [com.pixelpet.companion.service.PetNotificationListener]; null = no access. */
    private val _liveChipNotifications =
        MutableStateFlow<Map<String, com.pixelpet.companion.triggers.LiveChipKind>?>(null)
    val liveChipNotifications: StateFlow<Map<String, com.pixelpet.companion.triggers.LiveChipKind>?> =
        _liveChipNotifications.asStateFlow()

    fun updateLiveChipNotifications(chips: Map<String, com.pixelpet.companion.triggers.LiveChipKind>?) {
        _liveChipNotifications.value = chips
    }

    /** Packages with a visible notification icon (names only, memory only); null = no notification access. */
    private val _notificationPackages = MutableStateFlow<Set<String>?>(null)
    val notificationPackages: StateFlow<Set<String>?> = _notificationPackages.asStateFlow()

    fun updateNotificationPackages(packages: Set<String>?) {
        _notificationPackages.value = packages
    }

    fun updateZoneCalibration(
        isDragging: Boolean,
        activeLine: com.pixelpet.companion.engine.CalibrationLine?,
        settings: PetSettings,
        uptimeMs: Long
    ) {
        _zoneCalibration.value = ZoneCalibrationState(
            isDragging = isDragging,
            activeLine = activeLine,
            settings = settings,
            lastInteractionUptimeMs = uptimeMs
        )
    }

    fun updateLiveStatus(status: com.pixelpet.companion.engine.PetLiveStatus) {
        _liveStatus.value = status
    }

    fun dispatchQuickCommand(command: com.pixelpet.companion.engine.PetQuickCommand) {
        _quickCommands.tryEmit(command)
    }

    fun requestOpenActionBar() {
        _openActionBarRequests.tryEmit(Unit)
    }

    fun setOverlayRunning(running: Boolean) {
        _overlayRunning.value = running
    }

    fun setPaused(paused: Boolean) {
        _paused.value = paused
    }

    fun togglePaused(): Boolean {
        val next = !_paused.value
        _paused.value = next
        return next
    }

    fun updateSettings(newSettings: PetSettings) {
        _settings.value = newSettings
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _accessibilityWorld.value = _accessibilityWorld.value.copy(
            isAccessibilityConnected = connected
        )
    }

    fun updateWindowInspection(
        activePackageName: String,
        appCategory: AppCategory,
        keyboardBounds: KeyboardBounds?,
        focusedLedge: LedgeBounds?,
        isPasswordFieldFocused: Boolean,
        isFullscreenApp: Boolean,
        isPortraitVideoApp: Boolean,
        isShadeOpen: Boolean
    ) {
        _accessibilityWorld.value = _accessibilityWorld.value.copy(
            activePackageName = activePackageName,
            appCategory = appCategory,
            keyboardBounds = keyboardBounds,
            focusedLedge = focusedLedge,
            isPasswordFieldFocused = isPasswordFieldFocused,
            isFullscreenApp = isFullscreenApp,
            isPortraitVideoApp = isPortraitVideoApp,
            isShadeOpen = isShadeOpen
        )
    }

    fun clearShadeOpen() {
        _accessibilityWorld.value = _accessibilityWorld.value.copy(isShadeOpen = false)
    }

    fun updatePasswordFocus(isPasswordFocused: Boolean) {
        _accessibilityWorld.value = _accessibilityWorld.value.copy(
            isPasswordFieldFocused = isPasswordFocused
        )
    }

    fun updateFocusedLedge(ledge: LedgeBounds?) {
        _accessibilityWorld.value = _accessibilityWorld.value.copy(
            focusedLedge = ledge
        )
    }

    fun recordTypingEvent(uptimeMs: Long) {
        _signals.tryEmit(WorldSignal.TypingImpulse(uptimeMs))
    }

    fun recordScrollEvent(uptimeMs: Long, deltaYPx: Int = 0) {
        _signals.tryEmit(WorldSignal.ScrollImpulse(uptimeMs, deltaYPx))
    }

    fun recordNotificationEvent(
        uptimeMs: Long,
        burstCount: Int = 1,
        iconPackage: String? = null,
        liveChipKind: com.pixelpet.companion.triggers.LiveChipKind? = null
    ) {
        _signals.tryEmit(WorldSignal.NotificationPulse(uptimeMs, burstCount, iconPackage, liveChipKind))
    }

    fun recordScreenshotEvent() {
        _signals.tryEmit(WorldSignal.ScreenshotPulse)
    }

    fun recordMediaTrackChangedEvent() {
        _signals.tryEmit(WorldSignal.MediaTrackPulse)
    }

    fun recordClipboardVisualEvent(isPaste: Boolean) {
        _signals.tryEmit(WorldSignal.ClipboardPulse(isPaste))
    }

    fun recordAlarmDismissedEvent() {
        _signals.tryEmit(WorldSignal.AlarmDismissedPulse)
    }

    fun recordAlarmAlertShownEvent() {
        _signals.tryEmit(WorldSignal.AlarmAlertPulse)
    }

    fun recordTypingRhythmEvent(kind: com.pixelpet.companion.triggers.TypingRhythmKind) {
        _signals.tryEmit(WorldSignal.TypingRhythmPulse(kind))
    }

    fun resetAccessibilityState() {
        _accessibilityWorld.value = AccessibilityWorldSnapshot(isAccessibilityConnected = false)
    }
}
