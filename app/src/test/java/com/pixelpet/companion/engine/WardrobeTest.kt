package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.SeasonAndHolidayResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class WardrobeTest {

    private val normalDay = LocalDate.of(2026, 3, 10)
    private val christmas = LocalDate.of(2026, 12, 24)

    // ---------------------------------------------------------------- resolver

    @Test
    fun automaticWardrobeMatchesPlainRotation() {
        repeat(20) { seed ->
            val auto = SeasonAndHolidayResolver.resolveWardrobeOutfit(
                wardrobeOutfit = null,
                holidayOverride = true,
                date = normalDay,
                slotIndex = seed % 2,
                random = Random(seed)
            )
            val plain = SeasonAndHolidayResolver.pickOutfitForSlot(
                date = normalDay,
                slotIndex = seed % 2,
                random = Random(seed)
            )
            assertEquals(plain, auto)
        }
    }

    @Test
    fun fixedOutfitIsWornOnNormalDaysAndCanBeOverriddenOnHolidays() {
        assertEquals(
            PetOutfit.NERD_GLASSES,
            SeasonAndHolidayResolver.resolveWardrobeOutfit(PetOutfit.NERD_GLASSES, true, normalDay, 0)
        )
        assertEquals(
            PetOutfit.SANTA_HAT,
            SeasonAndHolidayResolver.resolveWardrobeOutfit(PetOutfit.NERD_GLASSES, true, christmas, 0)
        )
        assertEquals(
            PetOutfit.NERD_GLASSES,
            SeasonAndHolidayResolver.resolveWardrobeOutfit(PetOutfit.NERD_GLASSES, false, christmas, 1)
        )
        // "Ohne Outfit" is a real choice, not "automatic"
        assertEquals(
            PetOutfit.NONE,
            SeasonAndHolidayResolver.resolveWardrobeOutfit(PetOutfit.NONE, false, normalDay, 1)
        )
    }

    // ---------------------------------------------------------------- engine

    private fun engineOn(date: LocalDate, clock: () -> Long): PetEngine {
        val engine = PetEngine(
            clockMs = clock,
            timeOfDayProvider = { 10 to 0 },
            dateProvider = { date },
            director = BehaviorDirector(Random(3)),
            random = Random(3)
        )
        engine.updateScreenBounds(
            PetScreenBounds(
                widthPx = 1080,
                heightPx = 2400,
                density = 3f,
                safeTopPx = 110,
                safeBottomPx = 132,
                cameraCutoutLeftPx = 500,
                cameraCutoutRightPx = 580,
                cameraCutoutBottomPx = 110,
                hasCameraCutout = true
            )
        )
        return engine
    }

    @Test
    fun choosingAnOutfitInSettingsChangesTheWornOutfitImmediately() {
        var now = 10_000L
        val engine = engineOn(normalDay) { now }
        engine.updateSettings(PetSettings(wardrobeOutfit = PetOutfit.BOW_TIE))
        assertEquals(PetOutfit.BOW_TIE, engine.activeOutfit())

        // The portal choreography shows the change, then the new outfit stays on
        repeat(600) {
            now += 16L
            engine.tick(now)
        }
        assertEquals(PetOutfit.BOW_TIE, engine.activeOutfit())
        assertEquals(PetOutfit.BOW_TIE, engine.liveStatus(now).outfit)

        engine.updateSettings(PetSettings(wardrobeOutfit = PetOutfit.SCARF))
        assertEquals(PetOutfit.SCARF, engine.activeOutfit())
    }

    @Test
    fun holidaySwitchDecidesBetweenFixedAndHolidayOutfit() {
        val now = 10_000L
        val engine = engineOn(christmas) { now }
        assertEquals(PetOutfit.SANTA_HAT, engine.activeOutfit())

        engine.updateSettings(PetSettings(wardrobeOutfit = PetOutfit.BEANIE, wardrobeHolidayOverride = true))
        assertEquals(PetOutfit.SANTA_HAT, engine.activeOutfit())

        engine.updateSettings(PetSettings(wardrobeOutfit = PetOutfit.BEANIE, wardrobeHolidayOverride = false))
        assertEquals(PetOutfit.BEANIE, engine.activeOutfit())

        // Back to automatic: holiday rotation again
        engine.updateSettings(PetSettings(wardrobeOutfit = null))
        assertEquals(PetOutfit.SANTA_HAT, engine.activeOutfit())
        assertNotEquals(PetOutfit.BEANIE, engine.activeOutfit())
    }
}
