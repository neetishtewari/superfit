package com.superfit.app.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WidgetTipTest {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun showsFromTheSecondMealDayOnADayWithAMeal() {
        val prefs = MemoryPrefs()
        assertFalse(WidgetTip.shouldShow(prefs, mealDays = 1, mealToday = true, placed = false, nowMillis = 0))
        assertFalse(WidgetTip.shouldShow(prefs, mealDays = 2, mealToday = false, placed = false, nowMillis = 0))
        assertTrue(WidgetTip.shouldShow(prefs, mealDays = 2, mealToday = true, placed = false, nowMillis = 0))
        assertFalse(WidgetTip.shouldShow(prefs, mealDays = 2, mealToday = true, placed = true, nowMillis = 0))
    }

    @Test
    fun notNowSnoozesFiveDaysAtMostThreeTimes() {
        val prefs = MemoryPrefs()
        var now = 1_000L
        repeat(3) {
            assertTrue(WidgetTip.shouldShow(prefs, 5, true, false, now))
            WidgetTip.notNow(prefs, now)
            assertFalse(WidgetTip.shouldShow(prefs, 5, true, false, now + 4 * day))
            now += 5 * day
        }
        assertFalse(WidgetTip.shouldShow(prefs, 5, true, false, now + 100 * day))
    }

    @Test
    fun addedEndsIt() {
        val prefs = MemoryPrefs()
        WidgetTip.added(prefs)
        assertFalse(WidgetTip.shouldShow(prefs, 5, true, false, 0))
    }
}
