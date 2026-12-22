package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.SeasonalBehaviors
import com.pixelpet.companion.sprites.RoomSprites
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.SeasonAndHolidayResolver
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/** Idea 1: Christmas tree in the living room and fireworks at midnight, purely by date. */
class ChristmasAndNewYearTest {

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private class World(var at: LocalDateTime) { var now = 60_000L }

    private fun engine(w: World) = PetEngine(
        clockMs = { w.now },
        timeOfDayProvider = { w.at.hour to w.at.minute },
        dateProvider = { w.at.toLocalDate() },
        director = BehaviorDirector(Random(5)),
        random = Random(5)
    ).apply {
        updateScreenBounds(screen)
        updateSettings(PetSettings(sizeDp = 36))
    }

    private fun PetEngine.run(w: World, ms: Long, step: Long = 50L): List<PetRenderSnapshot> =
        (0 until ms / step).map { w.now += step; tick(w.now) }

    private fun PetEngine.password(focused: Boolean) = updateAccessibilityWorld(
        packageName = "com.example.app", category = AppCategory.GENERAL, keyboard = null, ledge = null,
        passwordFocused = focused, fullscreenApp = false, portraitVideoApp = false
    )

    @Test
    fun treeSeasonAndFireworksWindow() {
        fun tree(y: Int, m: Int, d: Int) = SeasonAndHolidayResolver.isChristmasTreeSeason(LocalDate.of(y, m, d))
        assertFalse(tree(2026, 11, 30))
        assertTrue(tree(2026, 12, 1))
        assertTrue(tree(2027, 1, 6))
        assertFalse(tree(2027, 1, 7))
        val eve = LocalDate.of(2026, 12, 31)
        val newYear = LocalDate.of(2027, 1, 1)
        assertFalse(SeasonAndHolidayResolver.isNewYearFireworksTime(eve, 23, 59))
        assertFalse(SeasonAndHolidayResolver.isNewYearFireworksTime(eve, 0, 0))
        assertTrue(SeasonAndHolidayResolver.isNewYearFireworksTime(newYear, 0, 0))
        assertFalse(SeasonAndHolidayResolver.isNewYearFireworksTime(newYear, 0, 5))
        assertEquals(29 * 60_000L, SeasonAndHolidayResolver.newYearWakeDelayMs(eve, 23, 30))
        assertEquals(1_000L, SeasonAndHolidayResolver.newYearWakeDelayMs(eve, 23, 59))
        assertNull(SeasonAndHolidayResolver.newYearWakeDelayMs(newYear, 0, 0))
    }

    @Test
    fun treeNeverMovesOrReplacesFurniture() {
        val unit = 4.5f
        for (width in listOf(300f, 380f, 420f, 488f, 700f)) for (limit in listOf(0f, 60f, 150f)) {
            val plain = RoomLayout.place(PetRoom.LIVING, 0f, width, limit, unit)
            val withTree = RoomLayout.withChristmasTree(plain, limit)
            assertEquals(plain.pieces, withTree.pieces.filter { it.piece != RoomFurniture.CHRISTMAS_TREE })
            withTree.pieces.firstOrNull { it.piece == RoomFurniture.CHRISTMAS_TREE }?.let { assertTrue(it.x >= limit) }
        }
        val usual = RoomLayout.withChristmasTree(RoomLayout.place(PetRoom.LIVING, 0f, 488f, 0f, unit), 0f)
        assertEquals("behind everything", RoomFurniture.CHRISTMAS_TREE, usual.pieces.first().piece)
        val rows = RoomSprites.rows(RoomFurniture.CHRISTMAS_TREE, 0)
        RoomSprites.TREE_LIGHTS.forEach { assertEquals("light sits on a branch", 'L', rows[rows.size - 1 - it.dyFromFloor][it.dx]) }
    }

    @Test
    fun treeStandsInTheLivingRoomOnlyInSeasonAndTheGiftIsUnwrappedNextToIt() {
        val w = World(LocalDateTime.of(2026, 12, 25, 15, 0))
        val e = engine(w)
        e.run(w, 1_000L)
        fun trees(s: PetRenderSnapshot) = s.zoneOverlay.room!!.furniture.filter { it.piece == RoomFurniture.CHRISTMAS_TREE }
        e.executeQuickCommand(PetQuickCommand.TestSeat(SeasonalBehaviors.CHRISTMAS_TREE_GIFT))
        val snap = e.run(w, 15_000L).first {
            it.activeBehaviorId == SeasonalBehaviors.CHRISTMAS_TREE_GIFT && it.appearance.prop == PetProp.CHRISTMAS_GIFT
        }
        assertEquals(PetRoom.LIVING, snap.zoneOverlay.room!!.room)
        val tree = trees(snap).single()
        assertTrue(tree.inUse)
        assertEquals(PetDirection.LEFT, snap.direction)
        assertTrue("next to the tree, not in front of it", snap.xPx > tree.x + 9 * snap.zoneOverlay.room!!.unit)
        w.at = LocalDateTime.of(2027, 1, 7, 15, 0)
        assertTrue(trees(e.tick(w.now)).isEmpty())
    }

    @Test
    fun neverBothTreesAtOnce() {
        for (seed in 1..12) {
            val w = World(LocalDateTime.of(2026, 12, 25, 15, 0))
            val e = engine(w)
            e.run(w, 500L)
            repeat(20) {
                e.executeQuickCommand(PetQuickCommand.SkipNextActivity)
                e.run(w, 4_000L + seed * 100L, 100L).forEach { s ->
                    val big = s.zoneOverlay.room?.furniture.orEmpty().any { it.piece == RoomFurniture.CHRISTMAS_TREE }
                    assertFalse(big && s.appearance.prop == PetProp.MINI_TREE)
                }
            }
        }
    }

    @Test
    fun fireworksWakeTheSleepingPetOnceAtMidnightAndEnd() {
        val w = World(LocalDateTime.of(2026, 12, 31, 23, 58))
        val e = engine(w)
        e.run(w, 500L)
        e.executeQuickCommand(PetQuickCommand.ToggleNap)
        val nap = e.run(w, 20_000L).last()
        assertEquals(PetState.NAP_SLEEPING, nap.state)
        assertNull(nap.zoneOverlay.fireworks)
        assertTrue(e.recommendedWakeDelayMs(w.now)!! <= 60_000L)
        w.at = w.at.plusMinutes(1)
        assertTrue(e.recommendedWakeDelayMs(w.now)!! <= 1_000L)

        w.at = w.at.plusMinutes(1)
        val show = e.run(w, FireworkShow.DURATION_MS - 100L)
        show.forEach {
            assertNotNull(it.zoneOverlay.fireworks)
            assertTrue("loop runs", it.loopMode != LoopMode.STOPPED_0_FPS)
        }
        val rockets = show.flatMap { it.zoneOverlay.fireworks!! }
        assertTrue(rockets.any { it.burst > 0f })
        rockets.forEach {
            assertTrue("never over the camera", it.xPx + it.radiusPx <= 500f || it.xPx - it.radiusPx >= 580f)
            assertTrue("inside the status bar", it.burst == 0f || it.yPx - it.radiusPx >= -0.5f)
        }
        val after = e.run(w, 1_000L)
        assertNull(after.last().zoneOverlay.fireworks)
        assertEquals("the voluntary nap goes on and rests", LoopMode.STOPPED_0_FPS, after.last().loopMode)
        assertTrue("only once", e.run(w, 20_000L).all { it.zoneOverlay.fireworks == null })
    }

    @Test
    fun petWavesItsSparkler() {
        val w = World(LocalDateTime.of(2026, 12, 31, 23, 59))
        val e = engine(w)
        e.run(w, 2_000L)
        w.at = w.at.plusMinutes(1)
        val night = e.run(w, 45_000L)
        val show = night.filter { it.zoneOverlay.fireworks != null }
        assertTrue(show.any { it.activeBehaviorId == SeasonalBehaviors.NEW_YEAR_SPARKLER })
        assertTrue("watches from the balcony", show.all { it.zoneOverlay.balcony != null })
        assertTrue("looks up", show.any { it.activeBehaviorId == com.pixelpet.companion.behaviors.BalconyBehaviors.WATCH_SKY })
        assertEquals("then goes back in", PetZone.HOME, e.run(w, 30_000L).let { e.activeZone() })
    }

    @Test
    fun noFireworksWhenTheScreenIsOffOrThePetIsHidden() {
        val w = World(LocalDateTime.of(2026, 12, 31, 23, 59))
        val e = engine(w)
        e.run(w, 500L)
        e.onTrigger(TriggerEvent.ScreenPowerChanged(isScreenOn = false))
        w.at = w.at.plusMinutes(1)
        e.run(w, 1_000L).forEach { assertNull(it.zoneOverlay.fireworks); assertEquals(LoopMode.STOPPED_0_FPS, it.loopMode) }
        e.onTrigger(TriggerEvent.ScreenPowerChanged(isScreenOn = true))
        e.password(true)
        assertTrue("password field", e.run(w, 1_000L).all { it.zoneOverlay.fireworks == null })
        e.password(false)
        assertTrue("catches up within the first minutes", e.run(w, 25_000L).any { it.zoneOverlay.fireworks != null })
    }

    @Test
    fun withoutRoomForABalconyTheShowIsWhereThePetIs() {
        val w = World(LocalDateTime.of(2026, 12, 31, 23, 59))
        val e = engine(w)
        e.updateSettings(PetSettings(sizeDp = 36, rightZoneEndPercent = 0.55f))
        e.run(w, 2_000L)
        w.at = w.at.plusMinutes(1)
        val show = e.run(w, 3_000L)
        assertTrue(show.any { it.zoneOverlay.fireworks != null })
        assertTrue(show.all { it.zoneOverlay.balcony == null })
    }
}
