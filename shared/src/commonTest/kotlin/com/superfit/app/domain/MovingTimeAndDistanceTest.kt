package com.superfit.app.domain

import com.superfit.app.data.ImportedWorkoutEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MovingTimeAndDistanceTest {
    private val start = 1_000_000L
    private val minute = 60_000L

    private fun run(
        id: String = "strava",
        startTime: Long = start,
        minutes: Double = 25.67,
        meters: Double? = 5_100.0,
        movingMillis: Long? = null,
        type: Int = ExerciseTypes.RUNNING
    ) = ImportedWorkoutEntity(
        id = id,
        sourcePackage = id,
        exerciseType = type,
        startTime = startTime,
        endTime = startTime + (minutes * minute).toLong(),
        distanceMeters = meters,
        detailsRead = true,
        movingMillis = movingMillis
    )

    private fun view(row: ImportedWorkoutEntity) = WorkoutDisplay.view(WorkoutMerge.merge(listOf(row)).single(), "Strava", 1_600.0)

    @Test
    fun paceUsesMovingTimeLikeStrava() {
        // Strava: 5.10 km, moving 24:07, clock time about 25:40. Strava shows 4:44 /km.
        val v = view(run(movingMillis = (24 * 60 + 7) * 1000L))
        assertEquals(4 * 60 + 44L, v.paceSecondsPerKm)
        assertEquals(24L, v.minutes)
    }

    @Test
    fun withoutPausesPaceStaysStartToEnd() {
        assertEquals(5 * 60 + 2L, view(run()).paceSecondsPerKm)
    }

    @Test
    fun movingTimeLongerThanTheWorkoutIsIgnored() {
        assertEquals(5 * 60 + 2L, view(run(movingMillis = 40 * minute)).paceSecondsPerKm)
    }

    @Test
    fun caloriesStillCountTheWholeWorkout() {
        val withPauses = view(run(movingMillis = 20 * minute).copy(totalKcal = 400.0))
        val without = view(run().copy(totalKcal = 400.0))
        assertEquals(without.exerciseKcal, withPauses.exerciseKcal)
    }

    @Test
    fun pausesAreTakenOffOnceEvenWhenTheyOverlap() {
        val end = start + 30 * minute
        val pauses = listOf(
            start + 5 * minute to start + 7 * minute,
            start + 6 * minute to start + 8 * minute,
            end - minute to end + 5 * minute
        )
        assertEquals(26 * minute, WorkoutMerge.movingMillis(start, end, pauses))
        assertNull(WorkoutMerge.movingMillis(start, end, emptyList()))
    }

    @Test
    fun aStravaRunCountsAtItsOwnDistanceForTheDay() {
        // The phone guessed 4.2 km for the day, 3.4 km of it during the run.
        val runs = DayDistance.footWorkouts(listOf(run()))
        assertEquals(5_900.0, DayDistance.total(4_200.0, runs.map { it to 3_400.0 }), 0.01)
    }

    @Test
    fun aWatchRunAlreadyInTheReadingsAddsNothing() {
        val runs = DayDistance.footWorkouts(listOf(run(meters = 5_000.0)))
        assertEquals(8_000.0, DayDistance.total(8_000.0, runs.map { it to 5_050.0 }), 0.01)
    }

    @Test
    fun theSameRunFromTwoAppsCountsOnceAtTheLongerDistance() {
        val runs = DayDistance.footWorkouts(
            listOf(run(id = "watch", meters = 4_900.0), run(id = "strava", startTime = start + 10_000, meters = 5_100.0))
        )
        assertEquals(1, runs.size)
        assertEquals(5_100.0, runs.single().meters, 0.01)
    }

    @Test
    fun ridesAndWorkoutsWithoutDistanceAreLeftOut() {
        val rows = listOf(run(id = "ride", type = ExerciseTypes.BIKING), run(id = "gym", meters = null))
        assertEquals(emptyList(), DayDistance.footWorkouts(rows))
    }

    @Test
    fun aRunSavedWithoutCaloriesGetsAnEstimateFromWeight() {
        // Strava saved no calories: 5.10 km at 55 kg is about 1 kcal per kg per km.
        val row = run(movingMillis = (24 * 60 + 7) * 1000L)
        val v = WorkoutDisplay.view(WorkoutMerge.merge(listOf(row)).single(), "Strava", 1_300.0, weightKg = 55.0)
        assertEquals(280.5, v.exerciseKcal!!, 0.01)
        assertEquals(true, v.kcalEstimated)
        assertEquals(280.5, WorkoutDisplay.dayExerciseKcal(listOf(v), 0.0), 0.01)
    }

    @Test
    fun walksCountHalfAndNoWeightMeansNoEstimate() {
        val walk = run(type = ExerciseTypes.WALKING, meters = 4_000.0)
        val v = WorkoutDisplay.view(WorkoutMerge.merge(listOf(walk)).single(), "Strava", 1_300.0, weightKg = 70.0)
        assertEquals(140.0, v.exerciseKcal!!, 0.01)
        assertNull(view(run()).exerciseKcal)
    }

    @Test
    fun caloriesTheAppSavedAreNeverReplaced() {
        val row = run().copy(totalKcal = 400.0)
        val v = WorkoutDisplay.view(WorkoutMerge.merge(listOf(row)).single(), "Strava", 1_300.0, weightKg = 55.0)
        assertEquals(false, v.kcalEstimated)
        assertEquals(WorkoutMerge.exerciseKcal(400.0, row.endTime - row.startTime, 1_300.0), v.exerciseKcal!!, 0.01)
    }
}
