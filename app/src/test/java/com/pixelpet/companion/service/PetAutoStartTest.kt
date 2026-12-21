package com.pixelpet.companion.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit point 2: back after reboot/update, but a pause or a stop by the user is respected. */
class PetAutoStartTest {

    private fun start(wanted: Boolean = true, paused: Boolean = false, running: Boolean = false, canShow: Boolean = true) =
        PetAutoStart.shouldStart(wanted, paused, running, canShow)

    @Test
    fun startsOnlyWhenItWasOnAndIsNotPaused() {
        assertTrue(start())
        assertFalse("paused by the user", start(paused = true))
        assertFalse("stopped or never started", start(wanted = false))
        assertFalse("already there", start(running = true))
        assertFalse("nowhere to draw yet", start(canShow = false))
    }
}
