package com.superfit.app.ui.stats

import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.StatBar
import com.superfit.app.domain.StatKind
import com.superfit.app.domain.StatMetric
import com.superfit.app.domain.StatRange
import com.superfit.app.domain.StatWindow
import com.superfit.app.domain.StatsEngine
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** The words and numbers on the stats pages, in the phone's own number and date style. */
object StatsText {

    /** A value with its unit split off, so the unit can be set smaller: "8,432" + "", "7.25" + "km". */
    data class Value(val number: String, val unit: String)

    fun value(metric: StatMetric, v: Double, averaged: Boolean = false): Value = when (metric) {
        StatMetric.SLEEP -> {
            val minutes = (v * 60).roundToLong()
            Value("${minutes / 60}h ${minutes % 60}m", "")
        }
        StatMetric.MOVE -> {
            val minutes = v.roundToLong()
            if (minutes >= 60) Value("${minutes / 60}h ${minutes % 60}m", "") else Value(LocalFormat.integer(minutes), "min")
        }
        StatMetric.DISTANCE -> Value(
            LocalFormat.decimal(
                v,
                if (v >= 100) {
                    0
                } else if (v >= 10) {
                    1
                } else {
                    2
                }
            ),
            "km"
        )
        StatMetric.WEIGHT, StatMetric.BODY_FAT -> Value(LocalFormat.decimal(v, 1), metric.unit)
        StatMetric.WORKOUTS -> Value(
            if (averaged && v % 1.0 != 0.0) LocalFormat.decimal(v, 1) else LocalFormat.integer(v.roundToLong()),
            if (!averaged && v.roundToLong() == 1L) "workout" else "workouts"
        )
        else -> Value(LocalFormat.integer(v.roundToLong()), metric.unit)
    }

    fun plain(metric: StatMetric, v: Double): String = value(metric, v).let { if (it.unit.isEmpty()) it.number else "${it.number} ${it.unit}" }

    /** The line above the chart: which days this is. */
    fun window(w: StatWindow): String = when (w.range) {
        StatRange.DAY -> when (w.offset) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> LocalFormat.dayLine(w.from)
        }
        StatRange.WEEK, StatRange.MONTH -> {
            val span = "${LocalFormat.dayMonth(w.from)} to ${LocalFormat.dayMonth(w.to)}"
            if (w.offset == 0) "Last ${w.range.days} days · $span" else span
        }
        StatRange.YEAR -> if (w.offset == 0) {
            "Last 12 months"
        } else {
            "${LocalFormat.monthYear(w.from)} to ${LocalFormat.monthYear(w.to)}"
        }
    }

    /** The small line under the big number when no bar is picked. */
    fun headline(w: StatWindow): String {
        val m = w.metric
        if (w.headline == null) {
            return when {
                w.range == StatRange.DAY && m.kind == StatKind.READING -> "Nothing measured on this day"
                w.range == StatRange.DAY -> "Nothing recorded on this day"
                else -> "Nothing recorded in these days"
            }
        }
        if (w.range == StatRange.DAY) {
            return when {
                m == StatMetric.DIET_QUALITY -> "Your 7-day score on this day"
                m.kind == StatKind.READING -> "Measured on this day"
                w.offset == 0 -> "Today so far"
                else -> "Total for the day"
            }
        }
        val parts = mutableListOf<String>()
        parts += when (m.kind) {
            StatKind.COUNT -> "Total"
            StatKind.READING -> "Average of ${w.daysWithData} ${if (w.daysWithData == 1) "day" else "days"} measured"
            StatKind.SCORE -> "Average 7-day score"
            else -> if (m == StatMetric.SLEEP) "Nightly average" else "Daily average"
        }
        if (w.total != null && w.range != StatRange.YEAR) parts += "total ${plain(m, w.total)}"
        if (m.fromMeals && m != StatMetric.DIET_QUALITY) parts += "${w.daysWithData} ${if (w.daysWithData == 1) "day" else "days"} logged"
        return parts.joinToString(" · ")
    }

    /** The small line under the big number for a picked bar. */
    fun bar(metric: StatMetric, bar: StatBar): String {
        bar.hour?.let { h -> return "${LocalFormat.shortClock(LocalTime(h, 0))} to ${LocalFormat.shortClock(LocalTime((h + 1) % 24, 0))}" }
        bar.month?.let { mo ->
            val name = LocalFormat.monthYear(LocalDate(mo.year, mo.month, 1))
            return when (metric.kind) {
                StatKind.COUNT -> "$name · total"
                StatKind.READING -> "$name · average"
                else -> "$name · daily average"
            }
        }
        return bar.date?.let { LocalFormat.dayLine(it) } ?: ""
    }

    /** "12% more than the 7 days before", or null when there's nothing fair to compare with. */
    fun compare(w: StatWindow): String? {
        if (w.range == StatRange.DAY) return null
        val before = when (w.range) {
            StatRange.WEEK -> "the 7 days before"
            StatRange.MONTH -> "the 30 days before"
            else -> "the 12 months before"
        }
        if (w.metric.kind == StatKind.READING) {
            val now = w.headline ?: return null
            val prev = w.previous ?: return null
            val diff = now - prev
            if (abs(diff) < 0.05) return "About the same as $before"
            return "${LocalFormat.decimal(abs(diff), 1)} ${w.metric.unit} ${if (diff < 0) "lower" else "higher"} than $before"
        }
        val change = StatsEngine.change(w) ?: return null
        val pct = (abs(change) * 100).roundToLong()
        if (pct == 0L) return "About the same as $before"
        return "$pct% ${if (change < 0) "less" else "more"} than $before"
    }

    /** One plain fact under the Year chart. */
    fun bestMonth(w: StatWindow): String? {
        val best = w.bestMonth ?: return null
        val mo = best.month ?: return null
        val name = LocalFormat.monthYear(LocalDate(mo.year, mo.month, 1))
        val v = best.value ?: return null
        return when (w.metric.kind) {
            StatKind.COUNT -> "Your busiest month was $name: ${plain(w.metric, v)}."
            StatKind.SCORE -> "Your best month was $name: ${plain(w.metric, v)} on average."
            else -> "Your best month was $name: ${plain(w.metric, v)} a day."
        }
    }

    /** Where a page's numbers come from, so nobody wonders. */
    fun source(page: com.superfit.app.domain.StatPage, healthApp: String): String = when (page) {
        com.superfit.app.domain.StatPage.STEPS -> "From your watch or phone, through $healthApp."
        com.superfit.app.domain.StatPage.CALORIES -> "Eaten: the meals you log. Active: your watch or phone, through $healthApp."
        com.superfit.app.domain.StatPage.MACROS -> "From the meals you log. Days without meals are left out, never counted as zero."
        com.superfit.app.domain.StatPage.WORKOUTS -> "Workouts from your watch or other apps, plus the ones you log in Superfit."
        com.superfit.app.domain.StatPage.SLEEP -> "From your watch or sleep app, through $healthApp."
        com.superfit.app.domain.StatPage.BODY -> "Your weigh-ins and smart scale readings."
        com.superfit.app.domain.StatPage.DIET_QUALITY -> "Each day's bar is your 7-day Diet Quality score on that day, from the meals you log."
    }
}
