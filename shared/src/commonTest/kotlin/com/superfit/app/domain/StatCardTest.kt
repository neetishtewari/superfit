package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

class StatCardTest {

    private val today = LocalDate(2026, 12, 28)

    /** The last 7 days at [now] a day and the 7 before at [before]. */
    private fun week(metric: StatMetric, now: Double, before: Double, range: StatRange = StatRange.WEEK): StatWindow {
        val daily = (0..13).associate { today.minus(DatePeriod(days = it)) to if (it < 7) now else before }
        return StatsEngine.window(metric, range, 0, today, daily, firstDay = today.minus(DatePeriod(days = 13)))
    }

    @Test
    fun theTappedNumberIsBigWithThePagesOtherNumbersUnderIt() {
        val card = assertNotNull(StatNumbers.card(listOf(week(StatMetric.STEPS, 9000.0, 6000.0), week(StatMetric.DISTANCE, 6.5, 6.4)), StatMetric.STEPS))
        assertEquals("AVG DAILY STEPS", card.heading)
        assertEquals("9,000" to "steps", card.bigValue to card.bigUnit)
        assertEquals(listOf("DISTANCE", "TOTAL", "BEST DAY"), card.stats.map { it.label })
        assertEquals("50% more steps than the 7 days before", card.moment)
        assertEquals(7, card.chart?.values?.size)
        val switched = card.numbers!!.withLead(card, StatMetric.DISTANCE.name)
        assertEquals("AVG DAILY DISTANCE", switched.heading)
        assertEquals(6.5, switched.chart?.values?.first())
    }

    @Test
    fun caloriesEatenAndWeightNeverSitUnderAnotherNumberOrReachTheAi() {
        val calories = listOf(week(StatMetric.EATEN, 1873.0, 1700.0), week(StatMetric.ACTIVE, 412.0, 300.0))
        val active = assertNotNull(StatNumbers.card(calories, StatMetric.ACTIVE))
        assertFalse(active.stats.any { "1,873" in it.value })
        val eaten = assertNotNull(StatNumbers.card(calories, StatMetric.EATEN))
        assertEquals("1,873", eaten.bigValue)
        assertFalse("1,873" in CardLines.facts(eaten, null))

        val body = assertNotNull(StatNumbers.card(listOf(week(StatMetric.WEIGHT, 63.5, 64.1), week(StatMetric.BODY_FAT, 19.7, 19.9)), StatMetric.WEIGHT))
        assertTrue(body.stats.isEmpty())
        assertNull(body.moment)
        assertFalse(body.numbers!!.aiReady)
        assertEquals("", CardLines.facts(body, null))
        assertEquals(true, body.chart?.dots)
    }

    @Test
    fun aQuieterStretchIsNeverHeldAgainstThem() {
        val card = assertNotNull(StatNumbers.card(listOf(week(StatMetric.STEPS, 5000.0, 9000.0)), StatMetric.STEPS))
        assertNull(card.moment)
        assertFalse("9,000" in CardLines.facts(card, null))
        assertTrue("5,000 steps a day on average" in CardLines.facts(card, null))
    }

    @Test
    fun aDayIsATotalNotAnAverage() {
        val card = assertNotNull(StatNumbers.card(listOf(week(StatMetric.SLEEP, 7.2, 6.0, StatRange.DAY)), StatMetric.SLEEP))
        assertEquals("MY SLEEP", card.heading)
        assertEquals("7h 12m", card.bigValue)
        assertNull(card.chart)
        assertTrue(card.stats.isEmpty())
    }

    @Test
    fun dietQualityRisesInPoints() {
        val card = assertNotNull(StatNumbers.card(listOf(week(StatMetric.DIET_QUALITY, 74.0, 66.0)), StatMetric.DIET_QUALITY))
        assertEquals("74" to "/100", card.bigValue to card.bigUnit)
        assertEquals("Diet Quality up 8 points on the 7 days before", card.moment)
    }

    @Test
    fun nothingRecordedMeansNoCard() {
        assertNull(StatNumbers.card(listOf(StatsEngine.window(StatMetric.STEPS, StatRange.WEEK, 0, today, emptyMap())), StatMetric.STEPS))
        assertNull(StatNumbers.card(emptyList(), StatMetric.STEPS))
    }
}
