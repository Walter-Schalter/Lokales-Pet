package com.pixelpet.companion.service

import android.app.NotificationManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.triggers.LiveChipKind
import com.pixelpet.companion.triggers.LiveChipTracker

/**
 * Optional (Benachrichtigungszugriff): tells which apps currently show a notification icon, so the pet only makes
 * room for icons that are really there, and exactly which live-chip notifications (running timer,
 * navigation) are present, so the pet comes back as soon as e.g. the navigation ends.
 * Reads only package name, the ongoing flag, category and importance of each notification, never its text;
 * nothing is stored.
 */
class PetNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        publish()
    }

    override fun onListenerDisconnected() {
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
        for (sbn in active) {
            if (sbn.packageName == packageName) continue
            val chip = LiveChipTracker.classify(sbn.packageName, sbn.notification?.category, sbn.isOngoing)
            if (chip != null) {
                chips[sbn.packageName] = chip // shown as a chip instead of an icon
                continue
            }
            val hasRanking = rankings?.getRanking(sbn.key, ranking) == true
            if (!hasRanking || ranking.importance >= minImportance) iconPackages += sbn.packageName
        }
        PetWorldState.updateLiveChipNotifications(chips)
        PetWorldState.updateNotificationPackages(iconPackages)
    }

    /** "Minimised" notifications never show an icon; silent ones only if the user has not hidden them. */
    private fun lowestImportanceWithIcon(): Int {
        val silentHidden = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
            getSystemService(NotificationManager::class.java).shouldHideSilentStatusBarIcons()
        }.getOrDefault(false)
        return if (silentHidden) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
    }
}
