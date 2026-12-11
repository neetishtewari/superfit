package com.superfit.app.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth

/** The switch on a stats page: one day hour by hour, the last 7 or 30 days, or the last 12 months. */
enum class StatRange(val letter: String) {
    DAY("D"),
    WEEK("W"),
    MONTH("M"),
    YEAR("Y");

    /** Days in a Week or Month window. */
    val days: Int get() = if (this == WEEK) 7 else 30
}

/** How a number adds up over days. */
enum class StatKind {
    /** A day's value is averaged over the days that have one (steps, calories, sleep). */
    AVERAGE,

    /** Like [AVERAGE], but a day with nothing is a real 0 once the person has any data (move time). */
    AVERAGE_ZERO_FILLED,

    /** Counted, not averaged: the window's total (workouts). */
    COUNT,

    /** Measurements taken now and then, drawn as dots and averaged (weight, body fat). */
    READING,

    /** A score that already looks back over days (Diet Quality's 7-day score). */
    SCORE
}

/** Every number with a stats page, with how it's shown. */
enum class StatMetric(val title: String, val unit: String, val decimals: Int, val kind: StatKind) {
    STEPS("Steps", "", 0, StatKind.AVERAGE),
    DISTANCE("Distance", "km", 2, StatKind.AVERAGE),
    EATEN("Calories eaten", "kcal", 0, StatKind.AVERAGE),
    ACTIVE("Active calories", "kcal", 0, StatKind.AVERAGE),
    PROTEIN("Protein", "g", 0, StatKind.AVERAGE),
    CARBS("Carbs", "g", 0, StatKind.AVERAGE),
    FAT("Fat", "g", 0, StatKind.AVERAGE),
    FIBRE("Fibre", "g", 0, StatKind.AVERAGE),
    MOVE("Move time", "min", 0, StatKind.AVERAGE_ZERO_FILLED),
    WORKOUTS("Workouts", "", 0, StatKind.COUNT),
    SLEEP("Sleep", "h", 1, StatKind.AVERAGE),
    WEIGHT("Weight", "kg", 1, StatKind.READING),
    BODY_FAT("Body fat", "%", 1, StatKind.READING),
    DIET_QUALITY("Diet Quality", "/100", 0, StatKind.SCORE);

    /** Food numbers: averaged only over days with meals logged, never counting a blank day as 0. */
    val fromMeals: Boolean get() = this in setOf(EATEN, PROTEIN, CARBS, FAT, FIBRE, DIET_QUALITY)

    /** Numbers where a day is the sum of its hours, so Day view draws 24 hour bars. */
    val hasHours: Boolean get() = this !in setOf(SLEEP, WEIGHT, BODY_FAT, DIET_QUALITY)

    /** Numbers where a higher month is plainly better, so Year view can name the best month. */
    val hasBestMonth: Boolean get() = this in setOf(STEPS, DISTANCE, ACTIVE, MOVE, WORKOUTS, DIET_QUALITY)
}

/** The groups shown as one stats page each, like Apple's Steps page holding steps and distance. */
enum class StatPage(val title: String, val metrics: List<StatMetric>) {
    STEPS("Steps", listOf(StatMetric.STEPS, StatMetric.DISTANCE)),
    CALORIES("Calories", listOf(StatMetric.EATEN, StatMetric.ACTIVE)),
    MACROS("Protein and macros", listOf(StatMetric.PROTEIN, StatMetric.CARBS, StatMetric.FAT, StatMetric.FIBRE)),
    WORKOUTS("Workouts", listOf(StatMetric.MOVE, StatMetric.WORKOUTS)),
    SLEEP("Sleep", listOf(StatMetric.SLEEP)),
    BODY("Body", listOf(StatMetric.WEIGHT, StatMetric.BODY_FAT)),
    DIET_QUALITY("Diet Quality", listOf(StatMetric.DIET_QUALITY))
}

/**
 * One bar. A day bar has [date]; a month bar has [month]; an hour bar has [date] and [hour].
 * [value] is null when there's nothing for it; [later] marks hours of today still to come.
 */
data class StatBar(
    val value: Double?,
    val date: LocalDate? = null,
    val month: YearMonth? = null,
    val hour: Int? = null,
    val later: Boolean = false
)

/** What a stats card shows for one number, one window. */
data class StatWindow(
    val metric: StatMetric,
    val range: StatRange,
    val offset: Int,
    /** First and last day the window covers. */
    val from: LocalDate,
    val to: LocalDate,
    val bars: List<StatBar>,
    /** The big number: the daily average (a total for Day view and for counts); null with no data. */
    val headline: Double?,
    /** Everything added up, shown beside the average for numbers that add up (steps, km, move time). */
    val total: Double?,
    /** Days in the window that had a value. */
    val daysWithData: Int,
    /** The same big number for the window before, for "12% more than the 7 days before". */
    val previous: Double?,
    /** In Year view, the month with the highest bar, when a higher month is plainly better. */
    val bestMonth: StatBar? = null
)

/**
 * Works out every stats card on the phone from per-day values: no AI, no guessing. Windows end
 * today (the last 7 days, 30 days or 12 months) and [StatWindow.offset] steps back one window at
 * a time. Shared by Android and iPhone.
 */
object StatsEngine {

    /**
     * [daily] holds only days that have a value. [hours] is the 24 hourly values for the Day view's
     * day (null when the number has no hours or they couldn't be read). [firstDay] is the first day
     * the person had any data at all, which is where [StatKind.AVERAGE_ZERO_FILLED] starts counting
     * blank days as 0. [nowHour] marks which hours of today are still to come.
     */
    fun window(
        metric: StatMetric,
        range: StatRange,
        offset: Int,
        today: LocalDate,
        daily: Map<LocalDate, Double>,
        hours: List<Double>? = null,
        firstDay: LocalDate? = null,
        nowHour: Int = 23
    ): StatWindow {
        val filled = filled(metric, daily, firstDay, today)
        return when (range) {
            StatRange.DAY -> dayWindow(metric, offset, today, filled, hours, nowHour)
            StatRange.WEEK, StatRange.MONTH -> daysWindow(metric, range, offset, today, filled, firstDay)
            StatRange.YEAR -> yearWindow(metric, offset, today, filled, firstDay)
        }
    }

    /** Move time and workouts: once the person has data, a day without any is a real 0. */
    private fun filled(metric: StatMetric, daily: Map<LocalDate, Double>, firstDay: LocalDate?, today: LocalDate): Map<LocalDate, Double> {
        if (metric.kind != StatKind.AVERAGE_ZERO_FILLED && metric.kind != StatKind.COUNT) return daily
        val start = firstDay ?: daily.keys.minOrNull() ?: return daily
        if (start > today) return daily
        val out = HashMap<LocalDate, Double>()
        var d = start
        while (d <= today) {
            out[d] = daily[d] ?: 0.0
            d = d.plus(DatePeriod(days = 1))
        }
        return out
    }

    private fun dayWindow(
        metric: StatMetric,
        offset: Int,
        today: LocalDate,
        daily: Map<LocalDate, Double>,
        hours: List<Double>?,
        nowHour: Int
    ): StatWindow {
        val date = today.minus(DatePeriod(days = offset))
        val value = daily[date]
        val bars = if (metric.hasHours && hours != null && hours.size == 24) {
            hours.mapIndexed { h, v ->
                val later = offset == 0 && h > nowHour
                StatBar(value = if (later) null else v, date = date, hour = h, later = later)
            }
        } else {
            emptyList()
        }
        val headline = when {
            metric.hasHours && hours != null && hours.size == 24 && bars.any { it.value != null } -> bars.sumOf { it.value ?: 0.0 }
            else -> value
        }?.takeIf { it > 0 || metric.kind == StatKind.COUNT || metric.kind == StatKind.AVERAGE_ZERO_FILLED }
        return StatWindow(
            metric = metric,
            range = StatRange.DAY,
            offset = offset,
            from = date,
            to = date,
            bars = bars,
            headline = headline,
            total = null,
            daysWithData = if (headline != null) 1 else 0,
            previous = null
        )
    }

    private fun daysWindow(
        metric: StatMetric,
        range: StatRange,
        offset: Int,
        today: LocalDate,
        daily: Map<LocalDate, Double>,
        firstDay: LocalDate?
    ): StatWindow {
        val n = range.days
        val to = today.minus(DatePeriod(days = n * offset))
        val from = to.minus(DatePeriod(days = n - 1))
        val bars = (0 until n).map { i ->
            val d = from.plus(DatePeriod(days = i))
            StatBar(value = daily[d], date = d)
        }
        val (headline, total, days) = summarise(metric, bars.mapNotNull { it.value })
        val prevTo = from.minus(DatePeriod(days = 1))
        val prevFrom = prevTo.minus(DatePeriod(days = n - 1))
        val previous = if (firstDay != null && prevTo < firstDay) {
            null
        } else {
            summarise(metric, dates(prevFrom, prevTo).mapNotNull { daily[it] }).first
        }
        return StatWindow(metric, range, offset, from, to, bars, headline, total, days, previous)
    }

    private fun yearWindow(
        metric: StatMetric,
        offset: Int,
        today: LocalDate,
        daily: Map<LocalDate, Double>,
        firstDay: LocalDate?
    ): StatWindow {
        val lastMonth = monthsBack(today.yearMonth, 12 * offset)
        val months = (11 downTo 0).map { monthsBack(lastMonth, it) }
        val bars = months.map { m ->
            StatBar(value = monthValue(metric, daily.filterKeys { it.yearMonth == m && it <= today }.values.toList()), month = m)
        }
        val from = LocalDate(months.first().year, months.first().month, 1)
        val to = minOf(LocalDate(lastMonth.year, lastMonth.month, 1).plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1)), today)
        val inYear = daily.filterKeys { it in from..to }.values.toList()
        val (headline, total, days) = summarise(metric, inYear)
        val prevMonths = (23 downTo 12).map { monthsBack(lastMonth, it) }.toSet()
        val prevValues = daily.filterKeys { it.yearMonth in prevMonths }.values.toList()
        val previous = if (firstDay != null && LocalDate(prevMonths.max().year, prevMonths.max().month, 1).plus(DatePeriod(months = 1)) <= firstDay) {
            null
        } else {
            summarise(metric, prevValues).first
        }
        val best = if (metric.hasBestMonth) bars.filter { (it.value ?: 0.0) > 0 }.maxByOrNull { it.value!! } else null
        return StatWindow(metric, StatRange.YEAR, offset, from, to, bars, headline, total, days, previous, best?.takeIf { bars.count { b -> (b.value ?: 0.0) > 0 } >= 2 })
    }

    /** A month bar: the month's total for counts, otherwise its daily average over days with a value. */
    private fun monthValue(metric: StatMetric, values: List<Double>): Double? {
        if (values.isEmpty()) return null
        return if (metric.kind == StatKind.COUNT) values.sum() else values.average()
    }

    /** Big number, total and days counted for a set of daily values. */
    private fun summarise(metric: StatMetric, values: List<Double>): Triple<Double?, Double?, Int> {
        if (values.isEmpty()) return Triple(null, null, 0)
        return when (metric.kind) {
            StatKind.COUNT -> Triple(values.sum(), null, values.size)
            StatKind.AVERAGE, StatKind.AVERAGE_ZERO_FILLED -> {
                val adds = metric in setOf(StatMetric.STEPS, StatMetric.DISTANCE, StatMetric.ACTIVE, StatMetric.MOVE)
                Triple(values.average(), if (adds) values.sum() else null, values.size)
            }
            StatKind.READING, StatKind.SCORE -> Triple(values.average(), null, values.size)
        }
    }

    /** The change from the window before, as a share (0.12 = 12% more), or null when it can't be said. */
    fun change(window: StatWindow): Double? {
        val now = window.headline ?: return null
        val before = window.previous ?: return null
        if (before == 0.0) return null
        return (now - before) / before
    }

    /** Whether there's anything to show before [window]: some day with data earlier than it starts. */
    fun hasEarlier(window: StatWindow, earliest: LocalDate?): Boolean = earliest != null && earliest < window.from

    private fun dates(from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        var d = from
        while (d <= to) {
            out += d
            d = d.plus(DatePeriod(days = 1))
        }
        return out
    }

    private fun monthsBack(m: YearMonth, n: Int): YearMonth =
        LocalDate(m.year, m.month, 1).minus(DatePeriod(months = n)).yearMonth
}
