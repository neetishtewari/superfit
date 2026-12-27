package com.superfit.app.data

import com.superfit.app.domain.ActivityPatterns
import com.superfit.app.domain.Ai
import com.superfit.app.domain.AppLog
import com.superfit.app.domain.BodyArea
import com.superfit.app.domain.CardChip
import com.superfit.app.domain.CardCount
import com.superfit.app.domain.CardLines
import com.superfit.app.domain.CardStat
import com.superfit.app.domain.CoachStyle
import com.superfit.app.domain.DayActivityCard
import com.superfit.app.domain.GoalForecast
import com.superfit.app.domain.HeartSample
import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.PhysiologyEngine
import com.superfit.app.domain.RoastAngles
import com.superfit.app.domain.RoastPicker
import com.superfit.app.domain.ShareCard
import com.superfit.app.domain.ShareCards
import com.superfit.app.domain.ShareJourney
import com.superfit.app.domain.SleepLink
import com.superfit.app.domain.StreakCard
import com.superfit.app.domain.StreakChip
import com.superfit.app.domain.StreakGoal
import com.superfit.app.domain.StreakSummary
import com.superfit.app.domain.StrengthCardDetail
import com.superfit.app.domain.StrengthCatalog
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.WeekMark
import com.superfit.app.domain.WorkoutHeart
import com.superfit.app.domain.WorkoutMoments
import com.superfit.app.domain.WorkoutRoastFacts
import com.superfit.app.domain.WorkoutSets
import com.superfit.app.domain.WorkoutView
import com.superfit.app.domain.currentAge
import com.superfit.app.ui.history.ProgressLog
import kotlin.math.abs
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/**
 * Fills in a workout card when its share screen opens, the same on Android and iPhone: the
 * heart-rate line from the phone's health app ([heartRate], read now, never stored), the line that
 * stands out against the person's earlier workouts (sleep first, when it's proven), the journey
 * footer, and for a voice-logged strength workout its reps, body areas and week. Anything that
 * can't be read is left out and the card stays as it was. The AI lines are written separately,
 * only when the person picks their chip ([aiLine]).
 */
class WorkoutCardData(
    private val log: LogRepository,
    /** The signed-in account's settings (goal, strength tags). */
    private val userPrefs: Prefs,
    private val share: ShareCardPrefs,
    /** Workouts from other apps as Today shows them (empty while the import is off). */
    private val importedViews: suspend (bmr: Double) -> List<WorkoutView>,
    /** Heart-rate readings the workout's own app recorded during it; null when not allowed. */
    private val heartRate: suspend (sourcePackage: String, start: Long, end: Long) -> List<HeartSample>?,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() }
) {

    private val roasts = RoastStore(userPrefs)

    suspend fun enrich(card: ShareCard.Activity): ShareCard.Activity {
        if (card.day != null) {
            // A whole day's activity already has its numbers; only the journey line is read here.
            return card.copy(journey = dayJourney())
        }
        if (card.workout == null && card.voice == null) return card
        val zone = zone()
        val profile = safe("profile") { log.getProfile() }
        val bmr = profile?.let { PhysiologyEngine.calculateBmr(it) } ?: 0.0
        val imported = safe("imported workouts") { importedViews(bmr) }.orEmpty()
        val voiceLogs = safe("voice workouts") { log.getAllWorkoutEntries() }.orEmpty()
        val start = card.workout?.startTime ?: card.voice!!.timestamp
        val weekCount = weekCount(start, card.workout?.title, imported, voiceLogs, zone)
        val journey = profile?.let { safe("journey") { journey(it, zone) } }

        var out = card.copy(journey = journey, weekCount = weekCount)
        val workout = card.workout
        if (workout != null) {
            val primary = workout.merged.primary
            val samples = safe("heart rate") { heartRate(primary.sourcePackage, primary.startTime, primary.endTime) }
            val heart = samples?.let { WorkoutHeart.line(it, primary.startTime, primary.endTime, profile?.currentAge()) }
            val moment = safe("moments") {
                val sleep = log.getAllSleepTelemetry()
                    .mapNotNull { s -> runCatching { LocalDate.parse(s.date) }.getOrNull()?.let { it to s.sleepDurationSeconds / 3600.0 } }
                    .filter { it.second > 0 }
                    .toMap()
                SleepLink.line(workout, imported, sleep, zone) ?: WorkoutMoments.line(workout, imported, zone)
            }
            safe("sets") { setsCard(out, workout, imported, voiceLogs, zone) }?.let { out = it }
            // The name the person gave this watch workout ("Push day") heads its card.
            safe("name") { WorkoutSets.forWorkout(log.getStrengthLogs(), workout.startTime) { it.workoutStart }?.name }
                ?.takeIf { it.isNotBlank() }
                ?.let { out = out.copy(heading = LocalFormat.uppercase(it.trim())) }
            out = ShareCards.withDetails(out, heart, moment)
        } else {
            val entry = card.voice!!
            val own = safe("own sets") { ownSetsCard(out, entry, imported, voiceLogs, zone) }
            if (own != null) {
                out = own
            } else if (entry.workoutType == "Strength" || ActivityPatterns.exercises(entry.description).isNotEmpty()) {
                safe("strength card") { strength(entry, imported, voiceLogs, zone) }?.let { out = ShareCards.withStrength(out, it) }
            }
            out = out.copy(moment = if (weekCount.n >= 3) weekCount.phrase().replaceFirstChar { it.uppercase() } else null)
        }
        return out.copy(fairLine = CardLines.fairLine(out.moment, weekCount))
    }

    /**
     * The coach line or the roast for [card], written once and kept. Null when the AI can't be
     * reached or its line fails the checks twice; the card then shares without it.
     */
    suspend fun aiLine(card: ShareCard.Activity, chip: CardChip): String? {
        if (chip != CardChip.COACH && chip != CardChip.ROAST) return null
        val style = if (chip == CardChip.COACH) CardLines.coachStyle(CoachStyle.current) else CoachStyle.ROAST
        // LINES_VERSION goes up when the prompts change, so older saved lines are written again.
        val key = listOf(LINES_VERSION, chip.key, cardKey(card), style.name).joinToString("|")
        share.savedLine(key)?.let { return it }
        if (chip == CardChip.ROAST) return (if (card.day != null) dayActivityRoast(card) else workoutRoast(card))?.also { share.saveLine(key, it) }
        val facts = CardLines.facts(card, card.weekCount)
        // v3: runs, walks, swims and rides are counted apart from other workouts.
        val system = (if (card.day != null) DayActivityCard.COACH_SYSTEM else CardLines.COACH_SYSTEM).trimIndent() + style.instruction()
        val maxWords = CardLines.COACH_MAX_WORDS
        repeat(2) {
            val raw = try {
                Ai.generate(prompt = CardLines.prompt(facts), systemInstructionText = system, isJson = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Writing the card line failed", e)
                return null
            }
            CardLines.accept(raw, facts, maxWords)?.let {
                share.saveLine(key, it)
                return it
            }
        }
        return null
    }

    /**
     * A roast of this workout about one thing that is true of it: compared with their own usual, their
     * night's sleep, their routine. Food only ever as what powered it.
     */
    private suspend fun workoutRoast(card: ShareCard.Activity): String? {
        val zone = zone()
        val workout = card.workout
        val start = workout?.startTime ?: card.voice?.timestamp ?: return null
        val bmr = safe("profile") { log.getProfile() }?.let { PhysiologyEngine.calculateBmr(it) } ?: 0.0
        val day = dateOf(start, zone)
        val areas = card.strength
        val angles = RoastAngles.forWorkout(
            WorkoutRoastFacts(
                noun = if (workout == null || workout.title == "Workout") "workout" else workout.noun,
                workout = workout,
                startTime = start,
                timed = workout != null,
                earlier = safe("imported workouts") { importedViews(bmr) }.orEmpty(),
                weekCount = card.weekCount,
                sleepHours = safe("sleep") { log.getAllSleepTelemetry().firstOrNull { it.date == day.toString() } }?.let { it.sleepDurationSeconds / 3600.0 },
                meals = safe("meals") { log.getAllNutritionEntries() }.orEmpty(),
                trainedAreas = areas?.today.orEmpty().map { it.label },
                skippedAreas = areas?.let { StrengthCardDetail.SHOWN - it.today - it.thisWeek }.orEmpty().map { it.label }
            ),
            zone
        )
        val today = Now.today()
        val angle = RoastPicker.pick(angles, roasts.memory(), today)
        val line = roasts.write(CardLines.ROAST_SYSTEM.trimIndent() + CoachStyle.ROAST.instruction(), CardLines.roastFacts(card, card.weekCount), angle, CardLines.ROAST_MAX_WORDS)
        return line?.also { roasts.remember(today, angle?.family ?: "other", it) }
    }

    /** A roast of a whole day's activity, from the numbers on its card. */
    private suspend fun dayActivityRoast(card: ShareCard.Activity): String? {
        val system = DayActivityCard.ROAST_SYSTEM.trimIndent() + CoachStyle.ROAST.instruction()
        val line = roasts.write(system, CardLines.facts(card, null), null, CardLines.ROAST_MAX_WORDS)
        return line?.also { roasts.remember(Now.today(), "day_activity", it) }
    }

    /** "Try another" on a day's roast card: the next thing worth roasting, never the last joke again. */
    suspend fun anotherDayRoast(roast: String, pool: List<CardStat>): String? = RoastCardData.again(share, roasts, roast, pool)

    /**
     * The streak in numbers for the streak card: goal progress during it, steps, distance and workouts,
     * and calories and protein on the days with meals. Null when nothing can be read.
     */
    @OptIn(ExperimentalTime::class)
    suspend fun streak(days: Int, kcalTarget: Double, proteinTargetG: Double): StreakSummary? {
        if (days <= 0) return null
        val zone = zone()
        val today = Now.today()
        val since = StreakCard.since(today, days)
        val from = since.atStartOfDayIn(zone).toEpochMilliseconds()
        val profile = safe("profile") { log.getProfile() }
        val bmr = profile?.let { PhysiologyEngine.calculateBmr(it) } ?: 0.0
        val meals = safe("meals") { log.getAllNutritionEntries() }.orEmpty()
            .filter { it.timestamp >= from }
            .groupBy { dateOf(it.timestamp, zone) }
            .mapValues { (_, list) -> list.sumOf { it.calories } to list.sumOf { it.proteinG } }
        val steps = safe("steps") { log.getAllActivityTelemetry() }.orEmpty()
            .mapNotNull { a -> runCatching { LocalDate.parse(a.date) }.getOrNull()?.let { it to a.steps } }
            .toMap()
        val imported = safe("imported workouts") { importedViews(bmr) }.orEmpty().filter { it.startTime >= from }
        val voice = safe("voice workouts") { log.getAllWorkoutEntries() }.orEmpty().filter { it.timestamp >= from }
        val goal = profile?.let { safe("goal") { streakGoal(it, from, zone) } }
        return StreakCard.summarize(
            days = days,
            today = today,
            mealsByDay = meals,
            stepsByDay = steps,
            workouts = imported.count { it.title != "Walk" || it.minutes >= 30 } + voice.size,
            km = imported.sumOf { it.distanceKm ?: 0.0 },
            kcalTarget = kcalTarget,
            proteinTargetG = proteinTargetG,
            goal = goal
        )
    }

    /** The coach line or the roast about the streak, written once a day for what the card shows. */
    suspend fun streakLine(summary: StreakSummary, chips: Set<StreakChip>, chip: StreakChip): String? {
        if (chip != StreakChip.COACH && chip != StreakChip.ROAST) return null
        val style = if (chip == StreakChip.COACH) CardLines.coachStyle(CoachStyle.current) else CoachStyle.ROAST
        val facts = StreakCard.facts(summary, chips)
        val key = listOf("streak", LINES_VERSION, chip.key, Now.today().toString(), facts.hashCode().toString(), style.name).joinToString("|")
        share.savedLine(key)?.let { return it }
        if (chip == StreakChip.ROAST) {
            val line = roasts.write(StreakCard.ROAST_SYSTEM.trimIndent() + style.instruction(), facts, null, CardLines.ROAST_MAX_WORDS)
            return line?.also {
                share.saveLine(key, it)
                roasts.remember(Now.today(), "streak_card", it)
            }
        }
        val system = StreakCard.COACH_SYSTEM.trimIndent() + style.instruction()
        val maxWords = CardLines.COACH_MAX_WORDS
        repeat(2) {
            val raw = try {
                Ai.generate(prompt = CardLines.prompt(facts), systemInstructionText = system, isJson = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Writing the streak line failed", e)
                return null
            }
            CardLines.accept(raw, facts, maxWords)?.let {
                share.saveLine(key, it)
                return it
            }
        }
        return null
    }

    /** How far along the weight goal is, and how much moved during the streak. Null without a goal. */
    private suspend fun streakGoal(profile: UserProfileEntity, from: Long, zone: TimeZone): StreakGoal? {
        if (!GoalDatePref.hasGoal(userPrefs, profile)) return null
        val weighIns = ProgressLog.weighIns(log.getAllWeightEntries(), zone)
        val lose = profile.targetWeightKg < profile.startingWeightKg
        val dir = if (lose) -1.0 else 1.0
        val total = abs(profile.targetWeightKg - profile.startingWeightKg)
        if (total < 0.5) return null
        val current = weighIns.lastOrNull()?.second ?: profile.weightKg
        val done = ((current - profile.startingWeightKg) * dir).coerceIn(0.0, total)
        val fromDay = dateOf(from, zone)
        // The last weigh-in before the streak began (or its first one), against the latest.
        val atStart = weighIns.lastOrNull { it.first < fromDay }?.second ?: weighIns.firstOrNull { it.first >= fromDay }?.second
        val moved = atStart?.let { (current - it) * dir }?.takeIf { it > 0 }
        return StreakGoal(percent = (done / total * 100).toInt().coerceIn(0, 100), kgThisStreak = moved, lose = lose, showWeight = share.showWeight)
    }

    /** The journey line for a roast card ("Day 34 of my journey"), or null when no goal is set. */
    suspend fun dayJourney(): String? {
        val profile = safe("profile") { log.getProfile() } ?: return null
        return safe("journey") { journey(profile, zone()) }
    }

    private fun cardKey(card: ShareCard.Activity): String =
        // The day's numbers keep growing, so its line is written again once they have changed.
        card.day?.let { "day_${CardLines.facts(card, null).hashCode()}" } ?: card.workout?.merged?.primary?.id ?: card.voice?.let { "voice_${it.id}_${it.timestamp}" } ?: card.dateLine

    @OptIn(ExperimentalTime::class)
    private fun dateOf(ms: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date

    private fun mondayOf(day: LocalDate): LocalDate = day.minus(DatePeriod(days = day.dayOfWeek.isoDayNumber - DayOfWeek.MONDAY.isoDayNumber))

    /**
     * How many of this kind the person did in the week (Monday on) of [start], up to and including
     * it: runs, walks, swims and rides each count apart; voice logs and every other type count as workouts.
     */
    @OptIn(ExperimentalTime::class)
    private fun weekCount(start: Long, title: String?, imported: List<WorkoutView>, voice: List<WorkoutEntryEntity>, zone: TimeZone): CardCount {
        val noun = CardCount.nounFor(title)
        val from = mondayOf(dateOf(start, zone)).atStartOfDayIn(zone).toEpochMilliseconds()
        val i = imported.count { CardCount.nounFor(it.title) == noun && it.startTime in from..start }
        val v = if (noun == "workout") voice.count { it.timestamp in from..start } else 0
        return CardCount((i + v).coerceAtLeast(1), noun)
    }

    /** "Day 34 of my journey", with goal progress only when the person allows weight on cards. Null without a goal. */
    private suspend fun journey(profile: UserProfileEntity, zone: TimeZone): String? {
        if (!GoalDatePref.hasGoal(userPrefs, profile)) return null
        val today = Now.today()
        val weighIns = ProgressLog.weighIns(log.getAllWeightEntries(), zone)
        val firstMeal = log.getAllNutritionEntries().minOfOrNull { it.timestamp }?.let { dateOf(it, zone) }
        val startDate = GoalForecast.startDate(
            profileStart = profile.startDateTimestamp.takeIf { it > 0 }?.let { dateOf(it, zone) },
            weighIns = weighIns,
            firstLogged = firstMeal,
            today = today
        )
        val day = startDate.daysUntil(today).coerceAtLeast(0) + 1L
        val lose = profile.targetWeightKg < profile.startingWeightKg
        val dir = if (lose) -1.0 else 1.0
        val current = weighIns.lastOrNull()?.second ?: profile.weightKg
        val total = abs(profile.targetWeightKg - profile.startingWeightKg)
        val done = ((current - profile.startingWeightKg) * dir).coerceIn(0.0, total)
        val reached = (profile.targetWeightKg - current) * dir <= 0
        return ShareJourney.line(day, done, total, lose, reached, share.showWeight)
    }

    /** Reps and exercises from the words, body areas from the recap's strength tags, and the week strip. */
    private suspend fun strength(
        entry: WorkoutEntryEntity,
        imported: List<WorkoutView>,
        voice: List<WorkoutEntryEntity>,
        zone: TimeZone
    ): StrengthCardDetail {
        val day = dateOf(entry.timestamp, zone)
        val monday = mondayOf(day)
        val lastWeek = voice.filter { it.workoutType == "Strength" && it.timestamp in (entry.timestamp - 7 * DAY)..entry.timestamp }
        val tags: Map<String, Pair<Set<BodyArea>, Int?>> = StrengthTags.load(userPrefs, (lastWeek + entry).distinctBy { StrengthTags.key(it) })
        val mine = tags[StrengthTags.key(entry)]
        // Health apps' strength workouts don't say what they worked, so only voice logs count here.
        val others = lastWeek.filter { StrengthTags.key(it) != StrengthTags.key(entry) }
            .flatMap { tags[StrengthTags.key(it)]?.first.orEmpty() }.toSet()
        val week = week(monday, imported, voice, strengthLogStarts(), zone)
        return StrengthCardDetail.build(
            said = entry.description,
            storedReps = entry.repsCount,
            minutes = mine?.second,
            todayAreas = mine?.first.orEmpty(),
            weekAreas = others,
            week = week,
            dayIndex = monday.daysUntil(day).coerceIn(0, 6)
        )
    }

    /** Sets the person added to this watch workout, as a strength card; null when there are none. */
    private suspend fun setsCard(
        card: ShareCard.Activity,
        workout: WorkoutView,
        imported: List<WorkoutView>,
        voice: List<WorkoutEntryEntity>,
        zone: TimeZone
    ): ShareCard.Activity? {
        val logs = log.getStrengthLogs()
        val mine = WorkoutSets.forWorkout(logs, workout.startTime) { it.workoutStart } ?: return null
        val exercises = StrengthLog.decode(mine.exercises).filter { it.reps > 0 }
        if (exercises.isEmpty()) return null
        val day = dateOf(workout.startTime, zone)
        val monday = mondayOf(day)
        val weekAreas = logs.filter { it.cloudId != mine.cloudId && it.workoutStart in (workout.startTime - 7 * DAY)..workout.startTime }
            .flatMap { l -> StrengthLog.decode(l.exercises).mapNotNull { it.area ?: StrengthCatalog.find(it.name)?.area } }
            .toSet()
        val detail = StrengthCardDetail.fromSets(
            exercises = exercises,
            weekAreas = weekAreas,
            week = week(monday, imported, voice, logs.filter { it.exercises.length > 2 }.map { it.workoutStart }, zone),
            dayIndex = monday.daysUntil(day).coerceIn(0, 6)
        )
        return ShareCards.withSets(card, exercises, detail)
    }

    /** A workout logged in the app with its exercises saved alongside (same start): its own sets card; null otherwise. */
    private suspend fun ownSetsCard(
        card: ShareCard.Activity,
        entry: WorkoutEntryEntity,
        imported: List<WorkoutView>,
        voice: List<WorkoutEntryEntity>,
        zone: TimeZone
    ): ShareCard.Activity? {
        val logs = log.getStrengthLogs()
        val mine = logs.firstOrNull { it.workoutStart == entry.timestamp && it.workoutEnd == it.workoutStart } ?: return null
        val exercises = StrengthLog.decode(mine.exercises).filter { it.reps > 0 || it.timed }
        if (exercises.isEmpty()) return null
        val day = dateOf(entry.timestamp, zone)
        val monday = mondayOf(day)
        val weekAreas = logs.filter { it.cloudId != mine.cloudId && it.workoutStart in (entry.timestamp - 7 * DAY)..entry.timestamp }
            .flatMap { l -> StrengthLog.decode(l.exercises).mapNotNull { it.area ?: StrengthCatalog.find(it.name)?.area } }
            .toSet()
        val detail = StrengthCardDetail.fromSets(
            exercises = exercises,
            weekAreas = weekAreas,
            week = week(monday, imported, voice, logs.filter { it.exercises.length > 2 }.map { it.workoutStart }, zone),
            dayIndex = monday.daysUntil(day).coerceIn(0, 6)
        )
        return ShareCards.withOwnSets(card, entry.description, exercises, detail)
    }

    private suspend fun strengthLogStarts(): List<Long> = safe("strength logs") { log.getStrengthLogs().filter { it.exercises.length > 2 }.map { it.workoutStart } }.orEmpty()

    /** Monday to Sunday: strength days (voice-logged, a health app's strength workout, or one with sets added), then cardio. */
    private fun week(
        monday: LocalDate,
        imported: List<WorkoutView>,
        voice: List<WorkoutEntryEntity>,
        setsStarts: List<Long>,
        zone: TimeZone
    ): List<WeekMark> {
        val withSets: (WorkoutView) -> Boolean = { w -> setsStarts.any { abs(it - w.startTime) <= WorkoutSets.SAME_START_MILLIS } }
        return (0..6).map { i ->
            val d = monday.plus(DatePeriod(days = i))
            val strengthDay = voice.any { it.workoutType == "Strength" && dateOf(it.timestamp, zone) == d } ||
                imported.any { (it.title == "Strength workout" || withSets(it)) && dateOf(it.startTime, zone) == d }
            val cardioDay = voice.any { it.workoutType != "Strength" && dateOf(it.timestamp, zone) == d } ||
                imported.any { it.title != "Strength workout" && dateOf(it.startTime, zone) == d && (it.title != "Walk" || it.minutes >= 30) }
            when {
                strengthDay -> WeekMark.STRENGTH
                cardioDay -> WeekMark.CARDIO
                else -> WeekMark.NONE
            }
        }
    }

    private suspend fun <T> safe(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "Couldn't read $what", e)
        null
    }

    private companion object {
        const val TAG = "WorkoutCardData"
        const val DAY = 86_400_000L
        const val LINES_VERSION = "v4"
    }
}
