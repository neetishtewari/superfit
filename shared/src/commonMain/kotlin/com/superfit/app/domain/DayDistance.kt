package com.superfit.app.domain

import com.superfit.app.data.ImportedWorkoutEntity
import com.superfit.app.domain.ExerciseTypes as E

/**
 * A day's walking and running distance with on-foot workouts counted at their own distance.
 *
 * The phone's pedometer guesses distance from steps and comes up short on a run (a friend's
 * 5.10 km Strava run showed as 4.2 km for the day). Apps like Strava save only the workout's total,
 * not distance readings, so the day's total never sees their GPS distance. For each on-foot
 * workout, the part of the day it covers counts at whichever is longer: the readings in that time,
 * or the workout's own distance.
 */
object DayDistance {

    /** One on-foot workout of the day: its time span and the longest distance any app saved for it. */
    data class FootWorkout(val startTime: Long, val endTime: Long, val meters: Double)

    private val FOOT_TYPES = setOf(E.RUNNING, E.RUNNING_TREADMILL, E.WALKING, E.HIKING)

    /** The day's on-foot workouts with a distance, each counted once however many apps saved it. */
    fun footWorkouts(rows: List<ImportedWorkoutEntity>): List<FootWorkout> {
        val byId = rows.associateBy { it.id }
        return WorkoutMerge.merge(rows.filter { it.exerciseType in FOOT_TYPES })
            .mapNotNull { merged ->
                val copies = merged.memberIds.mapNotNull(byId::get)
                val meters = copies.maxOf { it.distanceMeters ?: 0.0 }
                if (meters <= 0) {
                    null
                } else {
                    FootWorkout(copies.minOf { it.startTime }, copies.maxOf { it.endTime }, meters)
                }
            }
    }

    /**
     * [daySum] is the day's distance readings; [inWorkout] pairs each workout with the readings in
     * its time span. Workouts never lower the total.
     */
    fun total(daySum: Double, inWorkout: List<Pair<FootWorkout, Double>>): Double =
        daySum + inWorkout.sumOf { (workout, readings) -> (workout.meters - readings).coerceAtLeast(0.0) }
}
