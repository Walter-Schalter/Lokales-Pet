package com.pixelpet.companion.triggers

/**
 * Rough estimate of how many notification icons currently sit in the status bar, left of the camera.
 *
 * The accessibility service only sees notifications being posted, never removed, and reads nothing
 * but the posting package name. So an icon counts as "present" from its package's last post until
 * - the user opens that app (they have most likely seen it), or
 * - [ICON_LIFETIME_MS] passed without a new post from that package.
 * One app shows one icon, so packages are counted, not notifications.
 */
class NotificationIconEstimator(
    private val lifetimeMs: Long = ICON_LIFETIME_MS
) {
    private val lastPostedAtMs = LinkedHashMap<String, Long>()

    /** Returns true when the package's icon is new (was not already counted). */
    fun onNotificationPosted(packageName: String, nowMs: Long): Boolean {
        if (packageName.isBlank()) return false
        expire(nowMs)
        val isNew = !lastPostedAtMs.containsKey(packageName)
        lastPostedAtMs.remove(packageName)
        lastPostedAtMs[packageName] = nowMs
        return isNew
    }

    /** The user brought [packageName] to the foreground: its icon is considered read. */
    fun onAppOpened(packageName: String) {
        lastPostedAtMs.remove(packageName)
    }

    fun clear() {
        lastPostedAtMs.clear()
    }

    fun iconCount(nowMs: Long): Int {
        expire(nowMs)
        return lastPostedAtMs.size
    }

    /** Milliseconds until the next icon expires, or null without icons. */
    fun nextExpiryInMs(nowMs: Long): Long? {
        expire(nowMs)
        val oldest = lastPostedAtMs.values.minOrNull() ?: return null
        return (oldest + lifetimeMs - nowMs).coerceAtLeast(0L)
    }

    private fun expire(nowMs: Long) {
        val it = lastPostedAtMs.entries.iterator()
        while (it.hasNext()) {
            if (nowMs - it.next().value >= lifetimeMs) it.remove()
        }
    }

    companion object {
        const val ICON_LIFETIME_MS = 30L * 60_000L
    }
}
