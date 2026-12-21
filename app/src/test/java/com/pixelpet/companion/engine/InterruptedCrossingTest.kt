package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

/** Audit point 7: keyboard or a reaction in the middle of a side/room change must not throw the pet back. */
class InterruptedCrossingTest {

    private val petSize = 108f
    private val holeL = 500f
    private val holeR = 580f
    private val now = longArrayOf(60_000L)

    private fun engine(): PetEngine {
        now[0] = 60_000L
        val e = PetEngine(
            clockMs = { now[0] },
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(11)),
            random = Random(11)
        )
        e.updateScreenBounds(
            PetScreenBounds(
                widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
                cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
            )
        )
        e.updateSettings(PetSettings(sizeDp = 36))
        return e
    }

    private fun keyboard(e: PetEngine) = e.updateAccessibilityWorld(
        "com.example.notes", AppCategory.GENERAL, KeyboardBounds(0, 1500, 1080, 2400), null, false, false, false
    )

    private fun reaction(e: PetEngine) = e.onTrigger(TriggerEvent.NotificationArrived(isBurst = false))

    /** Interrupts [plan] every 200 ms of its animation and compares the pet before and after. */
    private fun check(name: String, plan: ZoneCrossingPlan, interrupt: (PetEngine) -> Unit) {
        var at = 0L
        var interrupted = 0
        while (true) {
            val e = engine()
            e.executeQuickCommand(PetQuickCommand.TestZoneCrossing(plan))
            var snap = e.tick(now[0])
            while (snap.state != PetState.ZONE_CROSSING) {
                now[0] += 16L
                snap = e.tick(now[0])
                assertTrue("$name never starts", now[0] < 90_000L)
            }
            val end = now[0] + at
            while (now[0] < end && snap.state == PetState.ZONE_CROSSING) {
                now[0] += 16L
                snap = e.tick(now[0])
            }
            if (snap.state != PetState.ZONE_CROSSING) break
            interrupt(e)
            val after = e.currentSnapshot(now[0])
            val label = "$name after $at ms: ${snap.xPx} -> ${after.xPx} (${after.state})"
            assertNotEquals(label, PetState.ZONE_CROSSING, after.state)
            CameraSafety.assertOffHole(after)
            val body = snap.zoneOverlay.glowEyes?.xPx ?: (snap.xPx + petSize / 2f)
            val side = if (body < (holeL + holeR) / 2f) PetZone.HOME else PetZone.LOOKOUT
            assertEquals(label, side, e.activeZone())
            val besideHole = snap.xPx + petSize <= holeL - 12f || snap.xPx >= holeR + 12f
            // Beside the camera it stays put; half inside the hole it only steps out on its own side.
            assertTrue(label, abs(after.xPx - snap.xPx) <= if (besideHole) 8f else petSize + 40f + 12f)
            interrupted++
            at += 200L
        }
        assertTrue("$name was interrupted only $interrupted times", interrupted > 8)
    }

    private val animated = ZoneCrossingPlan.TEST_PLANS.filter { it.second.variant != ZoneCrossingVariant.PORTAL }

    @Test
    fun keyboardLeavesThePetWhereItIsInEveryVariant() = animated.forEach { (name, plan) -> check(name, plan, ::keyboard) }

    @Test
    fun reactionLeavesThePetWhereItIsInEveryVariant() = animated.forEach { (name, plan) -> check(name, plan, ::reaction) }

    @Test
    fun interruptedWalkToTheCameraIsFinishedOnFootInEveryVariant() {
        for ((name, plan) in ZoneCrossingPlan.TEST_PLANS) {
            val e = engine()
            // Stand far away from the camera first.
            e.updateSettings(PetSettings(sizeDp = 36, touchInteractionEnabled = true))
            e.onDragStarted()
            e.onDragMoved(230f, 0f)
            e.onDragEnded()
            e.executeQuickCommand(PetQuickCommand.TestZoneCrossing(plan))
            var last = e.tick(now[0])
            assertTrue("$name should have to walk", last.xPx < 330f)
            repeat(10) {
                now[0] += 16L
                last = e.tick(now[0])
            }
            reaction(e)
            // Until the animation starts there is no jump from frame to frame.
            var steps = 0
            while (last.state != PetState.ZONE_CROSSING && last.state != PetState.PORTAL_EVENT) {
                now[0] += 16L
                val snap = e.tick(now[0])
                assertTrue("$name jumps ${last.xPx} -> ${snap.xPx}", abs(snap.xPx - last.xPx) <= 12f)
                last = snap
                assertTrue("$name never starts", ++steps < 3_000)
            }
        }
    }

    @Test
    fun interruptedRoomDoorKeepsPositionAndTheRoomThatIsShown() {
        for (interrupt in listOf(::keyboard, ::reaction)) {
            var at = 0L
            val rooms = HashSet<PetRoom?>()
            while (true) {
                val e = engine()
                e.executeQuickCommand(PetQuickCommand.TestRoom(PetRoom.BEDROOM))
                var snap = e.tick(now[0])
                while (snap.state != PetState.ZONE_CROSSING) {
                    now[0] += 16L
                    snap = e.tick(now[0])
                    assertTrue(now[0] < 90_000L)
                }
                val end = now[0] + at
                while (now[0] < end && snap.state == PetState.ZONE_CROSSING) {
                    now[0] += 16L
                    snap = e.tick(now[0])
                }
                if (snap.state != PetState.ZONE_CROSSING) break
                interrupt(e)
                val after = e.currentSnapshot(now[0])
                assertEquals("$at ms", snap.zoneOverlay.room?.room, after.zoneOverlay.room?.room)
                assertTrue("$at ms: ${snap.xPx} -> ${after.xPx}", abs(after.xPx - snap.xPx) <= petSize * 0.65f)
                rooms += after.zoneOverlay.room?.room
                at += 200L
            }
            assertTrue("both rooms seen: $rooms", rooms.size == 2)
        }
    }
}
