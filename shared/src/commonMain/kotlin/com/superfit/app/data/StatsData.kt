package com.superfit.app.data

import com.superfit.app.domain.ActivityFact
import com.superfit.app.domain.CoachPatternEngine
import com.superfit.app.domain.DietScoreEngine
import com.superfit.app.domain.MealTags
import com.superfit.app.domain.PhysiologyEngine
import com.superfit.app.domain.ScaleReading
import com.superfit.app.domain.SleepNight
import com.superfit.app.domain.SleepSpan
import com.superfit.app.domain.StatMetric
import com.superfit.app.domain.StatPage
import com.superfit.app.domain.StatRange
import com.superfit.app.domain.StatWindow
import com.superfit.app.domain.StatsEngine
import com.superfit.app.domain.WorkoutView
import com.superfit.app.ui.history.HistoryLog
import com.superfit.app.ui.history.ProgressLog
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** Numbers the phone's health app holds by the day or hour. */
enum class StatsHealthKind { STEPS, DISTANCE_M, ACTIVE_KCAL, EXERCISE_MIN }

/**
 * Past days from the phone's health app, for the stats pages: Health Connect on Android, Apple
 * Health on iPhone. Each answer is null when it couldn't be read, so the stats fall back to what
 * Superfit saved, never to zeros.
 */
interface StatsHealth {
    /** Day totals from [from] to [to], both included; only days with something recorded. */
    suspend fun daily(kind: StatsHealthKind, from: LocalDate, to: LocalDate): Map<LocalDate, Double>?

    /** The 24 hourly totals of [date]. */
    suspend fun hourly(kind: StatsHealthKind, date: LocalDate): List<Double>?

    /** Asleep stretches between the start of [from] and the end of [to]. */
    suspend fun sleepSpans(from: LocalDate, to: LocalDate): List<SleepSpan>?
}

/** Goals drawn as a dashed line on the charts; null where there's no goal. */
data class StatGoals(val steps: Int?, val kcal: Double?, val proteinG: Double?, val fibreG: Double?)

/** What Superfit itself keeps on the phone: meals, workouts, weigh-ins and the days it saved. */
class StatsLocal(
    val meals: List<NutritionEntryEntity>,
    val voiceWorkouts: List<WorkoutEntryEntity>,
    /** Workouts from other apps by the day they started. */
    val imported: Map<LocalDate, List<WorkoutView>>,
    val weighIns: List<Pair<LocalDate, Double>>,
    val scale: List<ScaleReading>,
    val savedActivity: List<ActivityTelemetryEntity>,
    val savedSleep: List<SleepTelemetryEntity>,
    val goals: StatGoals
) {
    companion object {
        /** Everything the stats need from Superfit's own records; null before sign-up is finished. */
        suspend fun load(
            log: LogRepository,
            prefs: Prefs,
            importedViews: suspend (bmr: Double) -> List<WorkoutView>,
            scale: List<ScaleReading>,
            zone: TimeZone
        ): StatsLocal? {
            val profile = log.getProfile() ?: return null
            val kcal = HistoryLog.calorieTarget(profile, prefs, emptyList(), emptyList())
            return StatsLocal(
                meals = log.getAllNutritionEntries(),
                voiceWorkouts = log.getAllWorkoutEntries(),
                imported = DayTotalsBuilder.byDate(importedViews(PhysiologyEngine.calculateBmr(profile)), zone),
                weighIns = ProgressLog.weighIns(log.getAllWeightEntries(), zone),
                scale = scale,
                savedActivity = log.getAllActivityTelemetry(),
                savedSleep = log.getAllSleepTelemetry(),
                goals = StatGoals(
                    steps = StepGoalStore.ownGoal(prefs) ?: StepGoalStore.load(prefs)?.goal,
                    kcal = kcal,
                    proteinG = PhysiologyEngine.proteinTargetG(profile),
                    fibreG = CoachPatternEngine.fibreTargetG(kcal)
                )
            )
        }
    }
}

/**
 * The stats pages' numbers: per-day values for every [StatMetric], read once and kept while
 * Progress is open, then handed to [StatsEngine]. Health app days are read two years at a time
 * and further back only when the person steps back that far.
 */
@OptIn(ExperimentalTime::class)
class StatsData(
    private val health: StatsHealth?,
    private val loadLocal: suspend () -> StatsLocal?,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val today: () -> LocalDate = { Now.today() },
    private val nowHour: () -> Int = { Now.hour() }
) {
    private val lock = Mutex()
    private var local: StatsLocal? = null
    private val days = HashMap<StatMetric, Map<LocalDate, Double>>()
    private val healthDays = HashMap<StatsHealthKind, MutableMap<LocalDate, Double>>()
    private var sleepFromHealth: MutableMap<LocalDate, Double>? = null
    private var healthFrom: LocalDate? = null
    private var loadedOn: LocalDate? = null

    /** Forget everything read, so the next look reads it again (after a meal is logged, say). */
    suspend fun clear() = lock.withLock {
        local = null
        days.clear()
        healthDays.clear()
        sleepFromHealth = null
        healthFrom = null
        loadedOn = null
    }

    suspend fun goals(): StatGoals? = lock.withLock { ensureLocal()?.goals }

    fun goal(goals: StatGoals?, metric: StatMetric): Double? = when (metric) {
        StatMetric.STEPS -> goals?.steps?.toDouble()
        StatMetric.EATEN -> goals?.kcal
        StatMetric.PROTEIN -> goals?.proteinG
        StatMetric.FIBRE -> goals?.fibreG
        else -> null
    }

    /** The pages that have anything in the last 12 months, in their usual order. */
    suspend fun pages(): List<StatPage> {
        val since = today().minus(DatePeriod(days = 365))
        return StatPage.entries.filter { page -> page.metrics.any { m -> daily(m, since).any { (d, v) -> d >= since && (v > 0 || m == StatMetric.MOVE) } } }
    }

    /** Whether [metric] has anything at all, so an empty card can be left off its page. */
    suspend fun hasData(metric: StatMetric): Boolean = daily(metric, today().minus(DatePeriod(days = 730))).values.any { it > 0 }

    /** The first day [metric] has a value, as far as has been read. */
    suspend fun earliest(metric: StatMetric): LocalDate? = daily(metric, today().minus(DatePeriod(days = 730))).keys.minOrNull()

    suspend fun window(metric: StatMetric, range: StatRange, offset: Int): StatWindow {
        val day = today()
        val from = when (range) {
            StatRange.DAY -> day.minus(DatePeriod(days = offset + 1))
            StatRange.WEEK, StatRange.MONTH -> day.minus(DatePeriod(days = range.days * (offset + 2)))
            StatRange.YEAR -> day.minus(DatePeriod(months = 12 * (offset + 2)))
        }
        val values = daily(metric, from)
        val hours = if (range == StatRange.DAY && metric.hasHours) hourly(metric, day.minus(DatePeriod(days = offset))) else null
        return StatsEngine.window(
            metric = metric,
            range = range,
            offset = offset,
            today = day,
            daily = values,
            hours = hours,
            firstDay = firstDay(metric, values),
            nowHour = nowHour()
        )
    }

    /** Last night's asleep stretches (the sleep that ended on [date]), for the Day view. */
    suspend fun night(date: LocalDate): List<SleepSpan>? {
        val spans = read { health?.sleepSpans(date.minus(DatePeriod(days = 1)), date) } ?: return null
        return SleepNight.sleepEnding(spans, date, zone())
    }

    private fun firstDay(metric: StatMetric, values: Map<LocalDate, Double>): LocalDate? = when (metric) {
        // Move time counts a day without a workout as 0 only from the first workout on.
        StatMetric.MOVE, StatMetric.WORKOUTS -> values.filterValues { it > 0 }.keys.minOrNull()
        else -> values.keys.minOrNull()
    }

    /** Every day of [metric] from at least [from] to today. */
    private suspend fun daily(metric: StatMetric, from: LocalDate): Map<LocalDate, Double> = lock.withLock {
        val day = today()
        if (loadedOn != day) {
            days.clear()
            healthDays.clear()
            sleepFromHealth = null
            healthFrom = null
            local = null
            loadedOn = day
        }
        val l = ensureLocal() ?: return@withLock emptyMap()
        if (metric.fromHealth && ensureHealth(from, day)) {
            // More health app days came in: work these numbers out again.
            days.keys.removeAll { it.fromHealth }
        }
        days.getOrPut(metric) { build(metric, l) }
    }

    private val StatMetric.fromHealth: Boolean
        get() = this in setOf(StatMetric.STEPS, StatMetric.DISTANCE, StatMetric.ACTIVE, StatMetric.SLEEP, StatMetric.MOVE)

    private suspend fun ensureLocal(): StatsLocal? = local ?: loadLocal()?.also { local = it }

    /** Reads health app days back to [from], in whole years, adding to what was read before. */
    private suspend fun ensureHealth(from: LocalDate, day: LocalDate): Boolean {
        val h = health ?: return false
        val loaded = healthFrom
        if (loaded != null && loaded <= from) return false
        val end = loaded?.minus(DatePeriod(days = 1)) ?: day
        val start = minOf(from, end.minus(DatePeriod(days = if (loaded == null) 730 else 365)))
        for (kind in StatsHealthKind.entries) {
            val got = read { h.daily(kind, start, end) } ?: continue
            healthDays.getOrPut(kind) { HashMap() }.putAll(got)
        }
        read { h.sleepSpans(start.minus(DatePeriod(days = 1)), end) }?.let { spans ->
            val nights = SleepNight.byDay(spans, zone()).filterKeys { it in start..end }.mapValues { it.value / 3600.0 }
            (sleepFromHealth ?: HashMap<LocalDate, Double>().also { sleepFromHealth = it }).putAll(nights)
        }
        healthFrom = start
        return true
    }

    private fun build(metric: StatMetric, l: StatsLocal): Map<LocalDate, Double> {
        val tz = zone()
        fun dateOf(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz).date
        val meals by lazy { l.meals.groupBy { dateOf(it.timestamp) } }
        fun food(f: (NutritionEntryEntity) -> Double) = meals.mapValues { (_, list) -> list.sumOf(f) }
        return when (metric) {
            StatMetric.STEPS -> saved(l.savedActivity.associate { it.date to it.steps.toDouble() }) + healthDays[StatsHealthKind.STEPS].orEmpty()
            StatMetric.DISTANCE -> healthDays[StatsHealthKind.DISTANCE_M].orEmpty().mapValues { it.value / 1000.0 }
            StatMetric.ACTIVE -> saved(l.savedActivity.associate { it.date to it.activeCalories }) + healthDays[StatsHealthKind.ACTIVE_KCAL].orEmpty()
            StatMetric.SLEEP -> saved(l.savedSleep.associate { it.date to it.sleepDurationSeconds / 3600.0 }) + sleepFromHealth.orEmpty()
            StatMetric.EATEN -> food { it.calories }
            StatMetric.PROTEIN -> food { it.proteinG }
            StatMetric.CARBS -> food { it.carbsG }
            StatMetric.FAT -> food { it.fatG }
            StatMetric.FIBRE -> food { MealTags.of(it).fiberG }
            StatMetric.MOVE -> {
                // The larger of workouts and the phone's own exercise minutes, as on Today.
                val workouts = l.imported.mapValues { (_, list) -> list.sumOf { ActivityFact.of(it, tz).minutes }.toDouble() }
                val exercise = healthDays[StatsHealthKind.EXERCISE_MIN].orEmpty()
                (workouts.keys + exercise.keys).associateWith { maxOf(workouts[it] ?: 0.0, exercise[it] ?: 0.0) }.filterValues { it > 0 }
            }
            StatMetric.WORKOUTS -> {
                val voice = l.voiceWorkouts.groupBy { dateOf(it.timestamp) }.mapValues { it.value.size }
                (voice.keys + l.imported.keys).associateWith { ((voice[it] ?: 0) + (l.imported[it]?.size ?: 0)).toDouble() }.filterValues { it > 0 }
            }
            StatMetric.WEIGHT -> l.weighIns.toMap()
            StatMetric.BODY_FAT -> l.scale.filter { it.bodyFatPct != null }.sortedBy { it.timeMs }
                .associate { dateOf(it.timeMs) to it.bodyFatPct!! }
            StatMetric.DIET_QUALITY -> dietQuality(l, meals)
        }
    }

    /** Saved days by date, skipping zeros (a day saved before any steps came in). */
    private fun saved(byDate: Map<String, Double>): Map<LocalDate, Double> =
        byDate.mapNotNull { (d, v) -> runCatching { LocalDate.parse(d) }.getOrNull()?.takeIf { v > 0 }?.let { it to v } }.toMap()

    /** Each day's Diet Quality: the 7-day score as Insights showed it that day. */
    private fun dietQuality(l: StatsLocal, meals: Map<LocalDate, List<NutritionEntryEntity>>): Map<LocalDate, Double> {
        val first = meals.keys.minOrNull() ?: return emptyMap()
        val protein = l.goals.proteinG ?: return emptyMap()
        val kcal = l.goals.kcal ?: return emptyMap()
        val out = HashMap<LocalDate, Double>()
        var d = first
        val last = today()
        while (d <= last) {
            val week = (0..6).flatMap { meals[d.minus(DatePeriod(days = it))].orEmpty() }
            if (week.isNotEmpty()) {
                DietScoreEngine.score(week, d, protein, kcal, zone())?.let { out[d] = it.score.toDouble() }
            }
            d = d.plus(DatePeriod(days = 1))
        }
        return out
    }

    private suspend fun hourly(metric: StatMetric, date: LocalDate): List<Double>? {
        val tz = zone()
        fun hourOf(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz)
        val l = lock.withLock { ensureLocal() } ?: return null
        fun byHour(items: List<Pair<Int, Double>>): List<Double> = List(24) { h -> items.filter { it.first == h }.sumOf { it.second } }
        val meals = l.meals.map { hourOf(it.timestamp) to it }.filter { it.first.date == date }.map { it.first.hour to it.second }
        return when (metric) {
            StatMetric.STEPS -> read { health?.hourly(StatsHealthKind.STEPS, date) }
            StatMetric.DISTANCE -> read { health?.hourly(StatsHealthKind.DISTANCE_M, date) }?.map { it / 1000.0 }
            StatMetric.ACTIVE -> read { health?.hourly(StatsHealthKind.ACTIVE_KCAL, date) }
            StatMetric.EATEN -> byHour(meals.map { it.first to it.second.calories })
            StatMetric.PROTEIN -> byHour(meals.map { it.first to it.second.proteinG })
            StatMetric.CARBS -> byHour(meals.map { it.first to it.second.carbsG })
            StatMetric.FAT -> byHour(meals.map { it.first to it.second.fatG })
            StatMetric.FIBRE -> byHour(meals.map { it.first to MealTags.of(it.second).fiberG })
            StatMetric.MOVE -> byHour(
                l.imported[date].orEmpty().map { hourOf(it.startTime).hour to ActivityFact.of(it, tz).minutes.toDouble() }
            )
            StatMetric.WORKOUTS -> byHour(
                l.imported[date].orEmpty().map { hourOf(it.startTime).hour to 1.0 } +
                    l.voiceWorkouts.map { hourOf(it.timestamp) }.filter { it.date == date }.map { it.hour to 1.0 }
            )
            else -> null
        }
    }

    private suspend fun <T> read(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        com.superfit.app.domain.AppLog.w("StatsData", "Reading the health app failed", e)
        null
    }
}
