package com.superfit.app.domain

import com.superfit.app.data.ImportedWorkoutEntity
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

/** Runs on the JVM, which behaves like Android here: workouts show the watch's total calories. */
class WatchKcalTest {
    // Neetish's strength session on 1 Dec: Samsung said 376 kcal for 47:28.
    private val start = 1_000_000_000L
    private val strength = ImportedWorkoutEntity(
        id = "s",
        sourcePackage = "com.sec.android.app.shealth",
        exerciseType = ExerciseTypes.STRENGTH_TRAINING,
        startTime = start,
        endTime = start + (47 * 60 + 28) * 1000L,
        totalKcal = 376.0,
        avgHeartRate = 123,
        detailsRead = true
    )
    private val view = WorkoutDisplay.view(MergedWorkout(strength, listOf("s")), "Samsung Health", bmr = 1460.0)

    @Test
    fun showsTheWatchNumber() {
        assertEquals(376, view.shownKcal!!.roundToInt())
        assertEquals("376", ShareCards.activity(view).stats.first { it.label == "BURNED" }.value)
    }

    @Test
    fun cutsDownLikeTheWatchApp() {
        val card = ShareCards.activity(view.copy(shownKcal = 376.6))
        assertEquals("376", card.stats.first { it.label == "BURNED" }.value)
    }

    @Test
    fun foodBudgetStillAddsOnlyThePartAboveRestingBurn() {
        assertEquals(328, view.exerciseKcal!!.roundToInt())
    }
}
