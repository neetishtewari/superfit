package com.superfit.app.domain

import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** How the stats pages write a number and label a bar, so a shared card always matches the screen. */
object StatFormat {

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

    /** What goes under bar [i]; blank where a label would crowd its neighbours. */
    fun label(w: StatWindow, i: Int): String {
        val b = w.bars[i]
        return when (w.range) {
            StatRange.DAY -> if ((b.hour ?: 0) % 6 == 0) LocalFormat.shortClock(LocalTime(b.hour ?: 0, 0)).replace(":00", "") else ""
            StatRange.WEEK -> b.date?.let { LocalFormat.weekday(it).take(1) } ?: ""
            StatRange.MONTH -> if ((w.bars.size - 1 - i) % 7 == 0) b.date?.day?.toString() ?: "" else ""
            StatRange.YEAR -> b.month?.let { LocalFormat.monthYear(LocalDate(it.year, it.month, 1)).take(1) } ?: ""
        }
    }
}
