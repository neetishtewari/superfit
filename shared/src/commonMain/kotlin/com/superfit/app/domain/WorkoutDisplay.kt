package com.superfit.app.domain

import com.superfit.app.domain.ExerciseTypes as E
import kotlin.math.roundToLong

/** An imported workout ready to show: names, pace and exercise calories worked out. */
data class WorkoutView(
    val merged: MergedWorkout,
    val title: String,
    val sourceName: String,
    val minutes: Long,
    val distanceKm: Double?,
    val paceSecondsPerKm: Long?,
    val speedKmh: Double?,
    val avgHeartRate: Long?,
    /** The part above resting burn: what the food budget adds for this workout. */
    val exerciseKcal: Double?,
    /** The calories to show, matching what the watch app shows (see [WorkoutKcalShowsTotal]). */
    val shownKcal: Double? = exerciseKcal,
    /** True when the app saved no calories and Superfit worked them out from distance and weight. */
    val kcalEstimated: Boolean = false
) {
    val startTime: Long get() = merged.primary.startTime

    /** "8.66 km · 52 min · 6:00 /km · 148 bpm" with whatever the app shared. */
    val detailLine: String
        get() = listOfNotNull(
            distanceKm?.let { "${Decimals.fixed(it, 2)} km" },
            "$minutes min",
            paceSecondsPerKm?.let { "${it / 60}:${(it % 60).toString().padStart(2, '0')} /km" },
            speedKmh?.let { "${Decimals.one(it)} km/h" },
            avgHeartRate?.let { "$it bpm" }
        ).joinToString(" · ")

    /** Lower-case name for sentences, e.g. "from your run". */
    val noun: String get() = title.lowercase()
}

object WorkoutDisplay {

    /** [weightKg], when known, lets a run or walk saved without calories (Strava) get an estimate. */
    fun view(merged: MergedWorkout, sourceName: String, bmr: Double, weightKg: Double? = null): WorkoutView {
        val w = merged.primary
        val durationMillis = merged.durationMillis
        val movingMillis = merged.movingMillis
        val km = w.distanceMeters?.div(1000.0)?.takeIf { it >= 0.05 }
        val foot = w.exerciseType in FOOT_TYPES
        val wheels = w.exerciseType in WHEEL_TYPES
        val estimated = if (w.totalKcal == null && foot && km != null) estimateExerciseKcal(w.exerciseType, km, weightKg) else null
        val restingKcal = bmr * durationMillis / (24.0 * 3600 * 1000)
        return WorkoutView(
            merged = merged,
            title = title(w.exerciseType),
            sourceName = sourceName,
            minutes = (movingMillis / 60_000.0).roundToLong(),
            distanceKm = km,
            paceSecondsPerKm = if (foot && km != null) (movingMillis / 1000.0 / km).roundToLong() else null,
            speedKmh = if (wheels && km != null) km / (movingMillis / 3_600_000.0) else null,
            avgHeartRate = w.avgHeartRate,
            exerciseKcal = w.totalKcal?.let { WorkoutMerge.exerciseKcal(it, durationMillis, bmr) } ?: estimated,
            shownKcal = when {
                w.totalKcal != null -> if (WorkoutKcalShowsTotal) w.totalKcal else WorkoutMerge.exerciseKcal(w.totalKcal, durationMillis, bmr)
                estimated != null -> if (WorkoutKcalShowsTotal) estimated + restingKcal else estimated
                else -> null
            },
            kcalEstimated = estimated != null
        )
    }

    /**
     * Calories above resting for a run or walk with no calories saved: about 1 kcal per kg of body
     * weight per km running and half that walking or hiking (the ACSM net cost of moving on foot,
     * which hardly depends on speed). Null without a weight.
     */
    fun estimateExerciseKcal(type: Int, km: Double, weightKg: Double?): Double? {
        val kg = weightKg?.takeIf { it in 25.0..350.0 } ?: return null
        val perKgKm = if (type == E.RUNNING || type == E.RUNNING_TREADMILL) 1.0 else 0.5
        return perKgKm * kg * km
    }

    /** Names for Health Connect's own exercise types; anything else is a "Workout". */
    fun title(type: Int): String = when (type) {
        E.RUNNING, E.RUNNING_TREADMILL -> "Run"
        E.WALKING -> "Walk"
        E.HIKING -> "Hike"
        E.BIKING, E.BIKING_STATIONARY -> "Ride"
        E.SWIMMING_POOL, E.SWIMMING_OPEN_WATER -> "Swim"
        E.STRENGTH_TRAINING, E.WEIGHTLIFTING -> "Strength workout"
        E.HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        E.YOGA -> "Yoga"
        E.PILATES -> "Pilates"
        E.ELLIPTICAL -> "Elliptical"
        E.ROWING, E.ROWING_MACHINE -> "Row"
        E.STAIR_CLIMBING, E.STAIR_CLIMBING_MACHINE -> "Stair climb"
        E.DANCING -> "Dance"
        E.BADMINTON -> "Badminton"
        E.TENNIS -> "Tennis"
        E.CRICKET -> "Cricket"
        E.SOCCER -> "Football"
        E.BASKETBALL -> "Basketball"
        E.BOXING -> "Boxing"
        E.MARTIAL_ARTS -> "Martial arts"
        E.CALISTHENICS -> "Calisthenics"
        E.STRETCHING -> "Stretching"
        E.EXERCISE_CLASS -> "Exercise class"
        E.BOOT_CAMP -> "Boot camp"
        E.GYMNASTICS -> "Gymnastics"
        E.SQUASH -> "Squash"
        E.TABLE_TENNIS -> "Table tennis"
        E.VOLLEYBALL -> "Volleyball"
        E.SURFING -> "Surfing"
        E.PADDLING -> "Paddling"
        E.SKIING -> "Skiing"
        E.ROCK_CLIMBING -> "Climbing"
        E.GOLF -> "Golf"
        else -> "Workout"
    }

    private val FOOT_TYPES = setOf(
        E.RUNNING,
        E.RUNNING_TREADMILL,
        E.WALKING,
        E.HIKING
    )
    private val WHEEL_TYPES = setOf(E.BIKING, E.BIKING_STATIONARY)

    /**
     * A day's exercise calories: imported workouts (exercise part only) plus voice-logged ones.
     * Never added to the "burned today" number, which already comes from Health Connect.
     */
    fun dayExerciseKcal(imported: List<WorkoutView>, voiceLoggedKcal: Double): Double =
        imported.sumOf { it.exerciseKcal ?: 0.0 } + voiceLoggedKcal

    /** "from your run", or "from your workouts" when the day had several. */
    fun boostSource(imported: List<WorkoutView>, voiceLoggedCount: Int): String {
        val withKcal = imported.filter { (it.exerciseKcal ?: 0.0) > 0 }
        return if (withKcal.size == 1 && voiceLoggedCount == 0) {
            "from your ${withKcal.first().noun}"
        } else {
            "from your workouts"
        }
    }
}
