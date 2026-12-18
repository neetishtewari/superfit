package com.superfit.app.domain

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** The small picture in front of the widget's second line (Material icons on both phones). */
enum class WidgetIcon { DONE, WALK, WORKOUT, TIME }

/** Where tapping the widget's second line goes: Today's Activity side, or straight to logging a workout. */
enum class WidgetTap { ACTIVITY, WORKOUT_LOG }

data class WidgetLine(val icon: WidgetIcon, val text: String, val tap: WidgetTap = WidgetTap.ACTIVITY, val nudge: Boolean = false)

/** [line] shows from [fromMillis] until the next entry's time (or the end of the day). */
data class TimedWidgetLine(val fromMillis: Long, val line: WidgetLine)

/** A personal best or a workout ready to share: it takes over the line until [untilMillis]. */
data class WidgetMoment(val line: WidgetLine, val untilMillis: Long)

/** One past day: what was eaten and burned (steps and workouts), for working out a good day. */
data class DayBurn(val date: LocalDate, val eatenKcal: Double, val burnedKcal: Double)

/**
 * Today's numbers for the widget's balance line. [burnedKcal] is calories burned so far (the
 * health app's active calories plus workouts logged in Superfit). [activityAsOfMillis] is when
 * the health numbers were last read; null when there are none (no health app connected).
 */
data class WidgetBalance(
    val eatenKcal: Int,
    val targetKcal: Int,
    val burnedKcal: Int,
    /** What a good day burns by bedtime, or null when there's nothing to compare with yet. */
    val goodDayBurn: Int?,
    val weightKg: Double,
    /** Today is a weekday this person usually works out on. */
    val usualWorkoutDay: Boolean,
    val activityAsOfMillis: Long?,
    /** Any workout or health data ever; without it the line just offers to log a workout. */
    val anyActivity: Boolean
)

/**
 * The home-screen widget's second line: today against a good day for this person, how much
 * they've moved and burned next to what they've eaten, with a walk or a workout sized to any gap.
 * Worked out here once for both phones; the widgets only pick the entry for the current time.
 */
@OptIn(ExperimentalTime::class)
object WidgetLines {
    /** Nudges only between these hours; outside them the line just states the facts. */
    const val NUDGE_FROM_HOUR = 10
    const val NUDGE_UNTIL_HOUR = 21

    /** The day's bar rises from 7:00 to 22:00, so an afternoon isn't compared with a whole day. */
    private const val DAY_START_MIN = 7 * 60
    private const val DAY_LENGTH_MIN = 15 * 60

    /** Health numbers older than this are shown with their time and never nudge. */
    const val STALE_MILLIS = 2 * 60 * 60 * 1000L

    const val MAX_WALK_MIN = 45
    private const val MIN_GOOD_DAYS = 5
    private const val GOOD_DAY_WINDOW = 28

    /** Share of a good day's burn expected by [minuteOfDay]. */
    fun pace(minuteOfDay: Int): Double = ((minuteOfDay - DAY_START_MIN).toDouble() / DAY_LENGTH_MIN).coerceIn(0.0, 1.0)

    /** Minutes of brisk walking (3.5 METs) that burn [kcal], rounded up to 5. */
    fun walkMinutes(kcal: Double, weightKg: Double): Int {
        val perMinute = 3.5 * 3.5 * weightKg.coerceAtLeast(30.0) / 200.0
        val minutes = kcal / perMinute
        return (ceil(minutes / 5.0) * 5).toInt().coerceAtLeast(5)
    }

    /**
     * What a good day burns: the middle of this person's last 4 weeks of days with meals logged and
     * eaten within [targetKcal]. With fewer than 5 such days, [fallback] (from their step goal).
     */
    fun goodDayBurn(days: List<DayBurn>, today: LocalDate, targetKcal: Double, fallback: Int?): Int? {
        val from = today.minus(DatePeriod(days = GOOD_DAY_WINDOW))
        val good = days
            .filter { it.date >= from && it.date < today && it.eatenKcal > 0 && it.burnedKcal > 0 && it.eatenKcal <= targetKcal }
            .map { it.burnedKcal }
            .sorted()
        if (good.size < MIN_GOOD_DAYS) return fallback
        val mid = good.size / 2
        val median = if (good.size % 2 == 1) good[mid] else (good[mid - 1] + good[mid]) / 2
        return median.roundToInt().takeIf { it > 0 } ?: fallback
    }

    /** Active calories from walking the step goal, for people without enough good days yet. */
    fun stepGoalBurn(stepGoal: Int, weightKg: Double): Int = (stepGoal * 0.04 * weightKg.coerceAtLeast(30.0) / 70.0).roundToInt()

    /** Today is a weekday on which at least 2 of the last 4 had a workout. */
    fun usualWorkoutDay(workoutDates: Collection<LocalDate>, today: LocalDate): Boolean {
        val dates = workoutDates.toSet()
        return (1..4).count { today.minus(DatePeriod(days = 7 * it)) in dates } >= 2
    }

    /** The line at [nowMillis] (phone's local time from [zone]). */
    fun balance(b: WidgetBalance, nowMillis: Long, zone: TimeZone): WidgetLine {
        val local = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone)
        val minute = local.hour * 60 + local.minute
        val burned = b.burnedKcal
        val burnedText = "${Decimals.grouped(burned.toLong())} kcal burned"
        if (!b.anyActivity && burned <= 0) return WidgetLine(WidgetIcon.WORKOUT, "Log a workout", WidgetTap.WORKOUT_LOG)
        val asOf = b.activityAsOfMillis
        if (asOf != null && nowMillis - asOf > STALE_MILLIS) {
            val at = Instant.fromEpochMilliseconds(asOf).toLocalDateTime(zone)
            val time = "${at.hour.toString().padStart(2, '0')}:${at.minute.toString().padStart(2, '0')}"
            return WidgetLine(WidgetIcon.TIME, "$burnedText · as of $time")
        }
        val good = b.goodDayBurn
        val nudgeTime = local.hour in NUDGE_FROM_HOUR until NUDGE_UNTIL_HOUR
        if (good == null || good <= 0) return WidgetLine(WidgetIcon.WALK, "$burnedText so far")
        if (burned >= good * 1.3) return WidgetLine(WidgetIcon.DONE, "Big moving day · $burnedText")

        val bar = good * pace(minute)
        val over = b.eatenKcal - b.targetKcal
        if (over > 0 && b.eatenKcal > 0) {
            if (!nudgeTime) return WidgetLine(WidgetIcon.WALK, "$burnedText today")
            return gapLine("${Decimals.grouped(over.toLong())} kcal over", over.toDouble(), b, "burns about that", "even it out")
        }
        val eatenAhead = b.eatenKcal > 0 && b.eatenKcal > b.targetKcal * pace(minute) && burned < bar
        if (eatenAhead && nudgeTime) {
            val gap = maxOf(bar - burned, b.eatenKcal - b.targetKcal * pace(minute))
            return gapLine("Eaten ahead of moving", gap, b, "evens it", "even it out")
        }
        if (burned < bar * 0.8 && nudgeTime) {
            return gapLine("Less moving than a good day", bar - burned, b, "catches up", "catch up")
        }
        if (burned >= bar * 0.8 && minute >= DAY_START_MIN + 60) {
            return WidgetLine(WidgetIcon.DONE, "In balance · $burnedText, like a good day")
        }
        return WidgetLine(WidgetIcon.WALK, "$burnedText so far")
    }

    /** "[lead] · a 20 min walk [walkVerb]", or a workout when the walk would be long or it's a usual workout day. */
    private fun gapLine(lead: String, gapKcal: Double, b: WidgetBalance, walkVerb: String, workoutVerb: String): WidgetLine {
        val minutes = walkMinutes(gapKcal, b.weightKg)
        if (minutes > MAX_WALK_MIN || b.usualWorkoutDay) {
            return WidgetLine(WidgetIcon.WORKOUT, "$lead · a workout would $workoutVerb", WidgetTap.WORKOUT_LOG, nudge = true)
        }
        return WidgetLine(WidgetIcon.WALK, "$lead · a $minutes min walk $walkVerb", nudge = true)
    }

    /**
     * The line for every half hour from [nowMillis] to midnight, so a widget that redraws on its own
     * (Android every 30 minutes, iPhone on its timeline) shows the right one without the app.
     * A moment covers the entries before its end; repeated lines are merged.
     */
    fun schedule(b: WidgetBalance, moments: List<WidgetMoment>, nowMillis: Long, zone: TimeZone): List<TimedWidgetLine> {
        val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
        val midnight = today.plus(DatePeriod(days = 1)).atStartOfDayIn(zone).toEpochMilliseconds()
        val step = 30 * 60 * 1000L
        val times = buildList {
            add(nowMillis)
            var t = (nowMillis / step + 1) * step
            while (t < midnight) {
                add(t)
                t += step
            }
            // Moments end mid-slot: the balance line comes back right then.
            moments.map { it.untilMillis }.filter { it in (nowMillis + 1) until midnight }.forEach { add(it) }
            // So does the moment the health numbers turn stale.
            b.activityAsOfMillis?.let { it + STALE_MILLIS + 1 }?.takeIf { it in (nowMillis + 1) until midnight }?.let { add(it) }
        }.distinct().sorted()
        val out = mutableListOf<TimedWidgetLine>()
        for (t in times) {
            val line = moments.firstOrNull { t < it.untilMillis }?.line ?: balance(b, t, zone)
            if (out.lastOrNull()?.line != line) out += TimedWidgetLine(t, line)
        }
        return out
    }

    /**
     * The entry showing at [nowMillis]; null before the first, or when the schedule is from another
     * day (after midnight, until the app or the background refresh writes today's).
     */
    fun at(schedule: List<TimedWidgetLine>, nowMillis: Long, zone: TimeZone = TimeZone.currentSystemDefault()): WidgetLine? {
        val first = schedule.firstOrNull() ?: return null
        val day = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
        if (Instant.fromEpochMilliseconds(first.fromMillis).toLocalDateTime(zone).date != day) return null
        return schedule.lastOrNull { it.fromMillis <= nowMillis }?.line
    }

    /** Moments: a new personal best for the rest of today, then a workout ready to share for ~3 hours after it ends. */
    fun moments(bestLabel: String?, share: Pair<String, Long>?, nowMillis: Long, zone: TimeZone): List<WidgetMoment> {
        val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
        val midnight = today.plus(DatePeriod(days = 1)).atStartOfDayIn(zone).toEpochMilliseconds()
        return buildList {
            bestLabel?.let { add(WidgetMoment(WidgetLine(WidgetIcon.DONE, "New personal best · $it"), midnight)) }
            share?.let { (what, endMillis) ->
                val until = minOf(endMillis + SHARE_MILLIS, midnight)
                if (until > nowMillis) add(WidgetMoment(WidgetLine(WidgetIcon.DONE, "Your $what is ready to share"), until))
            }
        }
    }

    const val SHARE_MILLIS = 3 * 60 * 60 * 1000L

    // Saved as lines of "fromMillis|ICON|TAP|nudge|text", read by both widgets.
    fun encode(schedule: List<TimedWidgetLine>): String = schedule.joinToString("\n") {
        "${it.fromMillis}|${it.line.icon.name}|${it.line.tap.name}|${if (it.line.nudge) 1 else 0}|${it.line.text.replace("\n", " ")}"
    }

    fun decode(saved: String?): List<TimedWidgetLine> = saved.orEmpty().lineSequence().mapNotNull { row ->
        val parts = row.split('|', limit = 5)
        if (parts.size < 5) return@mapNotNull null
        val from = parts[0].toLongOrNull() ?: return@mapNotNull null
        val icon = WidgetIcon.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNull null
        val tap = WidgetTap.entries.firstOrNull { it.name == parts[2] } ?: WidgetTap.ACTIVITY
        TimedWidgetLine(from, WidgetLine(icon, parts[4], tap, parts[3] == "1"))
    }.toList()
}
