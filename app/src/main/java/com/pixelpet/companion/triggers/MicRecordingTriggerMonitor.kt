package com.pixelpet.companion.triggers

import android.content.Context
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Which recordings count as "the user is talking into the phone" (pure Kotlin, testable): microphone, voice
 * recognition, voice messages, camcorder. Hotword detection (Bixby/„Hey Google“ always listening, hidden source
 * 1999) and anything unknown does not count, so the pet does not chatter all day.
 */
object MicRecordingFilter {
    // MediaRecorder.AudioSource values
    const val MIC = 1
    const val CAMCORDER = 5
    const val VOICE_RECOGNITION = 6
    const val VOICE_COMMUNICATION = 7
    const val UNPROCESSED = 9
    const val VOICE_PERFORMANCE = 10

    private val USER_SOURCES = setOf(MIC, CAMCORDER, VOICE_RECOGNITION, VOICE_COMMUNICATION, UNPROCESSED, VOICE_PERFORMANCE)

    fun isUserRecording(sources: Collection<Int>): Boolean = sources.any { it in USER_SOURCES }
}

/**
 * Dec. 2026 „Du hast Vorrang“: notices when another app records from the microphone (e.g. a WhatsApp voice
 * message) via [AudioManager.registerAudioRecordingCallback]. Only the audio source type is read – never audio,
 * never which app (the system anonymises other apps' recordings). No permission needed.
 */
class MicRecordingTriggerMonitor(
    context: Context,
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false
    private var lastActive = false

    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            publish(configs.orEmpty())
        }
    }

    fun start() {
        if (registered || audioManager == null) return
        registered = true
        runCatching { audioManager.registerAudioRecordingCallback(callback, handler) }
        runCatching { publish(audioManager.activeRecordingConfigurations) }
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { audioManager?.unregisterAudioRecordingCallback(callback) }
        if (lastActive) {
            lastActive = false
            onTrigger(TriggerEvent.MicRecordingChanged(false))
        }
    }

    private fun publish(configs: List<AudioRecordingConfiguration>) {
        val sources = configs.filter { cfg ->
            // Android 10+: a recording silenced by the system (e.g. app in background) is not „talking“.
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !cfg.isClientSilenced
        }.map { it.clientAudioSource }
        val active = MicRecordingFilter.isUserRecording(sources)
        if (active != lastActive) {
            lastActive = active
            onTrigger(TriggerEvent.MicRecordingChanged(active))
        }
    }
}
