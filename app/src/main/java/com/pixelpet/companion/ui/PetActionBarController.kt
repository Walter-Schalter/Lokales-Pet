package com.pixelpet.companion.ui

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.pixelpet.companion.engine.PetLiveStatus
import com.pixelpet.companion.engine.PetQuickCommand

/**
 * Floating One-UI Dark Quick-Action Bar attached directly below the status bar when
 * the single Pixel-Pet Quick-Settings tile is tapped. Dismisses cleanly on outside tap,
 * Back key, close button, screen off, pause, or service stop.
 */
class PetActionBarController(
    private val context: Context,
    private val windowHostProvider: () -> Pair<WindowManager, Int>,
    private val onDispatchCommand: (PetQuickCommand) -> Unit,
    private val statusProvider: () -> PetLiveStatus
) {
    private var rootView: ActionBarRootLayout? = null
    private var attachedWindowManager: WindowManager? = null
    private var headerTextView: TextView? = null
    private var feedbackTextView: TextView? = null
    private var latestStatus: PetLiveStatus = PetLiveStatus()
    private val tileBindings = mutableListOf<TileBinding>()

    private data class TileBinding(
        val action: PetQuickAction,
        val container: LinearLayout,
        val labelView: TextView
    )

    fun isShowing(): Boolean = rootView != null

    fun show(safeTopPx: Int, status: PetLiveStatus) {
        if (rootView != null) {
            updateStatus(status)
            return
        }
        latestStatus = status
        tileBindings.clear()

        val density = context.resources.displayMetrics.density
        val screenWidthPx = context.resources.displayMetrics.widthPixels

        val root = ActionBarRootLayout(context) { dismiss() }.apply {
            setBackgroundColor(Color.TRANSPARENT)
            isFocusableInTouchMode = true
            requestFocus()
            setOnClickListener { dismiss() }
        }

        val cardBackground = GradientDrawable().apply {
            setColor(COLOR_SURFACE)
            cornerRadius = 22f * density
            setStroke((1f * density).toInt().coerceAtLeast(1), COLOR_BORDER)
        }

        val cardWidthPx = minOf(
            (screenWidthPx - dp(24, density)).coerceAtLeast(dp(240, density)),
            dp(376, density)
        )

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBackground
            elevation = 10f * density
            setPadding(dp(14, density), dp(12, density), dp(14, density), dp(12, density))
            setOnClickListener { /* Consume taps inside the card */ }
        }

        // Status Header Row
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2, density), 0, 0, dp(6, density))
        }

        val headerTv = TextView(context).apply {
            text = PetActionBarRegistry.formatLiveStatusHeader(status)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerRow.addView(
            headerTv,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        headerTextView = headerTv

        val closeBtn = TextView(context).apply {
            text = "✕"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_SECONDARY)
            val size = dp(30, density)
            minimumWidth = size
            minimumHeight = size
            setOnClickListener { dismiss() }
        }
        headerRow.addView(
            closeBtn,
            LinearLayout.LayoutParams(dp(30, density), dp(30, density))
        )
        card.addView(
            headerRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // Minigame / Action feedback text (hidden until an action is tapped)
        val feedbackTv = TextView(context).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(COLOR_ACCENT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
            setPadding(dp(2, density), 0, dp(2, density), dp(6, density))
        }
        card.addView(
            feedbackTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        feedbackTextView = feedbackTv

        // Modular 3-column Action Grid
        val actionContext = object : PetActionBarContext {
            override fun dispatch(command: PetQuickCommand) {
                onDispatchCommand(command)
            }

            override fun currentStatus(): PetLiveStatus = statusProvider()
        }

        val columns = 3
        val grid = GridLayout(context).apply {
            columnCount = columns
            useDefaultMargins = false
        }

        val actions = PetActionBarRegistry.ACTIONS
        actions.forEachIndexed { index, action ->
            val tileContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6, density), dp(7, density), dp(6, density), dp(7, density))
                minimumHeight = dp(56, density)
            }

            val iconTv = TextView(context).apply {
                text = action.icon
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(COLOR_TEXT_PRIMARY)
            }
            tileContainer.addView(iconTv)

            val labelTv = TextView(context).apply {
                text = action.displayLabel(status)
                textSize = 11f
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(COLOR_TEXT_PRIMARY)
                setPadding(0, dp(2, density), 0, 0)
            }
            tileContainer.addView(labelTv)

            val binding = TileBinding(action, tileContainer, labelTv)
            tileBindings.add(binding)
            applyTileStyle(binding, status, density)

            tileContainer.setOnClickListener {
                val feedback = action.onTrigger(actionContext)
                feedbackTextView?.apply {
                    text = feedback
                    visibility = View.VISIBLE
                }
                updateStatus(statusProvider())
            }

            val rowSpec = GridLayout.spec(index / columns)
            val colSpec = GridLayout.spec(index % columns, 1f)
            val cellParams = GridLayout.LayoutParams(rowSpec, colSpec).apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                val m = dp(3, density)
                setMargins(m, m, m, m)
            }
            grid.addView(tileContainer, cellParams)
        }

        card.addView(
            grid,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val cardParams = FrameLayout.LayoutParams(
            cardWidthPx,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply {
            topMargin = (safeTopPx + dp(10, density)).coerceAtLeast(dp(38, density))
        }
        root.addView(card, cardParams)

        val (targetWm, targetWindowType) = windowHostProvider()
        val windowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            targetWindowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        runCatching {
            targetWm.addView(root, windowParams)
            attachedWindowManager = targetWm
            rootView = root
        }
    }

    fun updateStatus(status: PetLiveStatus) {
        latestStatus = status
        if (rootView == null) return
        val density = context.resources.displayMetrics.density
        headerTextView?.text = PetActionBarRegistry.formatLiveStatusHeader(status)
        tileBindings.forEach { binding ->
            binding.labelView.text = binding.action.displayLabel(status)
            applyTileStyle(binding, status, density)
        }
    }

    fun dismiss() {
        val view = rootView ?: return
        val wm = attachedWindowManager
        rootView = null
        attachedWindowManager = null
        headerTextView = null
        feedbackTextView = null
        tileBindings.clear()
        runCatching { wm?.removeViewImmediate(view) }
    }

    private fun applyTileStyle(binding: TileBinding, status: PetLiveStatus, density: Float) {
        val isActiveTile = (binding.action.id == "nap" && status.isNapMode) ||
            (binding.action.id == "ball" && status.isBallGameActive) ||
            (binding.action.id == "zero_g" && status.isZeroGActive)
        val bg = GradientDrawable().apply {
            setColor(if (isActiveTile) COLOR_TILE_ACTIVE else COLOR_TILE)
            cornerRadius = 14f * density
            setStroke(
                (1f * density).toInt().coerceAtLeast(1),
                if (isActiveTile) COLOR_ACCENT else COLOR_TILE_BORDER
            )
        }
        binding.container.background = bg
    }

    private fun dp(dp: Int, density: Float): Int = (dp * density + 0.5f).toInt()

    private class ActionBarRootLayout(
        context: Context,
        private val onBackPressed: () -> Unit
    ) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                onBackPressed()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    companion object {
        private const val COLOR_SURFACE = 0xFA121212.toInt()
        private const val COLOR_BORDER = 0xFF2B2B2B.toInt()
        private const val COLOR_TILE = 0xFF1E1E1E.toInt()
        private const val COLOR_TILE_BORDER = 0xFF2E2E2E.toInt()
        private const val COLOR_TILE_ACTIVE = 0xFF1B334D.toInt()
        private const val COLOR_ACCENT = 0xFF60A5FA.toInt()
        private const val COLOR_TEXT_PRIMARY = 0xFFF3F4F6.toInt()
        private const val COLOR_TEXT_SECONDARY = 0xFF9CA3AF.toInt()
    }
}
