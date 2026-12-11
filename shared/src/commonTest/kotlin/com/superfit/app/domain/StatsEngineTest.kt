package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus

class StatsEngineTest {
    private val today = LocalDate(2026, 12, 11)
    private fun ago(n: Int) = today.minus(DatePeriod(days = n))

    @Test
    fun weekIsTheLastSevenDaysEndingTodayWithTheirAverageAndTotal() {
        val steps = (0..6).associate { ago(it) to 1000.0 * (it + 1) }
        val w = StatsEngine.window(StatMetric.STEPS, StatRange.WEEK, 0, today, steps)
        assertEquals(ago(6), w.from)
        assertEquals(today, w.to)
        assertEquals(7, w.bars.size)
        assertEquals(7000.0, w.bars.first().value)
        assertEquals(1000.0, w.bars.last().value)
        assertEquals(4000.0, w.headline)
        assertEquals(28000.0, w.total)
        assertEquals(7, w.daysWithData)
    }

    @Test
    fun blankFoodDaysAreLeftOutNotCountedAsZero() {
        val eaten = mapOf(ago(0) to 2000.0, ago(3) to 1800.0)
        val w = StatsEngine.window(StatMetric.EATEN, StatRange.WEEK, 0, today, eaten)
        assertEquals(1900.0, w.headline)
        assertEquals(2, w.daysWithData)
        assertNull(w.total)
        assertEquals(5, w.bars.count { it.value == null })
    }

    @Test
    fun moveTimeCountsDaysWithoutWorkoutsAsZeroOnceThereIsData() {
        val move = mapOf(ago(1) to 70.0)
        val w = StatsEngine.window(StatMetric.MOVE, StatRange.WEEK, 0, today, move, firstDay = ago(20))
        assertEquals(10.0, w.headline)
        assertEquals(70.0, w.total)
    }

    @Test
    fun workoutsAreCountedNotAveraged() {
        val count = mapOf(ago(0) to 1.0, ago(2) to 2.0)
        val w = StatsEngine.window(StatMetric.WORKOUTS, StatRange.WEEK, 0, today, count, firstDay = ago(30))
        assertEquals(3.0, w.headline)
    }

    @Test
    fun comparisonUsesTheWindowBefore() {
        val steps = (0..13).associate { ago(it) to if (it < 7) 1100.0 else 1000.0 }
        val w = StatsEngine.window(StatMetric.STEPS, StatRange.WEEK, 0, today, steps)
        assertEquals(1000.0, w.previous)
        assertEquals(0.1, StatsEngine.change(w)!!, 1e-9)
    }

    @Test
    fun noComparisonBeforeTheFirstDay() {
        val steps = (0..3).associate { ago(it) to 5000.0 }
        val w = StatsEngine.window(StatMetric.STEPS, StatRange.WEEK, 0, today, steps, firstDay = ago(3))
        assertNull(w.previous)
        assertNull(StatsEngine.change(w))
    }

    @Test
    fun steppingBackMovesAWholeWindow() {
        val w = StatsEngine.window(StatMetric.STEPS, StatRange.MONTH, 1, today, mapOf(ago(30) to 9000.0))
        assertEquals(ago(30), w.to)
        assertEquals(ago(59), w.from)
        assertEquals(9000.0, w.headline)
        assertTrue(StatsEngine.hasEarlier(w, ago(80)))
        assertTrue(!StatsEngine.hasEarlier(w, ago(59)))
    }

    @Test
    fun yearHasTwelveMonthBarsOfDailyAveragesEndingThisMonth() {
        val steps = mapOf(
            LocalDate(2026, 6, 1) to 8000.0,
            LocalDate(2026, 6, 2) to 10000.0,
            LocalDate(2026, 12, 1) to 5000.0,
            LocalDate(2025, 12, 31) to 99999.0
        )
        val y = StatsEngine.window(StatMetric.STEPS, StatRange.YEAR, 0, today, steps)
        assertEquals(12, y.bars.size)
        assertEquals(YearMonth(2026, Month.JANUARY), y.bars.first().month)
        assertEquals(YearMonth(2026, Month.DECEMBER), y.bars.last().month)
        assertEquals(9000.0, y.bars[5].value)
        assertEquals(5000.0, y.bars[11].value)
        assertNull(y.bars[0].value)
        // Average of every day with data in the 12 months, not of the month bars.
        assertEquals((8000.0 + 10000.0 + 5000.0) / 3, y.headline!!, 1e-9)
        assertEquals(99999.0, y.previous)
        assertEquals(YearMonth(2026, Month.JUNE), y.bestMonth?.month)
    }

    @Test
    fun noBestMonthForFoodOrWeight() {
        val days = mapOf(LocalDate(2026, 6, 1) to 2000.0, LocalDate(2026, 7, 1) to 2500.0)
        assertNull(StatsEngine.window(StatMetric.EATEN, StatRange.YEAR, 0, today, days).bestMonth)
        assertNull(StatsEngine.window(StatMetric.WEIGHT, StatRange.YEAR, 0, today, days).bestMonth)
    }

    @Test
    fun dayViewAddsUpHoursAndLeavesLaterHoursEmpty() {
        val hours = List(24) { if (it in 8..20) 100.0 else 0.0 }
        val d = StatsEngine.window(StatMetric.STEPS, StatRange.DAY, 0, today, emptyMap(), hours, nowHour = 18)
        assertEquals(24, d.bars.size)
        assertEquals(1100.0, d.headline)
        assertTrue(d.bars[19].later)
        assertNull(d.bars[19].value)
        assertEquals(100.0, d.bars[18].value)
    }

    @Test
    fun dayViewWithoutHoursUsesTheDayValue() {
        val d = StatsEngine.window(StatMetric.SLEEP, StatRange.DAY, 1, today, mapOf(ago(1) to 7.5))
        assertEquals(7.5, d.headline)
        assertTrue(d.bars.isEmpty())
    }
}
