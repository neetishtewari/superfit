package com.superfit.app.data

import com.superfit.app.domain.StepGoal
import com.superfit.app.domain.TimedWidgetLine
import com.superfit.app.domain.WidgetFacts
import com.superfit.app.domain.WorkoutView
import com.superfit.app.domain.currentAge
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

/**
 * Reads what the widget's second line needs from the phone's log and settings, on Android and
 * iPhone, from the app or from a background refresh with nothing on screen.
 */
object WidgetLineData {
    private const val KEY_AS_OF = "widget_activity_as_of"
    private const val KEY_BASE_TARGET = "widget_base_target"
    private const val KEY_BEST = "widget_best_label"
    private const val KEY_BEST_DAY = "widget_best_day"

    /** The health app was just read successfully (steps and calories are fresh as of now). */
    fun markHealthRead(prefs: Prefs, nowMillis: Long = Now.millis()) = prefs.edit { putLong(KEY_AS_OF, nowMillis) }

    /** Today's target without today's workouts added back, which past days are judged against. */
    fun saveBaseTarget(prefs: Prefs, kcal: Int) {
        if (prefs.getInt(KEY_BASE_TARGET, -1) != kcal) prefs.edit { putInt(KEY_BASE_TARGET, kcal) }
    }

    /** Today's new personal best as Home offers it ("Longest walk"), or null once it's shared or dismissed. */
    fun saveBest(prefs: Prefs, title: String?) {
        val day = Now.today().toString()
        if (prefs.getString(KEY_BEST, null) == title && prefs.getString(KEY_BEST_DAY, null) == day) return
        prefs.edit {
            putString(KEY_BEST, title)
            putString(KEY_BEST_DAY, day)
        }
    }

    /**
     * The line for the rest of today. [targetKcal] is today's calorie target as the widget shows it;
     * [shareOffer] the run or walk Home would offer to share, if any.
     */
    suspend fun schedule(log: LogRepository, prefs: Prefs, targetKcal: Int, shareOffer: WorkoutView?): List<TimedWidgetLine> {
        val now = Now.millis()
        val zone = TimeZone.currentSystemDefault()
        val today = Now.today()
        val profile = log.getProfile()
        val nutrition = log.allNutritionEntriesFlow.first()
        val eaten = nutrition.filter { Now.local(it.timestamp).date == today }.sumOf { it.calories }
        val stepGoal = StepGoalStore.ownGoal(prefs) ?: StepGoalStore.load(prefs)?.goal ?: StepGoal.starter(profile?.currentAge() ?: 35)
        val bestTitle = prefs.getString(KEY_BEST, null)?.takeIf { prefs.getString(KEY_BEST_DAY, null) == today.toString() }
        return WidgetFacts.schedule(
            nowMillis = now,
            zone = zone,
            eatenKcal = eaten.toInt(),
            targetKcal = targetKcal,
            baseTargetKcal = prefs.getInt(KEY_BASE_TARGET, targetKcal).toDouble(),
            weightKg = profile?.weightKg?.takeIf { it > 0 } ?: 70.0,
            stepGoal = stepGoal,
            activity = log.allActivityTelemetryFlow.first(),
            nutrition = nutrition,
            workouts = log.getAllWorkoutEntries(),
            imported = log.importedWorkouts.getAll(),
            activityAsOfMillis = prefs.getLong(KEY_AS_OF, 0L).takeIf { it > 0 },
            bestTitle = bestTitle,
            shareOffer = shareOffer
        )
    }
}
