package com.superfit.app.domain

import com.superfit.app.data.ActivityTelemetryEntity
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.SleepTelemetryEntity
import com.superfit.app.data.UserProfileEntity
import com.superfit.app.data.WeightEntryEntity
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.json.JSONObject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** What the coach card shows: a short title, what was noticed, one thing to do, and the numbers behind it. */
data class CoachInsight(
    val headline: String,
    val action: String,
    val why: List<String>,
    val focusId: String,
    val focusKind: FindingKind,
    /** Set when the AI couldn't be reached and the plain summary is shown instead. */
    val note: String? = null,
    /** Two or three sentences under the title; empty in tips saved by older versions. */
    val body: String = "",
    /** Short facts from other parts of their logs, written by the app. */
    val also: List<String> = emptyList(),
    /** Written late in the evening, so the action is for tomorrow. */
    val forTomorrow: Boolean = false
) {
    /** One-line text for notifications and older screens. */
    fun asText(): String = listOf(headline, action).filter { it.isNotBlank() }.joinToString(" ")
}

/** What the coach said on a given day, so it can follow up instead of repeating itself. */
data class CoachMemoryEntry(
    val date: LocalDate,
    val focusId: String,
    val focusKind: FindingKind,
    val headline: String
)

object CoachMemory {
    private const val KEEP_DAYS = 14

    fun decode(raw: String?): List<CoachMemoryEntry> =
        raw.orEmpty().lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 4) return@mapNotNull null
            val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null
            val kind = runCatching { FindingKind.valueOf(parts[2]) }.getOrNull() ?: return@mapNotNull null
            CoachMemoryEntry(date, parts[1], kind, parts[3])
        }

    fun encode(entries: List<CoachMemoryEntry>): String =
        entries.joinToString("\n") { e ->
            listOf(e.date.toString(), e.focusId, e.focusKind.name, e.headline.replace('\t', ' ').replace('\n', ' '))
                .joinToString("\t")
        }

    /** Adds [entry] as the newest, once per subject and day, and keeps the last [KEEP_DAYS] days with a tip. */
    fun remember(existing: List<CoachMemoryEntry>, entry: CoachMemoryEntry): List<CoachMemoryEntry> =
        (listOf(entry) + existing.filterNot { it.date == entry.date && it.focusId == entry.focusId })
            .sortedByDescending { it.date }
            .let { all -> all.map { it.date }.distinct().take(KEEP_DAYS).let { days -> all.filter { it.date in days } } }
}

/** A tip the app has worked out ([plain]) and the request that has the AI put it into words. */
class CoachTipDraft(
    val focus: CoachFinding,
    val plain: CoachInsight,
    val prompt: String,
    val why: List<String>
)

class CoachingEngine {

    @OptIn(ExperimentalTime::class)
    suspend fun generateDailyInsight(
        profile: UserProfileEntity,
        macroTargets: MacroTargets,
        maintenanceCalories: Double?,
        historyNutrition: List<NutritionEntryEntity>,
        historyWorkouts: List<WorkoutEntryEntity>,
        historyActivity: List<ActivityTelemetryEntity>,
        historySleep: List<SleepTelemetryEntity>,
        historyWeights: List<WeightEntryEntity>,
        memory: List<CoachMemoryEntry>,
        notes: List<CoachNote> = emptyList(),
        stepGoal: Int? = null,
        zone: TimeZone = TimeZone.currentSystemDefault(),
        today: LocalDate = Clock.System.now().toLocalDateTime(zone).date,
        now: LocalTime = Clock.System.now().toLocalDateTime(zone).time
    ): CoachInsight = word(
        draft(
            profile, macroTargets, maintenanceCalories, historyNutrition, historyWorkouts, historyActivity,
            historySleep, historyWeights, memory, notes, stepGoal, zone = zone, today = today, now = now
        )
    )

    /**
     * Works out the tip without the AI. A subject already shown today isn't chosen again, except the
     * one named in [keep], which is written again.
     */
    @OptIn(ExperimentalTime::class)
    fun draft(
        profile: UserProfileEntity,
        macroTargets: MacroTargets,
        maintenanceCalories: Double?,
        historyNutrition: List<NutritionEntryEntity>,
        historyWorkouts: List<WorkoutEntryEntity>,
        historyActivity: List<ActivityTelemetryEntity>,
        historySleep: List<SleepTelemetryEntity>,
        historyWeights: List<WeightEntryEntity>,
        memory: List<CoachMemoryEntry>,
        notes: List<CoachNote> = emptyList(),
        stepGoal: Int? = null,
        bests: List<PersonalBest> = emptyList(),
        recentRoasts: List<RoastEntry> = emptyList(),
        keep: String? = null,
        zone: TimeZone = TimeZone.currentSystemDefault(),
        today: LocalDate = Clock.System.now().toLocalDateTime(zone).date,
        now: LocalTime = Clock.System.now().toLocalDateTime(zone).time
    ): CoachTipDraft {
        val patterns = CoachPatternEngine.analyze(
            today = today,
            now = now,
            weightKg = profile.weightKg,
            goal = profile.goal,
            targets = macroTargets,
            maintenanceCalories = maintenanceCalories,
            nutrition = historyNutrition,
            workouts = historyWorkouts,
            activity = historyActivity,
            sleep = historySleep,
            weights = historyWeights,
            targetWeightKg = profile.targetWeightKg,
            age = profile.currentAge(),
            stepGoal = stepGoal
        )
        val plans = CoachNotes.planFindings(notes, historyNutrition, historyWorkouts, today, zone)
        val discoveries = CoachDiscoveries.find(today, patterns, historyNutrition, bests, zone)
        val report = patterns.copy(findings = (patterns.findings + discoveries).sortedByDescending { it.priority })
        val focus = chooseFocus(report, memory, today, plans, lastTreatDay(historyNutrition, zone), keep)
        val support = alsoWorthKnowing(focus, report)
        val why = whyLines(focus, report)

        val forTomorrow = now.hour >= TOMORROW_FROM_HOUR
        val also = support.map { it.fact }
        return CoachTipDraft(
            focus = focus,
            plain = fallbackInsight(focus, why).copy(also = also, forTomorrow = forTomorrow),
            prompt = PersonalNutrition.adviceLine() + buildPrompt(profile, report, focus, support, memory, today, now, historyNutrition, notes, zone) +
                RoastLines.avoidText(recentRoasts),
            why = why
        )
    }

    /** The AI's wording of [draft], or the plain tip with a note when the AI can't be reached. */
    suspend fun word(draft: CoachTipDraft): CoachInsight {
        return try {
            val response = Ai.generate(
                prompt = draft.prompt,
                systemInstructionText = SYSTEM_INSTRUCTION + CoachStyle.current.instruction(),
                isJson = true
            )
            parseResponse(response, draft.focus, draft.why, draft.prompt).copy(also = draft.plain.also, forTomorrow = draft.plain.forTomorrow)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("CoachingEngine", "Coach AI call failed, showing the plain summary", e)
            draft.plain.copy(note = Ai.friendlyError(e))
        }
    }

    companion object {

        val SYSTEM_INSTRUCTION = """
            You are the coach inside Superfit, a fitness and nutrition app. You write the message the user reads on their home screen.
            The app has already studied the user's last few weeks of logs and picked THE FOCUS: the single most useful thing to talk about today. Your job is to say it the way a good personal coach texts a client: warm, direct, specific and in plain everyday words.

            Rules:
            1. Talk about THE FOCUS. Use its numbers and say briefly why it matters for this user's goal, using the "why it matters" note. Do not switch to a different topic.
            2. Only use numbers that are given to you, written the same way. Never invent, round or recalculate numbers. A message with any other number is thrown away.
            3. Days without logs are unknown, not days without food. Never say or imply the user is under-eating or skipping meals because something wasn't logged.
            4. Don't recite today's totals. Mention today only when it's needed for the action.
            5. If THE FOCUS is a win, celebrate it specifically and don't add a criticism. If it is an insight, it is something interesting in their data, not a problem: say what they can do with it.
            6. Don't repeat your recent messages. If THE FOCUS was also a recent topic, talk only about what's new since then and give a different, more concrete tip than before.
            7. Avoid jargon such as bioavailable, thermic, macronutrients, glycemic, telemetry.
            8. The action is one concrete thing for the rest of today, or for tomorrow if it's after 9 PM. Prefer foods the user already eats.
            9. Respect what you know about the user: never suggest something an injury, dislike or diet day rules out, and adapt the action instead (a walk instead of a run for a sore knee).
            10. Be kind but honest. Never tell the user a treat or fried food is fine or nothing to worry about when it works against their goal; say so gently and give the better option.

            Reply with JSON only, in this exact shape:
            {"title": "at most 9 words, says what you noticed, no full stop", "body": "2 or 3 sentences, at most 55 words: the numbers or foods behind it and why it matters for their goal; doesn't repeat the title; may put one key phrase in **bold**", "action": "one sentence, at most 25 words, no bold"}
        """.trimIndent()

        /** A subject the coach just talked about is left alone for this many days. */
        const val REST_DAYS = 4

        // After the rest it still gives way a little, less each day, so the top subject doesn't win every few days.
        private const val REST_PENALTY = 60
        private const val FADE_DAYS = 8
        private const val FADE_PER_DAY = 5

        private const val TOMORROW_FROM_HOUR = 21

        // Above most everyday patterns once a few days have gone by without a habit tip, below anything urgent.
        private const val HABIT_PRIORITY_DUE = 64
        private const val HABIT_PRIORITY = 34

        private fun habit(id: String, fact: String, meaning: String, suggestion: String) =
            CoachFinding(id = id, area = "habit", kind = FindingKind.HABIT, priority = 0, fact = fact, meaning = meaning, suggestion = suggestion)

        /** Everyday habits with solid evidence behind them. Nothing here asks anyone to eat less. */
        val HABITS = listOf(
            habit(
                "habit_walk_after_meals",
                "A short walk after a meal is one of the simplest habits with real benefits.",
                "10 minutes of walking after eating helps your body handle the sugar from the meal and adds easy steps.",
                "After your next main meal, walk for 10 minutes."
            ),
            habit(
                "habit_protein_breakfast",
                "Protein at breakfast makes the rest of the day's protein much easier to reach.",
                "It also keeps you full for longer, so mid-morning snacking drops.",
                "Add eggs, curd, paneer or sprouts to tomorrow's breakfast."
            ),
            habit(
                "habit_water",
                "Thirst is easy to mistake for hunger.",
                "Drinking enough water helps energy, workouts and appetite control.",
                "Keep a bottle on your desk and finish it before lunch."
            ),
            habit(
                "habit_bedtime",
                "A regular bedtime is one of the best things for recovery and appetite.",
                "Short or late sleep makes cravings for sweet and fried food stronger the next day.",
                "Pick a bedtime for tonight and put your phone away 30 minutes before it."
            ),
            habit(
                "habit_veg_first",
                "Starting a meal with vegetables or salad is an easy upgrade.",
                "It adds fibre and helps you feel full on a normal portion.",
                "Start your next lunch or dinner with a bowl of salad or sabzi."
            ),
            habit(
                "habit_strength",
                "Strength training twice a week protects muscle at any goal.",
                "Muscle keeps your metabolism up and makes everyday movement easier.",
                "Do 15 minutes of squats, push-ups and lunges at home this week."
            ),
            habit(
                "habit_slow_eating",
                "Eating slowly gives your body time to notice it's full.",
                "Fullness signals take about 20 minutes to arrive.",
                "Put your spoon down between bites at your next meal."
            ),
            habit(
                "habit_stand_breaks",
                "Long stretches of sitting slow you down even on workout days.",
                "Short standing or walking breaks add up to hundreds of extra steps.",
                "Stand up and move for 2 minutes every hour this afternoon."
            )
        )

        private val areaLabels = mapOf(
            "protein" to "your protein",
            "calories" to "your calories",
            "treats" to "treat meals",
            "veg" to "vegetables and fruit",
            "fibre" to "your fibre",
            "steps" to "your steps",
            "sleep" to "your sleep",
            "workouts" to "your workouts",
            "weight" to "your weight trend"
        )

        /**
         * Picks today's topic. A subject the coach talked about in the last [REST_DAYS] days gets a rest,
         * so a cake from three days ago isn't raised again and again; it can come back sooner only when
         * there's something new (a treat logged after the coach last mentioned treats). On quiet days an
         * everyday habit tip ([HABITS]) brings some variety.
         */
        fun chooseFocus(
            report: CoachReport,
            memory: List<CoachMemoryEntry>,
            today: LocalDate,
            plans: List<CoachFinding> = emptyList(),
            lastTreatDay: LocalDate? = null,
            keep: String? = null
        ): CoachFinding {
            // Newest first.
            val past = memory.filter { it.date < today }.sortedByDescending { it.date }
            // Newest first; the first one is on the card now.
            val shownToday = memory.filter { it.date == today }.map { it.focusId }
            val lastSaid = memory.filter { it.date <= today }.groupBy { areaOf(it.focusId) }
                .mapValues { (_, entries) -> entries.maxOf { it.date } }

            val findings = report.findings + followUps(report, past, today) + plans
            val habit = habitFor(memory.sortedByDescending { it.date }, today, report.keptHabits)
            val started = gettingStarted(report).takeIf { findings.isEmpty() }
            val all = findings + listOfNotNull(started, habit)
            if (keep != null) (all + HABITS).firstOrNull { it.id == keep }?.let { return it }

            // How complete the log is only leads when there's nothing better to say.
            val (logging, rest) = findings.filter { it.id !in shownToday }.partition { it.kind == FindingKind.LOGGING }
            val topics = rest.ifEmpty { logging + listOfNotNull(started?.takeIf { it.id !in shownToday }) }
            // A plan the user made with the coach always comes before a generic habit.
            val candidates = topics + listOfNotNull(habit?.takeIf { topics.isEmpty() || (topics.none { it.area == "plan" } && started == null) })
            if (candidates.none { it.id !in shownToday }) {
                // Everything has been shown today: the one seen longest ago comes back, never the one on the card.
                return shownToday.drop(1).asReversed().firstNotNullOfOrNull { id -> (all + HABITS).firstOrNull { it.id == id } }
                    ?: all.firstOrNull { it.id !in shownToday.take(1) } ?: all.first()
            }

            return candidates.filter { it.id !in shownToday }.maxBy { f ->
                val said = lastSaid[f.area]
                val newSince = f.area == "treats" && lastTreatDay != null && said != null && lastTreatDay > said
                // A follow-up is about a subject that was just raised, so it never rests.
                val followUp = f.id.startsWith("followup_")
                if (said == null || newSince || followUp || f.kind == FindingKind.HABIT) f.priority else f.priority - restPenalty(said.daysUntil(today))
            }
        }

        private fun restPenalty(daysAgo: Int): Int = when {
            daysAgo <= REST_DAYS -> REST_PENALTY
            else -> ((FADE_DAYS - daysAgo + 1) * FADE_PER_DAY).coerceAtLeast(0)
        }

        /** Two short facts from other parts of the logs to go under the tip: a win first, if there is one. */
        fun alsoWorthKnowing(focus: CoachFinding, report: CoachReport): List<CoachFinding> {
            val others = report.findings.filter { it.area != focus.area && focus.id != "followup_${it.area}" && it.kind != FindingKind.LOGGING }
            val win = others.firstOrNull { it.kind == FindingKind.WIN }
            val next = others.firstOrNull { it.area != win?.area && it !== win }
            return listOfNotNull(win, next)
        }

        /**
         * The next everyday habit the user hasn't heard in a while ([past] is newest first); it competes harder after a few days
         * without one. Habits the logs show they already keep ([kept], e.g. walks after meals) are skipped.
         */
        fun habitFor(past: List<CoachMemoryEntry>, today: LocalDate, kept: Set<String> = emptySet()): CoachFinding? {
            val lastHabit = past.firstOrNull { it.focusKind == FindingKind.HABIT }?.date
            val recentIds = past.map { it.focusId }
            val open = HABITS.filter { it.id !in kept }.ifEmpty { return null }
            val habit = open.firstOrNull { it.id !in recentIds }
                ?: open.maxBy { recentIds.indexOf(it.id) }
            val due = lastHabit == null || lastHabit.daysUntil(today) > REST_DAYS
            return habit.copy(priority = if (due) HABIT_PRIORITY_DUE else HABIT_PRIORITY)
        }

        /** The day of the latest real-sized treat, so treats can come back as soon as there's a new one. */
        @OptIn(ExperimentalTime::class)
        fun lastTreatDay(nutrition: List<NutritionEntryEntity>, zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate? =
            nutrition.filter { Treats.isRealTreat(it) }
                .maxOfOrNull { it.timestamp }
                ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date }

        /** Concerns the coach raised in the last two weeks that the latest logs no longer show. */
        fun followUps(report: CoachReport, past: List<CoachMemoryEntry>, today: LocalDate): List<CoachFinding> {
            val recentConcerns = past
                .filter { it.focusKind == FindingKind.CONCERN && it.date.daysUntil(today) <= 14 }
            return recentConcerns
                .groupBy { areaOf(it.focusId) }
                .mapNotNull { (area, entries) ->
                    val label = areaLabels[area] ?: return@mapNotNull null
                    if (area !in report.checkedAreas) return@mapNotNull null
                    if (report.findings.any { it.area == area && it.kind == FindingKind.CONCERN }) return@mapNotNull null
                    val flaggedOn = entries.maxOf { it.date }
                    val id = "followup_$area"
                    // Only celebrate once per concern.
                    if (past.any { it.focusId == id && it.date >= flaggedOn }) return@mapNotNull null
                    val currentWin = report.findings.firstOrNull { it.area == area && it.kind == FindingKind.WIN }
                    val daysAgo = flaggedOn.daysUntil(today)
                    val whenText = if (daysAgo <= 1) "Yesterday" else "$daysAgo days ago"
                    CoachFinding(
                        id = id,
                        area = area,
                        kind = FindingKind.WIN,
                        priority = 65,
                        fact = "$whenText I flagged $label. " +
                            (currentWin?.fact ?: "Your latest logs no longer show that pattern."),
                        meaning = "You acted on it, and it shows. That's exactly how lasting habits are built.",
                        suggestion = currentWin?.suggestion ?: "Keep doing what you changed."
                    )
                }
        }

        fun areaOf(focusId: String): String = focusId.substringBefore('_')

        private fun gettingStarted(report: CoachReport): CoachFinding {
            val t = report.today
            return CoachFinding(
                id = "getting_started",
                area = "logging",
                kind = FindingKind.LOGGING,
                priority = 0,
                fact = "There isn't enough history yet to spot patterns (${report.loggedDaysLastWeek} of the last 7 days have logs). " +
                    "Today so far: ${t.caloriesSoFar} kcal and ${t.proteinSoFar}g protein.",
                meaning = report.targetMeanings.first(),
                suggestion = "Log every meal for the next few days and I'll start spotting your patterns."
            )
        }

        fun whyLines(focus: CoachFinding, report: CoachReport): List<String> {
            val lines = mutableListOf(focus.fact, focus.meaning)
            if (focus.area in setOf("protein", "calories", "veg", "fibre")) {
                lines += "Based on ${report.completeDaysLastWeek} fully logged days in the last week. " +
                    "Days with missing meals aren't counted against you."
            }
            return lines
        }

        private val titles = mapOf(
            "getting_started" to "Let's find your patterns",
            "logging_gaps" to "A few days are missing",
            "logging_few_complete" to "Your week is only partly logged",
            "protein_low" to "Protein has been running low",
            "protein_good" to "Your protein is on point",
            "protein_meals_light" to "Your main meals are light on protein",
            "calories_high" to "Calories are a little over target",
            "calories_low_for_gain" to "Building muscle needs a bit more fuel",
            "calories_very_low" to "Your body needs more fuel",
            "calories_on_track" to "Your calories are right on track",
            "calories_weekend" to "Weekends look different",
            "weight_stale" to "Time for a weigh-in",
            "weight_stalled" to "The scale has paused",
            "weight_fast" to "You're losing weight a little fast",
            "weight_on_track" to "Your weight is moving the right way",
            "weight_gain_fast" to "You're gaining a little fast",
            "weight_gain_stalled" to "The scale has paused",
            "weight_gain_on_track" to "You're gaining at a good pace",
            "weight_drift" to "Your weight has drifted",
            "treats_down" to "Fewer treats this week",
            "veg_low" to "More colour on your plate",
            "veg_good" to "Vegetables every day",
            "steps_down" to "Fewer steps than usual",
            "steps_up" to "You're walking more than usual",
            "steps_low" to "Room for more steps",
            "steps_weekend" to "Weekends are your quiet days",
            "sleep_low" to "Your sleep is running short",
            "sleep_good" to "You're sleeping well",
            "workouts_down" to "Fewer workouts than usual",
            "workouts_up" to "You're training more than usual",
            "fibre_low" to "Fibre has been running low",
            "fibre_good" to "Your fibre is on point",
            "topprotein_foods" to "Where your protein comes from",
            "topcalories_foods" to "Where your calories come from",
            "bestmeal_week" to "Your best meal this week",
            "bestdays_protein" to "What your best days have in common"
        )

        /** The app's own title for a finding, used until (or unless) the AI writes one. */
        fun titleOf(f: CoachFinding): String = titles[f.id] ?: when {
            f.id.startsWith("followup_") -> "You turned it around"
            f.area == "plan" -> if (f.kind == FindingKind.WIN) "You're sticking to your plan" else "About the plan you made"
            f.area == "best" -> "A new personal best"
            f.area == "treats" -> "About your treats"
            f.area == "kept" -> "A habit that's working"
            f.kind == FindingKind.HABIT -> "A small habit worth trying"
            f.kind == FindingKind.LOGGING -> "A gap in your log"
            f.kind == FindingKind.WIN -> "Something going well"
            else -> "Worth a look today"
        }

        fun fallbackInsight(focus: CoachFinding, why: List<String>, note: String? = null) = CoachInsight(
            headline = titleOf(focus),
            action = focus.suggestion,
            // The body already says the fact and why it matters.
            why = why.drop(2),
            focusId = focus.id,
            focusKind = focus.kind,
            note = note,
            body = "${focus.fact} ${focus.meaning}"
        )

        /**
         * Reads the AI's tip. Numbers that weren't in [prompt] mean it made something up: a wrong one in
         * the title or body drops the whole text for the plain tip, one in the action only the action.
         */
        fun parseResponse(response: String, focus: CoachFinding, why: List<String>, prompt: String? = null): CoachInsight {
            val cleaned = response.trim()
                .removePrefix("```json").removePrefix("```")
                .removeSuffix("```")
                .trim()
            val json = runCatching { JSONObject(cleaned) }.getOrNull() ?: return fallbackInsight(focus, why)
            val title = json.optString("title").replace("**", "").trim().removeSuffix(".")
            val body = json.optString("body").trim()
            val action = json.optString("action").trim()
            val allowed = prompt?.let(::numbersIn)
            fun madeUp(text: String) = allowed != null && numbersIn(text).any { it !in allowed }
            if (title.isBlank() || body.isBlank() || words(title) > MAX_TITLE_WORDS || words(body) > MAX_BODY_WORDS || madeUp("$title $body")) {
                return fallbackInsight(focus, why)
            }
            return CoachInsight(
                headline = title,
                action = if (action.isBlank() || madeUp(action)) focus.suggestion else action,
                why = why,
                focusId = focus.id,
                focusKind = focus.kind,
                body = body
            )
        }

        // A little over what the AI is asked for, so one extra word doesn't throw a good tip away.
        private const val MAX_TITLE_WORDS = 12
        private const val MAX_BODY_WORDS = 75

        private fun words(text: String) = text.split(Regex("\\s+")).count { it.isNotBlank() }

        /** Numbers in [text]; "1,420" and "1420" are the same. */
        private fun numbersIn(text: String): Set<String> = CardLines.numbers(text.replace(Regex("(\\d),(\\d{3})"), "$1$2"))

        @OptIn(ExperimentalTime::class)
        fun buildPrompt(
            profile: UserProfileEntity,
            report: CoachReport,
            focus: CoachFinding,
            support: List<CoachFinding>,
            memory: List<CoachMemoryEntry>,
            today: LocalDate,
            now: LocalTime,
            nutrition: List<NutritionEntryEntity>,
            notes: List<CoachNote> = emptyList(),
            zone: TimeZone = TimeZone.currentSystemDefault()
        ): String {
            val t = report.today
            val goalText = when (profile.goal) {
                "LOSE_WEIGHT" -> "lose fat while keeping muscle"
                "GAIN_MUSCLE" -> "build muscle"
                else -> "tone up: keep weight steady while building some muscle"
            }
            // Named by food, not by meal: many people log the whole day at night, so the time says little.
            val meals = nutrition.filter { Instant.fromEpochMilliseconds(it.timestamp).toLocalDateTime(zone).date == today }
                .joinToString { it.foodText.trim().take(60) }.ifBlank { "nothing yet" }
            val treats = if (t.treatsToday.isEmpty()) "none" else t.treatsToday.joinToString()
            val recentMessages = memory.sortedByDescending { it.date }.take(6)
                .joinToString("\n") { "- ${if (it.date == today) "Today" else EnglishDates.weekdayShort(it.date)}: ${it.headline}" }
                .ifBlank { "- none yet" }

            return buildString {
                appendLine("Current time: ${EnglishDates.time(now)}")
                appendLine("User: goal is to $goalText. Age ${profile.currentAge()}, ${profile.weightKg.toInt()} kg.")
                appendLine()
                appendLine("THE FOCUS (${focus.kind.name.lowercase()}): ${focus.fact}")
                if (focus.kind == FindingKind.HABIT) {
                    appendLine("This is an everyday habit tip for variety, not a problem in their logs: don't say they did anything wrong. Link it to their own foods or day if one fits naturally.")
                }
                appendLine("Why it matters: ${focus.meaning}")
                appendLine("A tip you can use or improve on: ${focus.suggestion}")
                if (support.isNotEmpty()) {
                    appendLine()
                    appendLine("Already shown under your message, so don't repeat them:")
                    support.forEach { appendLine("- ${it.fact}") }
                }
                appendLine()
                appendLine("Today so far: ${t.caloriesSoFar} kcal, ${t.proteinSoFar}g protein (${t.proteinStillNeeded}g more to reach the target). Logged today: $meals. Treats today: $treats.")
                appendLine("Logging: ${report.completeDaysLastWeek} of the last 7 days look fully logged, ${report.loggedDaysLastWeek} have some logs.")
                appendLine()
                appendLine("What their targets mean:")
                report.targetMeanings.forEach { appendLine("- $it") }
                appendLine()
                appendLine("Foods they often eat: ${commonFoods(nutrition, today, zone).ifBlank { "not enough logs yet" }}")
                appendLine()
                appendLine("What you know about them from your chats (respect these):")
                appendLine(CoachNotes.promptLines(notes, today).ifBlank { "- nothing yet" })
                appendLine()
                appendLine("Your recent messages (newest first):")
                appendLine(recentMessages)
            }
        }

        /** The user's most-logged foods over the last two weeks, so tips fit what they actually eat. */
        @OptIn(ExperimentalTime::class)
        fun commonFoods(nutrition: List<NutritionEntryEntity>, today: LocalDate, zone: TimeZone = TimeZone.currentSystemDefault()): String {
            val cutoff = today.minus(14, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()
            return nutrition.filter { it.timestamp >= cutoff }
                .groupingBy { it.foodText.trim().lowercase().take(40) }
                .eachCount()
                .entries.sortedByDescending { it.value }
                .take(10)
                .joinToString { it.key }
        }

        /** Short summary of the latest patterns, for the coach chat. */
        fun chatContext(report: CoachReport): String = buildString {
            appendLine("What the app has noticed over the last few weeks:")
            if (report.findings.isEmpty()) appendLine("- Not enough logs yet to see patterns.")
            report.findings.take(5).forEach { appendLine("- ${it.fact}") }
            appendLine("- ${report.completeDaysLastWeek} of the last 7 days look fully logged; days with missing meals are unknown, not days without food.")
            appendLine("What their targets mean:")
            report.targetMeanings.forEach { appendLine("- $it") }
        }
    }
}
