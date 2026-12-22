package com.pixelpet.companion.ui

import android.content.Context
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.DailyRoutine
import com.pixelpet.companion.engine.LearnedRoutine
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.state.PetWorldState
import java.time.LocalDate
import java.time.LocalTime

/** Settings card "Was das Pet gelernt hat": learning on/off, a readable summary and "Vergessen". */
class RoutineSection(
    private val learnSwitch: MaterialSwitch,
    private val summary: TextView,
    private val forgetButton: MaterialButton,
    private val preferences: PetPreferences,
    private val currentSettings: () -> PetSettings,
    private val persist: (PetSettings) -> Unit
) {
    private var isApplying = false

    fun bind() {
        learnSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (!isApplying) persist(currentSettings().copy(routineLearningEnabled = isChecked))
        }
        forgetButton.setOnClickListener { confirmForget() }
    }

    fun apply(settings: PetSettings) {
        isApplying = true
        learnSwitch.isChecked = settings.routineLearningEnabled
        isApplying = false
        refresh()
    }

    private fun refresh() {
        summary.text = describe(summary.context, preferences)
        forgetButton.isEnabled = !preferences.getRoutineLogRaw().isNullOrBlank()
    }

    private fun confirmForget() {
        MaterialAlertDialogBuilder(forgetButton.context)
            .setTitle(R.string.routine_forget_title)
            .setMessage(R.string.routine_forget_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.routine_forget) { _, _ ->
                preferences.setRoutineLogRaw("")
                PetWorldState.requestForgetRoutine() // the running pet keeps its own copy
                refresh()
            }
            .show()
    }

    companion object {
        /** Plain-language summary, read from the local prefs only. */
        fun describe(context: Context, preferences: PetPreferences): String {
            val raw = preferences.getRoutineLogRaw()
            val routine = DailyRoutine(load = { raw })
            val days = routine.log.days.size
            if (days == 0) return context.getString(R.string.routine_nothing_yet)
            val today = LocalDate.now()
            val hour = LocalTime.now().hour
            val weekday = routine.learned(today, hour, weekend = false)
            val weekend = routine.learned(today, hour, weekend = true)
            val unknown = context.getString(R.string.routine_unknown)
            fun times(l: LearnedRoutine) = context.getString(
                R.string.format_routine_times,
                l.wakeClockMin?.let(DailyRoutine::formatClock) ?: unknown,
                l.bedClockMin?.let(DailyRoutine::formatClock) ?: unknown
            )
            val sameTimes = weekday.wakeClockMin == weekend.wakeClockMin && weekday.bedClockMin == weekend.bedClockMin
            return buildList {
                if (sameTimes) {
                    add(times(weekday))
                } else {
                    add(context.getString(R.string.routine_weekdays) + "\n" + times(weekday))
                    add(context.getString(R.string.routine_weekend) + "\n" + times(weekend))
                }
                val app = weekday.firstApp?.let { appName(context, it) } ?: unknown
                add(context.getString(R.string.format_routine_first_app, app))
                add(context.resources.getQuantityString(R.plurals.format_routine_days, days, days, DailyRoutine.KEEP_DAYS))
            }.joinToString("\n\n")
        }

        private fun appName(context: Context, packageName: String): String = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }
}
