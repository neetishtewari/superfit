package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/**
 * One thing worth teasing. The app finds it and counts it; the AI only writes the joke. Angles of
 * the same [family] count as the same joke, so a family rests after it has been used.
 */
data class RoastAngle(
    val family: String,
    /** True facts for the joke, each a short line. Every number the AI may use is in here. */
    val facts: List<String>,
    /** How to play it. */
    val brief: String,
    /** Higher is more fun: surprises and combinations beat the obvious. */
    val weight: Int
)

/** A roast that was shown: when, what it was about and what it said. */
data class RoastEntry(val date: LocalDate, val family: String, val text: String)

object RoastMemory {
    const val KEEP = 20

    fun remember(existing: List<RoastEntry>, entry: RoastEntry): List<RoastEntry> =
        (listOf(entry) + existing.filter { it.text != entry.text }).take(KEEP)

    fun encode(entries: List<RoastEntry>): String = entries.joinToString("\n") { e ->
        listOf(e.date.toString(), e.family, e.text.replace(Regex("\\s+"), " ").trim()).joinToString("\t")
    }

    fun decode(raw: String?): List<RoastEntry> = raw.orEmpty().lines().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size < 3) return@mapNotNull null
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null
        RoastEntry(date, parts[1], parts[2])
    }

    /** True when [text] shares most of its telling words with a roast already used. */
    fun tooClose(text: String, recent: List<RoastEntry>): Boolean {
        val mine = words(text)
        if (mine.isEmpty()) return false
        return recent.any { old ->
            val theirs = words(old.text)
            theirs.isNotEmpty() && (mine intersect theirs).size * 2 >= minOf(mine.size, theirs.size).coerceAtLeast(2)
        }
    }

    private fun words(text: String): Set<String> =
        Regex("\\p{L}{4,}").findAll(text.lowercase()).map { it.value }.filterNot { it in COMMON }.toSet()

    private val COMMON = setOf("your", "you're", "with", "that", "this", "than", "then", "from", "have", "even", "just", "like", "today", "week", "days", "again")
}

/** Picks which angle to use, so the same joke doesn't come back day after day. */
object RoastPicker {

    /** A family that was just used is left alone for this many days. */
    const val REST_DAYS = 7

    /** Angles this close to the best one take turns, so the choice isn't always the same order. */
    private const val CLOSE = 15

    /** All of [angles] in the order to use them: rested ones first, best first, then the longest unused. */
    fun order(angles: List<RoastAngle>, memory: List<RoastEntry>, today: LocalDate): List<RoastAngle> {
        val lastUsed = memory.groupBy { it.family }.mapValues { (_, list) -> list.maxOf { it.date } }
        val (resting, rested) = angles.distinctBy { it.family }.partition { a ->
            lastUsed[a.family]?.let { it.daysUntil(today) < REST_DAYS } == true
        }
        val left = rested.sortedByDescending { it.weight }.toMutableList()
        val out = mutableListOf<RoastAngle>()
        while (left.isNotEmpty()) {
            val close = left.filter { it.weight >= left.first().weight - CLOSE }
            val turn = (today.toEpochDays() + out.size).mod(close.size.toLong()).toInt()
            out += close[turn]
            left.remove(close[turn])
        }
        return out + resting.sortedBy { lastUsed[it.family] }
    }

    fun pick(angles: List<RoastAngle>, memory: List<RoastEntry>, today: LocalDate): RoastAngle? = order(angles, memory, today).firstOrNull()
}

/** What a workout roast can look at. Built the same way on Android and iPhone. */
data class WorkoutRoastFacts(
    /** Lower-case name for sentences: "run", "strength workout". */
    val noun: String,
    val workout: WorkoutView?,
    val startTime: Long,
    /** False for a workout logged by voice, whose time is when it was said. */
    val timed: Boolean,
    /** Earlier workouts from watches and apps, any kind. */
    val earlier: List<WorkoutView>,
    val weekCount: CardCount?,
    /** Hours slept in the night that ended on the workout's day. */
    val sleepHours: Double?,
    val meals: List<NutritionEntryEntity>,
    val trainedAreas: List<String> = emptyList(),
    val skippedAreas: List<String> = emptyList()
)

/**
 * Finds things worth roasting in the person's own data. A workout is judged only against their own
 * usual, never against other people, and a good day is as roastable as a bad one. Nothing here is
 * about body, weight or eating too little.
 */
@OptIn(ExperimentalTime::class)
object RoastAngles {

    const val PACE_SLOW = "pace_slow"
    const val FUEL = "fuel"
    const val TREATS = "treats"

    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L

    /** Earlier workouts of the same kind needed before anything is called fast, slow, long or short. */
    private const val MIN_USUAL = 5

    // ---------------------------------------------------------------------------------------
    // A workout
    // ---------------------------------------------------------------------------------------

    fun forWorkout(f: WorkoutRoastFacts, zone: TimeZone = TimeZone.currentSystemDefault()): List<RoastAngle> = buildList {
        val w = f.workout
        val sameKind = if (w == null) {
            emptyList()
        } else {
            f.earlier.filter { it.title == w.title && it.startTime < f.startTime && it.startTime >= f.startTime - 30 * DAY && it.merged.primary.id !in w.merged.memberIds }
        }
        if (w != null) {
            pace(w, sameKind)?.let(::add)
            distance(w, sameKind)?.let(::add)
            heart(w, sameKind)?.let(::add)
        }
        val goodNight = f.sleepHours?.takeIf { it >= 7.0 }
        val wentWell = any { it.family == "pace_fast" || it.family == "distance_long" }
        if (goodNight != null && wentWell) {
            add(
                RoastAngle(
                    "too_perfect",
                    listOf("Better than their usual ${f.noun}", "Slept ${Decimals.one(goodNight)} hours the night before"),
                    "They did everything right. Roast them for being annoyingly perfect, the teacher's pet of training.",
                    78
                )
            )
        }
        f.sleepHours?.takeIf { it in 1.0..<6.0 }?.let {
            add(
                RoastAngle(
                    "sleep_workout",
                    listOf("Slept only ${Decimals.one(it)} hours the night before this ${f.noun}"),
                    "Tease the choice to train on so little sleep: the pillow, the alarm or the bed can have feelings about it.",
                    82
                )
            )
        }
        f.weekCount?.takeIf { it.n >= 4 }?.let {
            add(
                RoastAngle(
                    "often",
                    listOf("${CardLines.ordinal(it.n).replaceFirstChar { c -> c.uppercase() }} ${it.noun} this week"),
                    "They do this all the time. Tease the devotion, as if the road, the shoes or the gym need a break from them.",
                    64
                )
            )
        }
        if (f.timed) {
            clock(f.startTime, sameKind, f.noun, zone)?.let(::add)
            comeback(f, zone)?.let(::add)
            fuel(f, zone)?.let(::add)
        }
        if (f.trainedAreas.isNotEmpty() && f.skippedAreas.isNotEmpty()) {
            add(
                RoastAngle(
                    "one_sided",
                    listOf("Worked today: ${f.trainedAreas.joinToString(", ")}", "Not trained in the last 7 days: ${f.skippedAreas.joinToString(", ")}"),
                    "Tease what they keep skipping, as if those muscles feel left out. About the plan, never about how they look.",
                    72
                )
            )
        }
        add(
            RoastAngle(
                "just_the_workout",
                emptyList(),
                "Tease the idea of doing this workout at all, or its timing. Nothing is known about whether it was good or bad, so don't judge it.",
                20
            )
        )
    }

    private fun pace(w: WorkoutView, sameKind: List<WorkoutView>): RoastAngle? {
        val now = w.paceSecondsPerKm ?: return null
        if ((w.distanceKm ?: 0.0) < 1.0) return null
        val before = sameKind.filter { (it.distanceKm ?: 0.0) >= 1.0 }.mapNotNull { it.paceSecondsPerKm }
        if (before.size < MIN_USUAL) return null
        val usual = median(before.map { it.toDouble() })
        val gap = usual - now
        val name = w.noun
        return when {
            gap >= usual * 0.03 -> RoastAngle(
                "pace_fast",
                listOf("${gap.roundToInt()} seconds per km faster than their usual $name"),
                "They were faster than usual. Tease the hurry: who or what were they running from, or late for?",
                76
            )
            gap <= -usual * 0.06 -> RoastAngle(
                PACE_SLOW,
                listOf("${(-gap).roundToInt()} seconds per km slower than their usual $name"),
                "It really was slower than their own usual. Tease the leisurely mood, lightly.",
                45
            )
            abs(gap) <= usual * 0.01 -> RoastAngle(
                "clockwork",
                listOf("Same pace as their usual $name, almost to the second"),
                "Tease how predictable they are, like a train timetable. The pace is fine: never call it slow.",
                55
            )
            else -> null
        }
    }

    private fun distance(w: WorkoutView, sameKind: List<WorkoutView>): RoastAngle? {
        val km = w.distanceKm?.takeIf { it >= 1.0 } ?: return null
        val before = sameKind.mapNotNull { it.distanceKm }.filter { it >= 0.5 }
        if (before.size < MIN_USUAL) return null
        val usual = median(before)
        val facts = listOf("${Decimals.one(km)} km today, their usual ${w.noun} is ${Decimals.one(usual)} km")
        return when {
            km >= usual * 1.3 -> RoastAngle("distance_long", facts, "Much further than usual. Tease it as if they got lost, or forgot the way home.", 74)
            km <= usual * 0.6 -> RoastAngle("distance_short", facts, "Shorter than their own usual. Tease it gently, like a trailer for a longer film.", 40)
            else -> null
        }
    }

    private fun heart(w: WorkoutView, sameKind: List<WorkoutView>): RoastAngle? {
        val now = w.avgHeartRate ?: return null
        val before = sameKind.mapNotNull { it.avgHeartRate }
        if (before.size < MIN_USUAL) return null
        val usual = median(before.map { it.toDouble() }).roundToLong()
        val facts = listOf("Average heart rate $now bpm, their usual for this is $usual bpm")
        return when {
            now >= usual + 10 -> RoastAngle("heart_high", facts, "Their heart worked harder than usual. Tease the drama of the effort, never their health.", 58)
            now <= usual - 10 -> RoastAngle("heart_low", facts, "Their heart barely noticed. Tease how unbothered it was. This is a good sign, so never call them lazy.", 60)
            else -> null
        }
    }

    private fun clock(start: Long, sameKind: List<WorkoutView>, noun: String, zone: TimeZone): RoastAngle? {
        fun minutes(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).let { it.hour * 60 + it.minute }
        val now = minutes(start)
        val at = EnglishDates.time(Instant.fromEpochMilliseconds(start).toLocalDateTime(zone).time)
        val recent = sameKind.sortedByDescending { it.startTime }.take(6)
        val near = recent.count { abs(minutes(it.startTime) - now) <= 20 }
        return when {
            near >= 4 -> RoastAngle(
                "same_time",
                listOf("Started at $at, within 20 minutes of $near of their last ${recent.size}"),
                "They always go at the same time. Tease the routine: the neighbours, the street dogs or the alarm set their day by it.",
                66
            )
            now < 6 * 60 -> RoastAngle("odd_hour", listOf("Started at $at"), "Tease the unreasonable hour of this $noun: even the sun wasn't ready.", 62)
            now >= 21 * 60 + 30 -> RoastAngle("odd_hour", listOf("Started at $at"), "Tease the late hour of this $noun: normal people were on the sofa.", 62)
            else -> null
        }
    }

    private fun comeback(f: WorkoutRoastFacts, zone: TimeZone): RoastAngle? {
        val last = f.earlier.filter { it.startTime < f.startTime && it.noun == f.noun }.maxByOrNull { it.startTime } ?: return null
        val days = dateOf(last.startTime, zone).daysUntil(dateOf(f.startTime, zone))
        if (days < 10) return null
        return RoastAngle(
            "comeback",
            listOf("First ${f.noun} in $days days"),
            "A comeback after a break. Tease it like a band's reunion tour, glad that they're back.",
            70
        )
    }

    /**
     * What they had eaten beforehand, as a passing detail only ("a biryani-powered run"): the joke stays
     * on the workout. Meals are often logged late, but one logged before the start was surely eaten before it.
     */
    private fun fuel(f: WorkoutRoastFacts, zone: TimeZone): RoastAngle? {
        val before = f.meals.filter { it.timestamp < f.startTime && it.timestamp >= f.startTime - 14 * HOUR }
        val food = before.flatMap { CalorieSourcesEngine.parts(it) }.maxByOrNull { it.kcal }?.takeIf { it.kcal >= 200 } ?: return null
        val evening = dateOf(before.maxOf { it.timestamp }, zone) < dateOf(f.startTime, zone)
        return RoastAngle(
            FUEL,
            listOf("Eaten before this ${f.noun}${if (evening) ", the evening before" else ""}: ${food.name.lowercase()}"),
            "The roast is about the ${f.noun}. Name the food once, as what powered it (like \"a biryani-powered run\"), and nothing else about food. " +
                "Never judge the food, and never say it was earned, burned off or made up for.",
            73
        )
    }

    // ---------------------------------------------------------------------------------------
    // A day, or the last few weeks
    // ---------------------------------------------------------------------------------------

    /**
     * Angles for the chat's roast, from the patterns in [report], every meal, workouts, steps and sleep.
     * [memory] is only used to hold back treats until there is a new one.
     */
    fun forDay(
        today: LocalDate,
        hour: Int,
        report: CoachReport,
        nutrition: List<NutritionEntryEntity>,
        workoutDays: Map<LocalDate, Int>,
        stepsByDate: Map<LocalDate, Int>,
        sleepHours: Map<LocalDate, Double>,
        targets: MacroTargets,
        stepGoal: Int?,
        memory: List<RoastEntry> = emptyList(),
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): List<RoastAngle> = buildList {
        val byDate = nutrition.groupBy { dateOf(it.timestamp, zone) }
        fun back(days: Int) = today.minus(days, DateTimeUnit.DAY)
        val week = (0..6).map(::back)
        val lastNight = sleepHours[today]?.takeIf { it >= 1.0 }

        addAll(repeatedFoods(week, byDate))

        // Weekdays against weekends, on days that look fully logged.
        val complete = report.days.take(28).filter { it.status == DayLogStatus.COMPLETE }
        val (weekend, weekday) = complete.partition { it.date.dayOfWeek == DayOfWeek.SATURDAY || it.date.dayOfWeek == DayOfWeek.SUNDAY }
        if (weekend.size >= 2 && weekday.size >= 3) {
            val we = weekend.map { it.calories }.average()
            val wd = weekday.map { it.calories }.average()
            if (we > wd * 1.2 && we > targets.calories) {
                add(
                    RoastAngle(
                        "weekend",
                        listOf("Weekdays average ${wd.roundToInt()} kcal, weekends ${we.roundToInt()} kcal"),
                        "Two different people live here: the careful weekday one and the weekend one. Tease the double life.",
                        74
                    )
                )
            }
        }

        // Treats: only a new one, so the same cake isn't roasted twice.
        val lastTreat = CoachingEngine.lastTreatDay(nutrition, zone)
        val lastTreatRoast = memory.filter { it.family == TREATS }.maxOfOrNull { it.date }
        if (lastTreat != null && lastTreat >= back(2) && (lastTreatRoast == null || lastTreat > lastTreatRoast)) {
            val name = byDate[lastTreat].orEmpty().firstNotNullOfOrNull { CoachPatternEngine.treatCategoryOf(it) }
            if (name != null) {
                add(
                    RoastAngle(
                        TREATS,
                        listOf("Had $name ${if (lastTreat == today) "today" else "on ${EnglishDates.weekday(lastTreat)}"}"),
                        "Tease this one treat with a fresh joke, honestly: it works against the goal.",
                        50
                    )
                )
            }
        }

        // Steps: big swings, judged on finished days or in the evening.
        val yesterday = stepsByDate[back(1)] ?: 0
        val now = stepsByDate[today] ?: 0
        if (hour >= 19 && yesterday >= 9000 && now in 1..(yesterday / 3)) {
            add(RoastAngle("steps_drop", listOf("$yesterday steps yesterday, $now so far today"), "Tease the shoes for resigning overnight.", 66))
        }
        if (now >= 12_000 && now >= yesterday * 2 && yesterday > 0) {
            add(RoastAngle("steps_jump", listOf("$now steps today, $yesterday yesterday"), "Tease the sudden wandering: are they lost, or avoiding someone at home?", 66))
        }

        // Sleep against the day that followed, and sleep that can't make up its mind.
        if (lastNight != null && lastNight < 6.0 && ((workoutDays[today] ?: 0) > 0 || now >= 10_000)) {
            val did = if ((workoutDays[today] ?: 0) > 0) "then worked out" else "then walked $now steps"
            add(RoastAngle("sleep_workout", listOf("Slept ${Decimals.one(lastNight)} hours, $did"), "Tease the clash between a tired body clock and a busy day. The bed misses them.", 80))
        }
        val nights = week.mapNotNull { sleepHours[it] }.filter { it >= 1.0 }
        if (nights.size >= 5 && nights.max() - nights.min() >= 3.0) {
            add(
                RoastAngle(
                    "sleep_swings",
                    listOf("This week's nights range from ${Decimals.one(nights.min())} to ${Decimals.one(nights.max())} hours of sleep"),
                    "Tease a sleep schedule that looks like lottery numbers.",
                    68
                )
            )
        }

        val active = week.count { (workoutDays[it] ?: 0) > 0 }
        if (active >= 5) {
            add(RoastAngle("often", listOf("Worked out on $active of the last 7 days"), "Tease the devotion: the shoes have asked for a day off.", 62))
        }

        // Doing well is roastable too: yesterday if it was a full, good day, or today once it is.
        perfectDay(today, back(1), report, targets, stepsByDate, sleepHours, stepGoal)?.let(::add)

        val run = report.days.takeWhile { it.status != DayLogStatus.BLANK }.size
        if (run >= 14) {
            add(
                RoastAngle(
                    "streak",
                    listOf("Logged meals every single day for ${if (run >= CoachPatternEngine.LOOKBACK_DAYS) "over $run" else "$run"} days"),
                    "Tease the commitment: longer than most gym memberships, hobbies or New Year resolutions.",
                    60
                )
            )
        }

        val inOneGo = report.days.take(7).count { it.status == DayLogStatus.COMPLETE && CoachPatternEngine.loggedInOneGo(it.entries) }
        if (inOneGo >= 3) {
            add(
                RoastAngle(
                    "one_go",
                    listOf("Logged the whole day's food in one go on $inOneGo of the last 7 days"),
                    "Tease them for doing the food log like homework on the bus. Only the logging habit, not the eating.",
                    58
                )
            )
        }

        report.findings.firstOrNull { it.id == "protein_low" }?.let {
            add(RoastAngle("protein", listOf(it.fact), "Tease protein for never showing up. About the choice of foods, never about eating too little.", 48))
        }
        report.findings.firstOrNull { it.id == "steps_weekend" }?.let {
            add(RoastAngle("steps_weekend", listOf(it.fact), "Tease the sofa for owning their weekends.", 54))
        }
    }

    /** The same food again and again: loyalty to a good one, blind faith in a poor one. Names come from their own log. */
    private fun repeatedFoods(week: List<LocalDate>, byDate: Map<LocalDate, List<NutritionEntryEntity>>): List<RoastAngle> {
        data class Seen(val name: String, val day: LocalDate, val rating: Int?, val approved: Boolean)

        val loggedDays = week.count { byDate[it].orEmpty().isNotEmpty() }
        if (loggedDays < 3) return emptyList()
        val seen = week.flatMap { day ->
            byDate[day].orEmpty().flatMap { meal ->
                val ratings = RatedFoods.of(meal).associateBy { CalorieSourcesEngine.key(it.name) }
                CalorieSourcesEngine.parts(meal).filter { it.kcal >= 40 }.map { p ->
                    val rated = ratings[p.key]
                    p.key to Seen(p.name, day, rated?.rating, rated?.approved == true)
                }
            }
        }.groupBy({ it.first }, { it.second })

        return buildList {
            val poor = seen.values.filter { list ->
                list.map { it.day }.distinct().size >= 3 && list.none { it.approved } &&
                    list.mapNotNull { it.rating }.let { it.size >= 2 && it.average() <= 4.5 }
            }.maxByOrNull { list -> list.map { it.day }.distinct().size }
            poor?.let { list ->
                val days = list.map { it.day }.distinct().size
                add(
                    RoastAngle(
                        "food_faith",
                        listOf("${list.first().name} on $days of the last $loggedDays logged days", "It is not a healthy choice for their goal"),
                        "They keep eating this as if it were a health food. Tease that belief, like \"Wow, you really think this is healthy\".",
                        76
                    )
                )
            }
            val loyal = seen.values.filter { it !== poor && it.map { s -> s.day }.distinct().size >= maxOf(4, loggedDays - 2) }
                .maxByOrNull { list -> list.map { it.day }.distinct().size }
            loyal?.let { list ->
                val days = list.map { it.day }.distinct().size
                add(
                    RoastAngle(
                        "food_repeat",
                        listOf("${list.first().name} on $days of the last $loggedDays logged days"),
                        "The same food almost every day. Tease the loyalty, like \"Do you plan to live on this forever?\". About the lack of variety, never the amount.",
                        75
                    )
                )
            }
        }
    }

    private fun perfectDay(
        today: LocalDate,
        yesterday: LocalDate,
        report: CoachReport,
        targets: MacroTargets,
        stepsByDate: Map<LocalDate, Int>,
        sleepHours: Map<LocalDate, Double>,
        stepGoal: Int?
    ): RoastAngle? {
        val goal = stepGoal?.takeIf { it > 0 } ?: return null
        val day = report.days.firstOrNull { it.date == yesterday && it.status == DayLogStatus.COMPLETE }
        val slept = sleepHours[yesterday]
        val steps = stepsByDate[yesterday] ?: 0
        if (day == null || steps < goal || day.proteinG < targets.proteinG * 0.9) return null
        // Around the target, not under it: eating less is never what makes a day perfect.
        if (abs(day.calories - targets.calories) > targets.calories * 0.1) return null
        return RoastAngle(
            "too_perfect",
            listOfNotNull(
                "Yesterday: protein target hit",
                "Yesterday: step goal hit with $steps steps",
                slept?.takeIf { it >= 7.0 }?.let { "Slept ${Decimals.one(it)} hours" }
            ),
            "They did everything right. Roast them for being annoyingly perfect and predictable: nobody likes a show-off. No advice needed.",
            78
        ).takeIf { yesterday.daysUntil(today) == 1 }
    }

    private fun dateOf(ms: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}

/** The prompt parts and checks every roast shares, whichever screen asked for it. */
object RoastLines {

    /** Asked for more than one so a line that fails a check, or repeats an old joke, costs nothing. */
    const val OPTIONS = """
        Write 3 different roasts, one per line, with no numbering. Make them really different: another image, another opening word.
        Add a fix only when the angle is about something to improve. When they did well, end on the joke.
    """

    fun prompt(facts: String, angle: RoastAngle?, recent: List<RoastEntry>): String = buildString {
        appendLine("Facts:")
        appendLine(facts)
        appendLine()
        append(angleText(angle))
        append(avoidText(recent))
    }.trim()

    fun angleText(angle: RoastAngle?): String {
        angle ?: return ""
        return buildString {
            appendLine("THE ANGLE (the roast is about this):")
            angle.facts.forEach { appendLine("- $it") }
            appendLine("How to play it: ${angle.brief}")
            appendLine()
        }
    }

    fun avoidText(recent: List<RoastEntry>): String {
        if (recent.isEmpty()) return ""
        return buildString {
            appendLine("Roasts they already got. Don't reuse the joke, the image or the wording:")
            recent.take(8).forEach { appendLine("- ${it.text}") }
        }
    }

    private val numbering = Regex("^\\s*(?:\\d+[.)]|[-*•])\\s+")
    private val slowWords = Regex("\\b(slow\\w*|snails?|turtles?|tortoises?|sloths?)\\b", RegexOption.IGNORE_CASE)

    /** The first line of [raw] that passes every check, or null. */
    fun choose(raw: String?, facts: String, angle: RoastAngle?, recent: List<RoastEntry>, maxWords: Int): String? {
        val allowed = facts + "\n" + angle?.facts.orEmpty().joinToString("\n")
        return raw.orEmpty().lines()
            .map { it.replace(numbering, "") }
            .mapNotNull { CardLines.accept(it, allowed, maxWords) }
            .firstOrNull { line ->
                // Only a workout slower than their own usual may be called slow.
                (angle == null || angle.family == RoastAngles.PACE_SLOW || !slowWords.containsMatchIn(line)) && !RoastMemory.tooClose(line, recent)
            }
    }
}
