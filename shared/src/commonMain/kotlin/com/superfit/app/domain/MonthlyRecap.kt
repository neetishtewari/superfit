package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** One fact on the "What moved the needle" card, e.g. "Protein on target" / "19 of 24 logged days". */
data class RecapFact(val title: String, val detail: String)

/** Something missing that would make next month's recap (and the app) better. */
enum class SetupItem { HEALTH_CONNECT, MIC, WIDGET, LOG_DAILY }

/**
 * One story card of the monthly recap. The app works out every number here; the AI only writes
 * the words around them (see [RecapWriter]). A card with nothing to say is never made.
 */
sealed interface RecapCard {
    val id: String

    /** Goal progress: [monthKg] towards the goal this month (negative = the wrong way), null without weigh-ins. */
    data class Goal(val monthKg: Double?, val kgDone: Double, val kgTotal: Double, val eta: LocalDate?, val reached: Boolean, val lose: Boolean) : RecapCard {
        override val id = "goal"
    }

    /** Body fat, muscle and resting burn from the smart scale, start of the month against its end. */
    data class Body(val change: BodyChange, val lose: Boolean) : RecapCard {
        override val id = "body"
    }

    data class Needle(val helped: List<RecapFact>, val held: List<RecapFact>) : RecapCard {
        override val id = "needle"
    }

    /** The month's top 5 foods by calories added, the biggest treat against them and the most-logged food. */
    data class Calories(val sources: CalorieSources, val daysInMonth: Int) : RecapCard {
        override val id = "calories"
    }

    /** Average share of the protein goal (0-100) overall, Mon-Fri and Sat-Sun; carbs as % of calories; fibre a day. */
    data class Macros(val proteinPct: Int, val weekdayProteinPct: Int?, val weekendProteinPct: Int?, val carbsPct: Int?, val fibreG: Int?) : RecapCard {
        override val id = "macros"
    }

    data class Choices(val good: List<String>, val rethink: List<String>) : RecapCard {
        override val id = "choices"
    }

    /** Average pace in seconds per km for [activity] ("run" or "walk"), this month and last. */
    data class Faster(val activity: String, val paceNow: Long, val pacePrev: Long) : RecapCard {
        override val id = "faster"
    }

    /** [activeDays] are the days of the month with a workout or 7,500+ steps. */
    data class Moving(val km: Double, val avgSteps: Int, val activeDays: Set<Int>, val daysInMonth: Int, val prevActiveDays: Int?) : RecapCard {
        override val id = "moving"
    }

    /** [detail] adds how often, how long and what was trained, from whatever the user said when logging. */
    data class Strength(val sessions: Int, val prevSessions: Int, val km: Double, val detail: StrengthDetail? = null) : RecapCard {
        override val id = "strength"
    }

    /** Walks or runs at the same pace or faster than last month, with a lower heart rate. */
    data class Heart(val change: HeartChange) : RecapCard {
        override val id = "heart"
    }

    /** Reps logged by voice this month and last. */
    data class Reps(val totals: RepTotals) : RecapCard {
        override val id = "reps"
    }

    /** The usual workout hour and the biggest step day of the week. */
    data class Rhythm(val rhythm: MovingRhythm) : RecapCard {
        override val id = "rhythm"
    }

    /** Not shareable: only what's missing, each with a one-tap fix in the app. */
    data class Setup(val items: List<SetupItem>, val loggedDays: Int, val daysInMonth: Int) : RecapCard {
        override val id = "setup"
    }
}

/** A month's recap, or with [wholeYear] the year recap of [month]'s year (built by [YearlyRecap]). */
data class MonthRecap(val month: YearMonth, val loggedDays: Int, val cards: List<RecapCard>, val wholeYear: Boolean = false) {
    /** Fewer than 10 fully logged days: a shorter recap that leans on Health Connect. */
    val partial: Boolean get() = loggedDays < MonthlyRecap.FULL_DAYS
}

/** What the user's setup is missing, read on the phone when the recap opens. */
data class RecapSetup(val healthConnect: Boolean, val mic: Boolean, val widget: Boolean)

/**
 * Builds a month's recap from the logs, on the phone. Cards are chosen from what happened: a card
 * with no data is left out, so there is no fixed template. Blank days are unknown, never "ate less".
 */
@OptIn(ExperimentalTime::class)
object MonthlyRecap {

    const val FULL_DAYS = 10
    private const val MIN_DAYS = 3
    private const val MEAL_DAYS = 5

    /** Story order: goal first, then meals, then activity; "Get more from Superfit" always last. */
    val ORDER = listOf("goal", "body", "needle", "calories", "macros", "choices", "faster", "heart", "moving", "rhythm", "strength", "reps", "setup")

    fun build(
        month: YearMonth,
        days: Map<LocalDate, DayTotals>,
        meals: List<NutritionEntryEntity>,
        strength: List<StrengthSession>,
        weighIns: List<Pair<LocalDate, Double>>,
        journey: JourneyForecast?,
        goalSet: Boolean,
        setup: RecapSetup,
        zone: TimeZone = TimeZone.currentSystemDefault(),
        body: BodyChange? = null
    ): MonthRecap? {
        val first = month.firstDay
        val last = month.lastDay
        val monthDays = InsightsEngine.range(days, first, last)
        val prevFirst = first.minus(1, DateTimeUnit.MONTH)
        val prev = InsightsEngine.range(days, prevFirst, first.minus(1, DateTimeUnit.DAY))
        val logged = monthDays.filter { it.logged }
        val active = monthDays.filter { it.active }
        if (logged.size < MIN_DAYS && active.size < MIN_DAYS) return null

        val monthMeals = meals.filter { dateOf(it.timestamp, zone).let { d -> d >= first && d <= last } }
        val loggedDates = logged.map { it.date }.toSet()
        val lose = journey?.let { it.targetKg < it.startKg } ?: true
        val strengthMonth = strength.filter { it.date >= first && it.date <= last }
        val strengthNow = strengthMonth.size
        val strengthPrev = strength.count { it.date >= prevFirst && it.date < first }

        val cards = buildList {
            if (goalSet && journey != null) add(goal(journey, weighIns, first, last))
            body?.takeIf { it.notable }?.let { add(RecapCard.Body(it, lose)) }
            needle(monthDays, prev, lose)?.let { add(it) }
            if (logged.size >= MEAL_DAYS) {
                CalorieSourcesEngine.build(monthMeals)?.takeIf { it.top.size >= 3 }?.let { add(RecapCard.Calories(it, month.numberOfDays)) }
                macros(logged, monthMeals.filter { dateOf(it.timestamp, zone) in loggedDates })?.let { add(it) }
                choices(monthMeals)?.let { add(it) }
            }
            faster(monthDays, prev)?.let { add(it) }
            moving(monthDays, prev, month)?.let { add(it) }
            ActivityPatterns.heart(monthDays.flatMap { it.workouts }, prev.flatMap { it.workouts }, minNow = 3, minBefore = 3)?.let { add(RecapCard.Heart(it)) }
            ActivityPatterns.rhythm(monthDays)?.let { add(RecapCard.Rhythm(it)) }
            if (strengthNow > 0 || active.isNotEmpty()) add(RecapCard.Strength(strengthNow, strengthPrev, monthDays.sumOf { it.workoutKm }, StrengthSessions.detail(strengthMonth, month.numberOfDays)))
            ActivityPatterns.reps(monthDays.flatMap { it.workouts }, prev.flatMap { it.workouts }, minTotal = 100)?.let { add(RecapCard.Reps(it)) }
            setup(setup, logged.size, month.numberOfDays)?.let { add(it) }
        }
        return MonthRecap(month, logged.size, cards.sortedBy { ORDER.indexOf(it.id) })
    }

    fun goal(journey: JourneyForecast, weighIns: List<Pair<LocalDate, Double>>, first: LocalDate, last: LocalDate): RecapCard.Goal {
        val dir = if (journey.targetKg < journey.startKg) -1.0 else 1.0
        val sorted = weighIns.sortedBy { it.first }
        val before = sorted.lastOrNull { it.first < first } ?: sorted.firstOrNull { it.first <= last }
        val end = sorted.lastOrNull { it.first <= last }
        val monthKg = if (before != null && end != null && before.first != end.first) (end.second - before.second) * dir else null
        return RecapCard.Goal(
            monthKg = monthKg?.let { round1(it) },
            kgDone = round1(journey.kgDone),
            kgTotal = round1(abs(journey.targetKg - journey.startKg)),
            eta = journey.forecastDate,
            reached = journey.status == ForecastStatus.REACHED,
            lose = dir < 0
        )
    }

    fun needle(month: List<DayTotals>, prev: List<DayTotals>, lose: Boolean): RecapCard.Needle? {
        val logged = month.filter { it.logged }
        val helped = mutableListOf<RecapFact>()
        val held = mutableListOf<RecapFact>()
        val proteinDays = logged.count { it.proteinHit }
        if (logged.size >= MEAL_DAYS) {
            if (proteinDays * 2 >= logged.size) {
                helped += RecapFact("Protein on target", "$proteinDays of ${logged.size} logged days")
            } else if (proteinDays * 3 < logged.size) {
                held += RecapFact("Protein fell short", "on target only $proteinDays of ${logged.size} logged days")
            }
        }
        if (logged.size >= 20) helped += RecapFact("Logging every day", "${logged.size} of ${month.size} days fully logged")
        ActivityPatterns.moveDayPlates(month)?.let { helped += RecapFact("Better meals on move days", "rated ${it.activeRating} vs ${it.restRating} on rest days") }
        val activeNow = month.count { it.active }
        val activePrev = prev.count { it.active }
        if (activeNow >= 15 || (activePrev > 0 && activeNow >= activePrev + 4)) {
            helped += RecapFact("Moving most days", if (activePrev > 0 && activeNow > activePrev) "$activeNow active days, up from $activePrev" else "$activeNow active days")
        }
        if (lose && logged.size >= MEAL_DAYS) {
            val weekdays = logged.filter { it.date.dayOfWeek.isoDayNumber <= 5 }
            InsightsEngine.weekendSplit(month)?.let { (weekendAvg, share) ->
                if (weekendAvg >= 300 && share >= 0.3) {
                    held += RecapFact("Weekends", "${InsightsEngine.kcal(weekendAvg)} kcal over target on Sat and Sun, after a weekday average of ${InsightsEngine.kcal(-weekdays.map { it.net }.average())} under")
                }
            }
            val under = logged.count { it.net <= 0 }
            if (under * 3 >= logged.size * 2) helped += RecapFact("Calories in range", "$under of ${logged.size} logged days at or under target")
            if (logged.count { it.net > 0 } * 2 > logged.size && held.none { it.title == "Weekends" }) {
                held += RecapFact("Over target most days", "${logged.count { it.net > 0 }} of ${logged.size} logged days above target")
            }
        }
        if (logged.size in MIN_DAYS until FULL_DAYS) held += RecapFact("Gaps in the log", "${logged.size} of ${month.size} days fully logged")
        if (helped.isEmpty() && held.isEmpty()) return null
        return RecapCard.Needle(helped.take(2), held.take(2))
    }

    fun macros(logged: List<DayTotals>, meals: List<NutritionEntryEntity>): RecapCard.Macros? {
        val shares = logged.mapNotNull { d -> d.proteinShare?.let { d to it } }
        if (shares.size < MEAL_DAYS) return null
        fun pct(list: List<Pair<DayTotals, Double>>) = list.takeIf { it.size >= 2 }?.let { l -> (l.map { it.second }.average() * 100).roundToInt() }
        val weekend = shares.filter { it.first.date.dayOfWeek == kotlinx.datetime.DayOfWeek.SATURDAY || it.first.date.dayOfWeek == kotlinx.datetime.DayOfWeek.SUNDAY }
        val kcal = meals.sumOf { it.calories }
        val fibreDays = meals.mapNotNull { m -> fibreOf(m)?.let { m.timestamp to it } }
        val fibre = if (fibreDays.size * 2 >= meals.size && meals.isNotEmpty()) (fibreDays.sumOf { it.second } / logged.size).roundToInt() else null
        return RecapCard.Macros(
            proteinPct = pct(shares) ?: return null,
            weekdayProteinPct = pct(shares - weekend.toSet()),
            weekendProteinPct = pct(weekend),
            carbsPct = if (kcal > 0) (meals.sumOf { it.carbsG } * 4 / kcal * 100).roundToInt() else null,
            fibreG = fibre
        )
    }

    /** The best-rated foods and the ones worth a rethink, by name, from the AI's ratings, food by food in mixed meals. */
    fun choices(meals: List<NutritionEntryEntity>): RecapCard.Choices? {
        val rated = meals.flatMap { m ->
            MealTags.decode(m.qualityTags)?.takeIf { !it.estimated }?.let { RatedFoods.of(m, it) }.orEmpty()
        }.filter { it.rating != null }
        fun names(list: List<RatedFood>) = list.map { if (it.isItem) it.name else mealName(it.entry) }.distinctBy { it.lowercase() }
        val good = names(rated.filter { it.rating!! >= 8 }.sortedByDescending { it.rating }).take(3)
        // A small taste (a teaspoon of cake) is portion control, never a choice to rethink.
        val rethink = names(rated.filter { it.rating!! <= 4 && it.kcal >= CalorieSourcesEngine.SMALL_TASTE_KCAL }.sortedBy { it.rating }).take(2)
        if (good.isEmpty() && rethink.isEmpty()) return null
        return RecapCard.Choices(good, rethink)
    }

    /** Runs first, else walks: a faster average pace than last month, with at least two of each. */
    fun faster(month: List<DayTotals>, prev: List<DayTotals>): RecapCard.Faster? {
        fun pace(days: List<DayTotals>, run: Boolean): Long? {
            val list = days.flatMap { it.workouts }.filter { (if (run) it.isRun else it.title == "Walk") && it.paceSecondsPerKm != null && (it.distanceKm ?: 0.0) >= 1.0 }
            if (list.size < 2) return null
            val km = list.sumOf { it.distanceKm!! }
            return (list.sumOf { it.paceSecondsPerKm!! * it.distanceKm!! } / km).toLong()
        }
        for (run in listOf(true, false)) {
            val now = pace(month, run) ?: continue
            val before = pace(prev, run) ?: continue
            if (before - now >= 5) return RecapCard.Faster(if (run) "run" else "walk", now, before)
        }
        return null
    }

    fun moving(month: List<DayTotals>, prev: List<DayTotals>, ym: YearMonth): RecapCard.Moving? {
        val active = month.filter { it.active }.map { it.date.day }.toSet()
        val km = month.sumOf { it.workoutKm }
        val stepDays = month.filter { it.steps > 0 }
        if (active.isEmpty() && km < 1) return null
        return RecapCard.Moving(
            km = round1(km),
            avgSteps = if (stepDays.isEmpty()) 0 else stepDays.map { it.steps }.average().roundToInt(),
            activeDays = active,
            daysInMonth = ym.numberOfDays,
            prevActiveDays = prev.count { it.active }.takeIf { it > 0 }
        )
    }

    fun setup(setup: RecapSetup, loggedDays: Int, daysInMonth: Int): RecapCard.Setup? {
        val items = buildList {
            if (!setup.healthConnect) add(SetupItem.HEALTH_CONNECT)
            if (!setup.mic) add(SetupItem.MIC)
            if (!setup.widget) add(SetupItem.WIDGET)
            if (loggedDays * 2 < daysInMonth) add(SetupItem.LOG_DAILY)
        }
        return if (items.isEmpty()) null else RecapCard.Setup(items, loggedDays, daysInMonth)
    }

    /** "6:42" for 402 seconds a km. */
    fun pace(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    internal fun fibreOf(meal: NutritionEntryEntity): Double? =
        MealItems.decode(meal.items)?.let { mi -> mi.items.sumOf { it.fiber * it.qty } }?.takeIf { it > 0 }
            ?: MealTags.decode(meal.qualityTags)?.takeIf { !it.estimated }?.fiberG

    private fun mealName(meal: NutritionEntryEntity): String {
        val name = meal.foodText.trim().replaceFirstChar { it.titlecase() }
        return if (name.length <= 40) name else name.take(39).substringBeforeLast(' ').trimEnd(',', ' ') + "…"
    }

    private fun round1(v: Double) = (v * 10).roundToInt() / 10.0

    private fun dateOf(millis: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date
}
