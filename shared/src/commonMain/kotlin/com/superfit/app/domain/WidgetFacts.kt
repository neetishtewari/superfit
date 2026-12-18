package com.superfit.app.domain

import com.superfit.app.data.ActivityTelemetryEntity
import com.superfit.app.data.ImportedWorkoutEntity
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.WorkoutEntryEntity
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Turns what's saved on the phone into the widget's second line for the rest of today, the same
 * on Android and iPhone: today's burn and food against a good day, plus any personal best or
 * workout ready to share.
 */
@OptIn(ExperimentalTime::class)
object WidgetFacts {

    /**
     * [targetKcal] is today's calorie target; [baseTargetKcal] the same without today's workouts
     * added back, which past days are judged against. [activityAsOfMillis] is when the health app
     * was last read (null without one).
     */
    fun schedule(
        nowMillis: Long,
        zone: TimeZone,
        eatenKcal: Int,
        targetKcal: Int,
        baseTargetKcal: Double,
        weightKg: Double,
        stepGoal: Int,
        activity: List<ActivityTelemetryEntity>,
        nutrition: List<NutritionEntryEntity>,
        workouts: List<WorkoutEntryEntity>,
        imported: List<ImportedWorkoutEntity>,
        activityAsOfMillis: Long?,
        /** Today's new personal best ("Longest walk"), while Home still offers it. */
        bestTitle: String?,
        shareOffer: WorkoutView?
    ): List<TimedWidgetLine> {
        val today = dayOf(nowMillis, zone)
        val days = dayBurns(activity, nutrition, workouts, zone)
        val todayBurn = days.firstOrNull { it.date == today }?.burnedKcal ?: 0.0
        val hasHealth = activity.any { it.steps > 0 || it.activeCalories > 0 }
        val fallback = if (hasHealth) WidgetLines.stepGoalBurn(stepGoal, weightKg) else null
        val workoutDates = workouts.map { dayOf(it.timestamp, zone) } + imported.map { dayOf(it.startTime, zone) }
        val balance = WidgetBalance(
            eatenKcal = eatenKcal,
            targetKcal = targetKcal,
            burnedKcal = todayBurn.toInt(),
            goodDayBurn = WidgetLines.goodDayBurn(days, today, baseTargetKcal, fallback),
            weightKg = weightKg,
            usualWorkoutDay = WidgetLines.usualWorkoutDay(workoutDates, today),
            activityAsOfMillis = activityAsOfMillis.takeIf { hasHealth },
            anyActivity = hasHealth || workoutDates.isNotEmpty()
        )
        val moments = WidgetLines.moments(
            bestLabel = bestTitle?.replaceFirstChar { it.lowercase() },
            share = shareOffer?.let { shareWhat(it) to it.merged.primary.endTime },
            nowMillis = nowMillis,
            zone = zone
        )
        return WidgetLines.schedule(balance, moments, nowMillis, zone)
    }

    /** "5.2 km run", or "45 min walk" without a distance. */
    fun shareWhat(w: WorkoutView): String {
        val kind = w.title.lowercase()
        val km = w.distanceKm
        return if (km != null && km > 0) "${Decimals.one(km)} km $kind" else "${w.minutes} min $kind"
    }

    /** Each day's food and burn: the health app's active calories plus workouts logged in Superfit. */
    fun dayBurns(
        activity: List<ActivityTelemetryEntity>,
        nutrition: List<NutritionEntryEntity>,
        workouts: List<WorkoutEntryEntity>,
        zone: TimeZone
    ): List<DayBurn> {
        val eaten = nutrition.groupBy { dayOf(it.timestamp, zone) }.mapValues { (_, l) -> l.sumOf { it.calories } }
        val logged = workouts.groupBy { dayOf(it.timestamp, zone) }.mapValues { (_, l) -> l.sumOf { it.caloriesBurned } }
        val health = activity.mapNotNull { a -> runCatching { LocalDate.parse(a.date) }.getOrNull()?.let { it to a.activeCalories } }.toMap()
        return (eaten.keys + logged.keys + health.keys).map { d ->
            DayBurn(d, eaten[d] ?: 0.0, (health[d] ?: 0.0) + (logged[d] ?: 0.0))
        }
    }

    private fun dayOf(millis: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date
}
