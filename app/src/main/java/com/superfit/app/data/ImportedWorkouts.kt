package com.superfit.app.data

import android.content.Context
import com.superfit.app.domain.DailyTarget
import com.superfit.app.domain.PhysiologyEngine
import com.superfit.app.domain.WorkoutDisplay
import com.superfit.app.domain.WorkoutMerge
import com.superfit.app.domain.WorkoutView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Shared by Home, History, the coach and the evening reminder, so they all agree on a day's workouts and target. */
object ImportedWorkouts {

    /** Workouts without doubles or hidden ones, newest first. */
    fun views(
        context: Context,
        rows: List<ImportedWorkoutEntity>,
        prefs: WorkoutImportPrefs,
        bmr: Double,
        weightKg: Double? = null
    ): List<WorkoutView> =
        WorkoutMerge.merge(rows, prefs.mainApp, prefs.hiddenIds).map {
            WorkoutDisplay.view(it, SourceAppNames.label(context, it.primary.sourcePackage), bmr, weightKg)
        }

    fun byDate(views: List<WorkoutView>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<WorkoutView>> =
        views.groupBy { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() }

    /**
     * A day's targets with that day's workouts added back for people who connected them.
     * Imported workouts only count while the import is on.
     */
    fun target(
        profile: UserProfileEntity,
        prefs: WorkoutImportPrefs,
        imported: List<WorkoutView>,
        voiceLogged: List<WorkoutEntryEntity>
    ): DailyTarget = com.superfit.app.ui.dashboard.TodayState.target(profile, prefs, imported, voiceLogged)

    /** The shape the coach already understands; calories are the exercise part only (shared with the iPhone). */
    fun coachEntry(view: WorkoutView): WorkoutEntryEntity = WorkoutSync.coachEntry(view)
}
