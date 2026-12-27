package com.superfit.app.domain

import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/** The numbers in Insights' "Your week"; the tiles there and the big number on its share card. */
enum class WeekNumber(val label: String) {
    MOVING("Moving"),
    DISTANCE("Distance"),
    CALORIES("Calories"),
    PROTEIN("Protein"),
    WORKOUTS("Workouts"),
    ACTIVE_DAYS("Active days")
}

/** The week's numbers as Insights' tiles write them, so a shared card always matches the screen. */
object WeekFormat {
    fun hours(minutes: Long): String = if (minutes >= 60) "${oneDecimal(minutes / 60.0)} h" else "$minutes min"

    fun km(v: Double): String = if (v >= 10) round(v).toLong().toString() else oneDecimal(v)

    /** Like "%.1f" with a dot, whatever the phone's language ("1.5"). */
    fun oneDecimal(v: Double): String {
        val tenths = round(v * 10).toLong()
        return "${tenths / 10}.${abs(tenths % 10)}"
    }
}

/**
 * The share card for "Your week" in Insights. Calories against the target are private until asked
 * for: they show only when the person makes them the big number, never under another one.
 */
data class WeekNumbers(val report: WeekReport) : NumbersCard {

    private val week get() = report.thisWeek
    private val before get() = report.lastWeek

    /** The four tiles on Insights: calories and protein once meals are logged, else workouts and active days. */
    private val tiles: List<WeekNumber> = listOf(WeekNumber.MOVING, WeekNumber.DISTANCE) +
        if (week.loggedDays > 0) listOf(WeekNumber.CALORIES, WeekNumber.PROTEIN) else listOf(WeekNumber.WORKOUTS, WeekNumber.ACTIVE_DAYS)

    val available: List<WeekNumber> get() = tiles.filter { stat(it) != null }

    override val choices get() = available.map { NumbersCard.Choice(it.name, it.label) }

    override fun withLead(card: ShareCard.Activity, key: String): ShareCard.Activity {
        val lead = available.firstOrNull { it.name == key } ?: return card
        val big = stat(lead) ?: return card
        val moment = standOut(lead)
        return card.copy(
            heading = heading(lead),
            bigValue = big.value,
            bigUnit = if (lead == WeekNumber.ACTIVE_DAYS) "of 7 days" else big.unit ?: "workouts",
            stats = UNDER.filter { it != lead }.mapNotNull { under(it) }.take(3),
            leadKey = key,
            moment = moment,
            fairLine = CardLines.fairLine(moment, null)
        )
    }

    private fun heading(number: WeekNumber): String = when (number) {
        WeekNumber.MOVING -> "WEEKLY MOVE TIME"
        WeekNumber.DISTANCE -> "WEEKLY DISTANCE"
        WeekNumber.CALORIES -> if (week.netKcal > 0) "WEEK OVER TARGET" else "WEEK UNDER TARGET"
        WeekNumber.PROTEIN -> "WEEKLY PROTEIN"
        WeekNumber.WORKOUTS -> "WEEKLY WORKOUTS"
        WeekNumber.ACTIVE_DAYS -> "WEEKLY ACTIVE DAYS"
    }

    /** A small number under the big one; active days say what they are out of. */
    private fun under(number: WeekNumber): CardStat? =
        stat(number)?.let { if (number == WeekNumber.ACTIVE_DAYS) it.copy(unit = "/7") else it }

    private fun stat(number: WeekNumber): CardStat? = when (number) {
        WeekNumber.MOVING -> week.moveMinutes.takeIf { it > 0 }?.let {
            val (value, unit) = WeekFormat.hours(it).split(" ")
            CardStat("MOVING", value, unit)
        }
        WeekNumber.DISTANCE -> week.distanceKm.takeIf { it >= 0.05 }?.let { CardStat("DISTANCE", WeekFormat.km(it), "km") }
        WeekNumber.CALORIES -> week.netKcal.takeIf { week.loggedDays > 0 && abs(it) >= 1 }?.let { CardStat("CALORIES", InsightsEngine.kcal(it), "kcal") }
        WeekNumber.PROTEIN -> week.proteinPct?.takeIf { it > 0 }?.let { CardStat("PROTEIN", "$it%", "of goal") }
        WeekNumber.WORKOUTS -> week.workouts.takeIf { it > 0 }?.let { CardStat("WORKOUTS", "$it") }
        WeekNumber.ACTIVE_DAYS -> week.activeDays.takeIf { it > 0 }?.let { CardStat("ACTIVE DAYS", "$it") }
    }

    /** "2.1x last week's distance", "43% more moving than last week" or "Active 6 of 7 days": [lead] first, else what does stand out. */
    fun standOut(lead: WeekNumber): String? =
        (listOf(lead) + (UNDER - lead)).firstNotNullOfOrNull { line(it) }

    private fun line(number: WeekNumber): String? = when (number) {
        // Against a next-to-nothing week, any week looks huge.
        WeekNumber.MOVING -> versus(week.moveMinutes.toDouble(), before.moveMinutes.toDouble(), 30.0, "move time")
        WeekNumber.DISTANCE -> versus(week.distanceKm, before.distanceKm, 2.0, "distance")
        WeekNumber.PROTEIN -> week.proteinPct?.let { now ->
            val rise = before.proteinPct?.let { now - it } ?: 0
            if (rise >= 10) "Protein up $rise points on last week" else null
        }
        WeekNumber.WORKOUTS -> (week.workouts - before.workouts).takeIf { before.workouts > 0 && it >= 2 }?.let { "$it more workouts than last week" }
        WeekNumber.ACTIVE_DAYS -> if (week.activeDays >= 5) "Active ${week.activeDays} of 7 days" else null
        WeekNumber.CALORIES -> null
    }

    private fun versus(now: Double, last: Double, smallest: Double, words: String): String? {
        if (last < smallest) return null
        val more = NumbersCard.more(now, last) ?: return null
        return more.times?.let { "${it}x last week's $words" } ?: "${more.percent}% more $words than last week"
    }

    /** Calories against the target stay out, and last week is given only where this one beat it. */
    override fun facts(dateLine: String): String = buildList {
        add("Week: $dateLine")
        if (week.moveMinutes > 0) {
            val last = before.moveMinutes.takeIf { it in 1 until week.moveMinutes }?.let { " (last week: ${WeekFormat.hours(it)})" }.orEmpty()
            add("Time in workouts: ${WeekFormat.hours(week.moveMinutes)}$last")
        }
        stat(WeekNumber.DISTANCE)?.let { s ->
            val last = before.distanceKm.takeIf { it >= 0.05 && it < week.distanceKm }?.let { " (last week: ${WeekFormat.km(it)} km)" }.orEmpty()
            add("Distance: ${s.value} km$last")
        }
        if (week.workouts > 0) add("Workouts: ${week.workouts}")
        if (week.activeDays > 0) add("Active days: ${week.activeDays} of 7")
        week.proteinPct?.takeIf { it >= 70 }?.let { add("Protein goal: $it% reached on average") }
        standOut(WeekNumber.MOVING)?.let { add("Stand-out: $it") }
    }.joinToString("\n")

    override val coachSystem get() = COACH_SYSTEM
    override val roastSystem get() = ROAST_SYSTEM
    override val type get() = "week"

    companion object {
        /** What can sit under the big number, in order. Never calories. */
        private val UNDER = listOf(WeekNumber.MOVING, WeekNumber.DISTANCE, WeekNumber.PROTEIN, WeekNumber.ACTIVE_DAYS, WeekNumber.WORKOUTS)

        /** Null when the week has no numbers. [lead] is the tile tapped; one the week doesn't have gives way to the first it does. */
        fun card(report: WeekReport, lead: WeekNumber): ShareCard.Activity? {
            val numbers = WeekNumbers(report)
            val first = lead.takeIf { it in numbers.available } ?: numbers.available.firstOrNull() ?: return null
            val dates = "${LocalFormat.dayMonth(report.from)} to ${LocalFormat.dayMonth(report.to)}"
            return numbers.withLead(NumbersCard.blank(dates, numbers), first.name)
        }

        private const val COACH_SYSTEM = """
            You are the user's AI fitness coach. Write ONE line for a share card the user will post about their week.
            - Up to 22 words, one or two sentences. Friendly and a little chatty, about the whole week, not one day.
            - The user is posting this publicly: celebrate what they did. Never say it wasn't enough and never tell them to do more.
            - Use only the facts given. Any number you use must be one of the numbers in the facts, written the same way; using none is fine.
            - Protein may be mentioned only if it is in the facts. Never mention calories eaten, weight, body shape or looks, and never talk about earning or burning off food.
            - No hashtags, no emojis, no quotes, no lists. Plain text only, no markdown.
        """

        private const val ROAST_SYSTEM = """
            You roast the user's week of moving for a share card they will post. Write the roast only.
            - Two short sentences, at most 16 words in total. Lead with the punchline. An unexpected image beats a description.
            - Never call the week lazy, short, easy or not enough. A big week gets roasted for being big.
            - Roast the week and the choices, never the person. Never joke about their body, shape, weight, looks or identity. No swearing.
            - Never joke that they eat too little, and never talk about earning or burning off food.
            - Use only the facts given. Any number you use must be one of the numbers in the facts, written the same way; using none is fine.
            - No hashtags, no emojis, no quotes. Plain text only, no markdown.
        """
    }
}
