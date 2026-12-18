package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.VoiceChatBehaviors
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.MicRecordingFilter
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Dec. 2026 „Du hast Vorrang“: talking along to voice messages, furniture visible only while used. */
class YouFirstTest {

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun newEngine(clock: () -> Long, settings: PetSettings = PetSettings(sizeDp = 36)): PetEngine {
        val engine = PetEngine(
            clockMs = clock,
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(5)),
            random = Random(5)
        )
        engine.updateScreenBounds(screen)
        engine.updateSettings(settings)
        return engine
    }

    private fun run(engine: PetEngine, now: LongArray, ms: Long): PetRenderSnapshot {
        val end = now[0] + ms
        var snap = engine.tick(now[0])
        while (now[0] < end) {
            now[0] += 16L
            snap = engine.tick(now[0])
        }
        return snap
    }

    @Test
    fun onlyRealRecordingsCount() {
        assertTrue(MicRecordingFilter.isUserRecording(listOf(MicRecordingFilter.MIC)))
        assertTrue(MicRecordingFilter.isUserRecording(listOf(1999, MicRecordingFilter.VOICE_COMMUNICATION)))
        assertFalse("hotword listening is no voice message", MicRecordingFilter.isUserRecording(listOf(1999)))
        assertFalse(MicRecordingFilter.isUserRecording(emptyList()))
    }

    @Test
    fun talksAlongForAsLongAsTheMicIsOnThenGoesBack() {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] })
        run(engine, now, 2_000L)
        engine.onTrigger(TriggerEvent.MicRecordingChanged(true))
        var snap = run(engine, now, 300L)
        assertTrue("talks along: ${snap.activeBehaviorId}", snap.activeBehaviorId in VoiceChatBehaviors.IDS)
        // a long voice message: still talking after 40 s (variants restart)
        snap = run(engine, now, 40_000L)
        assertTrue("still talking: ${snap.activeBehaviorId}", snap.activeBehaviorId in VoiceChatBehaviors.IDS)
        engine.onTrigger(TriggerEvent.MicRecordingChanged(false))
        snap = run(engine, now, 300L)
        assertFalse("done: ${snap.activeBehaviorId}", snap.activeBehaviorId in VoiceChatBehaviors.IDS)
    }

    @Test
    fun noChatterDuringAPhoneCall() {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] })
        run(engine, now, 2_000L)
        engine.onTrigger(TriggerEvent.CallStateChanged(CallAudioState.IN_CALL))
        engine.onTrigger(TriggerEvent.MicRecordingChanged(true))
        val snap = run(engine, now, 1_000L)
        assertFalse(snap.activeBehaviorId in VoiceChatBehaviors.IDS)
    }

    @Test
    fun furnitureIsFadedUnlessThePetUsesIt() {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] }, PetSettings(sizeDp = 36, furnitureOpacityPercent = 70))
        var snap = run(engine, now, 2_000L)
        val room = snap.zoneOverlay.room!!
        assertEquals(70 * 255 / 100, room.idleAlpha)
        engine.executeQuickCommand(PetQuickCommand.TestSeat(BehaviorRooms.ROOM_SOFA_TV))
        val end = now[0] + 20_000L
        while (now[0] < end && snap.seatClip == null) {
            now[0] += 16L
            snap = engine.tick(now[0])
        }
        val used = snap.zoneOverlay.room!!.furniture.filter { it.inUse }.map { it.piece }.toSet()
        assertEquals(setOf(RoomFurniture.SOFA, RoomFurniture.TV_LOWBOARD), used)
    }
}
