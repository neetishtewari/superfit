package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class StreakCardTest {
    private val today = LocalDate(2026, 12, 15)

    private fun summary(goal: StreakGoal? = null) = StreakCard.summarize(
        days = 3,
        today = today,
        mealsByDay = mapOf(
            LocalDate(2026, 12, 13) to (1800.0 to 100.0),
            LocalDate(2026, 12, 14) to (2000.0 to 120.0),
            // Before the streak: left out.
            LocalDate(2026, 12, 10) to (4000.0 to 10.0)
        ),
        stepsByDay = mapOf(LocalDate(2026, 12, 13) to 6000, LocalDate(2026, 12, 15) to 8000, LocalDate(2026, 12, 14) to 0),
        workouts = 2,
        km = 7.5,
        kcalTarget = 1900.0,
        proteinTargetG = 120.0,
        goal = goal
    )

    @Test
    fun averagesCountOnlyDaysWithData() {
        val s = summary()
        assertEquals(LocalDate(2026, 12, 13), s.since)
        assertEquals(1900, s.avgKcal)
        assertEquals(110, s.avgProteinG)
        assertEquals(7000, s.avgSteps)
        assertEquals(2, s.loggedDays)
    }

    @Test
    fun chipsPickTheTiles() {
        val s = summary()
        assertTrue(StreakCard.tiles(s, setOf(StreakChip.FOOD)).map { it.label } == listOf("CALORIES", "PROTEIN"))
        assertTrue(StreakCard.tiles(s, emptySet()).isEmpty())
        // No goal set: no Goal chip.
        assertFalse(StreakChip.GOAL in StreakCard.available(s))
    }

    @Test
    fun goalShowsKilosOnlyWhenAllowed() {
        val hidden = StreakCard.goalTile(summary(StreakGoal(35, 1.2, lose = true, showWeight = false)))!!
        assertEquals("of the way to my goal", hidden.note)
        val shown = StreakCard.goalTile(summary(StreakGoal(35, 1.2, lose = true, showWeight = true)))!!
        assertTrue(shown.note!!.endsWith("kg down this streak"))
        assertNull(StreakCard.goalTile(summary()))
    }

    @Test
    fun coachAndRoastNeverTogether() {
        val on = StreakChip.toggle(StreakChip.DEFAULTS + StreakChip.COACH, StreakChip.ROAST)
        assertTrue(StreakChip.ROAST in on && StreakChip.COACH !in on)
    }

    @Test
    fun factsHoldOnlyWhatIsShown() {
        val facts = StreakCard.facts(summary(), setOf(StreakChip.MOVING))
        assertTrue("steps" in facts)
        assertFalse("calories" in facts)
    }

    @Test
    fun roastChipAlwaysRoasts() {
        assertEquals(CoachStyle.ROAST, CoachChat.styleFor("Roast", CoachStyle.SUPPORTIVE))
        assertEquals(CoachStyle.SUPPORTIVE, CoachChat.styleFor("How am I doing?", CoachStyle.SUPPORTIVE))
        assertEquals(CoachChat.ROAST_MY_DAY, CoachChat.withRoast(listOf("a"), CoachStyle.STRAIGHT).last())
    }

    @Test
    fun ownSetsLines() {
        val e = LoggedExercise("Bench press", kind = WeightKind.PAIR, kg = 7.0, sets = listOf(10, 10, 10))
        val line = ExerciseLine.of(e)
        assertEquals("3 × 10", line.amount)
        assertEquals("2 × 7 kg", line.gear)
        assertNull(ExerciseLine.of(LoggedExercise("Push-ups", sets = listOf(12, 10))).gear)
        assertEquals("12, 10 reps", ExerciseLine.of(LoggedExercise("Push-ups", sets = listOf(12, 10))).amount)
    }

    @Test
    fun volumeCountsBothDumbbells() {
        val bench = LoggedExercise("Bench press", kind = WeightKind.PAIR, kg = 14.0, sets = listOf(10, 10, 10, 10, 10))
        val squat = LoggedExercise("Squat", kind = WeightKind.TOTAL, kg = 40.0, sets = listOf(5))
        assertEquals(1600.0, StrengthLog.volumeKg(listOf(bench, squat)))
        assertNull(StrengthLog.volumeKg(listOf(LoggedExercise("Push-ups", sets = listOf(10)))))
    }
}
