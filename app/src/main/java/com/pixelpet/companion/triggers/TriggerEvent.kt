package com.pixelpet.companion.triggers

/**
 * Neutral trigger signals sent from decoupled system/UI monitors into BehaviorDirector / PetEngine.
 */
sealed interface TriggerEvent {
    data object UnlockPresent : TriggerEvent
    data class NotificationArrived(val isBurst: Boolean) : TriggerEvent
    data class MusicPlaybackChanged(val isPlaying: Boolean) : TriggerEvent
    data class HighVolumeDetected(val volumeRatio: Float) : TriggerEvent
    data object PowerConnected : TriggerEvent
    data class BatteryLevelChanged(val percent: Int, val isCharging: Boolean) : TriggerEvent
    data object ShakeDetected : TriggerEvent
    data object DoomscrollDetected : TriggerEvent
    data object TypingImpulse : TriggerEvent
    data object ScrollActivity : TriggerEvent
    data class ScreenPowerChanged(val isScreenOn: Boolean) : TriggerEvent
}
