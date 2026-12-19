package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus

@OptIn(ExperimentalTime::class)
class WidgetLineTest {
    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 12, 18)

    private fun at(hour: Int, minute: Int = 0): Long =
        today.atStartOfDayIn(zone).toEpochMilliseconds() + hour * 3_600_000L + minute * 60_000L

    private fun balance(
        eaten: Int = 0,
        target: Int = 2100,
        burned: Int = 0,
        good: Int? = 600,
        usualWorkout: Boolean = false,
        asOf: Long? = null,
        any: Boolean = true
    ) = WidgetBalance(eaten, target, burned, good, 70.0, usualWorkout, asOf, any)

    @Test
    fun walkMinutesRoundUpToFive() {
        // 70 kg walks off ~4.3 kcal a minute.
        assertEquals(25, WidgetLines.walkMinutes(100.0, 70.0))
        assertEquals(5, WidgetLines.walkMinutes(1.0, 70.0))
        assertEquals(50, WidgetLines.walkMinutes(210.0, 70.0))
    }

    @Test
    fun paceRisesFromSevenToTen() {
        assertEquals(0.0, WidgetLines.pace(6 * 60))
        assertEquals(0.5, WidgetLines.pace(14 * 60 + 30))
        assertEquals(1.0, WidgetLines.pace(23 * 60))
    }

    @Test
    fun goodDayIsTheMiddleOfDaysEatenWithinTarget() {
        val days = (1..7).map { DayBurn(today.minus(DatePeriod(days = it)), 1800.0, 300.0 + it * 100) } +
            // Over target, a big burn: not a good day.
            DayBurn(today.minus(DatePeriod(days = 8)), 2600.0, 2000.0) +
            // Nothing eaten logged: not counted.
            DayBurn(today.minus(DatePeriod(days = 9)), 0.0, 900.0)
        assertEquals(700, WidgetLines.goodDayBurn(days, today, 2100.0, fallback = 50))
        // Fewer than 5 good days: the step goal's estimate.
        assertEquals(50, WidgetLines.goodDayBurn(days.take(4), today, 2100.0, fallback = 50))
        assertNull(WidgetLines.goodDayBurn(emptyList(), today, 2100.0, fallback = null))
    }

    @Test
    fun usualWorkoutDayNeedsTwoOfTheLastFourSameWeekdays() {
        val two = listOf(today.minus(DatePeriod(days = 7)), today.minus(DatePeriod(days = 21)))
        assertTrue(WidgetLines.usualWorkoutDay(two, today))
        assertFalse(WidgetLines.usualWorkoutDay(two.take(1) + today.minus(DatePeriod(days = 6)), today))
    }

    @Test
    fun inBalanceWhenMovingLikeAGoodDay() {
        // 14:30 is halfway: a good day has burned 300 by now.
        val line = WidgetLines.balance(balance(burned = 320), at(14, 30), zone)
        assertEquals(WidgetIcon.DONE, line.icon)
        assertEquals("Like a good day · 320 kcal", line.text)
        assertFalse(line.nudge)
    }

    @Test
    fun lessMovingSuggestsAWalkSizedToTheGap() {
        val line = WidgetLines.balance(balance(burned = 200), at(14, 30), zone)
        assertEquals("Below a good day · walk 25 min", line.text)
        assertTrue(line.nudge)
        assertEquals(WidgetTap.ACTIVITY, line.tap)
    }

    @Test
    fun bigGapOrUsualWorkoutDaySuggestsAWorkout() {
        val big = WidgetLines.balance(balance(burned = 0, good = 1200), at(16), zone)
        assertEquals("Below a good day · try a workout", big.text)
        assertEquals(WidgetTap.WORKOUT_LOG, big.tap)
        val usual = WidgetLines.balance(balance(burned = 200, usualWorkout = true), at(14, 30), zone)
        assertEquals(WidgetIcon.WORKOUT, usual.icon)
    }

    @Test
    fun eatenAheadOfMoving() {
        // By 14:30 half the target (1050) is "on pace"; 1150 eaten is ahead, burn behind.
        val line = WidgetLines.balance(balance(eaten = 1150, burned = 200), at(14, 30), zone)
        assertTrue(line.text.startsWith("Ahead on food · walk "), line.text)
        assertTrue(line.text.endsWith(" min"), line.text)
    }

    @Test
    fun overTarget() {
        val line = WidgetLines.balance(balance(eaten = 2200, burned = 500), at(18), zone)
        assertEquals("100 kcal over · walk 25 min", line.text)
        // Late at night: facts only.
        assertEquals("500 kcal burned", WidgetLines.balance(balance(eaten = 2200, burned = 500), at(22), zone).text)
    }

    @Test
    fun nothingLoggedNeverReadsAsEatingLittle() {
        // No meals yet, burn on track: in balance, not "eaten ahead".
        assertEquals(WidgetIcon.DONE, WidgetLines.balance(balance(eaten = 0, burned = 320), at(14, 30), zone).icon)
    }

    @Test
    fun noNudgesEarlyOrLate() {
        assertFalse(WidgetLines.balance(balance(burned = 10), at(9), zone).nudge)
        assertFalse(WidgetLines.balance(balance(burned = 10), at(21, 30), zone).nudge)
    }

    @Test
    fun bigMovingDay() {
        assertEquals("Big moving day · 800 kcal", WidgetLines.balance(balance(burned = 800), at(12), zone).text)
    }

    @Test
    fun staleHealthDataShowsItsTimeAndNeverNudges() {
        val line = WidgetLines.balance(balance(burned = 100, asOf = at(11, 5)), at(15), zone)
        assertEquals("100 kcal · as of 11:05", line.text)
        assertEquals(WidgetIcon.TIME, line.icon)
        assertFalse(line.nudge)
    }

    @Test
    fun noDataOffersToLogAWorkout() {
        val line = WidgetLines.balance(balance(good = null, any = false), at(12), zone)
        assertEquals("Log a workout", line.text)
        assertEquals(WidgetTap.WORKOUT_LOG, line.tap)
        assertEquals("120 kcal burned", WidgetLines.balance(balance(burned = 120, good = null), at(12), zone).text)
    }

    @Test
    fun momentsComeFirstThenTheBalanceLineReturns() {
        val now = at(9)
        val moments = WidgetLines.moments(bestLabel = "longest walk", share = "5.2 km run" to at(8), nowMillis = now, zone = zone)
        assertEquals("New best · longest walk", moments.first().line.text)
        val shareOnly = WidgetLines.moments(null, "5.2 km run" to at(8), now, zone)
        val schedule = WidgetLines.schedule(balance(burned = 320), shareOnly, now, zone)
        assertEquals("5.2 km run · ready to share", WidgetLines.at(schedule, at(10, 59), zone)?.text)
        // Three hours after the run ended (11:00), the balance line is back.
        assertEquals("Like a good day · 320 kcal", WidgetLines.at(schedule, at(11, 0), zone)?.text)
    }

    @Test
    fun scheduleRunsToMidnightAndSurvivesEncoding() {
        val schedule = WidgetLines.schedule(balance(burned = 200), emptyList(), at(9, 10), zone)
        assertEquals(at(9, 10), schedule.first().fromMillis)
        assertTrue(schedule.all { it.fromMillis < at(23, 59) + 60_000 })
        assertEquals(schedule, WidgetLines.decode(WidgetLines.encode(schedule)))
        assertNull(WidgetLines.at(schedule, at(9, 0), zone))
        // Tomorrow: yesterday's lines are not shown.
        assertNull(WidgetLines.at(schedule, at(9, 0) + 24 * 3_600_000L, zone))
    }

    @Test
    fun linesFitTwoShortWidgetRows() {
        // About 20 characters a row on a 3x1 widget with large phone text: stay within 36.
        val cases = listOf(
            balance(eaten = 1800, burned = 1250, good = 900),
            balance(eaten = 3900, burned = 100, good = 1200),
            balance(eaten = 3900, burned = 100, good = 1200, usualWorkout = true),
            balance(eaten = 1500, burned = 50, good = 1500),
            balance(eaten = 900, burned = 1500, good = 1000),
            balance(burned = 1250, asOf = at(6)),
            balance(burned = 1250, good = null)
        )
        for (hour in listOf(9, 12, 15, 18, 22)) {
            for (c in cases) {
                val text = WidgetLines.balance(c, at(hour), zone).text
                assertTrue(text.length <= 36, "Too long for the widget: $text")
            }
        }
    }
}
