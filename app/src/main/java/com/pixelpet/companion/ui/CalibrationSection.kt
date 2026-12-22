package com.pixelpet.companion.ui

import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.BalconyTestKind
import com.pixelpet.companion.engine.BehaviorRooms
import com.pixelpet.companion.engine.CalibrationLine
import com.pixelpet.companion.engine.PetQuickCommand
import com.pixelpet.companion.engine.PetRoom
import com.pixelpet.companion.engine.PetScreenBounds
import com.pixelpet.companion.engine.SmallWin
import com.pixelpet.companion.engine.ZoneCalibration
import com.pixelpet.companion.engine.ZoneCrossingPlan
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.state.PetWorldState

/**
 * Settings card "Kalibrierung" (roadmap point 2): five sliders in screen pixels with -/+ buttons for
 * single-pixel steps, live preview lines in the status bar, reset to the Android cutout and a test run
 * for every zone-crossing variant. The rows are built in code; the layout only holds [container].
 */
class CalibrationSection(
    private val container: LinearLayout,
    private val resetButton: MaterialButton,
    private val testButton: MaterialButton,
    private val rawBounds: () -> PetScreenBounds,
    private val currentSettings: () -> PetSettings,
    private val persist: (PetSettings) -> Unit
) {
    private class Row(val slider: Slider, val value: TextView)

    private val rows = LinkedHashMap<CalibrationLine, Row>()
    private var isApplying = false
    private var builtForWidth = -1

    fun bind() {
        resetButton.setOnClickListener {
            val updated = ZoneCalibration.reset(currentSettings())
            persist(updated)
            preview(updated, line = null, dragging = false)
            apply(updated)
        }
        testButton.setOnClickListener { chooseTestVariant() }
    }

    fun apply(settings: PetSettings) {
        val bounds = rawBounds()
        if (builtForWidth != bounds.widthPx) buildRows(bounds)
        val px = ZoneCalibration.currentPx(bounds, settings)
        isApplying = true
        try {
            rows.forEach { (line, row) ->
                val v = px.valueOf(line).coerceIn(row.slider.valueFrom.toInt(), row.slider.valueTo.toInt())
                row.slider.value = v.toFloat()
                row.value.text = formatValue(line, v, bounds, settings)
            }
        } finally {
            isApplying = false
        }
    }

    /** Leaving the screen in the middle of a drag: treat it as released. Otherwise there is nothing to show. */
    fun onPause() {
        if (PetWorldState.zoneCalibration.value.isDragging) {
            preview(currentSettings(), line = null, dragging = false)
        }
    }

    // ------------------------------------------------------------------ rows

    private fun buildRows(bounds: PetScreenBounds) {
        container.removeAllViews()
        rows.clear()
        builtForWidth = bounds.widthPx
        CalibrationLine.entries.forEach { line -> rows[line] = addRow(line, bounds) }
    }

    private fun addRow(line: CalibrationLine, bounds: PetScreenBounds): Row {
        val ctx = container.context
        val density = ctx.resources.displayMetrics.density
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * density).toInt(), 0, 0)
        }
        val label = TextView(ctx).apply {
            text = ctx.getString(labelRes(line))
            setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            textSize = 14f
        }
        val swatch = TextView(ctx).apply {
            text = "■ "
            setTextColor(colorFor(line))
            textSize = 14f
        }
        val value = TextView(ctx).apply {
            setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        header.addView(swatch)
        header.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(value)
        container.addView(header)

        val range = ZoneCalibration.range(line, bounds)
        val slider = Slider(ctx).apply {
            valueFrom = range.fromPx.toFloat()
            valueTo = range.toPx.toFloat().coerceAtLeast(range.fromPx + 1f)
            stepSize = 1f
            this.value = range.fromPx.toFloat()
            labelBehavior = com.google.android.material.slider.LabelFormatter.LABEL_GONE
        }
        val minus = stepButton("−") { step(line, -1) }
        val plus = stepButton("+") { step(line, +1) }
        val sliderRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sliderRow.addView(minus)
        sliderRow.addView(slider, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sliderRow.addView(plus)
        container.addView(sliderRow)

        val row = Row(slider, value)
        slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(s: Slider) = preview(currentSettings(), line, dragging = true)
            override fun onStopTrackingTouch(s: Slider) = preview(currentSettings(), line, dragging = false)
        })
        slider.addOnChangeListener { _, v, fromUser ->
            if (!fromUser || isApplying) return@addOnChangeListener
            setValue(line, v.toInt(), dragging = true)
        }
        return row
    }

    private fun stepButton(text: String, onClick: () -> Unit): MaterialButton {
        val ctx = container.context
        val density = ctx.resources.displayMetrics.density
        return MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            this.text = text
            minWidth = (44 * density).toInt()
            minimumWidth = (44 * density).toInt()
            setPadding(0, 0, 0, 0)
            insetTop = 0
            insetBottom = 0
            setOnClickListener { onClick() }
        }
    }

    private fun step(line: CalibrationLine, delta: Int) {
        val current = ZoneCalibration.currentPx(rawBounds(), currentSettings()).valueOf(line)
        setValue(line, current + delta, dragging = false)
    }

    private fun setValue(line: CalibrationLine, px: Int, dragging: Boolean) {
        val bounds = rawBounds()
        val updated = ZoneCalibration.withValue(currentSettings(), bounds, line, px)
        persist(updated)
        preview(updated, line, dragging)
        if (dragging) {
            val shown = ZoneCalibration.currentPx(bounds, updated).valueOf(line)
            rows[line]?.value?.text = formatValue(line, shown, bounds, updated)
        } else {
            apply(updated)
        }
    }

    private fun preview(settings: PetSettings, line: CalibrationLine?, dragging: Boolean) {
        PetWorldState.updateZoneCalibration(
            isDragging = dragging,
            activeLine = line,
            settings = settings,
            uptimeMs = SystemClock.uptimeMillis()
        )
    }

    private fun formatValue(line: CalibrationLine, px: Int, bounds: PetScreenBounds, settings: PetSettings): String {
        val ctx = container.context
        val auto = line != CalibrationLine.LEFT_ZONE_START &&
            line != CalibrationLine.RIGHT_ZONE_END &&
            !settings.hasCameraOverride()
        return ctx.getString(if (auto) R.string.format_calibration_px_auto else R.string.format_calibration_px, px)
    }

    // ------------------------------------------------------------------ test run

    private fun chooseTestVariant() {
        val ctx = container.context
        val plans = ZoneCrossingPlan.TEST_PLANS
        val rooms = PetRoom.HOME
        val roomLabels = rooms.map { ctx.getString(R.string.format_calibration_test_room, it.germanLabel) }
        val seats = SEAT_TESTS
        val seatLabels = seats.map { ctx.getString(R.string.format_calibration_test_seat, it.second) }
        val homeLabels = roomLabels + seatLabels + listOf(
            ctx.getString(R.string.calibration_test_home_find),
            ctx.getString(R.string.calibration_test_home_upgrade),
            ctx.getString(R.string.calibration_test_routine_morning),
            ctx.getString(R.string.calibration_test_routine_evening),
            ctx.getString(R.string.calibration_test_win_alarm),
            ctx.getString(R.string.calibration_test_win_break),
            ctx.getString(R.string.calibration_test_fireworks),
            ctx.getString(R.string.calibration_test_left_stroll),
            ctx.getString(R.string.calibration_test_balcony_smoke),
            ctx.getString(R.string.calibration_test_balcony_music),
            ctx.getString(R.string.calibration_test_balcony_rain),
            ctx.getString(R.string.calibration_test_balcony_pigeon),
            ctx.getString(R.string.calibration_test_routine_learned)
        )
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.calibration_test_title)
            .setItems((plans.map { it.first } + homeLabels).toTypedArray()) { _, which ->
                if (which < plans.size) {
                    runTest(plans[which].first, PetQuickCommand.TestZoneCrossing(plans[which].second))
                } else {
                    val index = which - plans.size
                    val label = homeLabels[index]
                    if (index < rooms.size) {
                        runTest(label, PetQuickCommand.TestRoom(rooms[index]))
                        return@setItems
                    }
                    if (index < rooms.size + seats.size) {
                        runTest(label, PetQuickCommand.TestSeat(seats[index - rooms.size].first))
                        return@setItems
                    }
                    when (index - rooms.size - seats.size) {
                        0 -> runTest(label, PetQuickCommand.TestHome(upgrade = false))
                        1 -> runTest(label, PetQuickCommand.TestHome(upgrade = true))
                        2 -> runTest(label, PetQuickCommand.TestRoutine(evening = false))
                        3 -> runTest(label, PetQuickCommand.TestRoutine(evening = true))
                        4 -> runTest(label, PetQuickCommand.TestSmallWin(SmallWin.ALARM_UP_RIGHT_AWAY))
                        5 -> runTest(label, PetQuickCommand.TestSmallWin(SmallWin.BREAK_AFTER_LONG_SCROLL))
                        6 -> runTest(label, PetQuickCommand.TestFireworks)
                        7 -> runTest(label, PetQuickCommand.TestLeftStroll)
                        in 8..11 -> runTest(label, PetQuickCommand.TestBalcony(BALCONY_TESTS[index - rooms.size - seats.size - 8]))
                        else -> showLearnedRoutine()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Shows what the pet learned so far (read from the local prefs, nothing leaves the phone). */
    private fun showLearnedRoutine() {
        val ctx = container.context
        val message = RoutineSection.describe(ctx, com.pixelpet.companion.state.PetPreferences(ctx))
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.calibration_test_routine_learned)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun runTest(label: String, command: PetQuickCommand) {
        val ctx = container.context
        if (!PetWorldState.overlayRunning.value || PetWorldState.paused.value) {
            android.widget.Toast.makeText(ctx, R.string.calibration_test_needs_pet, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        PetWorldState.dispatchQuickCommand(command)
        android.widget.Toast.makeText(
            ctx,
            ctx.getString(R.string.format_calibration_test_started, label),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    companion object {
        /** In the order of the labels. */
        private val BALCONY_TESTS = listOf(
            BalconyTestKind.SMOKE, BalconyTestKind.DODGE_MUSIC, BalconyTestKind.RAIN, BalconyTestKind.PIGEON
        )

        /** Test runs "Möbel benutzen": behaviour id → label. */
        private val SEAT_TESTS: List<Pair<String, String>> = listOf(
            BehaviorRooms.ROOM_SOFA_SIT to "Couch sitzen",
            BehaviorRooms.ROOM_SOFA_LIE to "Couch liegen",
            BehaviorRooms.ROOM_SOFA_TV to "Fernsehen auf der Couch",
            BehaviorRooms.ROOM_BED_CUDDLE to "Im Bett kuscheln (zudecken)",
            BehaviorRooms.ROOM_TUB_SOAK to "In der Wanne",
            BehaviorRooms.ROOM_TABLE_SIT to "Am Tisch essen",
            BehaviorRooms.ROOM_LAMP_ADJUST to "Stehlampe dimmen/heller",
            BehaviorRooms.ROOM_TV_ZAP to "Am Fernseher umschalten",
            BehaviorRooms.ROOM_WARDROBE_TRY_ON to "Am Schrank stöbern",
            BehaviorRooms.ROOM_TOWEL_DRY to "Am Handtuchregal abtrocknen",
            com.pixelpet.companion.behaviors.SeasonalBehaviors.CHRISTMAS_TREE_GIFT to "Geschenk am Weihnachtsbaum",
            BehaviorRooms.ROOM_OVEN_ON to "Backofen an (20 s, dann Essen raus)",
            BehaviorRooms.ROOM_KITCHEN_FRIDGE to "Kühlschrank auf (20 s, dann zu)",
            BehaviorRooms.ROOM_TABLE_READ to "Am Tisch Buch lesen",
            BehaviorRooms.ROOM_NIGHT_LIGHT to "Nachtlicht an",
        )

        fun labelRes(line: CalibrationLine): Int = when (line) {
            CalibrationLine.LEFT_ZONE_START -> R.string.calibration_left_zone_start
            CalibrationLine.CAMERA_LEFT -> R.string.calibration_camera_left
            CalibrationLine.CAMERA_RIGHT -> R.string.calibration_camera_right
            CalibrationLine.CAMERA_BOTTOM -> R.string.calibration_camera_bottom
            CalibrationLine.RIGHT_ZONE_END -> R.string.calibration_right_zone_end
        }

        /** Same colors as the preview lines in the status bar. */
        fun colorFor(line: CalibrationLine): Int = when (line) {
            CalibrationLine.LEFT_ZONE_START -> com.pixelpet.companion.sprites.PetPalette.ICE_BLUE
            CalibrationLine.CAMERA_LEFT, CalibrationLine.CAMERA_RIGHT -> com.pixelpet.companion.sprites.PetPalette.WARM_ORANGE
            CalibrationLine.CAMERA_BOTTOM -> com.pixelpet.companion.sprites.PetPalette.SAGE_GREEN
            CalibrationLine.RIGHT_ZONE_END -> com.pixelpet.companion.sprites.PetPalette.WARM_RED
        }
    }
}
