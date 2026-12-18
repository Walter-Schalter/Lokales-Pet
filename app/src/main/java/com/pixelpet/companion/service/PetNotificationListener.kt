package com.pixelpet.companion.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.triggers.LiveChipKind
import com.pixelpet.companion.triggers.LiveChipTracker

/**
 * Optional (Benachrichtigungszugriff): tells exactly which live-chip notifications (running timer,
 * navigation) are present, so the pet comes back as soon as e.g. the navigation ends.
 * Reads only package name, the ongoing flag and the category of each notification, never its text.
 */
class PetNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        publish()
    }

    override fun onListenerDisconnected() {
        PetWorldState.updateLiveChipNotifications(null)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = publish()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val chips = HashMap<String, LiveChipKind>()
        for (sbn in active) {
            if (sbn.packageName == packageName) continue
            LiveChipTracker.classify(sbn.packageName, sbn.notification?.category, sbn.isOngoing)
                ?.let { chips[sbn.packageName] = it }
        }
        PetWorldState.updateLiveChipNotifications(chips)
    }
}
