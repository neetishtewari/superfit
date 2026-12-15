package com.superfit.app.domain

import kotlin.math.roundToInt
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** What a streak card can show. Coach and Roast never sit on a card together. */
enum class StreakChip(val key: String, val label: String) {
    GOAL("goal", "Goal"),
    MOVING("moving", "Moving"),
    FOOD("food", "Food"),
    COACH("coach", "Coach"),
    ROAST("roast", "Roast");

    companion object {
        val DEFAULTS: Set<StreakChip> = setOf(GOAL, MOVING, FOOD)

        fun toggle(chips: Set<StreakChip>, chip: StreakChip): Set<StreakChip> = when {
            chip in chips -> chips - chip
            chip == COACH -> chips - ROAST + COACH
            chip == ROAST -> chips - COACH + ROAST
            else -> chips + chip
        }
    }
}

/** Where the person stands on their weight goal, for the streak card. */
data class StreakGoal(
    /** 0..100: how much of the way from start to goal weight is done. */
    val percent: Int,
    /** Weight change during the streak, in the goal's direction (positive = progress); null without weigh-ins. */
    val kgThisStreak: Double?,
    val lose: Boolean,
    /** The person allows weight on cards (Settings); without it only the percent shows. */
    val showWeight: Boolean
)

/** The whole streak in numbers, worked out on the phone. Averages count only the days that have data. */
data class StreakSummary(
    val days: Int,
    val since: LocalDate,
    val goal: StreakGoal?,
    val avgSteps: Int?,
    val workouts: Int,
    val km: Double?,
    val avgKcal: Int?,
    val kcalTarget: Int?,
    val avgProteinG: Int?,
    val proteinTargetG: Int?,
    /** Days with at least one meal logged. */
    val loggedDays: Int
)

/**
 * The streak share card: the streak, the goal progress during it, how the person moved and ate on
 * average, and an optional coach line or roast about the whole streak. Every number comes from the
 * app; the AI only phrases it, and a line with a number that isn't in the facts is thrown away.
 */
object StreakCard {

    fun since(today: LocalDate, days: Int): LocalDate = today.minus(DatePeriod(days = (days - 1).coerceAtLeast(0)))

    /** [mealsByDay]: calories and protein per day that has meals. [stepsByDay]: steps per day that has steps. */
    fun summarize(
        days: Int,
        today: LocalDate,
        mealsByDay: Map<LocalDate, Pair<Double, Double>>,
        stepsByDay: Map<LocalDate, Int>,
        workouts: Int,
        km: Double,
        kcalTarget: Double,
        proteinTargetG: Double,
        goal: StreakGoal?
    ): StreakSummary {
        val since = since(today, days)
        val inRange: (LocalDate) -> Boolean = { it >= since && it <= today }
        val meals = mealsByDay.filterKeys(inRange).filterValues { it.first > 0 }
        val steps = stepsByDay.filterKeys(inRange).filterValues { it > 0 }
        return StreakSummary(
            days = days,
            since = since,
            goal = goal,
            avgSteps = steps.values.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            workouts = workouts,
            km = km.takeIf { it >= 0.1 },
            avgKcal = meals.values.takeIf { it.isNotEmpty() }?.map { it.first }?.average()?.roundToInt(),
            kcalTarget = kcalTarget.roundToInt().takeIf { it > 0 },
            avgProteinG = meals.values.takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.roundToInt(),
            proteinTargetG = proteinTargetG.roundToInt().takeIf { it > 0 },
            loggedDays = meals.size
        )
    }

    fun goalTile(s: StreakSummary): CardStat? {
        val g = s.goal ?: return null
        val kg = g.kgThisStreak?.takeIf { g.showWeight && it >= 0.1 }
        val note = if (kg != null) "${kgText(kg)} kg ${if (g.lose) "down" else "up"} this streak" else "of the way to my goal"
        return CardStat("GOAL", "${g.percent}", "%", note, g.percent / 100f)
    }

    fun movingTiles(s: StreakSummary): List<CardStat> = buildList {
        s.avgSteps?.let { add(CardStat("STEPS", LocalFormat.integer(it.toLong()), note = "a day on average")) }
        s.km?.let { add(CardStat("DISTANCE", kmText(it), "km", "walked, run and ridden")) }
        if (s.workouts > 0) add(CardStat("WORKOUTS", "${s.workouts}", note = "in ${s.days} days"))
    }

    fun foodTiles(s: StreakSummary): List<CardStat> = buildList {
        s.avgKcal?.let { kcal ->
            val target = s.kcalTarget
            add(
                CardStat(
                    "CALORIES",
                    LocalFormat.integer(kcal.toLong()),
                    "kcal",
                    if (target != null) "a day · target ${LocalFormat.integer(target.toLong())}" else "a day on average",
                    target?.let { (kcal.toFloat() / it).coerceIn(0f, 1f) }
                )
            )
        }
        s.avgProteinG?.let { p ->
            val target = s.proteinTargetG
            add(CardStat("PROTEIN", "$p", "g", if (target != null) "a day · goal $target g" else "a day on average", target?.let { (p.toFloat() / it).coerceIn(0f, 1f) }))
        }
    }

    /** The tiles for the chips that are on, goal first. */
    fun tiles(s: StreakSummary, chips: Set<StreakChip>): List<CardStat> = buildList {
        if (StreakChip.GOAL in chips) goalTile(s)?.let(::add)
        if (StreakChip.MOVING in chips) addAll(movingTiles(s))
        if (StreakChip.FOOD in chips) addAll(foodTiles(s))
    }

    /** Chips this streak can offer: a number chip only when it has something to show. */
    fun available(s: StreakSummary): List<StreakChip> = StreakChip.entries.filter {
        when (it) {
            StreakChip.GOAL -> goalTile(s) != null
            StreakChip.MOVING -> movingTiles(s).isNotEmpty()
            StreakChip.FOOD -> foodTiles(s).isNotEmpty()
            else -> true
        }
    }

    /** The facts the AI may use: only what the card shows, so a line never brings in something hidden. */
    fun facts(s: StreakSummary, chips: Set<StreakChip>): String = buildList {
        add("Logging streak: ${s.days} days in a row")
        if (StreakChip.GOAL in chips) {
            s.goal?.let { g ->
                add("Weight goal: ${g.percent}% of the way there (${if (g.lose) "losing" else "gaining"} weight)")
                g.kgThisStreak?.takeIf { g.showWeight && it >= 0.1 }?.let { add("Weight change during the streak: ${kgText(it)} kg toward the goal") }
            }
        }
        if (StreakChip.MOVING in chips) {
            s.avgSteps?.let { add("Average steps a day: $it") }
            s.km?.let { add("Distance walked, run and ridden: ${kmText(it)} km") }
            add("Workouts during the streak: ${s.workouts}")
        }
        if (StreakChip.FOOD in chips) {
            s.avgKcal?.let { add("Average calories eaten a day: $it" + (s.kcalTarget?.let { t -> " (target $t)" } ?: "")) }
            s.avgProteinG?.let { add("Average protein a day: $it g" + (s.proteinTargetG?.let { t -> " (goal $t g)" } ?: "")) }
        }
    }.joinToString("\n") { "- $it" }

    const val COACH_SYSTEM = """
        You are the user's AI fitness coach. Write ONE line for a share card the user will post about their logging streak.
        - Up to 22 words, one or two sentences. Warm and specific, about what the streak shows, not about one day.
        - The user is posting this publicly: celebrate the consistency. Never say it wasn't enough and never tell them to do more.
        - Use only the facts given. Any number you use must be one of the numbers in the facts; using none is fine.
        - Mention weight or calories only if they are in the facts. Never talk about body shape or looks, or earning or burning off food.
        - No hashtags, no emojis, no quotes, no lists. Plain text only, no markdown.
    """

    const val ROAST_SYSTEM = """
        You roast the user's logging streak for a share card they will post. Write the roast only.
        - Two short sentences, at most 16 words in total. Lead with the punchline. Roast the habits over the streak, never the person.
        - Never joke about their body, shape, weight, looks or identity. No swearing.
        - Never joke that they eat too little, and never mention food as something to earn or burn off.
        - End on something fair: the streak itself is real effort.
        - Use only the facts given. Any number you use must be one of the numbers in the facts; using none is fine.
        - No hashtags, no emojis, no quotes. Plain text only, no markdown.
    """

    private fun kgText(v: Double): String {
        val r = (v * 10).roundToInt() / 10.0
        return if (r % 1.0 == 0.0) r.toInt().toString() else LocalFormat.decimal(r, 1)
    }

    private fun kmText(v: Double): String = if (v >= 100) "${v.roundToInt()}" else LocalFormat.decimal(v, 1)
}
