package com.pixelpet.companion.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetSpriteProvider
import com.pixelpet.companion.engine.SpriteRenderer
import com.pixelpet.companion.engine.ZoneOverlaySnapshot
import com.pixelpet.companion.engine.ZoneWeatherEffect
import com.pixelpet.companion.sprites.PetPalette
import kotlin.math.roundToInt

/**
 * Strictly non-touchable status-bar zone layer rendering:
 * 1) Live calibration boundary guide line (2dp wide at exact maxX edge while slider is dragged + ~1s fade)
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
    private var boundaryLineXPx: Float = 700f
    private var leftBoundaryLineXPx: Float = -1f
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
        boundaryLineXPx: Float,
        leftBoundaryLineXPx: Float = -1f,
        cameraEdgeXPx: Float = minZoneXPx,
        cameraOnRight: Boolean = false
    ) {
        val changed = this.density != density ||
            this.petSizePx != petSizePx ||
            this.petFloorYPx != petFloorYPx ||
            this.minZoneXPx != minZoneXPx ||
            this.maxZoneXPx != maxZoneXPx ||
            this.boundaryLineXPx != boundaryLineXPx ||
            this.leftBoundaryLineXPx != leftBoundaryLineXPx ||
            this.cameraEdgeXPx != cameraEdgeXPx ||
            this.cameraOnRight != cameraOnRight
        this.density = density
        this.petSizePx = petSizePx
        this.petFloorYPx = petFloorYPx
        this.minZoneXPx = minZoneXPx
        this.maxZoneXPx = maxZoneXPx
        this.boundaryLineXPx = boundaryLineXPx
        this.leftBoundaryLineXPx = leftBoundaryLineXPx
        this.cameraEdgeXPx = cameraEdgeXPx
        this.cameraOnRight = cameraOnRight
        if (changed) invalidate()
    }

    fun updateCalibration(visible: Boolean, alpha: Float) {
        if (calibrationVisible == visible && calibrationAlpha == alpha) return
        calibrationVisible = visible
        calibrationAlpha = alpha.coerceIn(0f, 1f)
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

        // 8. Live right-boundary calibration guide line (2dp crisp vertical marker at maxX right edge)
        if (calibrationVisible && calibrationAlpha > 0.01f) {
            val lineW = (2f * density).coerceAtLeast(2f)
            val borderW = (1f * density).coerceAtLeast(1f)
            val x = boundaryLineXPx.coerceIn(0f, (width - lineW).coerceAtLeast(0f))
            val lineH = height.toFloat().coerceAtLeast(petFloorYPx)
            val alphaByte = (calibrationAlpha * 245f).roundToInt().coerceIn(0, 255)

            pixelPaint.color = (PetPalette.OUTLINE and 0x00FFFFFF) or (alphaByte shl 24)
            canvas.drawRect(x - borderW, 0f, x + lineW + borderW, lineH, pixelPaint)

            pixelPaint.color = (PetPalette.WARM_RED and 0x00FFFFFF) or (alphaByte shl 24)
            canvas.drawRect(x, 0f, x + lineW, lineH, pixelPaint)

            // Start of the home zone left of the camera (right after the clock)
            if (leftBoundaryLineXPx >= 0f) {
                val lx = leftBoundaryLineXPx.coerceIn(0f, (width - lineW).coerceAtLeast(0f))
                pixelPaint.color = (PetPalette.OUTLINE and 0x00FFFFFF) or (alphaByte shl 24)
                canvas.drawRect(lx - borderW, 0f, lx + lineW + borderW, lineH, pixelPaint)
                pixelPaint.color = (PetPalette.ICE_BLUE and 0x00FFFFFF) or (alphaByte shl 24)
                canvas.drawRect(lx, 0f, lx + lineW, lineH, pixelPaint)
            }
        }
    }
}
