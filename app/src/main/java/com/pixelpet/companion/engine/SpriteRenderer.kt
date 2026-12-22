package com.pixelpet.companion.engine

import android.graphics.Bitmap
import com.pixelpet.companion.sprites.BaseSprites
import com.pixelpet.companion.sprites.EmoteSprites
import com.pixelpet.companion.sprites.FaceLayer
import com.pixelpet.companion.sprites.IdleActivitySprites
import com.pixelpet.companion.sprites.OutfitOverlay
import com.pixelpet.companion.sprites.OutfitSlot
import com.pixelpet.companion.sprites.OutfitSprites
import com.pixelpet.companion.sprites.PetPalette
import com.pixelpet.companion.sprites.PropOverlay
import com.pixelpet.companion.sprites.PropSprites
import com.pixelpet.companion.sprites.RareEventSprites
import com.pixelpet.companion.sprites.SpritePalette
import com.pixelpet.companion.sprites.VisitorSprites

interface PetSpriteProvider {
    fun getBitmap(appearance: PetAppearance): Bitmap
    fun getEmoteBitmap(emote: PetEmote, tailOnRight: Boolean): Bitmap
    fun getVisitorBitmap(kind: VisitorKind, frame: VisitorFrame): Bitmap
    fun release()
}

/**
 * Slim compositor combining:
 * 1) Base 24x24 Chibi silhouette (`BaseSprites`)
 * 2) 12x6 friendly solid-eye face layer (`BaseSprites`, 2-frame blink support)
 * 3) Modular cozy-palette Outfit overlay (`OutfitSprites`) with automatic prop/pose collision hiding
 * 4) Primary & secondary Prop overlays (`PropSprites` / `IdleActivitySprites` / `RareEventSprites`)
 * 5) Modular 9x9 colorized pixel speech bubbles (`EmoteSprites`)
 * 6) Tiny 7x7 mini-visitor sprites (`VisitorSprites`)
 */
class SpriteRenderer : PetSpriteProvider {

    private val bitmapCache = object : LinkedHashMap<PetAppearance, Bitmap>(96, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PetAppearance, Bitmap>): Boolean {
            if (size > MAX_CACHED_BITMAPS) {
                eldest.value.recycle()
                return true
            }
            return false
        }
    }

    private val emoteCache = object : LinkedHashMap<Pair<PetEmote, Boolean>, Bitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Pair<PetEmote, Boolean>, Bitmap>
        ): Boolean {
            if (size > MAX_CACHED_EMOTES) {
                eldest.value.recycle()
                return true
            }
            return false
        }
    }

    private val visitorCache = object : LinkedHashMap<Pair<VisitorKind, VisitorFrame>, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Pair<VisitorKind, VisitorFrame>, Bitmap>
        ): Boolean {
            if (size > MAX_CACHED_VISITORS) {
                eldest.value.recycle()
                return true
            }
            return false
        }
    }

    override fun getBitmap(appearance: PetAppearance): Bitmap {
        val key = appearance.copy(emote = PetEmote.NONE)
        bitmapCache[key]?.let { existing ->
            if (!existing.isRecycled) return existing
            bitmapCache.remove(key)
        }
        val pixels = composePixels(key)
        val bitmap = Bitmap.createBitmap(
            pixels,
            GRID_SIZE,
            GRID_SIZE,
            Bitmap.Config.ARGB_8888
        )
        bitmapCache[key] = bitmap
        return bitmap
    }

    override fun getEmoteBitmap(emote: PetEmote, tailOnRight: Boolean): Bitmap {
        val key = emote to tailOnRight
        emoteCache[key]?.let { existing ->
            if (!existing.isRecycled) return existing
            emoteCache.remove(key)
        }
        val pixels = composeEmotePixels(emote, tailOnRight)
        val bitmap = Bitmap.createBitmap(
            pixels,
            EMOTE_SIZE,
            EMOTE_SIZE,
            Bitmap.Config.ARGB_8888
        )
        emoteCache[key] = bitmap
        return bitmap
    }

    override fun getVisitorBitmap(kind: VisitorKind, frame: VisitorFrame): Bitmap {
        val key = kind to frame
        visitorCache[key]?.let { existing ->
            if (!existing.isRecycled) return existing
            visitorCache.remove(key)
        }
        val pixels = VisitorSprites.composeVisitorPixels(kind, frame)
        val bitmap = Bitmap.createBitmap(
            pixels,
            VISITOR_SIZE,
            VISITOR_SIZE,
            Bitmap.Config.ARGB_8888
        )
        visitorCache[key] = bitmap
        return bitmap
    }

    override fun release() {
        bitmapCache.values.forEach { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        bitmapCache.clear()
        emoteCache.values.forEach { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        emoteCache.clear()
        visitorCache.values.forEach { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        visitorCache.clear()
    }

    companion object {
        const val GRID_SIZE = SpritePalette.GRID_SIZE
        const val EMOTE_SIZE = EmoteSprites.EMOTE_SIZE
        const val VISITOR_SIZE = VisitorSprites.VISITOR_SIZE
        private const val MAX_CACHED_BITMAPS = 128
        private const val MAX_CACHED_EMOTES = 24
        private const val MAX_CACHED_VISITORS = 16

        private val OUTFIT_SUPPRESSING_POSES = setOf(
            PetPose.HANDSTAND,
            PetPose.SLEEP,
            PetPose.PEEK_BEHIND_CAMERA,
            PetPose.UPSIDE_DOWN_CAMERA,
            PetPose.DUCK_DODGE,
            PetPose.LYING_BELLY,
            PetPose.LYING_BELLY_KICK,
            PetPose.CURLED_UP,
            PetPose.PUSHUP_DOWN,
            PetPose.PUSHUP_UP,
            PetPose.PORTAL_SHRINK_A,
            PetPose.PORTAL_SHRINK_B,
            PetPose.PORTAL_EMPTY,
            PetPose.PEEK_PORTAL,
            PetPose.SIT_BUMP
        )

        private val HEAD_CONFLICTING_PROPS = setOf(
            PetProp.HEADPHONES,
            PetProp.NIGHT_CAP,
            PetProp.WIZARD_CROWN,
            PetProp.HARD_HAT,
            PetProp.BALANCE_BALL,
            PetProp.UFO_BEAM,
            PetProp.PILOT_GOGGLES,
            PetProp.CHEF_PAN_DOWN,
            PetProp.CHEF_PAN_FLIP,
            PetProp.PANCAKE_ON_HEAD,
            PetProp.BUTTERFLY_ON_HEAD,
            PetProp.UMBRELLA_BLUE,
            PetProp.UMBRELLA_RED,
            PetProp.PORTAL_UFO_EMERGE,
            PetProp.PORTAL_UFO_RETREAT,
            PetProp.ASTRONAUT_HELMET,
            PetProp.EXPLORER_HAT,
            PetProp.BED_HEAD
        )

        /** Head at the bottom: a nightcap would slip off, so it is left out like the outfits. */
        private val HEAD_DOWN_POSES = setOf(
            PetPose.HANDSTAND,
            PetPose.UPSIDE_DOWN_CAMERA
        )

        private val BT_CONFLICTING_PROPS = setOf(
            PetProp.HEADPHONES,
            PetProp.HEADPHONES_OFF,
            PetProp.ASTRONAUT_HELMET,
            PetProp.CARDBOARD_BOX_CLOSED
        )

        private val EYES_CONFLICTING_PROPS = setOf(
            PetProp.SUNGLASSES,
            PetProp.READING_GLASSES,
            PetProp.BINOCULARS,
            PetProp.CINEMA_3D_GLASSES,
            PetProp.PILOT_GOGGLES
        )

        private val NECK_CONFLICTING_PROPS = setOf(
            PetProp.WEATHER_BLUE_SCARF
        )

        fun composeEmotePixels(emote: PetEmote, tailOnRight: Boolean): IntArray =
            EmoteSprites.composeEmotePixels(emote, tailOnRight)

        fun findPropOverlay(prop: PetProp): PropOverlay? {
            if (prop == PetProp.NONE) return null
            return PropSprites.OVERLAYS[prop]
                ?: IdleActivitySprites.OVERLAYS[prop]
                ?: RareEventSprites.OVERLAYS[prop]
        }

        fun shouldRenderOutfit(appearance: PetAppearance): Boolean {
            if (appearance.outfit == PetOutfit.NONE || appearance.suppressOutfit) return false
            if (appearance.pose in OUTFIT_SUPPRESSING_POSES) return false
            val overlay = OutfitSprites.OVERLAYS[appearance.outfit] ?: return false
            val p1 = appearance.prop
            val p2 = appearance.secondaryProp
            return when (overlay.slot) {
                OutfitSlot.HEAD -> p1 !in HEAD_CONFLICTING_PROPS && p2 !in HEAD_CONFLICTING_PROPS
                OutfitSlot.EYES -> p1 !in EYES_CONFLICTING_PROPS && p2 !in EYES_CONFLICTING_PROPS
                OutfitSlot.BODY -> p1 == PetProp.NONE && p2 == PetProp.NONE
                OutfitSlot.NECK -> p1 !in NECK_CONFLICTING_PROPS && p2 !in NECK_CONFLICTING_PROPS
            }
        }

        /**
         * Pure-Kotlin composition routine returning a 24x24 ARGB pixel array.
         */
        fun composePixels(appearance: PetAppearance): IntArray {
            val raw = IntArray(GRID_SIZE * GRID_SIZE) { PetPalette.TRANSPARENT }
            val body = BaseSprites.BODY_LAYERS[appearance.pose]
                ?: BaseSprites.BODY_LAYERS.getValue(PetPose.IDLE)

            // 1. Base 24x24 Chibi body silhouette
            for (y in 0 until GRID_SIZE) {
                val row = body.rows.getOrNull(y) ?: continue
                for (x in 0 until GRID_SIZE) {
                    val ch = row.getOrNull(x) ?: continue
                    val color = PetPalette.charToColor(ch)
                    if (color != PetPalette.TRANSPARENT) {
                        raw[y * GRID_SIZE + x] = color
                    }
                }
            }

            // 2. Swappable 12x6 face layer (2-frame blink -> emotion -> subtle gaze override)
            if (body.drawFace) {
                val resolvedBlink = when {
                    appearance.blinkPhase != BlinkPhase.NONE -> appearance.blinkPhase
                    appearance.isBlinking -> BlinkPhase.CLOSED
                    else -> BlinkPhase.NONE
                }
                val face: FaceLayer? = when {
                    resolvedBlink == BlinkPhase.HALF -> BaseSprites.BLINK_HALF_FACE_LAYER
                    resolvedBlink == BlinkPhase.CLOSED -> BaseSprites.BLINK_FACE_LAYER
                    appearance.emotion == PetEmotion.NEUTRAL &&
                        appearance.eyeLook != EyeLookDirection.CENTER ->
                        BaseSprites.GAZE_FACE_LAYERS[appearance.eyeLook]
                    else -> BaseSprites.FACE_LAYERS[appearance.emotion]
                }
                if (face != null) {
                    for (fy in 0 until SpritePalette.FACE_HEIGHT) {
                        val row = face.rows.getOrNull(fy) ?: continue
                        val targetY = body.faceTop + fy
                        if (targetY !in 0 until GRID_SIZE) continue
                        for (fx in 0 until SpritePalette.FACE_WIDTH) {
                            val ch = row.getOrNull(fx) ?: continue
                            val color = PetPalette.charToColor(ch)
                            if (color != PetPalette.TRANSPARENT) {
                                val targetX = body.faceLeft + fx
                                if (targetX in 0 until GRID_SIZE) {
                                    raw[targetY * GRID_SIZE + targetX] = color
                                }
                            }
                        }
                    }
                }
            }

            // 3. Modular outfit overlay (tracks vertical head squish & suppresses on collisions)
            val outfitRendered = shouldRenderOutfit(appearance)
            val outfitOverlay = if (outfitRendered) OutfitSprites.OVERLAYS[appearance.outfit] else null
            if (outfitOverlay != null) {
                val headShiftY = if (outfitOverlay.tracksHeadOffset) (body.faceTop - 10).coerceIn(-3, 4) else 0
                val shiftX = (body.faceLeft - 6).coerceIn(-2, 2)
                applyOutfit(raw, outfitOverlay, shiftX, headShiftY)
            }

            // 3b. Live Bluetooth headphones overlay (full headband or earcups-only if headwear active)
            if (appearance.wearBluetoothHeadphones &&
                appearance.pose !in OUTFIT_SUPPRESSING_POSES &&
                appearance.prop !in BT_CONFLICTING_PROPS &&
                appearance.secondaryProp !in BT_CONFLICTING_PROPS &&
                outfitOverlay?.slot != OutfitSlot.BODY
            ) {
                val hasHeadwear = outfitOverlay?.slot == OutfitSlot.HEAD ||
                    appearance.prop in HEAD_CONFLICTING_PROPS ||
                    appearance.secondaryProp in HEAD_CONFLICTING_PROPS
                val btOverlay = if (hasHeadwear) {
                    OutfitSprites.BLUETOOTH_HEADPHONES_EARCUPS_ONLY
                } else {
                    OutfitSprites.BLUETOOTH_HEADPHONES_FULL
                }
                val headShiftY = (body.faceTop - 10).coerceIn(-3, 4)
                val shiftX = (body.faceLeft - 6).coerceIn(-2, 2)
                applyOutfit(raw, btOverlay, shiftX, headShiftY)
            }

            // 4. Primary and secondary prop overlays (with optional 2-3 frame pop-in/out offset)
            for (prop in listOf(appearance.prop, appearance.secondaryProp)) {
                if (prop == PetProp.NIGHT_CAP) {
                    // Worn on the head: follows it through every pose, unclamped (SLEEP needs 5 rows).
                    if (appearance.pose in HEAD_DOWN_POSES) continue
                    applyProp(
                        raw,
                        findPropOverlay(prop),
                        appearance.propTransitionStage,
                        shiftX = body.faceLeft - 6,
                        shiftY = body.faceTop - 10
                    )
                } else {
                    applyProp(raw, findPropOverlay(prop), appearance.propTransitionStage)
                }
            }

            // 5. Optional micro-offset inside the 24x24 frame
            val dx = appearance.offsetXpx
            val dy = appearance.offsetYpx
            if (dx == 0 && dy == 0) {
                return raw
            }
            val shifted = IntArray(GRID_SIZE * GRID_SIZE) { PetPalette.TRANSPARENT }
            for (y in 0 until GRID_SIZE) {
                val ny = y + dy
                if (ny !in 0 until GRID_SIZE) continue
                for (x in 0 until GRID_SIZE) {
                    val nx = x + dx
                    if (nx !in 0 until GRID_SIZE) continue
                    shifted[ny * GRID_SIZE + nx] = raw[y * GRID_SIZE + x]
                }
            }
            return shifted
        }

        private fun applyOutfit(
            buffer: IntArray,
            overlay: OutfitOverlay,
            shiftX: Int,
            shiftY: Int
        ) {
            overlay.rows.forEachIndexed { rIdx, row ->
                val targetY = overlay.topRow + rIdx + shiftY
                if (targetY !in 0 until GRID_SIZE) return@forEachIndexed
                for (cIdx in row.indices) {
                    val color = PetPalette.charToColor(row[cIdx])
                    if (color != PetPalette.TRANSPARENT) {
                        val targetX = overlay.leftCol + cIdx + shiftX
                        if (targetX in 0 until GRID_SIZE) {
                            buffer[targetY * GRID_SIZE + targetX] = color
                        }
                    }
                }
            }
        }

        private fun applyProp(
            buffer: IntArray,
            overlay: PropOverlay?,
            transitionStage: Int = 0,
            shiftX: Int = 0,
            shiftY: Int = 0
        ) {
            if (overlay == null) return
            val yOffset = when (transitionStage) {
                1 -> 2
                2 -> 1
                else -> 0
            }
            overlay.rows.forEachIndexed { rIdx, row ->
                if (transitionStage == 1 && overlay.rows.size >= 3 && rIdx == 0) {
                    return@forEachIndexed
                }
                val targetY = overlay.topRow + rIdx + yOffset + shiftY
                if (targetY !in 0 until GRID_SIZE) return@forEachIndexed
                for (cIdx in row.indices) {
                    val color = PetPalette.charToColor(row[cIdx])
                    if (color != PetPalette.TRANSPARENT) {
                        val targetX = overlay.leftCol + cIdx + shiftX
                        if (targetX in 0 until GRID_SIZE) {
                            buffer[targetY * GRID_SIZE + targetX] = color
                        }
                    }
                }
            }
        }
    }
}
