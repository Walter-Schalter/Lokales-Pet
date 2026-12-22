package com.pixelpet.companion.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import com.pixelpet.companion.engine.CalibrationGuides
import com.pixelpet.companion.engine.CalibrationLine
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetSpriteProvider
import com.pixelpet.companion.engine.SpriteRenderer
import com.pixelpet.companion.engine.ZoneOverlaySnapshot
import com.pixelpet.companion.engine.ZoneWeatherEffect
import com.pixelpet.companion.engine.HomeItemKind
import com.pixelpet.companion.engine.RoomDoorAnimator
import com.pixelpet.companion.engine.RoomFurniture
import com.pixelpet.companion.engine.RoomCompositions
import com.pixelpet.companion.engine.RoomSky
import com.pixelpet.companion.engine.ZoneFirework
import com.pixelpet.companion.engine.ZoneRoomDoor
import com.pixelpet.companion.engine.ZoneRoomSnapshot
import com.pixelpet.companion.sprites.HomeItemSprites
import com.pixelpet.companion.sprites.RoomLineArt
import com.pixelpet.companion.sprites.RoomSprites
import com.pixelpet.companion.sprites.PetPalette
import com.pixelpet.companion.sprites.PigeonSprites
import kotlin.math.roundToInt

/** Room backdrops (bath tiles, balcony railing) are drawn this opaque, so they stay behind the furniture. */
private const val FADED_BACKDROP_ALPHA = 95
/** Dec. 2026 light pools: ring radii in furniture units (outer → inner) and their alpha at strength 1. */
private val GLOW_RADII = floatArrayOf(13f, 9f, 5f)
private val GLOW_RADII_SMALL = floatArrayOf(8f, 5.5f, 3f)
private val GLOW_ALPHAS = intArrayOf(24, 30, 38)
private val FIREWORK_COLORS = intArrayOf(PetPalette.WARM_RED, PetPalette.ICE_BLUE, PetPalette.WARM_ORANGE, PetPalette.SAGE_GREEN)
/** Floor lamp glow per brightness level 0 … 3. */
private val LAMP_GLOW = floatArrayOf(0f, 0.55f, 1f, 1.5f)

/**
 * Strictly non-touchable status-bar zone layer rendering:
 * 1) Live calibration guide lines (5 colored lines, the edited one thicker, fading after the last change)
 * 2) Subtle zone-wide weather effects (raindrops, wind leaves, thunder flash, snowflakes)
 * 3) Tiny 7x7 mini-visitor companion + emote bubble
 * 4) Flying paper plane, drifting soap bubbles, crawling ladybug, fluttering butterfly, portal flash
 *
 * Uses crisp nearest-neighbor pixel rendering (isAntiAlias = false, isFilterBitmap = false).
 */
class StatusBarZoneOverlayView(
    context: Context,
    private val spriteProvider: PetSpriteProvider = SpriteRenderer()
) : View(context) {

    private val pixelPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
        style = Paint.Style.FILL
    }

    private var density: Float = context.resources.displayMetrics.density
    private var petSizePx: Int = (35f * density).roundToInt()
    private var petFloorYPx: Float = (38f * density)
    private var minZoneXPx: Float = 0f
    private var maxZoneXPx: Float = 600f
    private var guides: CalibrationGuides? = null
    private var activeLine: CalibrationLine? = null
    private var cameraEdgeXPx: Float = 0f
    private var cameraOnRight: Boolean = false

    private var calibrationVisible: Boolean = false
    private var calibrationAlpha: Float = 0f

    private var zoneOverlay: ZoneOverlaySnapshot = ZoneOverlaySnapshot()
    private val visitorRect = Rect()
    private val visitorEmoteRect = Rect()

    fun updateMetrics(
        density: Float,
        petSizePx: Int,
        petFloorYPx: Float,
        minZoneXPx: Float,
        maxZoneXPx: Float,
        guides: CalibrationGuides? = null,
        cameraEdgeXPx: Float = minZoneXPx,
        cameraOnRight: Boolean = false
    ) {
        val changed = this.density != density ||
            this.petSizePx != petSizePx ||
            this.petFloorYPx != petFloorYPx ||
            this.minZoneXPx != minZoneXPx ||
            this.maxZoneXPx != maxZoneXPx ||
            this.guides != guides ||
            this.cameraEdgeXPx != cameraEdgeXPx ||
            this.cameraOnRight != cameraOnRight
        this.density = density
        this.petSizePx = petSizePx
        this.petFloorYPx = petFloorYPx
        this.minZoneXPx = minZoneXPx
        this.maxZoneXPx = maxZoneXPx
        this.guides = guides
        this.cameraEdgeXPx = cameraEdgeXPx
        this.cameraOnRight = cameraOnRight
        if (changed) invalidate()
    }

    fun updateCalibration(visible: Boolean, alpha: Float, line: CalibrationLine? = activeLine) {
        if (calibrationVisible == visible && calibrationAlpha == alpha && activeLine == line) return
        calibrationVisible = visible
        calibrationAlpha = alpha.coerceIn(0f, 1f)
        activeLine = line
        invalidate()
    }

    fun updateZoneOverlay(snapshot: ZoneOverlaySnapshot) {
        if (zoneOverlay == snapshot) return
        zoneOverlay = snapshot
        invalidate()
    }

    fun hasAnythingToDraw(): Boolean =
        (calibrationVisible && calibrationAlpha > 0.01f) || zoneOverlay.hasAnyContent

    fun release() {
        spriteProvider.release()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val px = (petSizePx / 24f).coerceAtLeast(1.5f)
        val topBase = (petFloorYPx - petSizePx).coerceAtLeast(0f)
        val zoneSpan = (maxZoneXPx + petSizePx - minZoneXPx).coerceAtLeast(petSizePx.toFloat())

        // 0. The room in the home zone (point 7): sky, furniture, treasure jar, room door – behind everything.
        zoneOverlay.room?.let { drawRoom(canvas, it) }
        zoneOverlay.balcony?.let { drawRoom(canvas, it) }

        zoneOverlay.pigeon?.let { p ->
            PigeonSprites.rows(p.frame).forEachIndexed { row, line ->
                val top = p.bottomPx - (PigeonSprites.HEIGHT - row) * p.unit
                line.forEachIndexed { col, ch ->
                    if (ch != '.') {
                        val left = p.xPx + (if (p.facingLeft) PigeonSprites.WIDTH - 1 - col else col) * p.unit
                        pixelPaint.color = PetPalette.charToColor(ch)
                        canvas.drawRect(left, top, left + p.unit, top + p.unit, pixelPaint)
                    }
                }
            }
        }

        // 0b. New Year fireworks above the furniture, behind the pet.
        zoneOverlay.fireworks?.forEach { drawFirework(canvas, it, px) }

        // 1. Portal flash at camera lens edge
        if (zoneOverlay.portalFlashAtCamera) {
            val fx = if (cameraOnRight) cameraEdgeXPx else (cameraEdgeXPx - 2f * px).coerceAtLeast(0f)
            val fy = topBase + 8f * px
            pixelPaint.color = PetPalette.ICE_BLUE
            canvas.drawRect(fx, fy, fx + 2f * px, fy + 2f * px, pixelPaint)
            pixelPaint.color = PetPalette.BODY_CREAM
            canvas.drawRect(fx + px, fy - px, fx + 2f * px, fy + px, pixelPaint)
        }

        // 2. Subtle weather effects strictly inside minX..maxX+petSizePx
        when (zoneOverlay.weatherEffect) {
            ZoneWeatherEffect.RAIN -> {
                val tick = zoneOverlay.weatherTick
                pixelPaint.color = PetPalette.ICE_BLUE
                for (i in 0 until 5) {
                    val x = minZoneXPx + ((i * 0.21f + (tick % 7) * 0.03f) % 0.94f) * zoneSpan
                    val y = topBase + ((tick * 3 + i * 5) % 18) * px
                    canvas.drawRect(x, y, x + px, y + 2f * px, pixelPaint)
                }
            }

            ZoneWeatherEffect.SNOW -> {
                val tick = zoneOverlay.weatherTick
                for (i in 0 until 3) {
                    val x = minZoneXPx + ((i * 0.31f + (tick % 11) * 0.025f) % 0.92f) * zoneSpan
                    val y = topBase + ((tick * 2 + i * 6) % 19) * px
                    pixelPaint.color = if (i % 2 == 0) PetPalette.BODY_CREAM else PetPalette.ICE_BLUE
                    canvas.drawRect(x, y, x + px, y + px, pixelPaint)
                }
            }

            ZoneWeatherEffect.WIND_LEAVES -> {
                val tick = zoneOverlay.weatherTick
                for (i in 0 until 2) {
                    val progress = ((tick * 0.07f + i * 0.45f) % 1.0f)
                    val x = minZoneXPx + progress * zoneSpan
                    val y = topBase + (5f + i * 6f + ((tick + i) % 3) * 1.5f) * px
                    pixelPaint.color = PetPalette.OUTLINE
                    canvas.drawRect(x - 1f, y - 1f, x + 2f * px + 1f, y + px + 1f, pixelPaint)
                    pixelPaint.color = if (i == 0) PetPalette.WARM_ORANGE else PetPalette.SAGE_GREEN
                    canvas.drawRect(x, y, x + 2f * px, y + px, pixelPaint)
                }
            }

            ZoneWeatherEffect.THUNDER_FLASH -> {
                val lx = minZoneXPx + zoneSpan * 0.65f
                val ly = topBase + 2f * px
                pixelPaint.color = PetPalette.HONEY_YELLOW
                canvas.drawRect(lx, ly, lx + 2f * px, ly + 2f * px, pixelPaint)
                canvas.drawRect(lx - px, ly + 2f * px, lx + px, ly + 4f * px, pixelPaint)
                canvas.drawRect(lx, ly + 4f * px, lx + 2f * px, ly + 6f * px, pixelPaint)
            }

            ZoneWeatherEffect.NONE -> Unit
        }

        // 3. Soap bubbles
        for (bubble in zoneOverlay.bubbles) {
            val r = bubble.radiusPx.coerceAtLeast(px)
            if (bubble.popped) {
                pixelPaint.color = PetPalette.ICE_BLUE
                canvas.drawRect(bubble.xPx - r, bubble.yPx, bubble.xPx - r + px, bubble.yPx + px, pixelPaint)
                canvas.drawRect(bubble.xPx + r, bubble.yPx, bubble.xPx + r + px, bubble.yPx + px, pixelPaint)
                canvas.drawRect(bubble.xPx, bubble.yPx - r, bubble.xPx + px, bubble.yPx - r + px, pixelPaint)
                canvas.drawRect(bubble.xPx, bubble.yPx + r, bubble.xPx + px, bubble.yPx + r + px, pixelPaint)
            } else {
                pixelPaint.color = PetPalette.STEEL_BLUE
                canvas.drawRect(bubble.xPx - r, bubble.yPx - r, bubble.xPx + r, bubble.yPx + r, pixelPaint)
                pixelPaint.color = PetPalette.ICE_BLUE
                canvas.drawRect(
                    bubble.xPx - r + px,
                    bubble.yPx - r + px,
                    bubble.xPx + r - px,
                    bubble.yPx + r - px,
                    pixelPaint
                )
                pixelPaint.color = PetPalette.BODY_CREAM
                canvas.drawRect(bubble.xPx - r + px, bubble.yPx - r + px, bubble.xPx, bubble.yPx, pixelPaint)
            }
        }

        // 4. Flying paper plane
        zoneOverlay.paperPlane?.let { plane ->
            val x = plane.xPx
            val y = plane.yPx
            val dir = if (plane.facingRight) 1f else -1f
            pixelPaint.color = PetPalette.OUTLINE
            canvas.drawRect(x - 2f * px, y - px, x + 3f * px, y + 2f * px, pixelPaint)
            pixelPaint.color = PetPalette.BODY_CREAM
            canvas.drawRect(x - px, y, x + 2f * px, y + px, pixelPaint)
            pixelPaint.color = PetPalette.STEEL_BLUE
            canvas.drawRect(x + dir * px, y - px, x + dir * 2f * px, y, pixelPaint)
        }

        // 5. Crawling/hopping ladybug
        zoneOverlay.ladybug?.let { bug ->
            val x = bug.xPx
            val y = bug.yPx
            pixelPaint.color = PetPalette.OUTLINE
            canvas.drawRect(x - 2f * px, y - 2f * px, x + 2f * px, y + 1f * px, pixelPaint)
            pixelPaint.color = PetPalette.WARM_RED
            canvas.drawRect(x - px, y - px, x + px, y, pixelPaint)
            pixelPaint.color = PetPalette.OUTLINE
            canvas.drawRect(x, y - px, x + px * 0.6f, y - px * 0.4f, pixelPaint)
        }

        // 5b. Crossing door around the camera hole: posts beside the hole, leaf swinging out.
        //     Nothing is drawn inside the hole's x range above its lower edge.
        zoneOverlay.door?.let { door ->
            val sc = door.scale.coerceIn(0f, 1f)
            if (sc > 0.01f) {
                val postW = 2f * px
                val top = door.floorYPx - door.floorYPx * sc
                val bottom = door.floorYPx
                pixelPaint.color = PetPalette.OUTLINE
                canvas.drawRect(door.holeLeftPx - postW - px * 0.5f, top, door.holeLeftPx, bottom, pixelPaint)
                canvas.drawRect(door.holeRightPx, top, door.holeRightPx + postW + px * 0.5f, bottom, pixelPaint)
                pixelPaint.color = PetPalette.WARM_WOOD
                canvas.drawRect(door.holeLeftPx - postW, top + px * 0.5f, door.holeLeftPx - px * 0.5f, bottom, pixelPaint)
                canvas.drawRect(door.holeRightPx + px * 0.5f, top + px * 0.5f, door.holeRightPx + postW, bottom, pixelPaint)
                val knobY = top + (bottom - top) * 0.55f
                // Left leaf swings out to the left of the left post.
                val leftW = 3f * px * door.leftOpenness.coerceIn(0f, 1f)
                if (leftW > 0.5f) {
                    val leafR = door.holeLeftPx - postW
                    pixelPaint.color = PetPalette.OUTLINE
                    canvas.drawRect(leafR - leftW - px * 0.5f, top, leafR, bottom, pixelPaint)
                    pixelPaint.color = PetPalette.WARM_ORANGE
                    canvas.drawRect(leafR - leftW, top + px * 0.5f, leafR - px * 0.5f, bottom, pixelPaint)
                    pixelPaint.color = PetPalette.HONEY_YELLOW
                    canvas.drawRect(leafR - leftW, knobY, leafR - leftW + px * 0.8f, knobY + px * 0.8f, pixelPaint)
                }
                // Right leaf: mirror image, swings out to the right of the right post.
                val rightW = 3f * px * door.rightOpenness.coerceIn(0f, 1f)
                if (rightW > 0.5f) {
                    val leafL = door.holeRightPx + postW
                    pixelPaint.color = PetPalette.OUTLINE
                    canvas.drawRect(leafL, top, leafL + rightW + px * 0.5f, bottom, pixelPaint)
                    pixelPaint.color = PetPalette.WARM_ORANGE
                    canvas.drawRect(leafL + px * 0.5f, top + px * 0.5f, leafL + rightW, bottom, pixelPaint)
                    pixelPaint.color = PetPalette.HONEY_YELLOW
                    canvas.drawRect(leafL + rightW - px * 0.8f, knobY, leafL + rightW, knobY + px * 0.8f, pixelPaint)
                }
            }
        }

        // 5c. Glowing eyes travelling through the tunnel, just below the camera hole.
        zoneOverlay.glowEyes?.let { eyes ->
            val eyeH = if (eyes.blink) px * 0.35f else px
            val y = eyes.yPx + (px - eyeH) * 0.5f
            pixelPaint.color = PetPalette.HONEY_YELLOW
            canvas.drawRect(eyes.xPx - 2f * px, y, eyes.xPx - px, y + eyeH, pixelPaint)
            canvas.drawRect(eyes.xPx + px, y, eyes.xPx + 2f * px, y + eyeH, pixelPaint)
        }

        // 6. Fluttering butterfly
        zoneOverlay.butterfly?.let { bf ->
            val x = bf.xPx
            val y = bf.yPx
            val wingSpread = if (bf.flapFrame % 2 == 0) 2f * px else px
            pixelPaint.color = PetPalette.OUTLINE
            canvas.drawRect(x, y - px, x + px, y + px, pixelPaint)
            pixelPaint.color = PetPalette.WARM_ORANGE
            canvas.drawRect(x - wingSpread, y - px, x, y + px, pixelPaint)
            pixelPaint.color = PetPalette.ICE_BLUE
            canvas.drawRect(x + px, y - px, x + px + wingSpread, y + px, pixelPaint)
        }

        // 7. Tiny 7x7 Mini-Visitor
        zoneOverlay.visitor?.let { vis ->
            val bmp = spriteProvider.getVisitorBitmap(vis.kind, vis.frame)
            if (!bmp.isRecycled) {
                val visPx = ((petSizePx * 7f) / 24f).roundToInt().coerceAtLeast(14)
                val left = vis.xPx.roundToInt()
                val top = (vis.yPx - visPx).roundToInt().coerceAtLeast(0)
                visitorRect.set(left, top, left + visPx, top + visPx)
                if (!vis.facingRight) {
                    canvas.save()
                    canvas.scale(-1f, 1f, left + visPx * 0.5f, top + visPx * 0.5f)
                    canvas.drawBitmap(bmp, null, visitorRect, pixelPaint)
                    canvas.restore()
                } else {
                    canvas.drawBitmap(bmp, null, visitorRect, pixelPaint)
                }

                if (vis.emote != PetEmote.NONE) {
                    val emoteBmp = spriteProvider.getEmoteBitmap(vis.emote, tailOnRight = false)
                    if (!emoteBmp.isRecycled) {
                        val emoteSize = ((petSizePx * 7f) / 24f).roundToInt().coerceAtLeast(10)
                        val eLeft = (left + visPx - 2).coerceAtMost(width - emoteSize)
                        val eTop = (top - emoteSize / 2).coerceAtLeast(0)
                        visitorEmoteRect.set(eLeft, eTop, eLeft + emoteSize, eTop + emoteSize)
                        canvas.drawBitmap(emoteBmp, null, visitorEmoteRect, pixelPaint)
                    }
                }
            }
        }

        // 7b. Crisp 1-2px dust puffs on jump, landing, sprint, kick & braking
        for (puff in zoneOverlay.dustPuffs) {
            val alphaByte = ((1f - puff.progress).coerceIn(0f, 1f) * 205f).roundToInt()
            if (alphaByte <= 8) continue
            val half = (px * (0.7f + puff.sizeScale * 0.45f)).coerceAtLeast(1.5f)
            val x = puff.xPx
            val y = puff.yPx
            pixelPaint.color = (PetPalette.OUTLINE and 0x00FFFFFF) or ((alphaByte / 3) shl 24)
            canvas.drawRect(x - half - 1f, y - half - 1f, x + half + 1f, y + half + 1f, pixelPaint)
            pixelPaint.color = (PetPalette.BODY_SHADOW and 0x00FFFFFF) or (alphaByte shl 24)
            canvas.drawRect(x - half, y - half, x + half, y + half, pixelPaint)
            pixelPaint.color = (PetPalette.BODY_CREAM and 0x00FFFFFF) or (alphaByte shl 24)
            canvas.drawRect(x - half * 0.5f, y - half * 0.5f, x + half * 0.5f, y + half * 0.5f, pixelPaint)
        }

        // 7c. Interactive tilt play ball (crisp cozy pixel ball with rotating stripe)
        zoneOverlay.ball?.let { ball ->
            val r = ball.radiusPx.coerceAtLeast(2.5f * px)
            val cx = ball.xPx
            val cy = ball.yPx
            val floorDist = (petFloorYPx - (cy + r)).coerceAtLeast(0f)
            if (floorDist < 3f * px) {
                pixelPaint.color = 0x33000000
                canvas.drawRect(cx - r * 0.8f, petFloorYPx - px, cx + r * 0.8f, petFloorYPx, pixelPaint)
            }
            pixelPaint.color = PetPalette.OUTLINE
            canvas.drawRect(cx - r, cy - r + px * 0.5f, cx + r, cy + r - px * 0.5f, pixelPaint)
            canvas.drawRect(cx - r + px * 0.5f, cy - r, cx + r - px * 0.5f, cy + r, pixelPaint)
            val inner = (r - px * 0.7f).coerceAtLeast(px)
            pixelPaint.color = PetPalette.WARM_RED
            canvas.drawRect(cx - inner, cy - inner, cx + inner, cy + inner, pixelPaint)
            val phase = ((ball.spinPhase % 4) + 4) % 4
            pixelPaint.color = PetPalette.STEEL_BLUE
            when (phase) {
                0, 2 -> canvas.drawRect(cx - inner, cy - px * 0.45f, cx + inner, cy + px * 0.45f, pixelPaint)
                else -> canvas.drawRect(cx - px * 0.45f, cy - inner, cx + px * 0.45f, cy + inner, pixelPaint)
            }
            pixelPaint.color = PetPalette.BODY_CREAM
            val sx = if (phase < 2) cx - inner * 0.55f else cx + inner * 0.1f
            val sy = if (phase % 2 == 0) cy - inner * 0.55f else cy + inner * 0.1f
            canvas.drawRect(sx, sy, sx + px, sy + px, pixelPaint)
        }

        // 8. Live calibration guide lines: zone start blue, camera edges orange, camera bottom green,
        //    zone end red. The line being edited is thicker and fully opaque.
        val g = guides
        if (calibrationVisible && calibrationAlpha > 0.01f && g != null) {
            val lineH = height.toFloat().coerceAtLeast(petFloorYPx)
            fun alphaFor(line: CalibrationLine): Int {
                val dim = if (activeLine == null || activeLine == line) 1f else 0.55f
                return (calibrationAlpha * dim * 245f).roundToInt().coerceIn(0, 255)
            }
            fun widthFor(line: CalibrationLine): Float =
                ((if (activeLine == line) 3f else 2f) * density).coerceAtLeast(2f)
            fun vertical(line: CalibrationLine, x: Float, color: Int) {
                val w = widthFor(line)
                val a = alphaFor(line)
                val border = (1f * density).coerceAtLeast(1f)
                val lx = x.coerceIn(0f, (width - w).coerceAtLeast(0f))
                pixelPaint.color = (PetPalette.OUTLINE and 0x00FFFFFF) or (a shl 24)
                canvas.drawRect(lx - border, 0f, lx + w + border, lineH, pixelPaint)
                pixelPaint.color = (color and 0x00FFFFFF) or (a shl 24)
                canvas.drawRect(lx, 0f, lx + w, lineH, pixelPaint)
            }
            vertical(CalibrationLine.LEFT_ZONE_START, g.leftZoneStartX, PetPalette.ICE_BLUE)
            if (g.hasCamera) {
                // Camera edges: the line sits on the outside of the hole, so it marks the edge itself.
                vertical(CalibrationLine.CAMERA_LEFT, g.cameraLeftX - widthFor(CalibrationLine.CAMERA_LEFT), PetPalette.WARM_ORANGE)
                vertical(CalibrationLine.CAMERA_RIGHT, g.cameraRightX, PetPalette.WARM_ORANGE)
                val w = widthFor(CalibrationLine.CAMERA_BOTTOM)
                val a = alphaFor(CalibrationLine.CAMERA_BOTTOM)
                val pad = 8f * density
                val y = g.cameraBottomY.coerceIn(0f, (lineH - w).coerceAtLeast(0f))
                pixelPaint.color = (PetPalette.OUTLINE and 0x00FFFFFF) or (a shl 24)
                canvas.drawRect(g.cameraLeftX - pad, y - density, g.cameraRightX + pad, y + w + density, pixelPaint)
                pixelPaint.color = (PetPalette.SAGE_GREEN and 0x00FFFFFF) or (a shl 24)
                canvas.drawRect(g.cameraLeftX - pad, y, g.cameraRightX + pad, y + w, pixelPaint)
            }
            vertical(CalibrationLine.RIGHT_ZONE_END, g.rightZoneEndX, PetPalette.WARM_RED)
        }
    }

    // ------------------------------------------------------------------ point 7: rooms

    /** Main colour of a collected item (its most common non-outline pixel), for the treasure jar. */
    private val jarItemColors = HashMap<HomeItemKind, Int>()

    private fun jarColor(kind: HomeItemKind): Int = jarItemColors.getOrPut(kind) {
        val ch = HomeItemSprites.pixels(kind).map { it.ch }.filter { it != '#' }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 'Y'
        PetPalette.charToColor(ch)
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun drawRoom(canvas: Canvas, room: ZoneRoomSnapshot) {
        val u = room.unit.coerceAtLeast(1f)
        val floor = petFloorYPx
        val tick = room.tick

        // Balcony sky behind the furniture.
        val span = (room.stripRight - room.stripLeft).coerceAtLeast(u)
        // The sky belongs to the complete balcony; while it grows out of the floor there is only the furniture.
        when (if (room.appear >= 1f) room.sky else RoomSky.NONE) {
            RoomSky.SUN -> {
                val cx = room.stripLeft + span * 0.22f
                val cy = floor - 19f * u
                pixelPaint.color = PetPalette.HONEY_YELLOW
                canvas.drawRect(cx - u, cy - u, cx + 2f * u, cy + 2f * u, pixelPaint)
                pixelPaint.color = withAlpha(PetPalette.HONEY_YELLOW, if ((tick / 4) % 2 == 0) 200 else 110)
                canvas.drawRect(cx, cy - 3f * u, cx + u, cy - 2f * u, pixelPaint)
                canvas.drawRect(cx, cy + 3f * u, cx + u, cy + 4f * u, pixelPaint)
                canvas.drawRect(cx - 3f * u, cy, cx - 2f * u, cy + u, pixelPaint)
                canvas.drawRect(cx + 3f * u, cy, cx + 4f * u, cy + u, pixelPaint)
            }
            RoomSky.RAIN -> {
                pixelPaint.color = PetPalette.ICE_BLUE
                for (i in 0 until 7) {
                    val x = room.stripLeft + ((i * 0.17f + 0.05f) % 0.96f) * span
                    val y = floor - 22f * u + ((tick * 2 + i * 7) % 20) * u
                    canvas.drawRect(x, y, x + u * 0.7f, y + 1.6f * u, pixelPaint)
                }
            }
            RoomSky.STARS -> {
                for (i in 0 until 6) {
                    val x = room.stripLeft + ((i * 0.23f + 0.07f) % 0.95f) * span
                    val y = floor - (14f + (i * 5) % 9) * u
                    val bright = (tick / 5 + i) % 3 != 0
                    pixelPaint.color = if (bright) PetPalette.HONEY_YELLOW else withAlpha(PetPalette.BODY_CREAM, 120)
                    canvas.drawRect(x, y, x + u, y + u, pixelPaint)
                }
            }
            RoomSky.NONE -> Unit
        }

        // Dec. 2026 „Stil E“: soft light pools behind the furniture (lamp, night light, kitchen, TV, oven).
        for (f in room.furniture) {
            val bx = f.x
            val by = floor - f.dy * u
            when (f.piece) {
                RoomFurniture.FLOOR_LAMP -> if (room.lampLevel > 0) {
                    drawGlow(canvas, bx + 4.5f * u, by - 24f * u, u, PetPalette.HONEY_YELLOW, LAMP_GLOW[room.lampLevel.coerceIn(0, 3)])
                }
                RoomFurniture.NIGHT_LAMP -> if (room.nightLight) {
                    val flicker = if ((tick / 6) % 2 == 0) 1f else 0.85f
                    drawGlow(canvas, bx + 4.5f * u, by - 16.5f * u, u, nightLightColor(room), 1.1f * flicker)
                }
                RoomFurniture.STOVE -> {
                    drawGlow(canvas, bx + 12f * u, by - 27f * u, u, PetPalette.HONEY_YELLOW, 0.7f)
                    if (room.ovenOn) drawGlow(canvas, bx + 12f * u, by - 8.5f * u, u, PetPalette.WARM_ORANGE, 0.45f, small = true)
                }
                RoomFurniture.TV_LOWBOARD -> if (f.open) {
                    val phase = (tick / 5) % 4
                    drawGlow(canvas, bx + 6.5f * u, by - 13.5f * u, u, PetPalette.ICE_BLUE, if (phase % 2 == 0) 0.6f else 0.85f)
                }
                else -> Unit
            }
        }

        for (f in room.furniture) {
            // Backdrops (tiles, railing) are drawn pale so they stay behind the furniture; a wide railing repeats.
            // Furniture the pet does not use right now is drawn at the user's „Möbel sichtbar“ opacity.
            val useAlpha = if (f.inUse) 255 else room.idleAlpha.coerceIn(0, 255)
            if (useAlpha == 0) continue
            val alpha = (if (f.piece.faded) FADED_BACKDROP_ALPHA else 255) * useAlpha / 255
            val grown = room.appear * RoomCompositions.MAX_HEIGHT_UNITS
            val pixels = RoomLineArt.pixels(f.piece, f.level, f.open)
            var offset = 0
            while (offset < f.widthUnits) {
                for (p in pixels) {
                    val dx = p.dx + offset
                    if (dx >= f.widthUnits || p.dyFromFloor + f.dy > grown) continue
                    pixelPaint.color = if (alpha < 255) withAlpha(p.color, alpha) else p.color
                    val left = f.x + dx * u
                    val bottom = floor - (p.dyFromFloor + f.dy) * u
                    canvas.drawRect(left, bottom - u, left + u, bottom, pixelPaint)
                }
                offset += f.piece.widthPx
            }
            if (f.piece == RoomFurniture.JAR && room.jarItems.isNotEmpty()) {
                // Each find fills three cells of the jar, bottom first: it visibly gets fuller.
                room.jarItems.forEachIndexed { i, kind ->
                    val c = RoomLineArt.mix(jarColor(kind), 0xFF121214.toInt(), 0.3f)
                    pixelPaint.color = if (useAlpha < 255) withAlpha(c, useAlpha) else c
                    for (cell in 0 until 3) {
                        val (dx, dy) = RoomSprites.JAR_CELLS.getOrNull(i * 3 + cell) ?: continue
                        val left = f.x + dx * u
                        val bottom = floor - dy * u
                        canvas.drawRect(left, bottom - u, left + u, bottom, pixelPaint)
                    }
                }
            }
            if (f.piece == RoomFurniture.CHRISTMAS_TREE) {
                fun cell(dx: Int, dy: Int, color: Int) {
                    pixelPaint.color = withAlpha(color, useAlpha)
                    val bottom = floor - (dy + f.dy) * u
                    canvas.drawRect(f.x + dx * u, bottom - u, f.x + (dx + 1) * u, bottom, pixelPaint)
                }
                RoomSprites.TREE_STAR.forEach { (dx, dy) -> cell(dx, dy, PetPalette.HONEY_YELLOW) }
                RoomSprites.TREE_LIGHTS.forEachIndexed { i, p ->
                    val lit = i % 2 == room.treeLights
                    cell(p.dx, p.dyFromFloor, RoomLineArt.mix(PetPalette.charToColor(p.ch), 0xFF121214.toInt(), if (lit) 0f else 0.55f))
                }
            }
            if (f.open && f.piece == RoomFurniture.TV_LOWBOARD) {
                // TV is on: the picture changes now and then (soft flicker of the lit screen).
                val phase = (room.tick / 5) % 4
                val left = f.x + 2 * u
                val bottom = floor - (10 + f.dy) * u
                pixelPaint.color = withAlpha(
                    if (phase == 1) PetPalette.SAGE_GREEN else if (phase == 3) PetPalette.WARM_ORANGE else PetPalette.ICE_BLUE,
                    if (phase % 2 == 0) 40 else 85
                )
                canvas.drawRect(left, bottom - 7 * u, left + 9 * u, bottom, pixelPaint)
            }
            if (room.ovenOn && f.piece == RoomFurniture.STOVE) {
                // Something is baking: a small orange light in the oven window, gently pulsing.
                val strong = (tick / 4) % 3 != 0
                pixelPaint.color = RoomLineArt.mix(PetPalette.WARM_ORANGE, 0xFF121214.toInt(), if (strong) 0.2f else 0.4f)
                val bottom = floor - (7 + f.dy) * u
                canvas.drawRect(f.x + 5f * u, bottom - 3f * u, f.x + 19f * u, bottom, pixelPaint)
                pixelPaint.color = withAlpha(PetPalette.HONEY_YELLOW, if (strong) 110 else 60)
                canvas.drawRect(f.x + 8f * u, bottom - 1f * u, f.x + 16f * u, bottom, pixelPaint)
            }
            if (room.nightLight && f.piece == RoomFurniture.NIGHT_LAMP) {
                // The shade lights up in the chosen colour (orange or red).
                pixelPaint.color = RoomLineArt.mix(nightLightColor(room), 0xFF121214.toInt(), 0.15f)
                val bottom = floor - (15 + f.dy) * u
                canvas.drawRect(f.x + 2f * u, bottom - 3f * u, f.x + 7f * u, bottom, pixelPaint)
            }
            if (room.bathFoam && f.piece == RoomFurniture.BATHTUB) {
                val top = floor - f.piece.surfacePx * u
                for (i in 1 until f.piece.widthPx - 4 step 2) {
                    val bob = if ((tick / 3 + i) % 4 == 0) u else 0f
                    pixelPaint.color = PetPalette.BODY_CREAM
                    canvas.drawRect(f.x + i * u, top - 1.5f * u - bob, f.x + (i + 2) * u, top + 0.5f * u, pixelPaint)
                    pixelPaint.color = PetPalette.ICE_BLUE
                    canvas.drawRect(f.x + (i + 1) * u, top - 1.5f * u - bob, f.x + (i + 1.6f) * u, top - 0.9f * u - bob, pixelPaint)
                }
            }
            if (f.piece == RoomFurniture.BED) room.blanket?.let { b -> drawBlanket(canvas, b, floor - (6 + f.dy) * u, u) }
        }

        room.door?.let { drawRoomDoor(canvas, it) }
    }

    /** Rising: a bright dot with a short tail. Burst: pixels flying apart in two rings, fading out. */
    private fun drawFirework(canvas: Canvas, f: ZoneFirework, px: Float) {
        val color = FIREWORK_COLORS[f.colorIndex % FIREWORK_COLORS.size]
        val half = px / 2f
        fun dot(x: Float, y: Float, c: Int, alpha: Int) {
            pixelPaint.color = withAlpha(c, alpha)
            canvas.drawRect(x - half, y - half, x + half, y + half, pixelPaint)
        }
        if (f.burst <= 0f) {
            dot(f.xPx, f.yPx, PetPalette.HONEY_YELLOW, 255)
            if (f.yPx + 2f * px < petFloorYPx) dot(f.xPx, f.yPx + px, color, 150)
            return
        }
        val spread = 1f - (1f - f.burst) * (1f - f.burst)
        val alpha = ((1f - f.burst) * 1.6f * 255f).roundToInt().coerceIn(0, 255)
        for (i in 0 until 12) {
            val angle = i * (Math.PI / 6.0)
            val r = (f.radiusPx - half) * spread * (if (i % 2 == 0) 1f else 0.6f)
            dot(
                f.xPx + (kotlin.math.cos(angle) * r).toFloat(),
                f.yPx + (kotlin.math.sin(angle) * r).toFloat(),
                if (i % 2 == 0) color else PetPalette.HONEY_YELLOW,
                alpha
            )
        }
    }

    private fun nightLightColor(room: ZoneRoomSnapshot): Int =
        if (room.nightLightRed) PetPalette.WARM_RED else PetPalette.WARM_ORANGE

    /** Three soft pixel-free rings of light around ([cx], [cy]); [strength] 1 = the „D1“ glow. */
    private fun drawGlow(canvas: Canvas, cx: Float, cy: Float, u: Float, color: Int, strength: Float, small: Boolean = false) {
        if (strength <= 0f) return
        val radii = if (small) GLOW_RADII_SMALL else GLOW_RADII
        for (i in radii.indices) {
            pixelPaint.color = withAlpha(color, (GLOW_ALPHAS[i] * strength).roundToInt().coerceIn(0, 255))
            canvas.drawCircle(cx, cy, radii[i] * u, pixelPaint)
        }
    }

    /** The blue blanket pulled up over the tucked-in pet: from the bed's blanket up to [ZoneBlanket.topY]. */
    private fun drawBlanket(canvas: Canvas, b: com.pixelpet.companion.engine.ZoneBlanket, bottomY: Float, u: Float) {
        if (b.topY >= bottomY - u) return
        val fill = RoomLineArt.accentColor('B') ?: return
        pixelPaint.color = fill
        canvas.drawRect(b.left, b.topY + u, b.right, bottomY, pixelPaint)
        canvas.drawRect(b.left + u, b.topY, b.right - u, b.topY + u, pixelPaint)
        // calm cream outline: top edge and the two rounded ends
        pixelPaint.color = RoomLineArt.LINE
        canvas.drawRect(b.left + u, b.topY - u, b.right - u, b.topY, pixelPaint)
        canvas.drawRect(b.left, b.topY, b.left + u, b.topY + u, pixelPaint)
        canvas.drawRect(b.right - u, b.topY, b.right, b.topY + u, pixelPaint)
        canvas.drawRect(b.left - u, b.topY + u, b.left, bottomY, pixelPaint)
        canvas.drawRect(b.right, b.topY + u, b.right + u, bottomY, pixelPaint)
    }

    /** The single room door left of the camera: posts, lintel, dark opening and one leaf swinging out to the left. */
    private fun drawRoomDoor(canvas: Canvas, door: ZoneRoomDoor) {
        // The door is sized to the pet (not to the furniture scale): width = DOOR_WIDTH_UNITS pet pixels.
        val u = (door.rightPx - door.leftPx) / RoomDoorAnimator.DOOR_WIDTH_UNITS
        val sc = door.scale.coerceIn(0f, 1f)
        if (sc <= 0.01f) return
        val height = RoomDoorAnimator.DOOR_HEIGHT_UNITS * u * sc
        val bottom = door.floorYPx
        val top = bottom - height
        val post = RoomDoorAnimator.POST_UNITS * u
        val left = door.leftPx
        val right = door.rightPx
        // Frame
        pixelPaint.color = PetPalette.OUTLINE
        canvas.drawRect(left, top, right, bottom, pixelPaint)
        pixelPaint.color = PetPalette.WARM_WOOD
        canvas.drawRect(left + u * 0.5f, top + u * 0.5f, left + post, bottom, pixelPaint)
        canvas.drawRect(right - post, top + u * 0.5f, right - u * 0.5f, bottom, pixelPaint)
        canvas.drawRect(left + u * 0.5f, top + u * 0.5f, right - u * 0.5f, top + 1.5f * u, pixelPaint)
        // Opening: dark inside, the closed part of the leaf covers it from the left.
        val openL = left + post
        val openR = right - post
        val openTop = top + 1.5f * u
        val openness = door.openness.coerceIn(0f, 1f)
        pixelPaint.color = PetPalette.OUTLINE
        canvas.drawRect(openL, openTop, openR, bottom, pixelPaint)
        val leafW = (openR - openL) * (1f - openness)
        if (leafW > 0.5f) {
            pixelPaint.color = PetPalette.WARM_ORANGE
            canvas.drawRect(openL, openTop, openL + leafW, bottom, pixelPaint)
            pixelPaint.color = PetPalette.HONEY_YELLOW
            val knobY = openTop + (bottom - openTop) * 0.55f
            canvas.drawRect(openL + leafW - 1.2f * u, knobY, openL + leafW - 0.4f * u, knobY + 0.8f * u, pixelPaint)
        }
        // Swung-out leaf in front of the left post.
        val outW = 3f * u * openness
        if (outW > 0.5f) {
            pixelPaint.color = PetPalette.OUTLINE
            canvas.drawRect(left - outW - u * 0.5f, openTop, left, bottom, pixelPaint)
            pixelPaint.color = PetPalette.WARM_ORANGE
            canvas.drawRect(left - outW, openTop + u * 0.5f, left - u * 0.5f, bottom, pixelPaint)
        }
    }
}
