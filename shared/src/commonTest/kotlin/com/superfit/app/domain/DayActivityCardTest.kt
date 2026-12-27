package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class DayActivityCardTest {

    private val sunday = LocalDate(2026, 12, 27)
    private val usual = UsualDay(steps = 8835, distanceKm = 6.6, moveMinutes = 36, workoutKcal = 163.0, samples = 4)
    private val day = TodayVsUsual(
        steps = 17966,
        distanceKm = 9.5,
        moveMinutes = 151,
        workoutKcal = 1134.6,
        usual = usual,
        weekday = "Sunday",
        distanceEstimated = false
    )

    @Test
    fun theTappedNumberIsBigAndTheOthersSitUnderIt() {
        val card = assertNotNull(DayActivityCard.of(day, sunday, DayNumber.MOVE))
        assertEquals("151" to "min", card.bigValue to card.bigUnit)
        assertEquals("MY MOVE TIME", card.heading)
        assertEquals(listOf("STEPS", "DISTANCE", "BURNED"), card.stats.map { it.label })
        // The same numbers as the tiles on Today.
        assertEquals(listOf("17,966", "9.5", "1134"), card.stats.map { it.value })
    }

    @Test
    fun changingTheBigNumberKeepsWhatWasAdded() {
        val card = assertNotNull(DayActivityCard.of(day, sunday, DayNumber.STEPS))
            .copy(journey = "Day 34 of my journey", chips = setOf(CardChip.JOURNEY, CardChip.STANDOUT))
        val led = DayActivityCard.withLead(card, day, DayNumber.DISTANCE)
        assertEquals("9.5", led.bigValue)
        assertEquals("Day 34 of my journey", led.shownJourney)
        assertEquals("43% more distance than my usual Sunday", led.moment)
    }

    @Test
    fun zerosAreLeftOut() {
        val rest = day.copy(moveMinutes = 0, workoutKcal = 0.0)
        assertEquals(listOf(DayNumber.STEPS, DayNumber.DISTANCE), DayActivityCard.available(rest))
        // A number the day doesn't have gives way to one it does.
        assertEquals("17,966", DayActivityCard.of(rest, sunday, DayNumber.BURN)?.bigValue)
        assertNull(DayActivityCard.of(rest.copy(steps = 0, distanceKm = 0.0), sunday, DayNumber.STEPS))
    }

    @Test
    fun anEstimatedDistanceIsMarked() {
        val card = DayActivityCard.of(day.copy(distanceEstimated = true), sunday, DayNumber.DISTANCE)
        assertEquals("~9.5", card?.bigValue)
    }

    @Test
    fun theStandOutLineNeverClaimsMoreThanWasDone() {
        assertEquals("2x my usual Sunday steps", DayActivityCard.standOut(day, DayNumber.STEPS))
        assertEquals("4.1x my usual Sunday move time", DayActivityCard.standOut(day, DayNumber.MOVE))
        // Just short of double stays a percentage, rounded down.
        assertEquals("99% more steps than my usual Sunday", DayActivityCard.standOut(day.copy(steps = 17660), DayNumber.STEPS))
    }

    @Test
    fun noStandOutOnAnOrdinaryDayOrWithoutHistory() {
        val ordinary = day.copy(steps = 9000, distanceKm = 6.7, moveMinutes = 37, workoutKcal = 165.0)
        assertNull(DayActivityCard.standOut(ordinary, DayNumber.STEPS))
        assertNull(DayActivityCard.standOut(day.copy(usual = null), DayNumber.STEPS))
        // One minute a week is no usual to beat.
        val barely = ordinary.copy(moveMinutes = 60, usual = usual.copy(moveMinutes = 1))
        assertNull(DayActivityCard.standOut(barely, DayNumber.MOVE))
    }

    @Test
    fun theAiHearsTheUsualOnlyWhenTheDayBeatIt() {
        val card = assertNotNull(DayActivityCard.of(day.copy(steps = 3000), sunday, DayNumber.STEPS))
        val facts = CardLines.facts(card, null)
        assertTrue("Steps: 3,000 steps" in facts)
        assertFalse("8,835" in facts)
        assertTrue("36 min" in facts)
        assertEquals("151 minutes on your feet.", CardLines.accept("151 minutes on your feet.", facts, 26))
        assertNull(CardLines.accept("You did 200 minutes.", facts, 26))
    }
}
