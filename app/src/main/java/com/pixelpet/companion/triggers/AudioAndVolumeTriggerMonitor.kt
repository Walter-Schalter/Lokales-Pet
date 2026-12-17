package com.pixelpet.companion.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.pixelpet.companion.engine.CallAudioState

enum class VolumeSignal {
    RAPID_TAP,
    MAX_VOLUME
}

/**
 * Pure-Kotlin tracker for rapid volume key tapping (>= 3 within 1.2s) and 100% max-volume peak.
 */
class VolumeButtonTracker(
    private val rapidWindowMs: Long = DEFAULT_RAPID_WINDOW_MS,
    private val rapidMinCount: Int = DEFAULT_RAPID_MIN_COUNT,
    private val rapidCooldownMs: Long = DEFAULT_RAPID_COOLDOWN_MS,
    private val maxCooldownMs: Long = DEFAULT_MAX_COOLDOWN_MS
) {
    private val tapTimestamps = ArrayDeque<Long>(8)
    private var lastRapidTriggerMs: Long = Long.MIN_VALUE / 2
    private var lastMaxTriggerMs: Long = Long.MIN_VALUE / 2
    private var wasAtMax: Boolean = false

    fun onVolumeEvent(currentVol: Int, maxVol: Int, uptimeMs: Long): VolumeSignal? {
        if (maxVol > 0 && currentVol >= maxVol) {
            val hitMaxNow = !wasAtMax
            wasAtMax = true
            if (hitMaxNow && (uptimeMs - lastMaxTriggerMs) >= maxCooldownMs) {
                lastMaxTriggerMs = uptimeMs
                tapTimestamps.clear()
                return VolumeSignal.MAX_VOLUME
            }
        } else {
            wasAtMax = false
        }

        if (tapTimestamps.isEmpty() || (uptimeMs - tapTimestamps.last()) >= 30L) {
            tapTimestamps.addLast(uptimeMs)
        }
        while (tapTimestamps.isNotEmpty() && (uptimeMs - tapTimestamps.first()) > rapidWindowMs) {
            tapTimestamps.removeFirst()
        }

        if (tapTimestamps.size >= rapidMinCount && (uptimeMs - lastRapidTriggerMs) >= rapidCooldownMs) {
            lastRapidTriggerMs = uptimeMs
            tapTimestamps.clear()
            return VolumeSignal.RAPID_TAP
        }
        return null
    }

    fun reset() {
        tapTimestamps.clear()
        wasAtMax = false
    }

    companion object {
        const val DEFAULT_RAPID_WINDOW_MS = 1_200L
        const val DEFAULT_RAPID_MIN_COUNT = 3
        const val DEFAULT_RAPID_COOLDOWN_MS = 5_000L
        const val DEFAULT_MAX_COOLDOWN_MS = 20_000L
    }
}

/**
 * Event-driven music playback, track skip, volume button/max, call audio mode, and alarm-end monitor.
 * Shuts down callbacks immediately on screen-off to keep idle CPU at 0%.
 */
class AudioAndVolumeTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val volumeButtonTracker = VolumeButtonTracker()

    private var started = false
    private var lastMusicActive = false
    private var musicStartedAtMs = 0L
    private var lastMediaConfigHash = 0
    private var lastTrackSkipMs = Long.MIN_VALUE / 2
    private var lastHighVolumeTriggerMs = Long.MIN_VALUE / 2
    private var lastCallState: CallAudioState = CallAudioState.IDLE
    private var wasAlarmPlaying = false
    private var modeListenerRegistered = false

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_VOLUME_CHANGED) {
                val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                val streamVol = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                evaluateVolumeKeyPress(streamType, streamVol)
                evaluateAudioAndVolume(allowVolumeTrigger = true)
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            evaluateCallState()
            evaluateAlarmPlayback(configs)
            evaluateMediaConfigTrackChange(configs)
            mainHandler.removeCallbacks(delayedEvaluateRunnable)
            mainHandler.postDelayed(delayedEvaluateRunnable, PLAYBACK_SETTLE_DELAY_MS)
        }
    }

    private val modeChangedListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AudioManager.OnModeChangedListener { mode ->
            handleAudioMode(mode)
        }
    } else {
        null
    }

    private val delayedEvaluateRunnable = Runnable {
        evaluateCallState()
        evaluateAudioAndVolume(allowVolumeTrigger = true)
    }

    fun updateActive(shouldMonitor: Boolean) {
        if (shouldMonitor == started) return
        if (shouldMonitor) {
            start()
        } else {
            stop()
        }
    }

    fun pollCurrentState() {
        if (!started) return
        evaluateCallState()
        evaluateAudioAndVolume(allowVolumeTrigger = false)
    }

    private fun start() {
        started = true
        volumeButtonTracker.reset()
        val filter = IntentFilter(ACTION_VOLUME_CHANGED)
        ContextCompat.registerReceiver(
            appContext,
            volumeReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        audioManager?.registerAudioPlaybackCallback(playbackCallback, mainHandler)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = modeChangedListener
            if (listener is AudioManager.OnModeChangedListener) {
                modeListenerRegistered = runCatching {
                    audioManager?.addOnModeChangedListener(
                        ContextCompat.getMainExecutor(appContext),
                        listener
                    )
                    audioManager != null
                }.getOrDefault(false)
            }
        }
        evaluateCallState()
        val activeConfigs = runCatching { audioManager?.activePlaybackConfigurations }.getOrNull()
        wasAlarmPlaying = activeConfigs?.any {
            it.audioAttributes?.usage == AudioAttributes.USAGE_ALARM
        } == true
        evaluateAudioAndVolume(allowVolumeTrigger = false)
    }

    fun stop() {
        if (!started) return
        started = false
        mainHandler.removeCallbacks(delayedEvaluateRunnable)
        runCatching { appContext.unregisterReceiver(volumeReceiver) }
        runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
        if (modeListenerRegistered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = modeChangedListener
            if (listener is AudioManager.OnModeChangedListener) {
                modeListenerRegistered = false
                runCatching { audioManager?.removeOnModeChangedListener(listener) }
            }
        }
        volumeButtonTracker.reset()
        wasAlarmPlaying = false
        if (lastCallState != CallAudioState.IDLE) {
            lastCallState = CallAudioState.IDLE
            onTrigger(TriggerEvent.CallStateChanged(CallAudioState.IDLE))
        }
        if (lastMusicActive) {
            lastMusicActive = false
            onTrigger(TriggerEvent.MusicPlaybackChanged(false))
        }
    }

    private fun evaluateVolumeKeyPress(streamType: Int, reportedLevel: Int) {
        val manager = audioManager ?: return
        val maxVol = runCatching { manager.getStreamMaxVolume(streamType) }.getOrDefault(0)
        val curVol = if (reportedLevel >= 0) {
            reportedLevel
        } else {
            runCatching { manager.getStreamVolume(streamType) }.getOrDefault(0)
        }
        val now = SystemClock.uptimeMillis()
        when (volumeButtonTracker.onVolumeEvent(curVol, maxVol, now)) {
            VolumeSignal.MAX_VOLUME -> onTrigger(TriggerEvent.VolumeMaxReached)
            VolumeSignal.RAPID_TAP -> onTrigger(TriggerEvent.VolumeRapidTap)
            null -> Unit
        }
    }

    private fun evaluateCallState() {
        val manager = audioManager ?: return
        val mode = runCatching { manager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        handleAudioMode(mode)
    }

    private fun handleAudioMode(mode: Int) {
        val next = when (mode) {
            AudioManager.MODE_RINGTONE -> CallAudioState.RINGING
            AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> CallAudioState.IN_CALL
            else -> CallAudioState.IDLE
        }
        if (next != lastCallState) {
            lastCallState = next
            onTrigger(TriggerEvent.CallStateChanged(next))
        }
    }

    private fun evaluateAlarmPlayback(configs: List<AudioPlaybackConfiguration>?) {
        val alarmPlayingNow = configs.orEmpty().any {
            it.audioAttributes?.usage == AudioAttributes.USAGE_ALARM
        }
        if (wasAlarmPlaying && !alarmPlayingNow) {
            onTrigger(TriggerEvent.MorningAlarmDismissed)
        }
        wasAlarmPlaying = alarmPlayingNow
    }

    private fun evaluateMediaConfigTrackChange(configs: List<AudioPlaybackConfiguration>?) {
        if (!lastMusicActive) return
        val mediaHashes = configs.orEmpty()
            .filter {
                val usage = it.audioAttributes?.usage
                usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_UNKNOWN
            }
            .map { it.audioAttributes.hashCode() }
        val hash = mediaHashes.hashCode()
        val now = SystemClock.uptimeMillis()
        if (mediaHashes.isNotEmpty() &&
            lastMediaConfigHash != 0 &&
            hash != lastMediaConfigHash &&
            (now - musicStartedAtMs) >= TRACK_CHANGE_ARM_MS &&
            (now - lastTrackSkipMs) >= TRACK_SKIP_COOLDOWN_MS
        ) {
            lastTrackSkipMs = now
            onTrigger(TriggerEvent.MediaTrackChanged)
        }
        if (mediaHashes.isNotEmpty()) {
            lastMediaConfigHash = hash
        }
    }

    private fun evaluateAudioAndVolume(allowVolumeTrigger: Boolean) {
        val manager = audioManager ?: return
        val musicActive = runCatching { manager.isMusicActive }.getOrDefault(false)
        if (musicActive != lastMusicActive) {
            lastMusicActive = musicActive
            if (musicActive) {
                musicStartedAtMs = SystemClock.uptimeMillis()
            } else {
                lastMediaConfigHash = 0
            }
            onTrigger(TriggerEvent.MusicPlaybackChanged(musicActive))
        }

        if (allowVolumeTrigger && musicActive) {
            val currentVol = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val maxVol = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (maxVol > 0) {
                val ratio = currentVol.toFloat() / maxVol.toFloat()
                val now = SystemClock.uptimeMillis()
                if (ratio > HIGH_VOLUME_RATIO_THRESHOLD &&
                    now - lastHighVolumeTriggerMs >= HIGH_VOLUME_COOLDOWN_MS
                ) {
                    lastHighVolumeTriggerMs = now
                    onTrigger(TriggerEvent.HighVolumeDetected(ratio))
                }
            }
        }
    }

    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        private const val PLAYBACK_SETTLE_DELAY_MS = 250L
        const val HIGH_VOLUME_RATIO_THRESHOLD = 0.85f
        private const val HIGH_VOLUME_COOLDOWN_MS = 25_000L
        private const val TRACK_CHANGE_ARM_MS = 2_500L
        private const val TRACK_SKIP_COOLDOWN_MS = 4_500L
    }
}
