package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BalconyBehaviors
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Idea 10: the balcony right of the camera – only there while the pet is out, never over the camera or the icons. */
class BalconyTest {

    // S25-Ultra-like (411 dp wide), camera in the middle.
    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2340, density = 2.625f, safeTopPx = 95, safeBottomPx = 126,
        cameraCutoutLeftPx = 505, cameraCutoutRightPx = 575, cameraCutoutBottomPx = 95, hasCameraCutout = true
    )

    private class Rig(
        val screen: PetScreenBounds,
        settings: PetSettings,
        var time: Pair<Int, Int>,
        var date: LocalDate = LocalDate.of(2026, 5, 12),
        seed: Int = 7,
    ) {
        var now = 60_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { time },
            dateProvider = { date },
            director = BehaviorDirector(Random(seed)),
            random = Random(seed)
        ).also {
            it.updateScreenBounds(screen)
            it.updateSettings(settings)
        }
        private val holeRight = screen.cameraCutoutRightPx
        private val iconsAt = screen.widthPx * settings.rightZoneEndPercent

        fun tick(stepMs: Long = 16L): PetRenderSnapshot {
            now += stepMs
            val snap = engine.tick(now)
            snap.zoneOverlay.balcony?.let { b ->
                assertEquals(PetRoom.BALCONY, b.room)
                assertTrue("sky over the camera", b.stripLeft >= holeRight && b.stripRight <= iconsAt + 0.5f)
                b.furniture.forEach {
                    assertTrue("${it.piece} over the camera", it.x >= holeRight)
                    assertTrue("${it.piece} over the status icons", it.x + it.widthUnits * b.unit <= iconsAt + 0.5f)
                }
            }
            CameraSafety.assertOffHole(snap, engine.statusBarFloorY() - 8.25f, 505f, 575f, 95f)
            return snap
        }

        /** Runs until [done]; fails after [maxMs]. */
        fun until(what: String, maxMs: Long, stepMs: Long = 16L, done: (PetRenderSnapshot) -> Boolean): PetRenderSnapshot {
            val end = now + maxMs
            while (now < end) tick(stepMs).let { if (done(it)) return it }
            throw AssertionError("$what: not within $maxMs ms, last ${engine.currentSnapshot(now).activeBehaviorId}")
        }
    }

    private fun rig(settings: PetSettings = PetSettings(sizeDp = 35), time: Pair<Int, Int> = 15 to 30, seed: Int = 7) =
        Rig(screen, settings, time, seed = seed)

    private fun PetRenderSnapshot.balcony() = zoneOverlay.balcony

    @Test
    fun layoutFitsTheStripFromFullBalconyToNone() {
        val unit = 4f
        fun pieces(units: Int) = BalconyLayout.place(100f, 100f + units * unit, unit)?.pieces?.map { it.piece }
        assertNull("too narrow", pieces(28))
        assertEquals("little space: only the railing", listOf(RoomFurniture.RAILING), pieces(34))
        assertEquals(listOf(RoomFurniture.RAILING, RoomFurniture.PALM), pieces(48))
        assertEquals(setOf(RoomFurniture.RAILING, RoomFurniture.PALM, RoomFurniture.DECKCHAIR), pieces(60)!!.toSet())
        assertEquals("all balcony furniture", RoomFurniture.of(PetRoom.BALCONY).toSet(), pieces(80)!!.toSet())
        for (units in 30..140) {
            val p = BalconyLayout.place(100f, 100f + units * unit, unit, maxHeightPx = 110f)!!
            assertTrue(p.unit * RoomCompositions.MAX_HEIGHT_UNITS <= 110f + 0.01f)
            p.pieces.forEach { assertTrue("$units ${it.piece}", it.x >= 100f && it.right <= 100f + units * unit + 0.01f) }
            assertEquals("ends with a bar", 1, p.pieces.first().widthUnits % 4)
        }
    }

    @Test
    fun balconyGrowsWhenThePetIsOutAndIsGoneBeforeItIsHome() {
        val r = rig()
        assertNull(r.tick().balcony())
        r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        val first = r.until("balcony appears", 30_000L) { it.balcony() != null }
        assertEquals(PetZone.LOOKOUT, r.engine.activeZone())
        assertTrue("grows out of the floor", first.balcony()!!.appear < 1f)
        assertEquals("smoothly", LoopMode.MOVING_60_FPS, first.loopMode)
        r.until("complete", 1_000L) { it.balcony()?.appear == 1f }
        repeat(600) { assertNotNull("stays while the music plays", r.tick(100L).balcony()) }

        r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))
        r.until("goes home", 60_000L) { s ->
            if (r.engine.activeZone() == PetZone.HOME) assertNull("left standing", s.balcony())
            r.engine.activeZone() == PetZone.HOME
        }
        repeat(100) { assertNull(r.tick().balcony()) }
    }

    @Test
    fun nothingIsLeftStandingWhenInterrupted() {
        val r = rig()
        fun out() {
            r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
            r.until("balcony", 60_000L) { it.balcony()?.appear == 1f }
        }
        out()
        r.engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        assertNull("screen off", r.tick().balcony())
        r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))
        repeat(200) { r.tick(100L) }
        r.engine.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        r.until("home after the break", 60_000L) { r.engine.activeZone() == PetZone.HOME }
        assertNull(r.tick().balcony())
        // Interrupted at any moment of the way in or out: balcony only on the right.
        for (delay in 100L..6_000L step 350L) {
            r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
            val end = r.now + delay
            while (r.now < end) r.tick()
            r.engine.onTrigger(TriggerEvent.ShakeDetected)
            r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))
            repeat(300) {
                val s = r.tick()
                if (r.engine.activeZone() == PetZone.HOME) assertNull("after $delay ms", s.balcony())
            }
            r.until("home again", 60_000L, 50L) { r.engine.activeZone() == PetZone.HOME && !r.engine.isZoneCrossingActive() }
        }
    }

    @Test
    fun aNarrowRightZoneWorksWithoutBalcony() {
        val r = rig(PetSettings(sizeDp = 35, rightZoneEndPercent = 0.63f))
        r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        r.until("goes over anyway", 60_000L) { r.engine.activeZone() == PetZone.LOOKOUT }
        repeat(300) { assertNull(r.tick(100L).balcony()) }
    }

    @Test
    fun lookingAtTheClockAndLeaningOnTheBatteryNeedNoBalcony() {
        val r = rig(time = 15 to 30)
        repeat(20) { r.tick() }
        r.time = 16 to 0
        r.engine.onTrigger(TriggerEvent.ScrollActivity)
        r.until("clock check", 60_000L) { r.engine.activeZone() == PetZone.LOOKOUT }
        while (r.engine.activeZone() == PetZone.LOOKOUT) assertNull("clock", r.tick().balcony())
    }

    /** Activities during [minutes] outside, and the longest time it just stood there. */
    private fun Rig.watchBalcony(minutes: Int): Pair<List<String>, Long> {
        until("balcony", 60_000L) { it.balcony()?.appear == 1f }
        val ids = mutableListOf<String>()
        var idle = 0L
        var longest = 0L
        val end = now + minutes * 60_000L
        while (now < end) {
            // Someone uses the phone now and then, so the pet does not nap.
            if (now % 60_000L < 100L) engine.onTrigger(TriggerEvent.ScrollActivity)
            val s = tick(100L)
            assertNotNull("stays outside", s.balcony())
            val id = s.activeBehaviorId
            idle = if (id == null) idle + 100L else 0L
            longest = maxOf(longest, idle)
            if (id != null && s.state != PetState.MOVING_TO_TARGET && ids.lastOrNull() != id) ids += id
        }
        return ids to longest
    }

    @Test
    fun dodgingWithMusicMeansSwayingAlongAndBalconyLife() {
        val r = rig(time = 9 to 30)
        r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        val (ids, idle) = r.watchBalcony(25)
        assertTrue("sways most: $ids", ids.count { it == BalconyBehaviors.SWAY } >= 5)
        listOf(BalconyBehaviors.LEAN, BalconyBehaviors.SIT, BalconyBehaviors.COFFEE, BalconyBehaviors.GAZE)
            .forEach { assertTrue("$it in $ids", it in ids) }
        assertTrue("hardly ever just stands there: $idle ms", idle <= 10_000L)
    }

    @Test
    fun dodgingBecauseOfManyIconsWorksWithoutMusic() {
        val r = rig(PetSettings(sizeDp = 35, leftZoneStartPercent = 0.2f))
        listOf("a.one", "b.two", "c.three", "d.four", "e.five").forEach { r.engine.onTrigger(TriggerEvent.NotificationIconPosted(it)) }
        val (ids, idle) = r.watchBalcony(12)
        assertEquals(LookoutPurpose.CROWDED, r.engine.activeLookoutPurpose())
        assertFalse("no swaying without music", BalconyBehaviors.SWAY in ids)
        assertTrue("$ids", ids.count { RoomActivities.of(it)?.room == PetRoom.BALCONY } >= 12)
        assertTrue("hardly ever just stands there: $idle ms", idle <= 25_000L)
    }

    @Test
    fun inTheRainThereIsAlwaysAnUmbrella() {
        val r = rig(PetSettings(sizeDp = 35, liveWeatherEnabled = true))
        r.engine.updateWeatherCondition(WeatherCondition.RAIN)
        r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        val s = r.until("balcony", 60_000L) { it.balcony()?.appear == 1f }
        assertEquals(RoomSky.RAIN, s.balcony()!!.sky)
        val (ids, _) = r.watchBalcony(8)
        val wet = ids.filter { it !in BalconyBehaviors.RAIN_IDS && RoomActivities.of(it) != null }
        assertTrue("without umbrella: $wet", wet.isEmpty())
        assertTrue("$ids", BalconyBehaviors.RAIN_SWAY in ids && ids.none { it.startsWith("music_") })
    }

    @Test
    fun oldBalconySkyMovedAlong() {
        fun sky(hour: Int, weather: WeatherCondition): RoomSky {
            val r = rig(PetSettings(sizeDp = 35, liveWeatherEnabled = true), time = hour to 30)
            r.engine.updateWeatherCondition(weather)
            r.engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
            return r.until("balcony", 60_000L) { it.balcony() != null }.balcony()!!.sky
        }
        assertEquals(RoomSky.SUN, sky(14, WeatherCondition.CLEAR_SUN))
        assertEquals(RoomSky.STARS, sky(21, WeatherCondition.CLEAR_SUN))
        assertEquals(RoomSky.RAIN, sky(21, WeatherCondition.RAIN))
        assertEquals(RoomSky.NONE, sky(14, WeatherCondition.NEUTRAL))
    }
}
