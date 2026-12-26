package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant

@OptIn(ExperimentalTime::class)
class CoachDiscoveriesTest {

    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 12, 25)

    private fun meal(text: String, daysAgo: Int, hour: Int, minute: Int, kcal: Double, protein: Double) = NutritionEntryEntity(
        foodText = text,
        timestamp = today.minus(daysAgo, DateTimeUnit.DAY).atTime(hour, minute).toInstant(zone).toEpochMilliseconds(),
        calories = kcal,
        proteinG = protein,
        carbsG = 50.0,
        fatG = 10.0
    )

    private fun report(meals: List<NutritionEntryEntity>) = CoachPatternEngine.analyze(
        today = today, now = LocalTime(20, 0), weightKg = 75.0, goal = "LOSE_WEIGHT", targets = MacroTargets(2000.0, 120.0, 200.0, 60.0),
        maintenanceCalories = 2300.0, nutrition = meals, workouts = emptyList(), activity = emptyList(), sleep = emptyList(), zone = zone
    )

    @Test
    fun aDayLoggedInOneGoAtNightIsNotAMissingBreakfast() {
        val atNight = (1..10).flatMap { listOf(meal("Poha", it, 21, 0, 500.0, 8.0), meal("Dal rice", it, 21, 5, 700.0, 10.0), meal("Roti sabzi", it, 21, 9, 700.0, 12.0)) }
        assertTrue(report(atNight).findings.none { it.id.startsWith("logging_missing") || it.id == "protein_meals_light" })
        // Logged through the day with no breakfast, it still is.
        val spread = (1..10).flatMap { listOf(meal("Dal rice", it, 13, 0, 900.0, 40.0), meal("Roti sabzi", it, 20, 0, 900.0, 40.0)) }
        assertTrue(report(spread).findings.any { it.id == "logging_missing_breakfast" })
    }

    @Test
    fun findsWhereProteinComesFromAndWhatTheBestDaysShare() {
        val meals = (1..12).flatMap { d ->
            listOf(
                meal("Poha", d, 9, 0, 500.0, 10.0),
                meal(if (d % 2 == 0) "Paneer bhurji" else "Dal rice", d, 13, 0, 700.0, if (d % 2 == 0) 45.0 else 12.0),
                meal("Roti sabzi", d, 20, 0, 700.0, 15.0)
            )
        }
        val found = CoachDiscoveries.find(today, report(meals), meals, zone = zone).associateBy { it.id }
        assertTrue(found.getValue("topprotein_foods").fact.startsWith("Your biggest protein source is Paneer bhurji, about 42%"))
        assertEquals("Paneer bhurji was there on 6 of your 6 best protein days, and on none of the other 6.", found.getValue("bestdays_protein").fact)
        assertTrue(CoachDiscoveries.find(today, report(emptyList()), emptyList(), zone = zone).isEmpty())
    }
}
