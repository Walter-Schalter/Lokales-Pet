package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.AppContextBehaviors
import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/**
 * Games, work/office, photos and food-delivery apps each get their own app-context reactions.
 */
class NewAppReactionsTest {

    @Test
    fun classifierRecognizesNewCategories() {
        assertEquals(AppCategory.GAMES, AppCategoryClassifier.classify("com.supercell.brawlstars"))
        assertEquals(AppCategory.GAMES, AppCategoryClassifier.classify("com.miHoYo.GenshinImpact"))
        assertEquals(AppCategory.GAMES, AppCategoryClassifier.classify("com.example.puzzlegame"))
        assertEquals(AppCategory.WORK_PRODUCTIVITY, AppCategoryClassifier.classify("com.google.android.gm"))
        assertEquals(AppCategory.WORK_PRODUCTIVITY, AppCategoryClassifier.classify("com.microsoft.office.outlook"))
        assertEquals(AppCategory.WORK_PRODUCTIVITY, AppCategoryClassifier.classify("com.Slack"))
        assertEquals(AppCategory.PHOTOS_GALLERY, AppCategoryClassifier.classify("com.google.android.apps.photos"))
        assertEquals(AppCategory.PHOTOS_GALLERY, AppCategoryClassifier.classify("com.sec.android.gallery3d"))
        assertEquals(AppCategory.FOOD_DELIVERY, AppCategoryClassifier.classify("com.ubercab.eats"))
        assertEquals(AppCategory.FOOD_DELIVERY, AppCategoryClassifier.classify("de.example.lieferando"))
    }

    @Test
    fun newCategoriesNeverOverrideExistingOnes() {
        // Checked after all older categories, so overlapping keywords keep the old result
        assertEquals(AppCategory.CAMERA_APP, AppCategoryClassifier.classify("com.photo.camera"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.game.browser"))
        assertEquals(AppCategory.SHOPPING_BANKING, AppCategoryClassifier.classify("com.food.shop"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("com.whatsapp"))
    }

    @Test
    fun everyNewCategoryHasRegisteredVariantsWithUniqueIds() {
        val newLists = mapOf(
            BehaviorCategory.APP_GAMES to AppContextBehaviors.GAMES_VARIANTS,
            BehaviorCategory.APP_WORK to AppContextBehaviors.WORK_VARIANTS,
            BehaviorCategory.APP_GALLERY to AppContextBehaviors.GALLERY_VARIANTS,
            BehaviorCategory.APP_FOOD to AppContextBehaviors.FOOD_VARIANTS
        )
        for ((category, variants) in newLists) {
            assertTrue("$category needs at least two variants", variants.size >= 2)
            assertTrue(variants.all { it.category == category })
            assertTrue(variants.all { it.targetState == PetState.APP_CONTEXT_REACT })
            assertTrue(variants.all { it.keyframes.isNotEmpty() })
            assertEquals(variants.map { it.id }.toSet(), BehaviorRegistry.byCategory(category).map { it.id }.toSet())
        }
        val allIds = BehaviorRegistry.ALL.map { it.id }
        assertEquals("Behavior ids must stay unique", allIds.size, allIds.toSet().size)
    }

    @Test
    fun everyNewVariantRendersAllKeyframes() {
        val variants = AppContextBehaviors.GAMES_VARIANTS + AppContextBehaviors.WORK_VARIANTS +
            AppContextBehaviors.GALLERY_VARIANTS + AppContextBehaviors.FOOD_VARIANTS
        for (def in variants) {
            for (frame in def.keyframes) {
                val pixels = SpriteRenderer.composePixels(frame.appearance)
                assertEquals(SpriteRenderer.GRID_SIZE * SpriteRenderer.GRID_SIZE, pixels.size)
                assertTrue("${def.id} renders an empty frame", pixels.any { it != 0 })
            }
        }
    }

    @Test
    fun openingAppOfNewCategoryStartsMatchingReaction() {
        val cases = listOf(
            Triple("com.supercell.brawlstars", AppCategory.GAMES, "app_games_"),
            Triple("com.google.android.gm", AppCategory.WORK_PRODUCTIVITY, "app_work_"),
            Triple("com.google.android.apps.photos", AppCategory.PHOTOS_GALLERY, "app_gallery_"),
            Triple("com.ubercab.eats", AppCategory.FOOD_DELIVERY, "app_food_")
        )
        for ((pkg, category, idPrefix) in cases) {
            var now = 2_000_000L
            val engine = PetEngine(
                clockMs = { now },
                timeOfDayProvider = { 16 to 0 },
                dateProvider = { LocalDate.of(2026, 7, 15) },
                director = BehaviorDirector(Random(11)),
                random = Random(11)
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
            engine.updateAccessibilityWorld(
                packageName = pkg,
                category = category,
                keyboard = null,
                ledge = null,
                passwordFocused = false,
                fullscreenApp = false,
                portraitVideoApp = false
            )
            now += 50L
            val snap = engine.tick(now)
            assertEquals("$pkg should react", PetState.APP_CONTEXT_REACT, snap.state)
            assertTrue(
                "$pkg started ${snap.activeBehaviorId}",
                snap.activeBehaviorId?.startsWith(idPrefix) == true
            )
        }
    }
}
