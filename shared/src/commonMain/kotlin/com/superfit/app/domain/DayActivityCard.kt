package com.superfit.app.domain

import kotlinx.datetime.LocalDate

/** The four numbers in Today's activity; any of them can be the big one on its share card. */
enum class DayNumber(val label: String, val heading: String, val words: String) {
    STEPS("Steps", "MY STEPS", "steps"),
    DISTANCE("Distance", "MY DISTANCE", "distance"),
    MOVE("Move time", "MY MOVE TIME", "move time"),
    BURN("Burn", "MY WORKOUT BURN", "workout burn")
}

/** Today's four numbers on a share card. */
data class DayNumbers(val day: TodayVsUsual) : NumbersCard {
    override val choices get() = DayActivityCard.available(day).map { NumbersCard.Choice(it.name, it.label) }
    override fun withLead(card: ShareCard.Activity, key: String) =
        DayNumber.entries.firstOrNull { it.name == key }?.let { DayActivityCard.withLead(card, day, it) } ?: card
    override fun facts(dateLine: String) = DayActivityCard.facts(day, dateLine)
    override val coachSystem get() = DayActivityCard.COACH_SYSTEM
    override val roastSystem get() = DayActivityCard.ROAST_SYSTEM
    override val type get() = "day_activity"
}

/**
 * The share card for Today's activity: one of the day's numbers big, the rest under it, the same
 * numbers as Today shows. It is a workout card, so it gets the same photo, styles and add-ons.
 */
object DayActivityCard {

    /** The numbers the day has. A zero (no workout, no steps yet) is left out, never shown on a picture. */
    fun available(day: TodayVsUsual): List<DayNumber> = DayNumber.entries.filter { stat(day, it) != null }

    /** Null when the day has no numbers yet. [lead] is the number tapped; one the day doesn't have gives way to the first it does. */
    fun of(day: TodayVsUsual, date: LocalDate, lead: DayNumber): ShareCard.Activity? {
        val numbers = available(day)
        if (numbers.isEmpty()) return null
        val blank = NumbersCard.blank(LocalFormat.dayLine(date), DayNumbers(day))
        return withLead(blank, day, if (lead in numbers) lead else numbers.first())
    }

    /** [card] with [lead] as its big number, and the stand-out line that goes with it. */
    internal fun withLead(card: ShareCard.Activity, day: TodayVsUsual, lead: DayNumber): ShareCard.Activity {
        val big = stat(day, lead) ?: return card
        val moment = standOut(day, lead)
        return card.copy(
            heading = lead.heading,
            bigValue = big.value,
            bigUnit = big.unit.orEmpty(),
            // "STEPS 17,966" needs no unit after it.
            stats = available(day).filter { it != lead }.mapNotNull { n -> stat(day, n)?.let { if (n == DayNumber.STEPS) it.copy(unit = null) else it } },
            leadKey = lead.name,
            moment = moment,
            fairLine = CardLines.fairLine(moment, null)
        )
    }

    /** The number as Today's tile writes it; a distance worked out from steps is marked "~". */
    private fun stat(day: TodayVsUsual, number: DayNumber): CardStat? = when (number) {
        DayNumber.STEPS -> day.steps.takeIf { it > 0 }?.let { CardStat("STEPS", Decimals.grouped(it.toLong()), "steps") }
        DayNumber.DISTANCE -> day.distanceKm.takeIf { it >= 0.05 }
            ?.let { CardStat("DISTANCE", (if (day.distanceEstimated) "~" else "") + Decimals.one(it), "km") }
        DayNumber.MOVE -> day.moveMinutes.takeIf { it > 0 }?.let { CardStat("MOVE TIME", "$it", "min") }
        DayNumber.BURN -> day.workoutKcal.toInt().takeIf { it > 0 }?.let { CardStat("BURNED", "$it", "kcal") }
    }

    /**
     * "2x my usual Sunday steps" or "43% more steps than my usual Sunday": about [lead] when it stands
     * out, else about the first number that does. Rounded down, so it never claims more than was done.
     */
    fun standOut(day: TodayVsUsual, lead: DayNumber): String? =
        (listOf(lead) + (DayNumber.entries - lead)).firstNotNullOfOrNull { line(day, it) }

    private fun line(day: TodayVsUsual, number: DayNumber): String? {
        val (value, usual) = againstUsual(day, number) ?: return null
        // Against a next-to-nothing usual, any day looks huge.
        if (usual < smallestUsual(number)) return null
        val more = NumbersCard.more(value, usual) ?: return null
        return more.times?.let { "${it}x my usual ${day.weekday} ${number.words}" } ?: "${more.percent}% more ${number.words} than my usual ${day.weekday}"
    }

    private fun againstUsual(day: TodayVsUsual, number: DayNumber): Pair<Double, Double>? {
        val u = day.usual ?: return null
        return when (number) {
            DayNumber.STEPS -> day.steps.toDouble() to u.steps.toDouble()
            DayNumber.DISTANCE -> day.distanceKm to u.distanceKm
            DayNumber.MOVE -> day.moveMinutes.toDouble() to u.moveMinutes.toDouble()
            DayNumber.BURN -> day.workoutKcal to u.workoutKcal
        }
    }

    private fun smallestUsual(number: DayNumber): Double = when (number) {
        DayNumber.STEPS -> 1000.0
        DayNumber.DISTANCE -> 1.0
        DayNumber.MOVE -> 10.0
        DayNumber.BURN -> 50.0
    }

    /**
     * The facts the AI may use for its coach line or roast. The usual is given only for numbers that
     * beat it: the person is posting this, so a quieter day is never held against them.
     */
    fun facts(day: TodayVsUsual, dateLine: String): String = buildList {
        add("Day: $dateLine")
        available(day).forEach { n ->
            val s = stat(day, n) ?: return@forEach
            val usual = againstUsual(day, n)?.takeIf { (value, usual) -> usual >= smallestUsual(n) && value >= usual }?.second
            val beaten = usual?.let { ", more than their usual ${day.weekday}: ${usualText(n, it)}" }.orEmpty()
            add("${n.words.replaceFirstChar { it.uppercase() }}: ${s.value} ${s.unit.orEmpty()}".trim() + beaten)
        }
        standOut(day, DayNumber.STEPS)?.let { add("Stand-out: $it") }
    }.joinToString("\n")

    private fun usualText(number: DayNumber, usual: Double): String = when (number) {
        DayNumber.STEPS -> Decimals.grouped(usual.toLong())
        DayNumber.DISTANCE -> Decimals.one(usual) + " km"
        DayNumber.MOVE -> "${usual.toInt()} min"
        DayNumber.BURN -> "${usual.toInt()} kcal"
    }

    const val COACH_SYSTEM = """
        You are the user's AI fitness coach. Write ONE line for a share card the user will post about how much they moved in a day.
        - Up to 22 words, one or two sentences. Friendly and a little chatty, about the whole day's movement.
        - The user is posting this publicly: celebrate what they did. Never say it wasn't enough and never tell them to do more.
        - Use only the facts given. Any number you use must be one of the numbers in the facts, written the same way; using none is fine.
        - Never mention food, calories eaten, weight, body shape or looks, and never talk about earning or burning off food.
        - No hashtags, no emojis, no quotes, no lists. Plain text only, no markdown.
    """

    const val ROAST_SYSTEM = """
        You roast how much the user moved in a day for a share card they will post. Write the roast only.
        - Two short sentences, at most 16 words in total. Lead with the punchline. An unexpected image beats a description.
        - Never call the day lazy, short, easy or not enough. A big day gets roasted for being big.
        - Roast the day and the choices, never the person. Never joke about their body, shape, weight, looks or identity. No swearing.
        - Never mention food, and never talk about earning or burning off food.
        - Use only the facts given. Any number you use must be one of the numbers in the facts, written the same way; using none is fine.
        - No hashtags, no emojis, no quotes. Plain text only, no markdown.
    """
}
