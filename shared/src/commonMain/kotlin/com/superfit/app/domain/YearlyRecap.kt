package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth

/** One personal best of the year, e.g. the fastest run pace. */
data class YearBest(val kind: Kind, val value: String, val date: LocalDate) {
    enum class Kind(val label: String) {
        FASTEST_RUN("Fastest run pace"),
        LONGEST_DISTANCE("Longest walk or run"),
        BIGGEST_STEP_DAY("Biggest step day"),
        LONGEST_WORKOUT("Longest workout"),
        BEST_WEEK("Most active week")
    }
}

/** "Before and after" on the year's "better than when you started" card. */
data class BetterRow(val label: String, val from: String, val to: String, val fraction: Float, val improved: Boolean, val facts: String)

/** A habit the year showed most clearly, picked from real patterns. Never about body or weight. */
enum class YearType(val label: String) {
    IRON_REGULAR("The Iron Regular"),
    EARLY_RISER("The Early Riser"),
    NIGHT_MOVER("The Night Mover"),
    WEEKEND_WARRIOR("The Weekend Warrior"),
    STRONG_FINISHER("The Strong Finisher"),
    PROTEIN_PRO("The Protein Pro"),
    STEADY_STEPPER("The Steady Stepper"),
    FAITHFUL_LOGGER("The Faithful Logger")
}

/** The one thing for next year, taken from what held the year back most. */
enum class NextFocus(val headline: String) {
    LEG_DAY("A leg day every week"),
    UPPER_DAY("An upper body day every week"),
    WEEKENDS("Weekends a bit more like weekdays"),
    TREAT("Swap your biggest treat"),
    PROTEIN("Protein at every meal"),
    STRENGTH("Two strength sessions a week"),
    FIBRE("More veg, dal and fruit"),
    LOGGING("Log on most days"),
    MOVING("Move on most days"),
    KEEP_GOING("Keep doing exactly this")
}

/**
 * The cards of the "Your 2026" year recap. Like the monthly ones, the app works out every number
 * and the AI only writes the words. A card with nothing to say is never made.
 */
sealed interface YearCard : RecapCard {
    /** The cover before Hello: "Your 2026" with gold confetti. It has no words of its own. */
    data class Cover(val year: Int) : YearCard {
        override val id = "cover"
    }

    /** [days] with a meal or workout logged, or an active day; [since] when the first log came after January. */
    data class Hello(val days: Int, val since: LocalDate?) : YearCard {
        override val id = "hello"
    }

    data class Totals(val meals: Int, val workouts: Int, val km: Double, val steps: Long) : YearCard {
        override val id = "totals"
    }

    /** [monthly] is the average weigh-in of each month, January first, null for months without one. */
    data class Goal(
        val yearKg: Double?,
        val kgDone: Double,
        val kgTotal: Double,
        val eta: LocalDate?,
        val reached: Boolean,
        val lose: Boolean,
        val monthly: List<Double?>,
        val targetKg: Double
    ) : YearCard {
        override val id = "ygoal"
    }

    /** Every day of [year] with a log or activity, the busiest month and the longest meal-log streak. */
    data class Days(val year: Int, val marked: Set<LocalDate>, val bestMonth: Month?, val bestMonthDays: Int, val longestStreak: Int) : YearCard {
        override val id = "ydays"
    }

    data class Plate(val sources: CalorieSources) : YearCard {
        override val id = "yplate"
    }

    data class Better(val from: YearMonth, val to: YearMonth, val rows: List<BetterRow>) : YearCard {
        override val id = "better"
    }

    data class Distance(val km: Double, val activeDays: Int, val walks: Int, val runs: Int) : YearCard {
        override val id = "distance"
    }

    data class Bests(val items: List<YearBest>) : YearCard {
        override val id = "bests"
    }

    data class Strength(val sessions: Int, val weeksWith: Int, val weeks: Int, val detail: StrengthDetail?) : YearCard {
        override val id = "ystrength"
    }

    data class Type(val type: YearType, val stat: String) : YearCard {
        override val id = "type"
    }

    /** [treat] names the food for [NextFocus.TREAT]. */
    data class Next(val focus: NextFocus, val nextYear: Int, val treat: String? = null) : YearCard {
        override val id = "next"
    }
}

/**
 * Builds the year recap from the logs, on the phone. It covers 1 January to [today] (or the whole
 * year once it is over), so it can open before the year ends and keep counting.
 */
@OptIn(ExperimentalTime::class)
object YearlyRecap {

    /** Fewer days with something logged or moved than this and there's no year recap. */
    const val MIN_DAYS = 14
    private const val PLATE_DAYS = 30
    private const val BETTER_MONTH_DAYS = 8
    private const val MARATHON_KM = 42.195

    /** Story order: hello and totals, goal, food, moving, the fun part, next year; setup always last. */
    val ORDER = listOf("cover", "hello", "totals", "ygoal", "ydays", "yplate", "better", "distance", "bests", "ystrength", "type", "next", "setup")

    /** The recap for [year] opens on this day (Neetish, 2026-12-16: live by the 20th, not after Christmas). */
    fun opensOn(year: Int): LocalDate = LocalDate(year, 12, 20)

    fun build(
        year: Int,
        today: LocalDate,
        days: Map<LocalDate, DayTotals>,
        meals: List<NutritionEntryEntity>,
        workoutDates: List<LocalDate>,
        strength: List<StrengthSession>,
        weighIns: List<Pair<LocalDate, Double>>,
        journey: JourneyForecast?,
        goalSet: Boolean,
        setup: RecapSetup,
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): MonthRecap? {
        val first = LocalDate(year, 1, 1)
        val last = minOf(LocalDate(year, 12, 31), today)
        if (last < first) return null
        val yearDays = InsightsEngine.range(days, first, last)
        val yearMeals = meals.filter { dateOf(it.timestamp, zone).let { d -> d >= first && d <= last } }
        val mealDates = yearMeals.map { dateOf(it.timestamp, zone) }.toSet()
        val loggedWorkoutDates = workoutDates.filter { it >= first && it <= last }.toSet()
        val marked = yearDays.filter { it.date in mealDates || it.active || it.workouts.isNotEmpty() || it.date in loggedWorkoutDates }.map { it.date }.toSet()
        if (marked.size < MIN_DAYS) return null

        val since = (mealDates + loggedWorkoutDates).minOrNull()?.takeIf { it > LocalDate(year, 1, 31) }
        val start = since ?: first
        val span = start.daysUntil(last) + 1
        val logged = yearDays.filter { it.logged }
        val lose = journey?.let { it.targetKg < it.startKg } ?: true
        val yearStrength = strength.filter { it.date >= first && it.date <= last }
        val plate = if (logged.size >= PLATE_DAYS) CalorieSourcesEngine.build(yearMeals)?.takeIf { it.top.size >= 3 } else null
        val strengthCard = strength(yearStrength, start, last)

        val cards = buildList<RecapCard> {
            add(YearCard.Cover(year))
            add(YearCard.Hello(marked.size, since))
            totals(yearDays, yearMeals.size)?.let { add(it) }
            if (goalSet && journey != null) add(goal(journey, weighIns, year, last))
            add(daysCard(year, yearDays, marked, mealDates))
            plate?.let { add(YearCard.Plate(it)) }
            better(yearDays, yearMeals, zone)?.let { add(it) }
            distance(yearDays)?.let { add(it) }
            bests(yearDays)?.let { add(it) }
            strengthCard?.let { add(it) }
            type(yearDays, yearStrength, marked, start, last, mealDates)?.let { add(it) }
            add(next(yearDays, yearMeals, yearStrength, strengthCard, plate, lose, span, year, zone))
            MonthlyRecap.setup(setup, logged.size, span)?.let { add(it) }
        }
        return MonthRecap(YearMonth(year, Month.DECEMBER), logged.size, cards.sortedBy { ORDER.indexOf(it.id) }, wholeYear = true)
    }

    fun totals(days: List<DayTotals>, meals: Int): YearCard.Totals? {
        val workouts = days.sumOf { it.workouts.size }
        val km = days.sumOf { it.workoutKm }
        val steps = days.sumOf { it.steps.toLong() }
        val shown = listOf(meals > 0, workouts > 0, km >= 1, steps > 0).count { it }
        return if (shown >= 2) YearCard.Totals(meals, workouts, round1(km), steps) else null
    }

    fun goal(journey: JourneyForecast, weighIns: List<Pair<LocalDate, Double>>, year: Int, last: LocalDate): YearCard.Goal {
        val dir = if (journey.targetKg < journey.startKg) -1.0 else 1.0
        val sorted = weighIns.sortedBy { it.first }
        val first = LocalDate(year, 1, 1)
        val before = sorted.lastOrNull { it.first < first } ?: sorted.firstOrNull { it.first <= last }
        val end = sorted.lastOrNull { it.first <= last }
        val yearKg = if (before != null && end != null && before.first != end.first) (end.second - before.second) * dir else null
        val monthly = Month.entries.map { m ->
            sorted.filter { it.first.year == year && it.first.month == m && it.first <= last }.map { it.second }.takeIf { it.isNotEmpty() }?.average()?.let(::round1)
        }
        return YearCard.Goal(
            yearKg = yearKg?.let(::round1),
            kgDone = round1(journey.kgDone),
            kgTotal = round1(abs(journey.targetKg - journey.startKg)),
            eta = journey.forecastDate,
            reached = journey.status == ForecastStatus.REACHED,
            lose = dir < 0,
            monthly = monthly,
            targetKg = journey.targetKg
        )
    }

    fun daysCard(year: Int, days: List<DayTotals>, marked: Set<LocalDate>, mealDates: Set<LocalDate>): YearCard.Days {
        val byMonth = marked.groupingBy { it.month }.eachCount()
        val best = byMonth.maxByOrNull { it.value }
        val streak = StreakEngine.fromLoggedDates(mealDates, days.lastOrNull()?.date ?: LocalDate(year, 12, 31)).longestStreak
        return YearCard.Days(year, marked, best?.key, best?.value ?: 0, streak)
    }

    /**
     * The first and the last month with at least 8 logged days, side by side: protein, fibre and
     * meal ratings. Null with fewer than two such months or nothing to compare.
     */
    fun better(days: List<DayTotals>, meals: List<NutritionEntryEntity>, zone: TimeZone): YearCard.Better? {
        val months = days.filter { it.logged }.groupBy { it.date.yearMonth }.filterValues { it.size >= BETTER_MONTH_DAYS }.keys.sorted()
        if (months.size < 2) return null
        val from = months.first()
        val to = months.last()
        fun inMonth(m: YearMonth) = days.filter { it.logged && it.date.yearMonth == m }
        val rows = buildList {
            fun protein(m: YearMonth) = inMonth(m).mapNotNull { it.proteinShare }.takeIf { it.size >= 5 }?.average()?.let { (it * 100).roundToInt() }
            val pFrom = protein(from)
            val pTo = protein(to)
            if (pFrom != null && pTo != null) {
                add(BetterRow("Protein of goal", "$pFrom%", "$pTo%", pTo / 100f, pTo > pFrom, "protein $pFrom% of the daily goal then, $pTo% now"))
            }
            fun fibre(m: YearMonth): Int? {
                val d = inMonth(m)
                val dates = d.map { it.date }.toSet()
                val monthMeals = meals.filter { dateOf(it.timestamp, zone) in dates }
                val withFibre = monthMeals.mapNotNull { MonthlyRecap.fibreOf(it) }
                if (monthMeals.isEmpty() || withFibre.size * 2 < monthMeals.size) return null
                return (withFibre.sum() / d.size).roundToInt()
            }
            val fFrom = fibre(from)
            val fTo = fibre(to)
            if (fFrom != null && fTo != null) {
                add(BetterRow("Fibre a day", "$fFrom g", "$fTo g", fTo / 30f, fTo > fFrom, "fibre about $fFrom g a day then, $fTo g now (aim 25 to 30 g)"))
            }
            fun rating(m: YearMonth) = inMonth(m).mapNotNull { it.mealRating }.takeIf { it.size >= 5 }?.average()
            val rFrom = rating(from)
            val rTo = rating(to)
            if (rFrom != null && rTo != null) {
                add(BetterRow("Meal rating", "${Decimals.one(rFrom)}/10", "${Decimals.one(rTo)}/10", (rTo / 10).toFloat(), rTo > rFrom + 0.05, "average meal rating ${Decimals.one(rFrom)} out of 10 then, ${Decimals.one(rTo)} now"))
            }
        }
        if (rows.isEmpty() || rows.none { it.improved }) return null
        return YearCard.Better(from, to, rows)
    }

    fun distance(days: List<DayTotals>): YearCard.Distance? {
        val km = days.sumOf { it.workoutKm }
        if (km < 50) return null
        val all = days.flatMap { it.workouts }
        return YearCard.Distance(round1(km), days.count { it.active }, all.count { it.isWalk }, all.count { it.isRun })
    }

    fun marathons(km: Double): Double = km / MARATHON_KM

    fun bests(days: List<DayTotals>): YearCard.Bests? {
        val items = buildList {
            days.flatMap { d -> d.workouts.filter { it.isRun && (it.distanceKm ?: 0.0) >= 3.0 && it.paceSecondsPerKm != null }.map { d.date to it } }
                .minByOrNull { it.second.paceSecondsPerKm!! }
                ?.let { add(YearBest(YearBest.Kind.FASTEST_RUN, "${MonthlyRecap.pace(it.second.paceSecondsPerKm!!)} /km", it.first)) }
            days.flatMap { d -> d.workouts.filter { (it.isRun || it.isWalk) && (it.distanceKm ?: 0.0) >= 3.0 }.map { d.date to it } }
                .maxByOrNull { it.second.distanceKm!! }
                ?.let { add(YearBest(YearBest.Kind.LONGEST_DISTANCE, "${RecapWriter.fmt(round1(it.second.distanceKm!!))} km", it.first)) }
            days.filter { it.steps >= 10_000 }.maxByOrNull { it.steps }
                ?.let { add(YearBest(YearBest.Kind.BIGGEST_STEP_DAY, "${Decimals.grouped(it.steps.toLong())} steps", it.date)) }
            days.flatMap { d -> d.workouts.filter { it.minutes >= 45 }.map { d.date to it } }
                .maxByOrNull { it.second.minutes }
                ?.let { add(YearBest(YearBest.Kind.LONGEST_WORKOUT, minutes(it.second.minutes), it.first)) }
            days.groupBy { StepGoal.weekStart(it.date) }
                .mapValues { (_, w) -> w.count { it.active } to w.sumOf { it.steps } }
                .filterValues { it.first >= 5 }
                .maxWithOrNull(compareBy<Map.Entry<LocalDate, Pair<Int, Int>>> { it.value.first }.thenBy { it.value.second })
                ?.let { add(YearBest(YearBest.Kind.BEST_WEEK, "${it.value.first} of 7 days", it.key)) }
        }
        return if (items.size >= 2) YearCard.Bests(items) else null
    }

    fun strength(sessions: List<StrengthSession>, start: LocalDate, last: LocalDate): YearCard.Strength? {
        if (sessions.size < 4) return null
        val weeksWith = sessions.map { StepGoal.weekStart(it.date) }.toSet().size
        val weeks = ((start.daysUntil(last) + 1 + 6) / 7).coerceAtLeast(1)
        return YearCard.Strength(sessions.size, weeksWith, weeks, StrengthSessions.detail(sessions, start.daysUntil(last) + 1))
    }

    /** The habit that stands out most, checked in this order; null when none is clear enough. */
    fun type(
        days: List<DayTotals>,
        strength: List<StrengthSession>,
        marked: Set<LocalDate>,
        start: LocalDate,
        last: LocalDate,
        mealDates: Set<LocalDate>
    ): YearCard.Type? {
        val span = start.daysUntil(last) + 1
        val weeks = span / 7.0
        val workouts = days.flatMap { d -> d.workouts.map { d.date to it } }
        val timed = workouts.mapNotNull { it.second.startHour }
        fun pct(part: Int, whole: Int) = (part * 100.0 / whole).roundToInt()

        if (strength.size >= 20 && weeks >= 4 && strength.size / weeks >= 1.5) {
            return YearCard.Type(YearType.IRON_REGULAR, "${Decimals.one(strength.size / weeks)} strength sessions a week")
        }
        if (timed.size >= 10) {
            val early = timed.count { it < 8 }
            if (early * 2 >= timed.size) return YearCard.Type(YearType.EARLY_RISER, "${pct(early, timed.size)}% of workouts before 8 am")
            val late = timed.count { it >= 18 }
            if (late * 2 >= timed.size) return YearCard.Type(YearType.NIGHT_MOVER, "${pct(late, timed.size)}% of workouts after 6 pm")
        }
        if (workouts.size >= 10) {
            val weekend = workouts.count { it.first.dayOfWeek == DayOfWeek.SATURDAY || it.first.dayOfWeek == DayOfWeek.SUNDAY }
            if (weekend * 100 >= workouts.size * 45) return YearCard.Type(YearType.WEEKEND_WARRIOR, "${pct(weekend, workouts.size)}% of workouts at the weekend")
        }
        val lastThree = marked.count { it > last.minus(DatePeriod(months = 3)) }
        val threeBefore = marked.count { it > last.minus(DatePeriod(months = 6)) && it <= last.minus(DatePeriod(months = 3)) }
        if (threeBefore >= 10 && lastThree * 2 >= threeBefore * 3) {
            return YearCard.Type(YearType.STRONG_FINISHER, "$lastThree active days in the last three months, up from $threeBefore")
        }
        val logged = days.filter { it.logged }
        if (logged.size >= 30) {
            val hit = logged.count { it.proteinHit }
            if (hit * 10 >= logged.size * 6) return YearCard.Type(YearType.PROTEIN_PRO, "Protein on target ${pct(hit, logged.size)}% of logged days")
        }
        val stepDays = days.filter { it.steps >= StepGoal.MIN_DAY_STEPS }
        if (stepDays.size >= 60) {
            val good = stepDays.count { it.steps >= DayTotals.ACTIVE_STEPS }
            if (good * 10 >= stepDays.size * 6) return YearCard.Type(YearType.STEADY_STEPPER, "7,500+ steps on ${pct(good, stepDays.size)}% of days")
        }
        val sinceFirstMeal = mealDates.minOrNull()?.let { it.daysUntil(last) + 1 } ?: 0
        if (mealDates.size >= 30 && mealDates.size * 4 >= sinceFirstMeal * 3) {
            return YearCard.Type(YearType.FAITHFUL_LOGGER, "Meals logged on ${pct(mealDates.size, sinceFirstMeal)}% of days")
        }
        return null
    }

    fun next(
        days: List<DayTotals>,
        meals: List<NutritionEntryEntity>,
        strength: List<StrengthSession>,
        strengthCard: YearCard.Strength?,
        plate: CalorieSources?,
        lose: Boolean,
        span: Int,
        year: Int,
        zone: TimeZone
    ): YearCard.Next {
        val logged = days.filter { it.logged }
        val active = days.count { it.active }
        fun card(f: NextFocus, treat: String? = null) = YearCard.Next(f, year + 1, treat)
        strengthCard?.detail?.missing?.let { return card(if (it == BodyArea.LOWER) NextFocus.LEG_DAY else NextFocus.UPPER_DAY) }
        if (lose && logged.size >= 10) {
            InsightsEngine.weekendSplit(days)?.let { (weekendAvg, share) -> if (weekendAvg >= 300 && share >= 0.3) return card(NextFocus.WEEKENDS) }
        }
        plate?.let { p -> if (p.treatRank != null) p.biggestTreat?.let { return card(NextFocus.TREAT, it.name) } }
        if (logged.size >= 10 && logged.count { it.proteinHit } * 3 < logged.size) return card(NextFocus.PROTEIN)
        if (active >= 20 && strength.size < 10) return card(NextFocus.STRENGTH)
        if (logged.size >= 10) {
            val dates = logged.map { it.date }.toSet()
            val loggedMeals = meals.filter { dateOf(it.timestamp, zone) in dates }
            val withFibre = loggedMeals.mapNotNull { MonthlyRecap.fibreOf(it) }
            if (loggedMeals.isNotEmpty() && withFibre.size * 2 >= loggedMeals.size && withFibre.sum() / logged.size < 20) return card(NextFocus.FIBRE)
        }
        if (logged.size * 2 < span) return card(NextFocus.LOGGING)
        if (active * 5 < span * 2) return card(NextFocus.MOVING)
        return card(NextFocus.KEEP_GOING)
    }

    private fun minutes(m: Long): String = if (m >= 60) "${m / 60} h ${(m % 60).toString().padStart(2, '0')} m" else "$m min"

    private fun round1(v: Double) = (v * 10).roundToInt() / 10.0

    private fun dateOf(millis: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date
}
