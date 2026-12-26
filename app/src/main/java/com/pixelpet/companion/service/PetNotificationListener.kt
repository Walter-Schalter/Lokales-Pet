package com.pixelpet.companion.service

import android.app.Notification
import android.app.NotificationManager
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.triggers.LiveChipKind
import com.pixelpet.companion.triggers.LiveChipTracker

/**
 * Optional (Benachrichtigungszugriff): tells which apps currently show a notification icon, so the pet only makes
 * room for icons that are really there, and exactly which live-chip notifications (running timer,
 * navigation, playing media player) are present, so the pet comes back as soon as e.g. the navigation ends.
 * Reads only package name, the ongoing flag, category, importance and the media session (playing or not) of each
 * notification, never its text or the track;
 * nothing is stored.
 */
class PetNotificationListener : NotificationListenerService() {

    private val players = HashMap<MediaSession.Token, Player>()

    override fun onListenerConnected() {
        publish()
    }

    override fun onListenerDisconnected() {
        players.values.forEach { it.release() }
        players.clear()
        PetWorldState.updateLiveChipNotifications(null)
        PetWorldState.updateNotificationPackages(null)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = publish()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val chips = HashMap<String, LiveChipKind>()
        val iconPackages = HashSet<String>()
        val minImportance = lowestImportanceWithIcon()
        val rankings = runCatching { currentRanking }.getOrNull()
        val ranking = Ranking()
        val tokens = HashSet<MediaSession.Token>()
        for (sbn in active) {
            if (sbn.packageName == packageName) continue
            val chip = LiveChipTracker.classify(sbn.packageName, sbn.notification?.category, sbn.isOngoing)
            if (chip != null) {
                chips[sbn.packageName] = chip // shown as a chip instead of an icon
                continue
            }
            mediaToken(sbn)?.let { token ->
                tokens += token
                if (players.getOrPut(token) { Player(token) }.playing) chips.putIfAbsent(sbn.packageName, LiveChipKind.MUSIC)
            }
            val hasRanking = rankings?.getRanking(sbn.key, ranking) == true
            if (!hasRanking || ranking.importance >= minImportance) iconPackages += sbn.packageName
        }
        (players.keys - tokens).forEach { players.remove(it)?.release() }
        PetWorldState.updateLiveChipNotifications(chips)
        PetWorldState.updateNotificationPackages(iconPackages)
    }

    @Suppress("DEPRECATION")
    private fun mediaToken(sbn: StatusBarNotification): MediaSession.Token? = runCatching {
        sbn.notification?.extras?.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
    }.getOrNull()

    /** Follows one player: a paused one keeps its notification, so the notification alone is not enough. */
    private inner class Player(token: MediaSession.Token) : MediaController.Callback() {
        private val controller = MediaController(this@PetNotificationListener, token)
        var playing = false
            private set

        init {
            controller.registerCallback(this, Handler(Looper.getMainLooper()))
            playing = isPlaying(controller.playbackState)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) = update(isPlaying(state))

        override fun onSessionDestroyed() = update(false)

        fun release() = controller.unregisterCallback(this)

        private fun update(now: Boolean) {
            if (now == playing) return // position updates arrive here too
            playing = now
            publish()
        }

        private fun isPlaying(state: PlaybackState?): Boolean = when (state?.state) {
            null, PlaybackState.STATE_NONE, PlaybackState.STATE_STOPPED,
            PlaybackState.STATE_PAUSED, PlaybackState.STATE_ERROR -> false
            else -> true
        }
    }

    /** "Minimised" notifications never show an icon; silent ones only if the user has not hidden them. */
    private fun lowestImportanceWithIcon(): Int {
        val silentHidden = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
            getSystemService(NotificationManager::class.java).shouldHideSilentStatusBarIcons()
        }.getOrDefault(false)
        return if (silentHidden) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
    }
}
