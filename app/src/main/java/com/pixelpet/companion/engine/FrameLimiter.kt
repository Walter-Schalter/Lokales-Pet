package com.pixelpet.companion.engine

/**
 * Caps the vsync-driven render loop at 60 fps on 90/120/144 Hz displays: frames that come too early are skipped.
 * The interval is a little below 1/60 s so that vsync jitter never halves the rate on a 60 Hz display.
 */
class FrameLimiter(private val minIntervalNanos: Long = MIN_INTERVAL_NANOS) {
    private var lastFrameNanos = 0L
    private var started = false

    fun shouldRender(frameTimeNanos: Long): Boolean {
        val sinceLast = frameTimeNanos - lastFrameNanos
        if (started && sinceLast in 0L until minIntervalNanos) return false
        started = true
        lastFrameNanos = frameTimeNanos
        return true
    }

    companion object {
        const val MIN_INTERVAL_NANOS = 15_500_000L
    }
}
