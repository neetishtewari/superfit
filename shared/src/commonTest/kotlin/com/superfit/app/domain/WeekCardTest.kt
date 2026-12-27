package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class WeekCardTest {

    private val week = WeekStats(moveMinutes = 430, distanceKm = 31.6, workouts = 6, activeDays = 6, loggedDays = 5, netKcal = -1062.4, proteinDaysHit = 3, proteinPct = 84)
    private val last = WeekStats(moveMinutes = 300, distanceKm = 14.4, workouts = 5, activeDays = 4, loggedDays = 5, netKcal = -1337.0, proteinDaysHit = 1, proteinPct = 59)

    private fun report(thisWeek: WeekStats = week, lastWeek: WeekStats = last) =
        WeekReport(LocalDate(2026, 12, 20), LocalDate(2026, 12, 26), thisWeek, lastWeek, "A steady week.", emptyList(), emptyList(), emptyList())

    @Test
    fun theTappedNumberIsBigAsTheTileWritesIt() {
        val card = assertNotNull(WeekNumbers.card(report(), WeekNumber.MOVING))
        assertEquals("7.2" to "h", card.bigValue to card.bigUnit)
        assertEquals(listOf("32", "84%", "6"), card.stats.map { it.value })
        assertEquals("43% more move time than last week", card.moment)
        assertEquals(listOf("Moving", "Distance", "Calories", "Protein"), card.numbers?.choices?.map { it.label })
    }

    @Test
    fun caloriesShowOnlyWhenTheyAreTheBigNumber() {
        val under = assertNotNull(WeekNumbers.card(report(), WeekNumber.CALORIES))
        assertEquals("WEEK UNDER TARGET", under.heading)
        assertEquals("1,062", under.bigValue)
        assertEquals("WEEK OVER TARGET", WeekNumbers.card(report(week.copy(netKcal = 1352.0)), WeekNumber.CALORIES)?.heading)
        for (lead in listOf(WeekNumber.MOVING, WeekNumber.DISTANCE, WeekNumber.PROTEIN)) {
            assertFalse(WeekNumbers.card(report(), lead)!!.stats.any { it.label == "CALORIES" })
        }
        // The AI is never told either.
        assertFalse("1,062" in CardLines.facts(under, null))
    }

    @Test
    fun aWeekWithoutMealsOffersWorkoutsAndActiveDays() {
        val moved = report(week.copy(loggedDays = 0, netKcal = 0.0, proteinPct = null))
        val card = assertNotNull(WeekNumbers.card(moved, WeekNumber.ACTIVE_DAYS))
        assertEquals("6" to "of 7 days", card.bigValue to card.bigUnit)
        assertEquals("Active 6 of 7 days", card.moment)
        assertEquals(listOf("MOVING", "DISTANCE", "WORKOUTS"), card.stats.map { it.label })
    }

    @Test
    fun anEmptyWeekHasNoCard() {
        val empty = WeekStats(0, 0.0, 0, 0, 0, 0.0, 0, null)
        assertNull(WeekNumbers.card(report(empty, empty), WeekNumber.MOVING))
    }

    @Test
    fun standOutLinesCompareWithLastWeek() {
        val numbers = WeekNumbers(report())
        assertEquals("2.1x last week's distance", numbers.standOut(WeekNumber.DISTANCE))
        assertEquals("Protein up 25 points on last week", numbers.standOut(WeekNumber.PROTEIN))
        // Next to nothing last week is no comparison, and a quieter week says nothing.
        assertNull(WeekNumbers(report(week.copy(activeDays = 3), WeekStats(5, 0.4, 0, 1, 0, 0.0, 0, null))).standOut(WeekNumber.MOVING))
        assertNull(WeekNumbers(report(week.copy(moveMinutes = 100, distanceKm = 5.0, workouts = 2, activeDays = 3, proteinPct = 50))).standOut(WeekNumber.MOVING))
    }

    @Test
    fun theAiHearsLastWeekOnlyWhereThisOneBeatIt() {
        val facts = CardLines.facts(WeekNumbers.card(report(week.copy(moveMinutes = 120)), WeekNumber.MOVING)!!, null)
        assertTrue("Time in workouts: 2.0 h" in facts)
        assertFalse("5.0 h" in facts)
        assertTrue("last week: 14 km" in facts)
    }
}
