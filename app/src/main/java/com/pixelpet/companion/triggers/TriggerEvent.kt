package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.CallAudioState
import com.pixelpet.companion.engine.TiltDirection
import com.pixelpet.companion.engine.WeatherCondition

/**
 * Neutral trigger signals sent from decoupled system/hardware/sensor monitors
 * into BehaviorDirector / PetEngine.
 */
sealed interface TriggerEvent {
    data object UnlockPresent : TriggerEvent
    data object ReunionUnlock : TriggerEvent
    data class NotificationArrived(val isBurst: Boolean) : TriggerEvent

    /** A notification icon from [packageName] appeared in the status bar (package name only). */
    data class NotificationIconPosted(val packageName: String) : TriggerEvent
    /** An ongoing timer/navigation notification from [packageName]: a live chip sits left in the status bar. */
    data class LiveChipNotification(val packageName: String, val kind: LiveChipKind) : TriggerEvent
    data class MusicPlaybackChanged(val isPlaying: Boolean) : TriggerEvent
    data class HighVolumeDetected(val volumeRatio: Float) : TriggerEvent
    data object PowerConnected : TriggerEvent
    data class BatteryLevelChanged(
        val percent: Int,
        val isCharging: Boolean,
        val isFastCharging: Boolean = false
    ) : TriggerEvent
    data object BatteryFullReached : TriggerEvent
    data object ShakeDetected : TriggerEvent
    data class TiltDetected(val direction: TiltDirection) : TriggerEvent
    data class TiltGravityUpdate(val normalizedX: Float) : TriggerEvent
    data object GentleRockDetected : TriggerEvent
    data object DoomscrollDetected : TriggerEvent
    data object TypingImpulse : TriggerEvent
    /** Some app records from the microphone (voice message, voice search …); nothing is listened to. */
    data class MicRecordingChanged(val active: Boolean) : TriggerEvent
    data object ScrollActivity : TriggerEvent
    data class ScreenPowerChanged(val isScreenOn: Boolean) : TriggerEvent
    data class FrontCameraActiveChanged(val active: Boolean) : TriggerEvent
    data class BackCameraActiveChanged(val active: Boolean) : TriggerEvent
    data class TorchChanged(val enabled: Boolean) : TriggerEvent
    data object BluetoothAudioConnected : TriggerEvent
    data class BluetoothAudioStateChanged(val connected: Boolean, val changedNow: Boolean = true) : TriggerEvent
    data class AirplaneModeChanged(val enabled: Boolean) : TriggerEvent
    data class ConnectivityChanged(val isOffline: Boolean) : TriggerEvent
    data class QuietModeChanged(val isQuiet: Boolean, val triggeredNow: Boolean) : TriggerEvent
    data class SPenStateChanged(val isOut: Boolean, val changedNow: Boolean = true) : TriggerEvent
    data object DeviceMotionDetected : TriggerEvent
    data class WeatherChanged(val condition: WeatherCondition) : TriggerEvent
    data object LightShadowStart : TriggerEvent
    data object LightPeekabooReveal : TriggerEvent
    data object LightDarkExplore : TriggerEvent
    data object LightBrightSun : TriggerEvent
    data object ScreenshotTaken : TriggerEvent
    data class CallStateChanged(val state: CallAudioState) : TriggerEvent
    data object VolumeRapidTap : TriggerEvent
    data object VolumeMaxReached : TriggerEvent
    data object MediaTrackChanged : TriggerEvent
    data class ClipboardVisualAction(val isPaste: Boolean) : TriggerEvent
    data object MorningAlarmDismissed : TriggerEvent
    /** Alarm alert window appeared (only used to time how fast it is switched off). */
    data object AlarmAlertShown : TriggerEvent
    data class DeviceTemperatureChanged(
        val state: com.pixelpet.companion.engine.DeviceThermalState,
        val temperatureCelsius: Float,
        val react: Boolean
    ) : TriggerEvent
    data class TypingRhythmDetected(val kind: TypingRhythmKind) : TriggerEvent
    data object SteadyScrollRead : TriggerEvent
    data object FastFlingScroll : TriggerEvent
}
