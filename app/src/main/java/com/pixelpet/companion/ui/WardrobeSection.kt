package com.pixelpet.companion.ui

import android.graphics.Bitmap
import android.widget.ImageView
import androidx.annotation.StringRes
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetOutfit
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.SpriteRenderer
import com.pixelpet.companion.state.PetSettings

/**
 * Settings card "Garderobe": pick a fixed outfit (or automatic rotation) with a live pixel preview.
 * Kept out of [MainActivity] so the activity only wires it up.
 */
class WardrobeSection(
    private val previewView: ImageView,
    private val chooseButton: MaterialButton,
    private val holidaySwitch: MaterialSwitch,
    private val renderer: SpriteRenderer,
    private val currentSettings: () -> PetSettings,
    private val persist: (PetSettings) -> Unit
) {
    private var isApplying = false
    private var lastPreviewOutfit: PetOutfit? = null
    private var wornOutfitInAutoMode: PetOutfit = PetOutfit.NONE

    fun bind() {
        chooseButton.setOnClickListener { showChooser() }
        holidaySwitch.setOnCheckedChangeListener { _, isChecked ->
            if (!isApplying) {
                persist(currentSettings().copy(wardrobeHolidayOverride = isChecked))
            }
        }
    }

    fun apply(settings: PetSettings) {
        isApplying = true
        try {
            val label = labelFor(settings.wardrobeOutfit)
            chooseButton.text = chooseButton.context.getString(
                R.string.format_wardrobe_button,
                chooseButton.context.getString(label)
            )
            holidaySwitch.isChecked = settings.wardrobeHolidayOverride
            holidaySwitch.isEnabled = settings.wardrobeOutfit != null
            renderPreview(settings.wardrobeOutfit ?: wornOutfitInAutoMode)
        } finally {
            isApplying = false
        }
    }

    /** Called with the outfit the running pet currently wears, so "Automatisch" previews it. */
    fun onWornOutfitChanged(outfit: PetOutfit) {
        wornOutfitInAutoMode = outfit
        if (currentSettings().wardrobeOutfit == null) {
            renderPreview(outfit)
        }
    }

    private fun showChooser() {
        val context = chooseButton.context
        val options: List<PetOutfit?> = listOf<PetOutfit?>(null) + PetOutfit.entries
        val labels = options.map { context.getString(labelFor(it)) }.toTypedArray()
        val checked = options.indexOf(currentSettings().wardrobeOutfit).coerceAtLeast(0)
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.wardrobe_dialog_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val updated = currentSettings().copy(wardrobeOutfit = options[which])
                persist(updated)
                apply(updated)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun renderPreview(outfit: PetOutfit) {
        if (outfit == lastPreviewOutfit) return
        lastPreviewOutfit = outfit
        val base = renderer.getBitmap(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.HAPPY, outfit = outfit)
        )
        previewView.setImageBitmap(Bitmap.createScaledBitmap(base, 144, 144, false))
    }

    companion object {
        @StringRes
        fun labelFor(outfit: PetOutfit?): Int = when (outfit) {
            null -> R.string.outfit_auto
            PetOutfit.NONE -> R.string.outfit_none
            PetOutfit.BASEBALL_CAP -> R.string.outfit_baseball_cap
            PetOutfit.BEANIE -> R.string.outfit_beanie
            PetOutfit.NERD_GLASSES -> R.string.outfit_nerd_glasses
            PetOutfit.BOW_TIE -> R.string.outfit_bow_tie
            PetOutfit.HEAD_LEAF -> R.string.outfit_head_leaf
            PetOutfit.BANDANA -> R.string.outfit_bandana
            PetOutfit.SCARF -> R.string.outfit_scarf
            PetOutfit.SPRING_FLOWER -> R.string.outfit_spring_flower
            PetOutfit.SUMMER_SUN_HAT -> R.string.outfit_summer_sun_hat
            PetOutfit.SUMMER_SUNGLASSES -> R.string.outfit_summer_sunglasses
            PetOutfit.WINTER_KNIT_HAT_SCARF -> R.string.outfit_winter_knit_hat_scarf
            PetOutfit.PARTY_HAT -> R.string.outfit_party_hat
            PetOutfit.SANTA_HAT -> R.string.outfit_santa_hat
            PetOutfit.HALLOWEEN_WITCH_HAT -> R.string.outfit_halloween_witch_hat
            PetOutfit.HALLOWEEN_GHOST_SHEET -> R.string.outfit_halloween_ghost_sheet
            PetOutfit.VALENTINE_HEARTS -> R.string.outfit_valentine_hearts
            PetOutfit.APRIL_FOOLS_MUSTACHE -> R.string.outfit_april_fools_mustache
            PetOutfit.EASTER_BUNNY_EARS -> R.string.outfit_easter_bunny_ears
        }
    }
}
