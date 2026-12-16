package com.pixelpet.companion.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * Event-driven music playback & loud-volume (>85%) monitor.
 * Shuts down callbacks immediately on screen-off to keep idle CPU at 0%.
 */
class AudioAndVolumeTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var started = false
    private var lastMusicActive = false
    private var lastHighVolumeTriggerMs = Long.MIN_VALUE / 2

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_VOLUME_CHANGED) {
                evaluateAudioAndVolume(allowVolumeTrigger = true)
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            mainHandler.removeCallbacks(delayedEvaluateRunnable)
            mainHandler.postDelayed(delayedEvaluateRunnable, PLAYBACK_SETTLE_DELAY_MS)
        }
    }

    private val delayedEvaluateRunnable = Runnable {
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
        evaluateAudioAndVolume(allowVolumeTrigger = false)
    }

    private fun start() {
        started = true
        val filter = IntentFilter(ACTION_VOLUME_CHANGED)
        ContextCompat.registerReceiver(
            appContext,
            volumeReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        audioManager?.registerAudioPlaybackCallback(playbackCallback, mainHandler)
        evaluateAudioAndVolume(allowVolumeTrigger = false)
    }

    fun stop() {
        if (!started) return
        started = false
        mainHandler.removeCallbacks(delayedEvaluateRunnable)
        runCatching { appContext.unregisterReceiver(volumeReceiver) }
        runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
        if (lastMusicActive) {
            lastMusicActive = false
            onTrigger(TriggerEvent.MusicPlaybackChanged(false))
        }
    }

    private fun evaluateAudioAndVolume(allowVolumeTrigger: Boolean) {
        val manager = audioManager ?: return
        val musicActive = runCatching { manager.isMusicActive }.getOrDefault(false)
        if (musicActive != lastMusicActive) {
            lastMusicActive = musicActive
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
        private const val PLAYBACK_SETTLE_DELAY_MS = 250L
        const val HIGH_VOLUME_RATIO_THRESHOLD = 0.85f
        private const val HIGH_VOLUME_COOLDOWN_MS = 25_000L
    }
}
