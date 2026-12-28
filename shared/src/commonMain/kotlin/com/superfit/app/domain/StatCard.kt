package com.superfit.app.domain

/** The bars (or dots, for weigh-ins) of a stats card, drawn on its share card. Null is a day with nothing. */
data class CardChart(val values: List<Double?>, val labels: List<String>, val dots: Boolean)

/**
 * The share card for a stats page: its numbers over one window, any of which can be the big one,
 * with that number's chart. Weight, body fat and calories eaten are private until asked for: they
 * show only when the person makes them the big number, never under another one, and the AI is never
 * told them.
 */
data class StatNumbers(val windows: List<StatWindow>) : NumbersCard {

    private val shown: List<StatWindow> get() = windows.filter { (it.headline ?: 0.0) > 0 }
    private val range: StatRange get() = windows.first().range

    override val choices get() = shown.map { NumbersCard.Choice(it.metric.name, shortName(it.metric)) }

    override fun withLead(card: ShareCard.Activity, key: String): ShareCard.Activity {
        val w = shown.firstOrNull { it.metric.name == key } ?: return card
        val big = big(w)
        val moment = standOut(w.metric)
        return card.copy(
            heading = heading(w.metric),
            bigValue = big.number,
            bigUnit = if (w.metric == StatMetric.STEPS) "steps" else big.unit,
            stats = (others(w) + extras(w)).take(3),
            leadKey = key,
            moment = moment,
            fairLine = CardLines.fairLine(moment, null),
            chart = chart(w)
        )
    }

    private fun big(w: StatWindow): StatFormat.Value =
        StatFormat.value(w.metric, w.headline ?: 0.0, averaged = w.metric.kind != StatKind.COUNT && range != StatRange.DAY)

    private fun stat(label: String, v: StatFormat.Value) = CardStat(label, v.number, v.unit.ifEmpty { null })

    /** The page's other numbers, except private ones. */
    private fun others(lead: StatWindow): List<CardStat> =
        shown.filter { it.metric != lead.metric && it.metric !in PRIVATE }
            // "WORKOUTS 5" needs no unit after it.
            .map { w -> stat(LocalFormat.uppercase(shortName(w.metric)), big(w)).let { if (w.metric == StatMetric.WORKOUTS) it.copy(unit = null) else it } }

    /** The window's total and best day, where they mean something. */
    private fun extras(w: StatWindow): List<CardStat> = buildList {
        if (range == StatRange.DAY || w.metric in PRIVATE) return@buildList
        // A year's total runs to seven figures; the stats page leaves it out too.
        if (range != StatRange.YEAR) w.total?.let { add(stat("TOTAL", StatFormat.value(w.metric, it))) }
        if (range != StatRange.YEAR && w.metric in BEST_DAY && w.daysWithData >= 2) {
            w.bars.mapNotNull { it.value }.maxOrNull()?.let { add(stat(if (w.metric == StatMetric.SLEEP) "LONGEST" else "BEST DAY", StatFormat.value(w.metric, it))) }
        }
    }

    private fun chart(w: StatWindow): CardChart? =
        if (w.bars.count { (it.value ?: 0.0) > 0 } < 2) {
            null
        } else {
            CardChart(w.bars.map { it.value }, w.bars.indices.map { StatFormat.label(w, it) }, dots = w.metric.kind == StatKind.READING)
        }

    private fun heading(metric: StatMetric): String {
        val average = range != StatRange.DAY
        return when (metric) {
            StatMetric.STEPS -> if (average) "AVG DAILY STEPS" else "MY STEPS"
            StatMetric.DISTANCE -> if (average) "AVG DAILY DISTANCE" else "MY DISTANCE"
            StatMetric.EATEN -> if (average) "AVG CALORIES EATEN" else "CALORIES EATEN"
            StatMetric.ACTIVE -> if (average) "AVG DAILY BURN" else "ACTIVE CALORIES"
            StatMetric.PROTEIN -> if (average) "AVG DAILY PROTEIN" else "MY PROTEIN"
            StatMetric.CARBS -> if (average) "AVG DAILY CARBS" else "MY CARBS"
            StatMetric.FAT -> if (average) "AVG DAILY FAT" else "MY FAT INTAKE"
            StatMetric.FIBRE -> if (average) "AVG DAILY FIBRE" else "MY FIBRE"
            StatMetric.MOVE -> if (average) "AVG DAILY MOVE TIME" else "MY MOVE TIME"
            StatMetric.WORKOUTS -> "MY WORKOUTS"
            StatMetric.SLEEP -> if (average) "AVG NIGHT'S SLEEP" else "MY SLEEP"
            StatMetric.WEIGHT -> if (average) "AVERAGE WEIGHT" else "MY WEIGHT"
            StatMetric.BODY_FAT -> if (average) "AVERAGE BODY FAT" else "MY BODY FAT"
            StatMetric.DIET_QUALITY -> "DIET QUALITY SCORE"
        }
    }

    /** "2.1x the steps of the 7 days before" or "43% more steps than the 7 days before": [lead] first, else another of the page's. */
    fun standOut(lead: StatMetric): String? =
        shown.sortedByDescending { it.metric == lead }.firstNotNullOfOrNull { line(it) }

    private fun line(w: StatWindow): String? {
        val now = w.headline ?: return null
        val before = w.previous ?: return null
        val span = before(w.range) ?: return null
        if (w.metric == StatMetric.DIET_QUALITY) {
            val rise = big(w).number.toIntOrNull()?.minus(StatFormat.value(w.metric, before).number.toIntOrNull() ?: return null) ?: return null
            return if (rise >= 5) "Diet Quality up $rise points on $span" else null
        }
        // Only where more is plainly good, and never against a next-to-nothing window.
        val (words, smallest) = MORE_IS_GOOD[w.metric] ?: return null
        if (before < smallest) return null
        val more = NumbersCard.more(now, before) ?: return null
        return more.times?.let { "${it}x the $words of $span" } ?: "${more.percent}% more $words than $span"
    }

    private fun before(range: StatRange): String? = when (range) {
        StatRange.DAY -> null
        StatRange.WEEK -> "the 7 days before"
        StatRange.MONTH -> "the 30 days before"
        StatRange.YEAR -> "the year before"
    }

    /** What the AI may hear; the window before is given only where this one beat it. */
    override fun facts(dateLine: String): String {
        val told = shown.filter { it.metric in TOLD }
        if (told.isEmpty()) return ""
        return buildList {
            add(
                when (range) {
                    StatRange.DAY -> "One day: $dateLine"
                    StatRange.WEEK -> "A week: $dateLine"
                    StatRange.MONTH -> "A month: $dateLine"
                    StatRange.YEAR -> "A year: $dateLine"
                }
            )
            told.forEach { w ->
                val v = big(w)
                val unit = if (w.metric == StatMetric.STEPS) "steps" else v.unit
                val how = if (range == StatRange.DAY || w.metric.kind == StatKind.COUNT) {
                    "in total"
                } else if (w.metric == StatMetric.SLEEP) {
                    "a night on average"
                } else {
                    "a day on average"
                }
                val beaten = w.previous?.takeIf { it > 0 && it < (w.headline ?: 0.0) }
                    ?.let { p -> before(range)?.let { " ($it: ${StatFormat.plain(w.metric, p)})" } }.orEmpty()
                add("${w.metric.title}: ${v.number} $unit".trim() + " $how$beaten")
            }
            told.firstNotNullOfOrNull { line(it) }?.let { add("Stand-out: $it") }
        }.joinToString("\n")
    }

    /** No coach line or roast for weight, calories eaten or a food score: there's nothing the AI may be told. */
    override val aiReady: Boolean get() = shown.any { it.metric in TOLD }

    override val coachSystem get() = COACH_SYSTEM
    override val roastSystem get() = ROAST_SYSTEM
    override val type get() = "stat"

    companion object {
        private val PRIVATE = setOf(StatMetric.EATEN, StatMetric.WEIGHT, StatMetric.BODY_FAT)
        private val TOLD = setOf(
            StatMetric.STEPS,
            StatMetric.DISTANCE,
            StatMetric.ACTIVE,
            StatMetric.MOVE,
            StatMetric.WORKOUTS,
            StatMetric.SLEEP,
            StatMetric.PROTEIN,
            StatMetric.FIBRE
        )
        private val BEST_DAY = setOf(StatMetric.STEPS, StatMetric.DISTANCE, StatMetric.ACTIVE, StatMetric.MOVE, StatMetric.SLEEP)

        /** How each number reads after "more", and the least the window before must have had to compare with. */
        private val MORE_IS_GOOD = mapOf(
            StatMetric.STEPS to ("steps" to 1000.0),
            StatMetric.DISTANCE to ("distance" to 1.0),
            StatMetric.ACTIVE to ("active calories" to 50.0),
            StatMetric.MOVE to ("move time" to 5.0),
            StatMetric.WORKOUTS to ("workouts" to 2.0),
            StatMetric.SLEEP to ("sleep" to 3.0),
            StatMetric.PROTEIN to ("protein" to 20.0),
            StatMetric.FIBRE to ("fibre" to 5.0)
        )

        private fun shortName(metric: StatMetric): String = when (metric) {
            StatMetric.EATEN -> "Eaten"
            StatMetric.ACTIVE -> "Active"
            else -> metric.title
        }

        /** Null when none of [windows] has a number. [lead] is the card tapped. All windows cover the same days. */
        fun card(windows: List<StatWindow>, lead: StatMetric): ShareCard.Activity? {
            if (windows.isEmpty()) return null
            val numbers = StatNumbers(windows)
            val first = numbers.shown.let { list -> list.firstOrNull { it.metric == lead } ?: list.firstOrNull() } ?: return null
            return numbers.withLead(NumbersCard.blank(dates(first), numbers), first.metric.name)
        }

        private fun dates(w: StatWindow): String = when (w.range) {
            StatRange.DAY -> LocalFormat.dayLine(w.from)
            StatRange.WEEK, StatRange.MONTH -> "${LocalFormat.dayMonth(w.from)} to ${LocalFormat.dayMonth(w.to)}"
            StatRange.YEAR -> {
                val from = LocalFormat.monthYear(w.from)
                // "January to December 2026": the year once is enough.
                "${if (w.from.year == w.to.year) from.removeSuffix(" ${w.from.year}") else from} to ${LocalFormat.monthYear(w.to)}"
            }
        }

        private const val COACH_SYSTEM = """
            You are the user's AI fitness coach. Write ONE line for a share card the user will post about their own numbers.
            - Up to 22 words, one or two sentences. Friendly and a little chatty. The first fact says how long a stretch the numbers cover.
            - The user is posting this publicly: celebrate what they did. Never say it wasn't enough and never tell them to do more.
            - Use only the facts given. Any number you use must be one of the numbers in the facts, written the same way; using none is fine.
            - Protein and fibre may be mentioned only if they are in the facts. Never mention calories eaten, weight, body shape or looks, and never talk about earning or burning off food.
            - No hashtags, no emojis, no quotes, no lists. Plain text only, no markdown.
        """

        private const val ROAST_SYSTEM = """
            You roast the user's own numbers for a share card they will post. Write the roast only.
            - Two short sentences, at most 16 words in total. Lead with the punchline. An unexpected image beats a description.
            - The first fact says how long a stretch the numbers cover. Never call them lazy, short, easy or not enough. Big numbers get roasted for being big.
            - Roast the numbers and the choices, never the person. Never joke about their body, shape, weight, looks or identity. No swearing.
            - Never joke that they eat or sleep too little, and never talk about earning or burning off food.
            - Use only the facts given. Any number you use must be one of the numbers in the facts, written the same way; using none is fine.
            - No hashtags, no emojis, no quotes. Plain text only, no markdown.
        """
    }
}
