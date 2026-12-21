package com.pixelpet.companion.triggers

/**
 * How many notification icons currently sit in the status bar, left of the camera.
 *
 * With notification access the real list of posting packages is used ([setExactPackages]); nothing but package
 * names is ever kept. Without it this is a rough estimate:
 * the accessibility service only sees notifications being posted, never removed, and reads nothing
 * but the posting package name. So an icon counts as "present" from its package's last post until
 * - the user opens that app (they have most likely seen it), or
 * - [ICON_LIFETIME_MS] passed without a new post from that package.
 *
 * One app shows one icon, so packages are counted, not notifications.
 */
class NotificationIconEstimator(
    private val lifetimeMs: Long = ICON_LIFETIME_MS
) {
    private val lastPostedAtMs = LinkedHashMap<String, Long>()
    private var exactPackages: Set<String>? = null
    private var seeded = false

    /** Packages that really show an icon right now, from the notification listener; null = no access. */
    fun setExactPackages(packages: Set<String>?, nowMs: Long) {
        if (exactPackages == null && packages == null) return
        exactPackages = packages
        if (packages == null) {
            seeded = false
            // Back to guessing: the icons known so far get a fresh lifetime.
            lastPostedAtMs.keys.toList().forEach { lastPostedAtMs[it] = nowMs }
            return
        }
        lastPostedAtMs.keys.retainAll(packages)
        // Icons that are already there are not "new" when their app updates the notification later. One that the
        // accessibility service has not reported yet still counts as new, see onNotificationPosted.
        if (!seeded) packages.forEach { lastPostedAtMs.putIfAbsent(it, nowMs) }
        seeded = true
    }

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
        if (exactPackages != null) return // the listener reports it as soon as the icon is really gone
        lastPostedAtMs.remove(packageName)
    }

    fun clear() {
        lastPostedAtMs.clear()
    }

    fun iconCount(nowMs: Long): Int {
        exactPackages?.let { return it.size }
        expire(nowMs)
        return lastPostedAtMs.size
    }

    /** Milliseconds until the next icon expires, or null without icons. */
    fun nextExpiryInMs(nowMs: Long): Long? {
        if (exactPackages != null) return null
        expire(nowMs)
        val oldest = lastPostedAtMs.values.minOrNull() ?: return null
        return (oldest + lifetimeMs - nowMs).coerceAtLeast(0L)
    }

    private fun expire(nowMs: Long) {
        if (exactPackages != null) return
        val it = lastPostedAtMs.entries.iterator()
        while (it.hasNext()) {
            if (nowMs - it.next().value >= lifetimeMs) it.remove()
        }
    }

    companion object {
        const val ICON_LIFETIME_MS = 30L * 60_000L
    }
}
