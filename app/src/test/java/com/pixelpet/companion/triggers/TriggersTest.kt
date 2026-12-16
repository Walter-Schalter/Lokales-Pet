package com.pixelpet.companion.triggers

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggersTest {

    @Test
    fun scrollTrackerTriggersAt8ScrollsWithinWindowAndRespectsCooldown() {
        val tracker = ScrollTracker()
        var t = 1_000L

        // 7 scrolls should not trigger yet
        repeat(7) {
            assertFalse(tracker.recordScroll(t))
            t += 200L
        }

        // 8th scroll inside 4.5s window triggers doomscroll
        assertTrue(tracker.recordScroll(t))

        // Immediate follow-up burst within 15s cooldown does not trigger
        t += 500L
        repeat(10) {
            assertFalse(tracker.recordScroll(t))
            t += 150L
        }

        // After 15s cooldown passes, 8 scrolls trigger again
        t += 16_000L
        repeat(7) {
            assertFalse(tracker.recordScroll(t))
            t += 200L
        }
        assertTrue(tracker.recordScroll(t))
    }

    @Test
    fun notificationBurstTrackerSeparatesNormalAndBurstNotifications() {
        val tracker = NotificationBurstTracker()

        val first = tracker.onNotificationEvent(1_000L)
        assertTrue(first.shouldTrigger)
        assertFalse(first.isBurst)

        // Second inside cooldown suppressed
        val second = tracker.onNotificationEvent(2_500L)
        assertFalse(second.shouldTrigger)

        // Third inside 8s triggers overwhelmed burst
        val third = tracker.onNotificationEvent(4_000L)
        assertTrue(third.shouldTrigger)
        assertTrue(third.isBurst)
    }

    @Test
    fun shakeDetectorIgnoresStaticGravityAndDetectsBriskShakes() {
        val detector = ShakeDetector()
        // At rest (earth gravity along Y axis)
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1_000L))
        assertFalse(detector.onSample(0.2f, 9.75f, 0.1f, 1_200L))

        // Two brisk lateral spikes trigger shake
        assertFalse(detector.onSample(24f, 9.8f, 0f, 2_000L))
        assertTrue(detector.onSample(-24f, 9.8f, 0f, 2_250L))

        // Immediate cooldown suppresses repeat
        assertFalse(detector.onSample(25f, 9.8f, 0f, 2_500L))
    }

    @Test
    fun appCategoryClassifierReliablyIdentifiesBrowsersReadersAndVideo() {
        val readerPackages = listOf(
            "app.mihon",
            "eu.kanade.tachiyomi",
            "com.rajarsheechatterjee.LNReader",
            "com.android.chrome",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "com.brave.browser",
            "com.reddit.frontpage",
            "org.example.custom.manga.reader"
        )
        readerPackages.forEach { pkg ->
            assertEquals("Expected reader/browser for $pkg", AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify(pkg))
        }

        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.google.android.youtube"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.zhiliaoapp.musically"))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.android.settings"))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.pixelpet.companion"))
    }
}
