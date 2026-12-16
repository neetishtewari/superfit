package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

@OptIn(ExperimentalTime::class)
class YearlyRecapTest {
    private val utc = TimeZone.UTC
    private val allSet = RecapSetup(healthConnect = true, mic = true, widget = true)
    private val today = LocalDate(2026, 12, 20)

    private fun day(
        date: LocalDate,
        meals: Int = 3,
        protein: Double = 100.0,
        steps: Int = 8000,
        workouts: List<ActivityFact> = emptyList(),
        rating: Double? = null
    ) = DayTotals(date, 1800.0, 1900.0, meals, protein, 110.0, steps, workouts, rating)

    private fun range(from: LocalDate, to: LocalDate, build: (LocalDate) -> DayTotals?): Map<LocalDate, DayTotals> {
        val out = mutableMapOf<LocalDate, DayTotals>()
        var d = from
        while (d <= to) {
            build(d)?.let { out[d] = it }
            d = d.plus(DatePeriod(days = 1))
        }
        return out
    }

    private fun meal(date: LocalDate, food: String, kcal: Double = 500.0) = NutritionEntryEntity(
        foodText = food,
        calories = kcal,
        proteinG = 25.0,
        carbsG = 60.0,
        fatG = 15.0,
        timestamp = date.atStartOfDayIn(utc).toEpochMilliseconds() + 13 * 3_600_000L,
        qualityTags = MealTags(processing = 1, fried = false, addedSugar = false, vegFruitServings = 1.0, fiberG = 8.0, treat = false, foodType = food, rating = 7).encode()
    )

    private fun build(days: Map<LocalDate, DayTotals>, meals: List<NutritionEntryEntity> = emptyList(), strength: List<StrengthSession> = emptyList(), on: LocalDate = today) =
        YearlyRecap.build(2026, on, days, meals, emptyList(), strength, emptyList(), journey = null, goalSet = false, setup = allSet, zone = utc)

    @Test
    fun tooFewDaysInTheYearGivesNoRecap() {
        val days = range(LocalDate(2026, 12, 1), LocalDate(2026, 12, 10)) { day(it) }
        assertNull(build(days))
    }

    @Test
    fun aLateJoinerIsWelcomedFromTheDayTheyStarted() {
        val start = LocalDate(2026, 9, 14)
        val days = range(start, today) { day(it) }
        val meals = range(start, today) { day(it) }.keys.map { meal(it, "dal") }
        val r = build(days, meals)!!
        assertTrue(r.wholeYear)
        val hello = r.cards.filterIsInstance<YearCard.Hello>().single()
        assertEquals(start, hello.since)
        assertEquals(days.size, hello.days)
    }

    @Test
    fun cardsComeInStoryOrderAndEndWithNextYear() {
        val start = LocalDate(2026, 6, 1)
        val days = range(start, today) { day(it, rating = if (it.month == Month.JUNE) 5.0 else 8.0, protein = if (it.month == Month.JUNE) 50.0 else 105.0) }
        val meals = days.keys.flatMap { listOf(meal(it, "dal"), meal(it, "roti", 300.0), meal(it, "chai", 80.0)) }
        val r = build(days, meals)!!
        val ids = r.cards.map { it.id }
        assertEquals(ids.sortedBy { YearlyRecap.ORDER.indexOf(it) }, ids)
        assertEquals(listOf("cover", "hello"), ids.take(2))
        assertEquals("next", ids.last())
        assertTrue("yplate" in ids)
        val better = r.cards.filterIsInstance<YearCard.Better>().single()
        assertEquals(Month.JUNE, better.from.month)
        assertTrue(better.rows.any { it.improved })
        assertEquals(2027, (r.cards.last() as YearCard.Next).nextYear)
    }

    @Test
    fun theYearKeepsCountingUntilToday() {
        val days = range(LocalDate(2026, 11, 1), LocalDate(2026, 12, 31)) { day(it) }
        val before = build(days, on = LocalDate(2026, 12, 20))!!.cards.filterIsInstance<YearCard.Hello>().single()
        val after = build(days, on = LocalDate(2026, 12, 31))!!.cards.filterIsInstance<YearCard.Hello>().single()
        assertEquals(after.days - 11, before.days)
    }

    @Test
    fun earlyMorningWorkoutsMakeAnEarlyRiser() {
        val run = ActivityFact("Run", 30, 5.0, 300.0, 360, isRun = true, startHour = 6)
        val days = range(LocalDate(2026, 10, 1), today) { d -> day(d, meals = 0, workouts = if (d.day % 2 == 0) listOf(run) else emptyList()) }
        val type = build(days)!!.cards.filterIsInstance<YearCard.Type>().single()
        assertEquals(YearType.EARLY_RISER, type.type)
    }

    @Test
    fun bestsNeedAtLeastTwoRecords() {
        val days = range(LocalDate(2026, 10, 1), today) { d -> day(d, steps = if (d == LocalDate(2026, 11, 3)) 31_480 else 6_000) }
        assertNull(YearlyRecap.bests(days.values.toList()))
        val withWalk = days.values.map { if (it.date == LocalDate(2026, 11, 4)) it.copy(workouts = listOf(ActivityFact("Walk", 90, 8.0, 300.0, 600, isRun = false))) else it }
        val bests = assertNotNull(YearlyRecap.bests(withWalk))
        assertTrue(bests.items.any { it.kind == YearBest.Kind.BIGGEST_STEP_DAY && it.value == "31,480 steps" })
    }

    @Test
    fun missingLegDaysBecomeNextYearsFocus() {
        val sessions = (1..12).map { StrengthSession(LocalDate(2026, 10, 1).plus(DatePeriod(days = it * 4)), 45, setOf(BodyArea.UPPER)) }
        val days = range(LocalDate(2026, 10, 1), today) { day(it) }
        val next = build(days, strength = sessions)!!.cards.filterIsInstance<YearCard.Next>().single()
        assertEquals(NextFocus.LEG_DAY, next.focus)
    }

    @Test
    fun everyCardHasPlainWordsWithoutTheAi() {
        val days = range(LocalDate(2026, 6, 1), today) { day(it) }
        val meals = days.keys.map { meal(it, "dal") }
        val r = build(days, meals)!!
        r.cards.forEach { c ->
            val w = RecapWriter.plain(c)
            assertTrue(w.title.isNotBlank(), c.id)
            if (c !is RecapCard.Setup) assertTrue(RecapWriter.facts(c).isNotBlank(), c.id)
        }
        val prompt = YearRecapWriter.prompt(r, today)
        assertTrue(prompt.contains("The year isn't over yet"))
    }
}
