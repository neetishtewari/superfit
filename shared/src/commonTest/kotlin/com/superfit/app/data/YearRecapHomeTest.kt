package com.superfit.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.YearMonth

class YearRecapHomeTest {

    @Test
    fun theYearIsOutFromThe20thOfDecemberToMidJanuary() {
        assertNull(RecapData.yearOut(LocalDate(2026, 12, 19)))
        assertEquals(2026, RecapData.yearOut(LocalDate(2026, 12, 20)))
        assertEquals(2026, RecapData.yearOut(LocalDate(2027, 1, 1)))
        assertEquals(2026, RecapData.yearOut(LocalDate(2027, 1, 15)))
        assertNull(RecapData.yearOut(LocalDate(2027, 1, 16)))
    }

    @Test
    fun closingOneCardOnHomeLeavesTheOther() {
        val prefs = MemoryPrefs()
        val newYearsDay = LocalDate(2027, 1, 1)
        assertEquals(2026, RecapData.yearOnHome(prefs, newYearsDay))
        assertEquals(true, RecapData.showOnHome(prefs, newYearsDay))
        RecapData.closeOnHome(prefs, "2026")
        assertNull(RecapData.yearOnHome(prefs, newYearsDay))
        assertEquals(true, RecapData.showOnHome(prefs, newYearsDay))
        RecapData.closeOnHome(prefs, YearMonth(2026, 12).toString())
        assertFalse(RecapData.showOnHome(prefs, newYearsDay))
    }

    @Test
    fun theYearIsRemindedOnceAt10OnThe20th() {
        val prefs = MemoryPrefs()
        val note = RecapData.yearReminder(prefs, LocalDateTime(2026, 12, 18, 21, 0), yearReady = true)!!
        assertEquals("recap-2026", note.id)
        assertEquals("Your 2026 is ready", note.title)
        assertNull(RecapData.yearReminder(prefs, LocalDateTime(2026, 12, 18, 21, 0), yearReady = false))
        RecapData.markYearOpened(prefs, 2026, LocalDate(2026, 12, 20))
        assertNull(RecapData.yearReminder(prefs, LocalDateTime(2026, 12, 21, 8, 0), yearReady = true))
    }

    @Test
    fun progressListsOnlyYearsWithEnoughDays() {
        assertEquals(listOf(2026, 2025), RecapData.years(LocalDate(2026, 12, 5)))
        assertEquals(listOf(2026), RecapData.years(LocalDate(2027, 3, 1)))
        assertEquals(emptyList(), RecapData.recapYears(emptyMap(), LocalDate(2026, 12, 5)))
    }
}
