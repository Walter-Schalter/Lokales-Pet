package com.pixelpet.companion.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.MicroCompanionSpriteProvider
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetSpriteProvider
import kotlin.math.hypot

/**
 * Lightweight native Canvas View rendering the 24x24 Micro-Companion with crisp nearest-neighbor
 * scaling (no anti-aliasing) and raw-screen-coordinate touch tracking for tap, drag & throw.
 */
class PetView(
    context: Context,
    private val spriteProvider: PetSpriteProvider = MicroCompanionSpriteProvider(),
) : View(context) {

    interface PetInteractionListener {
        fun onTouchDown()
        fun onDragStarted()
        fun onDragMoved(newXPx: Float, newYPx: Float)
        fun onDragEnded(throwVxPxPerSec: Float, throwVyPxPerSec: Float)
        fun onTapped()
    }

    var interactionListener: PetInteractionListener? = null
    var windowOriginProvider: (() -> Pair<Int, Int>)? = null

    private var currentAppearance: PetAppearance = PetAppearance(
        pose = PetPose.IDLE,
        emotion = PetEmotion.IDLE,
    )
    private var currentDirection: PetDirection = PetDirection.RIGHT

    private val pixelPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val destRect = Rect()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downRawX = 0f
    private var downRawY = 0f
    private var startWindowX = 0f
    private var startWindowY = 0f
    private var hasDraggedBeyondSlop = false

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
     * Only triggers a redraw when the visible pose, emotion, blink state, Zzz, or direction changed.
     */
    fun render(appearance: PetAppearance, direction: PetDirection) {
        if (currentAppearance == appearance && currentDirection == direction) {
            return
        }
        currentAppearance = appearance
        currentDirection = direction
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = spriteProvider.getBitmap(currentAppearance)
        if (bitmap.isRecycled) return

        destRect.set(0, 0, width, height)
        if (currentDirection == PetDirection.LEFT) {
            canvas.save()
            canvas.scale(-1f, 1f, width * 0.5f, height * 0.5f)
            canvas.drawBitmap(bitmap, null, destRect, pixelPaint)
            canvas.restore()
        } else {
            canvas.drawBitmap(bitmap, null, destRect, pixelPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                val (winX, winY) = windowOriginProvider?.invoke() ?: (0 to 0)
                startWindowX = winX.toFloat()
                startWindowY = winY.toFloat()
                hasDraggedBeyondSlop = false
                resetSamples(event.rawX, event.rawY, event.eventTime)
                interactionListener?.onTouchDown()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                recordSample(event.rawX, event.rawY, event.eventTime)
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!hasDraggedBeyondSlop && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                    hasDraggedBeyondSlop = true
                    interactionListener?.onDragStarted()
                }
                if (hasDraggedBeyondSlop) {
                    interactionListener?.onDragMoved(
                        newXPx = startWindowX + dx,
                        newYPx = startWindowY + dy,
                    )
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                recordSample(event.rawX, event.rawY, event.eventTime)
                if (hasDraggedBeyondSlop) {
                    val (vx, vy) = computeThrowVelocityPxPerSec()
                    interactionListener?.onDragEnded(vx, vy)
                } else {
                    performClick()
                    interactionListener?.onTapped()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (hasDraggedBeyondSlop) {
                    interactionListener?.onDragEnded(0f, 0f)
                } else {
                    interactionListener?.onTapped()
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
