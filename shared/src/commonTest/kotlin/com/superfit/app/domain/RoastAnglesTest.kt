package com.superfit.app.domain

import com.superfit.app.data.ImportedWorkoutEntity
import com.superfit.app.data.MemoryPrefs
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.RoastStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

@OptIn(ExperimentalTime::class)
class RoastAnglesTest {

    private val zone = TimeZone.UTC
    private val today = LocalDate(2026, 12, 25)

    private fun at(daysAgo: Int, hour: Int, minute: Int = 0) =
        today.minus(daysAgo, DateTimeUnit.DAY).atTime(hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun run(daysAgo: Int, pace: Long, km: Double = 5.0, hour: Int = 7, minute: Int = 0) = WorkoutView(
        merged = MergedWorkout(
            primary = ImportedWorkoutEntity("run$daysAgo", "app", 56, at(daysAgo, hour, minute), at(daysAgo, hour, minute) + 1_800_000L),
            memberIds = listOf("run$daysAgo")
        ),
        title = "Run",
        sourceName = "Watch",
        minutes = 30,
        distanceKm = km,
        paceSecondsPerKm = pace,
        speedKmh = null,
        avgHeartRate = null,
        exerciseKcal = null
    )

    private fun meal(text: String, daysAgo: Int, hour: Int, kcal: Double = 500.0, protein: Double = 20.0) =
        NutritionEntryEntity(foodText = text, timestamp = at(daysAgo, hour), calories = kcal, proteinG = protein, carbsG = 50.0, fatG = 10.0)

    private fun facts(w: WorkoutView, earlier: List<WorkoutView>, sleep: Double? = null, meals: List<NutritionEntryEntity> = emptyList()) =
        WorkoutRoastFacts("run", w, w.startTime, true, earlier, null, sleep, meals)

    // Different start times, so only the pace stands out.
    private val usual = (1..6).map { run(it, 360, hour = 7 + it) }

    private fun families(f: WorkoutRoastFacts) = RoastAngles.forWorkout(f, zone).map { it.family }

    @Test
    fun aRunIsOnlySlowNextToThePersonsOwnUsual() {
        assertTrue(RoastAngles.PACE_SLOW in families(facts(run(0, 420), usual)))
        // An ordinary or faster run, however slow it is for others, is never the "slow" joke.
        assertFalse(RoastAngles.PACE_SLOW in families(facts(run(0, 360), usual)))
        val fast = RoastAngles.forWorkout(facts(run(0, 330), usual), zone).single { it.family == "pace_fast" }
        assertEquals("30 seconds per km faster than their usual run", fast.facts.single())
        // With too few runs to know the usual, pace isn't mentioned.
        assertTrue(families(facts(run(0, 420), usual.take(3))).none { it.startsWith("pace") })
    }

    @Test
    fun aGreatRunAfterAGoodNightIsRoastedForBeingPerfect() {
        assertTrue("too_perfect" in families(facts(run(0, 330), usual, sleep = 7.8)))
        assertFalse("too_perfect" in families(facts(run(0, 420), usual, sleep = 7.8)))
        assertTrue("sleep_workout" in families(facts(run(0, 360), usual, sleep = 4.5)))
    }

    @Test
    fun foodOnAWorkoutCardIsOnlyWhatPoweredIt() {
        val meals = listOf(meal("Chicken biryani", 1, 21, 700.0), meal("Pizza", 0, 13, 900.0)) + (1..6).map { meal("Boiled eggs", it, 9) }
        val angles = RoastAngles.forWorkout(facts(run(0, 360), usual, meals = meals), zone)
        val fuel = angles.single { it.family == RoastAngles.FUEL }
        assertEquals("Eaten before this run, the evening before: chicken biryani", fuel.facts.single())
        assertTrue("roast is about the run" in fuel.brief)
        // Food eaten after the run, repeated foods and treats never come up from a workout.
        assertTrue(angles.none { it.family.startsWith("food") || it.family == RoastAngles.TREATS || "pizza" in it.facts.joinToString().lowercase() })
    }

    @Test
    fun aWorkoutWithNothingSpecialStillGetsAnAngle() {
        assertEquals(listOf("just_the_workout"), families(facts(run(0, 360, hour = 15), emptyList())))
    }

    private fun report(meals: List<NutritionEntryEntity>) = CoachPatternEngine.analyze(
        today = today, now = LocalTime(20, 0), weightKg = 75.0, goal = "LOSE_WEIGHT", targets = MacroTargets(2000.0, 120.0, 200.0, 60.0),
        maintenanceCalories = 2300.0, nutrition = meals, workouts = emptyList(), activity = emptyList(), sleep = emptyList(), zone = zone
    )

    private fun day(
        meals: List<NutritionEntryEntity>,
        steps: Map<LocalDate, Int> = emptyMap(),
        sleep: Map<LocalDate, Double> = emptyMap()
    ) = RoastAngles.forDay(
        today = today, hour = 20, report = report(meals), nutrition = meals, workoutDays = emptyMap(), stepsByDate = steps,
        sleepHours = sleep, targets = MacroTargets(2000.0, 120.0, 200.0, 60.0), stepGoal = 8000, zone = zone
    )

    @Test
    fun theSameFoodEveryDayIsWorthARoast() {
        val eggs = (0..5).map { meal("Boiled eggs", it, 9) }
        val angle = day(eggs).single { it.family == "food_repeat" }
        assertEquals("Boiled eggs on 6 of the last 6 logged days", angle.facts.single())
        val varied = listOf("Idli", "Poha", "Dal rice", "Paneer wrap", "Dosa").mapIndexed { i, f -> meal(f, i, 9) }
        assertTrue(day(varied).none { it.family.startsWith("food") })
    }

    @Test
    fun aPerfectDayCountsButEatingLessNeverMakesOne() {
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        fun meals(kcal: Double) = listOf(9, 13, 20).map { meal("Meal $it", 1, it, kcal / 3, 45.0) }
        val steps = mapOf(yesterday to 11_000)
        assertTrue(day(meals(2000.0), steps).any { it.family == "too_perfect" })
        assertTrue(day(meals(1500.0), steps).none { it.family == "too_perfect" })
    }

    @Test
    fun aJokeRestsForAWeek() {
        val angles = listOf(RoastAngle("a", emptyList(), "", 90), RoastAngle("b", emptyList(), "", 50))
        fun said(family: String, daysAgo: Int) = RoastEntry(today.minus(daysAgo, DateTimeUnit.DAY), family, "x")
        assertEquals("a", RoastPicker.pick(angles, emptyList(), today)?.family)
        assertEquals("b", RoastPicker.pick(angles, listOf(said("a", 6)), today)?.family)
        assertEquals("a", RoastPicker.pick(angles, listOf(said("a", 7)), today)?.family)
        // When everything rests, the one used longest ago comes back.
        assertEquals("a", RoastPicker.pick(angles, listOf(said("b", 1), said("a", 3)), today)?.family)
    }

    @Test
    fun aDailyRunnerDoesNotGetTheSameJokeAllWeek() {
        var memory = emptyList<RoastEntry>()
        val used = (0..5).map { d ->
            val date = today.plus(d, DateTimeUnit.DAY)
            val angles = listOf("pace_fast", "often", "same_time", "fuel", "sleep_workout", "heart_low").mapIndexed { i, f -> RoastAngle(f, emptyList(), "", 60 + i * 4) }
            val pick = RoastPicker.pick(angles, memory, date)!!
            memory = RoastMemory.remember(memory, RoastEntry(date, pick.family, "roast $d"))
            pick.family
        }
        assertEquals(6, used.distinct().size)
    }

    @Test
    fun keepsTheFirstOptionThatIsTrueAndNew() {
        val angle = RoastAngle("often", listOf("Fourth run this week"), "", 1)
        val recent = listOf(RoastEntry(today, "often", "Your running shoes filed for divorce."))
        val raw = "1. Your running shoes want a divorce.\n2. That was slow. Try 99 more.\n3. Slow and steady loses the bus.\n- The road asked for a holiday."
        assertEquals("The road asked for a holiday.", RoastLines.choose(raw, "Workout: Run", angle, recent, 20))
        assertNull(RoastLines.choose("Only 42 km short.", "Workout: Run", angle, emptyList(), 20))
        // Slow is allowed when the run really was.
        assertNotNull(RoastLines.choose("Slow and scenic.", "", angle.copy(family = RoastAngles.PACE_SLOW), emptyList(), 20))
    }

    @Test
    fun theStoreKeepsRoastsAndTheDaysAngles() {
        val store = RoastStore(MemoryPrefs())
        repeat(25) { store.remember(today, "f$it", "roast\nnumber\t$it") }
        assertEquals(RoastMemory.KEEP, store.memory().size)
        assertEquals("roast number 24", store.memory().first().text)

        val angles = listOf(RoastAngle("f24", listOf("used"), "", 90), RoastAngle("new", listOf("one", "two"), "how", 40))
        store.saveAngles(today, angles)
        assertEquals(angles, store.angles(today))
        assertEquals("new", store.nextAngle(today)?.family)
        assertTrue(store.angles(today.plus(1, DateTimeUnit.DAY)).isEmpty())
    }
}
