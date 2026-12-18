package com.pixelpet.companion.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetSpriteProvider
import com.pixelpet.companion.engine.SpriteRenderer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/**
 * Lightweight native Canvas View rendering the 24x24 Micro-Companion with crisp nearest-neighbor
 * scaling (no anti-aliasing) and gesture disambiguation for tap, petting (rubbing), and drag/throw.
 */
class PetView(
    context: Context,
    private val spriteProvider: PetSpriteProvider = SpriteRenderer(),
) : View(context) {

    interface PetInteractionListener {
        fun onTouchDown()
        fun onPetted()
        fun onDragStarted()
        fun onDragMoved(newXPx: Float, newYPx: Float)
        fun onDragEnded(throwVxPxPerSec: Float, throwVyPxPerSec: Float)
        fun onTapped()
    }

    var interactionListener: PetInteractionListener? = null
    var windowOriginProvider: (() -> Pair<Int, Int>)? = null

    private var currentAppearance: PetAppearance = PetAppearance(
        pose = PetPose.IDLE,
        emotion = PetEmotion.NEUTRAL,
    )
    private var currentDirection: PetDirection = PetDirection.RIGHT
    private var currentEmoteOnLeft: Boolean = false
    private var currentShadowScale: Float = 1f
    private var currentHiddenRect: RectF? = null
    private var currentHiddenBelowRect: RectF? = null
    private var currentRotationDeg: Float = 0f
    private val emoteDestRect = Rect()

    private val pixelPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val shadowPaint = Paint().apply {
        isAntiAlias = false
        isDither = false
        style = Paint.Style.FILL
        color = 0x33000000
    }
    private val destRect = Rect()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downRawX = 0f
    private var downRawY = 0f
    private var prevRawX = 0f
    private var prevRawY = 0f
    private var startWindowX = 0f
    private var startWindowY = 0f
    private var totalTravelPx = 0f
    private var lastHorizontalSign = 0f
    private var horizontalAccumPx = 0f
    private var directionReversals = 0
    private var hasDraggedBeyondSlop = false
    private var petTriggeredInSequence = false

    private val sampleRawX = FloatArray(VELOCITY_SAMPLE_COUNT)
    private val sampleRawY = FloatArray(VELOCITY_SAMPLE_COUNT)
    private val sampleTimeMs = LongArray(VELOCITY_SAMPLE_COUNT)
    private var sampleWriteIndex = 0
    private var sampleCount = 0

    init {
        contentDescription = context.getString(R.string.pet_content_description)
        isClickable = true
    }

    /**
     * Only triggers a redraw when the visible pose, emotion, blink state, gaze, props, shadow, rotation, or direction changed.
     */
    fun render(
        appearance: PetAppearance,
        direction: PetDirection,
        emoteOnLeft: Boolean = currentEmoteOnLeft,
        shadowScale: Float = 1f,
        rotationDeg: Float = 0f,
        hiddenRect: RectF? = null,
        hiddenBelowRect: RectF? = null
    ) {
        val clampedShadow = shadowScale.coerceIn(0f, 1f)
        if (currentAppearance == appearance &&
            currentDirection == direction &&
            currentEmoteOnLeft == emoteOnLeft &&
            abs(currentShadowScale - clampedShadow) < 0.01f &&
            abs(currentRotationDeg - rotationDeg) < 0.25f &&
            currentHiddenRect == hiddenRect &&
            currentHiddenBelowRect == hiddenBelowRect
        ) {
            return
        }
        currentAppearance = appearance
        currentDirection = direction
        currentEmoteOnLeft = emoteOnLeft
        currentShadowScale = clampedShadow
        currentRotationDeg = rotationDeg
        currentHiddenRect = hiddenRect
        currentHiddenBelowRect = hiddenBelowRect
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = spriteProvider.getBitmap(currentAppearance)
        if (bitmap.isRecycled) return
        // Camera hole / tunnel: nothing of the pet (shadow, sprite, emote) is drawn in this area.
        // Furniture front (couch, bed, tub): the pet sits in it, the room below shows through.
        val hidden = currentHiddenRect
        val hiddenBelow = currentHiddenBelowRect
        if (hidden != null || hiddenBelow != null) {
            canvas.save()
            if (hidden != null) canvas.clipOutRect(hidden)
            if (hiddenBelow != null) canvas.clipOutRect(hiddenBelow)
        }
        drawPet(canvas, bitmap)
        if (hidden != null || hiddenBelow != null) canvas.restore()
    }

    private fun drawPet(canvas: Canvas, bitmap: android.graphics.Bitmap) {

        val petSizePx = height.coerceAtLeast(1)
        val sideGutterPx = ((width - petSizePx) / 2).coerceAtLeast(0)
        destRect.set(sideGutterPx, 0, sideGutterPx + petSizePx, petSizePx)

        val cx = sideGutterPx + petSizePx * 0.5f
        val cy = petSizePx * 0.5f

        // Subtle 1px ground-contact shadow beneath feet (fades/shrinks on jump & Zero-G)
        if (currentShadowScale > 0.05f) {
            val px = (petSizePx / 24f).coerceAtLeast(1.5f)
            val halfWidth = petSizePx * 0.26f * currentShadowScale
            val top = (petSizePx.toFloat() - px).coerceAtLeast(0f)
            canvas.drawRect(cx - halfWidth, top, cx + halfWidth, petSizePx.toFloat(), shadowPaint)
        }

        val needRotate = abs(currentRotationDeg) > 0.25f
        val needFlip = currentDirection == PetDirection.LEFT
        if (needRotate || needFlip) {
            canvas.save()
            if (needRotate) {
                canvas.rotate(currentRotationDeg, cx, cy)
            }
            if (needFlip) {
                canvas.scale(-1f, 1f, cx, cy)
            }
            canvas.drawBitmap(bitmap, null, destRect, pixelPaint)
            canvas.restore()
        } else {
            canvas.drawBitmap(bitmap, null, destRect, pixelPaint)
        }

        val emote = currentAppearance.emote
        if (emote != com.pixelpet.companion.engine.PetEmote.NONE) {
            val emoteBitmap = spriteProvider.getEmoteBitmap(emote, tailOnRight = currentEmoteOnLeft)
            if (!emoteBitmap.isRecycled) {
                val emoteSizePx = ((petSizePx * 9f) / 24f).toInt().coerceAtLeast(9)
                val emoteTop = ((petSizePx * 2f) / 24f).toInt()
                val overlapPx = ((petSizePx * 2f) / 24f).toInt()
                val emoteLeft = if (currentEmoteOnLeft) {
                    (sideGutterPx + overlapPx - emoteSizePx).coerceAtLeast(0)
                } else {
                    (sideGutterPx + petSizePx - overlapPx).coerceAtMost(width - emoteSizePx)
                }
                emoteDestRect.set(
                    emoteLeft,
                    emoteTop,
                    emoteLeft + emoteSizePx,
                    emoteTop + emoteSizePx
                )
                canvas.drawBitmap(emoteBitmap, null, emoteDestRect, pixelPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dragThreshold = maxOf(touchSlop * 2.5f, width * 0.85f)
        val strokeReversalThreshold = maxOf(touchSlop * 0.6f, width * 0.2f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                prevRawX = event.rawX
                prevRawY = event.rawY
                val (winX, winY) = windowOriginProvider?.invoke() ?: (0 to 0)
                startWindowX = winX.toFloat()
                startWindowY = winY.toFloat()
                totalTravelPx = 0f
                lastHorizontalSign = 0f
                horizontalAccumPx = 0f
                directionReversals = 0
                hasDraggedBeyondSlop = false
                petTriggeredInSequence = false
                resetSamples(event.rawX, event.rawY, event.eventTime)
                interactionListener?.onTouchDown()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                recordSample(event.rawX, event.rawY, event.eventTime)
                val stepDx = event.rawX - prevRawX
                val stepDy = event.rawY - prevRawY
                prevRawX = event.rawX
                prevRawY = event.rawY
                totalTravelPx += hypot(stepDx.toDouble(), stepDy.toDouble()).toFloat()

                if (!hasDraggedBeyondSlop && !petTriggeredInSequence) {
                    if (abs(stepDx) > 1.5f) {
                        val s = sign(stepDx)
                        if (lastHorizontalSign == 0f) {
                            lastHorizontalSign = s
                            horizontalAccumPx = abs(stepDx)
                        } else if (s == lastHorizontalSign) {
                            horizontalAccumPx += abs(stepDx)
                        } else if (horizontalAccumPx >= strokeReversalThreshold) {
                            directionReversals++
                            lastHorizontalSign = s
                            horizontalAccumPx = abs(stepDx)
                        }
                    }

                    if (directionReversals >= 1) {
                        petTriggeredInSequence = true
                        interactionListener?.onPetted()
                        return true
                    }
                }

                val netDx = event.rawX - downRawX
                val netDy = event.rawY - downRawY
                val netDist = hypot(netDx.toDouble(), netDy.toDouble()).toFloat()
                if (!petTriggeredInSequence && !hasDraggedBeyondSlop && netDist >= dragThreshold) {
                    hasDraggedBeyondSlop = true
                    interactionListener?.onDragStarted()
                }
                if (hasDraggedBeyondSlop) {
                    interactionListener?.onDragMoved(
                        newXPx = startWindowX + netDx,
                        newYPx = startWindowY + netDy,
                    )
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                recordSample(event.rawX, event.rawY, event.eventTime)
                when {
                    hasDraggedBeyondSlop -> {
                        val (vx, vy) = computeThrowVelocityPxPerSec()
                        interactionListener?.onDragEnded(vx, vy)
                    }

                    petTriggeredInSequence -> Unit

                    totalTravelPx > touchSlop -> {
                        interactionListener?.onPetted()
                    }

                    else -> {
                        performClick()
                        interactionListener?.onTapped()
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (hasDraggedBeyondSlop) {
                    interactionListener?.onDragEnded(0f, 0f)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun release() {
        spriteProvider.release()
    }

    private fun resetSamples(rawX: Float, rawY: Float, eventTimeMs: Long) {
        sampleWriteIndex = 0
        sampleCount = 0
        recordSample(rawX, rawY, eventTimeMs)
    }

    private fun recordSample(rawX: Float, rawY: Float, eventTimeMs: Long) {
        sampleRawX[sampleWriteIndex] = rawX
        sampleRawY[sampleWriteIndex] = rawY
        sampleTimeMs[sampleWriteIndex] = eventTimeMs
        sampleWriteIndex = (sampleWriteIndex + 1) % VELOCITY_SAMPLE_COUNT
        if (sampleCount < VELOCITY_SAMPLE_COUNT) {
            sampleCount++
        }
    }

    private fun computeThrowVelocityPxPerSec(): Pair<Float, Float> {
        if (sampleCount < 2) return 0f to 0f

        val latestIndex = (sampleWriteIndex - 1 + VELOCITY_SAMPLE_COUNT) % VELOCITY_SAMPLE_COUNT
        val latestTime = sampleTimeMs[latestIndex]
        val latestX = sampleRawX[latestIndex]
        val latestY = sampleRawY[latestIndex]

        var anchorIndex = -1
        for (offset in sampleCount - 1 downTo 1) {
            val idx = (sampleWriteIndex - 1 - offset + VELOCITY_SAMPLE_COUNT) % VELOCITY_SAMPLE_COUNT
            val ageMs = latestTime - sampleTimeMs[idx]
            if (ageMs in MIN_THROW_WINDOW_MS..MAX_THROW_WINDOW_MS) {
                anchorIndex = idx
                break
            }
        }

        if (anchorIndex == -1) {
            val prevIndex = (latestIndex - 1 + VELOCITY_SAMPLE_COUNT) % VELOCITY_SAMPLE_COUNT
            val dtFallback = latestTime - sampleTimeMs[prevIndex]
            if (dtFallback <= 0L || dtFallback > MAX_THROW_WINDOW_MS) {
                return 0f to 0f
            }
            anchorIndex = prevIndex
        }

        val dtMs = latestTime - sampleTimeMs[anchorIndex]
        if (dtMs <= 0L) return 0f to 0f

        val vx = (latestX - sampleRawX[anchorIndex]) * 1000f / dtMs.toFloat()
        val vy = (latestY - sampleRawY[anchorIndex]) * 1000f / dtMs.toFloat()
        return vx to vy
    }

    companion object {
        private const val VELOCITY_SAMPLE_COUNT = 6
        private const val MIN_THROW_WINDOW_MS = 16L
        private const val MAX_THROW_WINDOW_MS = 140L
    }
}
