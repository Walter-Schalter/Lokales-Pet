package com.pixelpet.companion.ui

import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.OracleAnswer
import com.pixelpet.companion.engine.PetLiveStatus
import com.pixelpet.companion.engine.PetOutfit
import com.pixelpet.companion.engine.PetQuickCommand
import com.pixelpet.companion.engine.RpsChoice
import kotlin.random.Random

/**
 * Pure-Kotlin button & status header registry for the floating Pixel-Pet Quick-Action Bar.
 * Any new action can be appended cleanly to [ACTIONS] without modifying controller layout logic.
 */
interface PetActionBarContext {
    fun dispatch(command: PetQuickCommand)
    fun currentStatus(): PetLiveStatus
}

data class PetQuickAction(
    val id: String,
    val label: String,
    val icon: String,
    val dynamicLabel: ((PetLiveStatus) -> String)? = null,
    val onTrigger: (PetActionBarContext) -> String
) {
    fun displayLabel(status: PetLiveStatus): String = dynamicLabel?.invoke(status) ?: label
}

object PetActionBarRegistry {

    fun buildActions(random: Random = Random.Default): List<PetQuickAction> = listOf(
        PetQuickAction(
            id = "nap",
            label = "Nickerchen",
            icon = "☾",
            dynamicLabel = { status -> if (status.isNapMode) "Wecken" else "Nickerchen" },
            onTrigger = { ctx ->
                val wasNapping = ctx.currentStatus().isNapMode
                ctx.dispatch(PetQuickCommand.ToggleNap)
                if (wasNapping) "Wieder wach!" else "Macht ein Nickerchen (zZ)"
            }
        ),
        PetQuickAction(
            id = "skip",
            label = "Nächste Aktion",
            icon = "⏭",
            onTrigger = { ctx ->
                ctx.dispatch(PetQuickCommand.SkipNextActivity)
                "Nächste Wohnzimmer-Aktion!"
            }
        ),
        PetQuickAction(
            id = "coin",
            label = "Münzwurf",
            icon = "◎",
            onTrigger = { ctx ->
                val heads = random.nextBoolean()
                ctx.dispatch(PetQuickCommand.CoinFlip(heads))
                if (heads) "Münze: Kopf (K)" else "Münze: Zahl (Z)"
            }
        ),
        PetQuickAction(
            id = "dice",
            label = "Würfel (1–6)",
            icon = "⚄",
            onTrigger = { ctx ->
                val rolled = random.nextInt(1, 7)
                ctx.dispatch(PetQuickCommand.DiceRoll(rolled))
                "Würfel: $rolled"
            }
        ),
        PetQuickAction(
            id = "rps",
            label = "Schere Stein Papier",
            icon = "✌",
            onTrigger = { ctx ->
                val values = RpsChoice.values()
                val choice = values[random.nextInt(values.size)]
                ctx.dispatch(PetQuickCommand.RockPaperScissors(choice))
                "3… 2… 1… ${choice.germanLabel}!"
            }
        ),
        PetQuickAction(
            id = "oracle",
            label = "Orakel",
            icon = "✦",
            onTrigger = { ctx ->
                val values = OracleAnswer.values()
                val answer = values[random.nextInt(values.size)]
                ctx.dispatch(PetQuickCommand.Oracle(answer))
                "Orakel: ${answer.germanLabel}"
            }
        ),
        PetQuickAction(
            id = "pet_snack",
            label = "Streicheln / Snack",
            icon = "♥",
            onTrigger = { ctx ->
                ctx.dispatch(PetQuickCommand.PetOrSnack)
                "Streicheleinheit / Snack!"
            }
        ),
        PetQuickAction(
            id = "outfit",
            label = "Outfit wechseln",
            icon = "★",
            onTrigger = { ctx ->
                ctx.dispatch(PetQuickCommand.CycleOutfit)
                "Nächstes Outfit aktiviert!"
            }
        ),
        PetQuickAction(
            id = "trick",
            label = "Trick",
            icon = "⚡",
            onTrigger = { ctx ->
                ctx.dispatch(PetQuickCommand.TriggerTrick)
                "Trick gestartet!"
            }
        ),
        PetQuickAction(
            id = "ball",
            label = "Ball werfen",
            icon = "⚽",
            dynamicLabel = { status -> if (status.isBallGameActive) "Ball weg" else "Ball werfen" },
            onTrigger = { ctx ->
                val wasActive = ctx.currentStatus().isBallGameActive
                ctx.dispatch(PetQuickCommand.ToggleBallGame)
                if (wasActive) "Ball eingepackt!" else "Ball geworfen! Kipp dein Handy!"
            }
        ),
        PetQuickAction(
            id = "zero_g",
            label = "Zero-G",
            icon = "☄",
            dynamicLabel = { status -> if (status.isZeroGActive) "Zero-G aktiv" else "Zero-G" },
            onTrigger = { ctx ->
                ctx.dispatch(PetQuickCommand.TriggerZeroG)
                "Schwerelosigkeit aktiviert (10s)!"
            }
        )
    )

    val ACTIONS: List<PetQuickAction> = buildActions()

    fun formatLiveStatusHeader(status: PetLiveStatus): String = when {
        status.isPaused -> "Pausiert (0 FPS)"
        status.isNapMode -> "Schläft (Nickerchen)"
        else -> "Outfit: ${outfitLabel(status.outfit)} · Stimmung: ${moodLabel(status.dailyMood)}"
    }

    fun outfitLabel(outfit: PetOutfit): String = when (outfit) {
        PetOutfit.NONE -> "Klassisch"
        PetOutfit.BASEBALL_CAP -> "Cap"
        PetOutfit.BEANIE -> "Beanie"
        PetOutfit.NERD_GLASSES -> "Nerd-Brille"
        PetOutfit.BOW_TIE -> "Fliege"
        PetOutfit.HEAD_LEAF -> "Blatt"
        PetOutfit.BANDANA -> "Stirnband"
        PetOutfit.SCARF -> "Schal"
        PetOutfit.SPRING_FLOWER -> "Blume"
        PetOutfit.SUMMER_SUN_HAT -> "Sonnenhut"
        PetOutfit.SUMMER_SUNGLASSES -> "Sonnenbrille"
        PetOutfit.WINTER_KNIT_HAT_SCARF -> "Winterset"
        PetOutfit.PARTY_HAT -> "Partyhut"
        PetOutfit.SANTA_HAT -> "Nikolausmütze"
        PetOutfit.HALLOWEEN_WITCH_HAT -> "Hexenhut"
        PetOutfit.HALLOWEEN_GHOST_SHEET -> "Gespenst"
        PetOutfit.VALENTINE_HEARTS -> "Herzchen"
        PetOutfit.APRIL_FOOLS_MUSTACHE -> "Schnurrbart"
        PetOutfit.EASTER_BUNNY_EARS -> "Hasenohren"
    }

    fun moodLabel(mood: DailyMood): String = when (mood) {
        DailyMood.ACTIVE -> "Aktiv"
        DailyMood.RELAXED -> "Entspannt"
        DailyMood.PLAYFUL -> "Verspielt"
        DailyMood.SLEEPY -> "Verpennt"
    }
}
