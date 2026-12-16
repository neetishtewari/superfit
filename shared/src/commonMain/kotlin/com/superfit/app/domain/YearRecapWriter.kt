package com.superfit.app.domain

import kotlin.math.roundToInt

/**
 * The words on the year recap's cards, in the user's coach style, from one AI call. Like the
 * monthly recap, the app gives every number and the AI only phrases them.
 */
object YearRecapWriter {

    val SYSTEM_INSTRUCTION = """
        You write the words on the year-in-review cards inside Superfit, a fitness and nutrition app. It is like Spotify Wrapped for the user's whole year: each card is one highlight they may share as an Instagram story.
        For each card you get its facts. The card already shows its big number; you write:
        - "title": 2 to 6 words, a punchy heading.
        - "line": one or two sentences, at most 30 words, saying what the facts mean for the user and, where it helps, one thing to carry into next year.
        Rules:
        1. Only use the numbers you are given. Never invent or recalculate numbers.
        2. Days without logs are unknown, not days without food. Never say or imply the user ate too little.
        3. Never praise eating less or skipping meals, and never comment on the user's body, shape or looks.
        4. Be honest: an off-goal habit is named as working against the goal, kindly or with humour depending on the tone, never called fine.
        5. Plain everyday words, no jargon. No hashtags, no emoji. Never use the word "roast".
        6. If the user joined partway through the year, talk about their time with Superfit, never as if they did nothing before.
        7. Make it delightful and specific, the kind of line people want to share.
        Reply with JSON only: {"cards": {"<card id>": {"title": "...", "line": "..."}}} with one entry for every card id given.
    """.trimIndent()

    fun prompt(recap: MonthRecap, today: kotlinx.datetime.LocalDate): String = buildString {
        val year = recap.month.year
        append("Year: $year. ")
        if (today.year == year && today < kotlinx.datetime.LocalDate(year, 12, 31)) append("The year isn't over yet: these numbers run from 1 January to ${today.day} ${englishMonth(today.month)}. ")
        append("Fully logged days: ${recap.loggedDays}.\n\nCards:\n")
        recap.cards.filter { it !is RecapCard.Setup && it !is YearCard.Cover }.forEach { append("- ${it.id}: ${RecapWriter.facts(it)}\n") }
    }

    fun facts(card: YearCard): String = when (card) {
        is YearCard.Cover -> "Cover of the ${card.year} recap."
        is YearCard.Hello ->
            "${card.days} days with something logged or an active day this year" +
                (card.since?.let { " since they started with Superfit on ${it.day} ${englishMonth(it.month)}" } ?: "") + ". This card opens the year recap."
        is YearCard.Totals -> listOfNotNull(
            card.meals.takeIf { it > 0 }?.let { "${num(it)} meals logged" },
            card.workouts.takeIf { it > 0 }?.let { "${num(it)} workouts" },
            card.km.takeIf { it >= 1 }?.let { "${RecapWriter.fmt(it)} km walked, run or ridden in workouts" },
            card.steps.takeIf { it > 0 }?.let { "${Decimals.grouped(it)} steps" }
        ).joinToString("; ", postfix = ", all this year.")
        is YearCard.Goal -> listOfNotNull(
            if (card.reached) "Goal reached." else "${RecapWriter.fmt(card.kgDone)} of ${RecapWriter.fmt(card.kgTotal)} kg ${if (card.lose) "lost" else "gained"} towards the goal so far.",
            card.yearKg?.let { if (it >= 0) "${RecapWriter.fmt(it)} kg of that this year." else "Moved ${RecapWriter.fmt(-it)} kg the wrong way this year." },
            monthlyFacts(card),
            card.eta?.let { "At this pace the goal of ${RecapWriter.fmt(card.targetKg)} kg is reached around ${it.day} ${englishMonth(it.month)} ${it.year}." }
        ).joinToString(" ")
        is YearCard.Days -> listOfNotNull(
            "Something logged or an active day on ${card.marked.size} days this year.",
            card.bestMonth?.let { "Busiest month: ${englishMonth(it)} with ${card.bestMonthDays} days." },
            card.longestStreak.takeIf { it >= 3 }?.let { "Longest run of days with meals logged: $it days." }
        ).joinToString(" ")
        is YearCard.Plate -> RecapWriter.calorieFacts(card.sources, "this year")
        is YearCard.Better -> "First full month logged (${englishMonth(card.from.month)}) against the latest (${englishMonth(card.to.month)}): " +
            card.rows.joinToString("; ") { it.facts + if (it.improved) " (better)" else " (not better)" } + "."
        is YearCard.Distance -> "${RecapWriter.fmt(card.km)} km in workouts this year, about ${Decimals.one(YearlyRecap.marathons(card.km))} marathons. " +
            listOfNotNull(card.walks.takeIf { it > 0 }?.let { "$it walks" }, card.runs.takeIf { it > 0 }?.let { "$it runs" }).joinToString(" and ") +
            ". Active on ${card.activeDays} days (a workout or 7,500+ steps)."
        is YearCard.Bests -> "Personal bests of the year: " + card.items.joinToString("; ") { "${it.kind.label} ${it.value} on ${it.date.day} ${englishMonth(it.date.month)}" } + "."
        is YearCard.Strength ->
            "${card.sessions} strength sessions this year, in ${card.weeksWith} of ${card.weeks} weeks." +
                (card.detail?.let { RecapWriter.strengthFacts(it) } ?: "")
        is YearCard.Type ->
            "Their year's type, picked by the app from their habits: \"${card.type.label}\" (${card.stat}). " +
                "Write about this habit in a fun, shareable way. Never about body or weight."
        is YearCard.Next ->
            "The one thing to focus on in ${card.nextYear}: ${card.focus.headline}" +
                (card.treat?.let { " (their biggest treat food this year was $it)" } ?: "") + ". This is the last card: end the year on a high and look forward."
    }

    private fun monthlyFacts(card: YearCard.Goal): String? {
        val points = card.monthly.mapIndexedNotNull { i, kg -> kg?.let { englishMonth(kotlinx.datetime.Month.entries[i]) to it } }
        if (points.size < 2) return null
        return "Average weight by month: " + points.joinToString(", ") { "${it.first} ${RecapWriter.fmt(it.second)} kg" } + "."
    }

    fun plain(card: YearCard): RecapWords = when (card) {
        is YearCard.Cover -> RecapWords("Your ${card.year}", "Your year with Superfit")
        is YearCard.Hello -> RecapWords("Here's your year", if (card.since != null) "${card.days} days with Superfit. Here's what they added up to." else "${card.days} days of showing up. Here's what they added up to.")
        is YearCard.Totals -> RecapWords("It all added up", "Every log was a small decision you made on purpose.")
        is YearCard.Goal -> when {
            card.reached -> RecapWords("Goal reached", "You got there this year. Time to set the next one.")
            (card.yearKg ?: 0.0) > 0 -> RecapWords("${RecapWriter.fmt(card.yearKg!!)} kg closer this year", card.eta?.let { "At this pace you get there around ${it.day} ${localMonthName(it.month)}." } ?: "Steady progress. Keep going.")
            else -> RecapWords("Your goal", "${RecapWriter.fmt(card.kgDone)} of ${RecapWriter.fmt(card.kgTotal)} kg done so far.")
        }
        is YearCard.Days -> RecapWords("Your year, day by day", card.bestMonth?.let { "${localMonthName(it)} was your busiest month." } ?: "Every dot is a day you showed up.")
        is YearCard.Plate -> RecapWords("Your plate of the year", "The five foods that added the most calories this year.")
        is YearCard.Better -> RecapWords("Better than when you started", "Your first month next to your latest.")
        is YearCard.Distance -> RecapWords("${Decimals.one(YearlyRecap.marathons(card.km))} marathons", "Not in one go: a little on most days. That's how it works.")
        is YearCard.Bests -> RecapWords("Your highlights", "Records worth beating next year.")
        is YearCard.Strength -> RecapWords("${card.sessions} strength sessions", "Strength work keeps muscle while you lose fat. Keep it going.")
        is YearCard.Type -> RecapWords("You're ${card.type.label}", card.stat + ".")
        is YearCard.Next -> RecapWords("Here's to ${card.nextYear}", "One thing to carry into next year.")
    }

    /** "October" for the AI prompt. */
    private fun englishMonth(m: kotlinx.datetime.Month) = m.name.lowercase().replaceFirstChar { it.uppercase() }

    private fun num(v: Int) = Decimals.grouped(v.toLong())

    /** The bar fraction for a stored weight on the goal card's line, 0 (lightest) to 1 (heaviest). */
    fun lineFractions(monthly: List<Double?>): List<Float?> {
        val known = monthly.filterNotNull()
        if (known.isEmpty()) return monthly.map { null }
        val lo = known.min()
        val hi = known.max()
        val range = (hi - lo).takeIf { it > 0.01 } ?: 1.0
        return monthly.map { kg -> kg?.let { ((it - lo) / range).toFloat() } }
    }

    fun round(v: Double): Int = v.roundToInt()
}
