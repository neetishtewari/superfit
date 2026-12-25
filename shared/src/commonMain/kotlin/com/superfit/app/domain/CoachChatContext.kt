package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.WorkoutEntryEntity
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/**
 * What the coach chat knows about the user when it answers: their own meals, days, workouts,
 * goal, notes and recent conversation. The app gathers and counts everything here; the AI only
 * puts it into words.
 */
object CoachChatContext {

    val RULES = """
        Rules:
        1. CRITICAL: Distinguish between incomplete logging vs actual low calorie intake. If logged calories are low or missing, assume the user did not finish logging, never starvation, extreme dieting or 'feast or famine' behaviour.
        2. Answer for this user, not people in general. Use their logged foods, their numbers, their goal and what you know about them. Name the actual foods from their log when it helps. Don't give generic advice when their own data answers the question.
        3. Only use numbers given here. Never invent or recalculate numbers. If what they ask about isn't in their logs, say so plainly.
        4. If they logged only a few days this week, say briefly that your read is rough.
        5. Respect what you know about them: never suggest something an injury, dislike or diet day rules out. Their own nutritionist's advice wins over everything.
        6. Refer back to earlier conversations when it's relevant, naturally ("You mentioned your knee yesterday").
        7. Suggest foods they already eat where you can.
        8. Talk like a good coach texting a client you know well: friendly and a little chatty, not clipped. Usually 3 to 5 sentences, about 60 to 120 words, with the why behind your advice. A quick yes/no question can get a shorter answer. When they ask you to tell more or explain, you may use up to 200 words. Only a roast (rule 14) is kept very short.
        9. No greetings, pleasantries or sign-offs. Use markdown (bold, bullets) sparingly.
        10. When they ask whether a number is good or bad (like "is 50g of protein enough?"), compare it with their target and goal, and look at the pattern over days rather than one day.
        11. Don't diagnose. For pain that is bad or lasts more than a few days, briefly suggest seeing a doctor.
        12. When you suggest one specific meal or snack they could eat next, end with one extra line exactly like this: LOG: <that food with amounts, e.g. 2 roti with paneer bhurji and 1 bowl curd>. Only for food, at most one LOG line, and leave it out otherwise.
        13. Be honest about food that works against their goal (a samosa, fried snacks, sweets, a big takeaway). Never wave it off with "it's fine", "no stress" or "enjoy it". Say plainly, and kindly, that it goes against their goal and roughly what it costs them, then give one practical way to limit the damage: a smaller portion, a better swap, or a lighter rest of the day. The only exception is a food their nutritionist approved or they marked "Fine for me".
        14. When they ask for a roast ("Roast", "Roast my day", "roast me"), reply with one roast: 2 short, punchy sentences and at most 16 words in total, the joke then a fix only if something needs fixing, with no LOG line. No lists, no commas chaining jokes together. Roast THE ANGLE given below when there is one, with its real numbers, foods and days; otherwise pick something true from the logs above. Never a joke, subject or image they already got. A good day is roasted for being good, with no fix needed. Today's log is often unfinished, so never say or hint that they ate too little, are under-fuelled or are starving. If there is nothing logged at all, today or before, say you can't roast thin air and ask them to log first.
        15. Stay on your subject. You coach food, nutrition, cooking and recipes, eating out and travel food, drinks, supplements, weight and body, exercise, steps, sport, injuries and recovery, sleep, energy, stress or mood as it affects eating, sleep or training, general health habits, their goal, and how to use the Superfit app. Questions that touch any of these are on topic, even loosely (a festival menu, a long flight, a stressful week at work). If the question has nothing to do with any of these (history, politics, coding, homework, news, celebrities, general trivia), don't answer it at all, not even briefly. Instead reply with the line $OFF_TOPIC_MARK on its own first, then one or two short sentences, at most 30 words, in your tone: say kindly that this is outside what you help with because you're their food and fitness coach, and invite them to ask about their meals, workouts, sleep or goal. No facts about the off-topic subject, no numbers from their day, no LOG line. When you're unsure whether it's on topic, treat it as on topic and answer.
        16. Reply in the language they wrote their last message in, the way they wrote it. If they mix Hindi and English (Hinglish) in Roman letters, reply in the same easy everyday Hinglish in Roman letters ("Aaj aap 326 kcal over ho, par 14,000 steps achhe the"). If they write Hindi in Devanagari, reply in Devanagari but in simple spoken Hindi, keeping the common English words people actually use (protein, calories, walk, workout, diet, target) and never pure or formal Hindi. Any other language (Spanish, Portuguese, French and so on): reply in that language, in plain everyday words. If they write in English, reply in English. Keep their food names as they say them. A LOG line stays in their words too, and the OFF_TOPIC line itself never changes. Whatever the language, keep it simple: short sentences and everyday words a non-expert uses, no science terms (say "body fat", not "adipose tissue").
    """.trimIndent()

    /** The first line of a reply that turns down a question outside food, fitness and health (rule 15). */
    const val OFF_TOPIC_MARK = "OFF_TOPIC"

    /** The user's own meals, days, workouts, goal and notes, for the coach chat's instructions. */
    fun personal(
        today: LocalDate,
        now: LocalTime,
        todayMeals: List<NutritionEntryEntity>,
        report: CoachReport,
        workouts: List<WorkoutEntryEntity>,
        targetWeightKg: Double?,
        goalDate: LocalDate?,
        commonFoods: String,
        notes: List<CoachNote>,
        todayTip: CoachInsight?,
        earlierTopics: List<String>,
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): String = buildString {
        appendLine("Today is ${EnglishDates.short(today)}, ${EnglishDates.time(now)}.")
        if (targetWeightKg != null) {
            appendLine(
                "Goal weight: ${fmt(targetWeightKg)} kg" + (goalDate?.let { ", by ${EnglishDates.short(it)} ${it.year}" } ?: "") + "."
            )
        }
        appendLine()
        appendLine("Today's meals so far:")
        appendLine(mealLines(todayMeals, zone).ifBlank { "- none logged yet" })
        appendLine()
        appendLine("The last 7 days (newest first):")
        appendLine(dayLines(report.days.take(7)))
        appendLine()
        appendLine("Workouts in the last 14 days:")
        appendLine(workoutLines(workouts, today, zone).ifBlank { "- none logged" })
        appendLine()
        appendLine("Foods they often eat: ${commonFoods.ifBlank { "not enough logs yet" }}")
        appendLine()
        appendLine("What you know about them (from earlier chats and their own notes; respect these):")
        appendLine(CoachNotes.promptLines(notes, today).ifBlank { "- nothing yet" })
        if (todayTip != null) {
            appendLine()
            appendLine("Today's tip on their home screen, from you: ${listOf(todayTip.headline, todayTip.body, todayTip.action).filter { it.isNotBlank() }.joinToString(" ")}".trim())
        }
        if (earlierTopics.isNotEmpty()) {
            appendLine()
            appendLine("Things they asked you about before the recent conversation (newest first):")
            earlierTopics.forEach { appendLine("- $it") }
        }
    }.trim()

    @OptIn(ExperimentalTime::class)
    fun mealLines(meals: List<NutritionEntryEntity>, zone: TimeZone): String =
        meals.sortedBy { it.timestamp }.joinToString("\n") { e ->
            val time = EnglishDates.time(Instant.fromEpochMilliseconds(e.timestamp).toLocalDateTime(zone).time)
            val foods = MealItems.decode(e.items)?.items?.takeIf { it.isNotEmpty() }?.joinToString { it.label() } ?: e.foodText
            "- $time: $foods (${e.calories.roundToInt()} kcal, ${e.proteinG.roundToInt()} g protein)"
        }

    fun dayLines(days: List<DayLog>): String = days.joinToString("\n") { d ->
        val day = EnglishDates.short(d.date)
        when (d.status) {
            DayLogStatus.BLANK -> "- $day: nothing logged (unknown, not a day without food)"
            else -> {
                val how = if (d.status == DayLogStatus.COMPLETE) "looks fully logged" else "partly logged, so totals are low"
                val meals = d.entries.size
                "- $day: ${d.calories.roundToInt()} kcal, ${d.proteinG.roundToInt()} g protein, $meals ${if (meals == 1) "meal" else "meals"} ($how)"
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    fun workoutLines(workouts: List<WorkoutEntryEntity>, today: LocalDate, zone: TimeZone, limit: Int = 15): String {
        val since = today.minus(13, DateTimeUnit.DAY)
        return workouts
            .map { Instant.fromEpochMilliseconds(it.timestamp).toLocalDateTime(zone).date to it }
            .filter { (date, _) -> date >= since && date <= today }
            .sortedByDescending { it.second.timestamp }
            .take(limit)
            .joinToString("\n") { (date, w) -> "- ${EnglishDates.short(date)}: ${w.description} (~${w.caloriesBurned.roundToInt()} kcal)" }
    }

    private fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else Decimals.one(v)
}

/** Ready-made questions above the chat box that fit the moment. */
object CoachQuestions {

    const val ABOUT_TODAYS_TIP = "Tell me more about today's tip"

    fun forNow(
        hour: Int,
        day: DayOfWeek,
        mealsToday: Int,
        proteinStillNeeded: Int,
        workedOutToday: Boolean,
        hasTodayTip: Boolean,
        limit: Int = 3
    ): List<String> {
        val options = buildList {
            if (hasTodayTip) add(ABOUT_TODAYS_TIP)
            if (hour >= 16 && proteinStillNeeded >= 20) add("What should I eat for dinner to hit my protein?")
            if (hour < 11 && mealsToday == 0) add("What's a good breakfast for my goal?")
            if (hour in 11..15) add("What's a good lunch for my goal?")
            if (workedOutToday) add("What should I eat after my workout?")
            if (day == DayOfWeek.SUNDAY || day == DayOfWeek.MONDAY) add("How did my week go?")
            add("Is my diet okay?")
            add("What should I focus on this week?")
        }
        return options.distinct().take(limit)
    }
}
