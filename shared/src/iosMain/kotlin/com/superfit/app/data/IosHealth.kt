package com.superfit.app.data

import com.superfit.app.domain.AppleWorkoutTypes
import com.superfit.app.domain.BodyValue
import com.superfit.app.domain.DayDistance
import com.superfit.app.domain.HeartSample
import com.superfit.app.domain.ScaleReading
import com.superfit.app.domain.SleepNight
import com.superfit.app.domain.SleepSpan
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/**
 * Apple Health, read by the iPhone's Swift code (HealthKit, HealthKitBridge.swift). Swift only
 * answers plain questions over a time range in epoch milliseconds; which days, how sleep becomes a
 * night and what gets saved is decided in shared code. Each answer comes back once, on the main
 * thread, as a value or an error's description.
 */
interface IosHealth {
    fun isAvailable(): Boolean

    /** Shows Apple's access sheet for steps, active energy, walking distance and sleep (read only). */
    fun requestAccess(done: (String?) -> Unit)

    /** [kind] is "steps", "activeKcal", "distanceM" or "exerciseMin". The total, or null when Apple Health has none. */
    fun sum(kind: String, startMs: Long, endMs: Long, done: (Double?, String?) -> Unit)

    /**
     * [kind] as for [sum], added up by the day (or by the hour when [hourly]) from [startMs] to
     * [endMs], as bucket start, total, bucket start, total… for buckets that have something.
     */
    fun sums(kind: String, startMs: Long, endMs: Long, hourly: Boolean, done: (List<Double>?, String?) -> Unit)

    /** Asleep stretches as start, end, start, end… (in bed when nothing says asleep). */
    fun sleepSpans(startMs: Long, endMs: Long, done: (List<Long>?, String?) -> Unit)

    /** Workouts that started between two times, from every app and watch, newest first. */
    fun workouts(startMs: Long, endMs: Long, done: (List<IosWorkout>?, String?) -> Unit)

    /** [kind] is "weightKg", "bodyFatPct" (0 to 100), "leanKg" or "heightCm": every sample since [sinceMs]. */
    fun bodySamples(kind: String, sinceMs: Long, done: (List<IosBodySample>?, String?) -> Unit)

    /**
     * Heart-rate readings between two times as time, bpm, time, bpm…, for a workout's share card.
     * Only [sourceId]'s readings when it saved any (the watch or app that recorded the workout),
     * else every reading in that time. Read when the card opens and never stored.
     */
    fun heartRate(startMs: Long, endMs: Long, sourceId: String, done: (List<Long>?, String?) -> Unit)
}

/** One weigh-in or body measurement as Apple Health holds it, with the name of the app or scale that saved it. */
class IosBodySample(val id: String, val timeMs: Long, val value: Double, val sourceName: String)

/**
 * One Apple Health workout as Swift reads it. [appleType] is HKWorkoutActivityType's raw value;
 * [indoor] is true for indoor runs, rides and rows and for pool swims. [movingMs] is the time
 * spent moving when the app paused (Strava's moving time). Values Apple Health doesn't have are 0.
 */
class IosWorkout(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val appleType: Long,
    val indoor: Boolean,
    val startMs: Long,
    val endMs: Long,
    val distanceMeters: Double,
    val activeKcal: Double,
    val avgHeartRate: Double,
    val movingMs: Long
)

class IosHealthException(message: String) : Exception(message)

/** Shared code's view of Apple Health ([HealthSource]) on top of the Swift reader. */
@OptIn(ExperimentalTime::class)
class IosHealthSource(private val ios: IosHealth, private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() }) : HealthSource {
    override fun isAvailable(): Boolean = ios.isAvailable()

    /** The same Apple Health, read in day and hour buckets for the stats pages. */
    val stats: StatsHealth get() = IosStatsHealth(ios, zone)

    override suspend fun requestAccess(): Boolean = suspendCancellableCoroutine { c ->
        ios.requestAccess { error -> if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(true) }
    }

    override suspend fun readActivity(date: LocalDate): ActivityTelemetryEntity? {
        val (start, end) = range(date)
        // A failed steps read gives nothing to save, so a saved day keeps its count.
        val steps = sum("steps", start, end) ?: return null
        val kcal = sum("activeKcal", start, end) ?: 0.0
        return ActivityTelemetryEntity(date = date.toString(), steps = steps.toInt(), activeCalories = kcal)
    }

    override suspend fun readDistanceMeters(date: LocalDate): Double? {
        val (start, end) = range(date)
        val day = sum("distanceM", start, end)
        // Strava and similar apps save a run's GPS distance only on the workout, so the day's
        // readings (the phone's step-based guess) come up short; see DayDistance.
        val workouts = try {
            readIosWorkouts(start, end)?.let { list -> DayDistance.footWorkouts(list.map { AppleWorkouts.row(it, 0.0) }) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        if (workouts.isEmpty()) return day
        val inWorkout = workouts.map { w -> w to (sum("distanceM", w.startTime, minOf(w.endTime, end)) ?: 0.0) }
        return DayDistance.total(day ?: 0.0, inWorkout)
    }

    override suspend fun readExerciseMinutes(date: LocalDate): Double? {
        val (start, end) = range(date)
        return sum("exerciseMin", start, end)
    }

    override suspend fun readSleep(date: LocalDate): SleepTelemetryEntity? {
        // From the start of the day before, so a night that began before midnight is all there.
        val start = date.minus(DatePeriod(days = 1)).atStartOfDayIn(zone()).toEpochMilliseconds()
        val end = range(date).second
        val flat = suspendCancellableCoroutine<List<Long>?> { c ->
            ios.sleepSpans(start, end) { spans, error ->
                if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(spans)
            }
        } ?: return null
        val spans = flat.chunked(2).filter { it.size == 2 }.map { SleepSpan(it[0], it[1]) }
        return SleepNight.summarise(spans, date, zone())
    }

    override suspend fun readWorkouts(fromMs: Long, toMs: Long, bmr: Double): List<HealthWorkout>? {
        val workouts = readIosWorkouts(fromMs, toMs) ?: return null
        return workouts.map { HealthWorkout(AppleWorkouts.row(it, bmr), it.sourceName) }
    }

    override suspend fun readBody(sinceMs: Long): BodySamples? {
        val weights = samples("weightKg", sinceMs) ?: return null
        // Body fat and lean mass only add detail; a refused read leaves them out.
        val fat = runCatching { samples("bodyFatPct", sinceMs) }.getOrNull().orEmpty()
        val lean = runCatching { samples("leanKg", sinceMs) }.getOrNull().orEmpty()
        return BodySamples(
            weights = weights.map { ScaleReading(id = it.id, timeMs = it.timeMs, weightKg = it.value, source = it.sourceName) },
            bodyFat = fat.map { BodyValue(it.timeMs, it.sourceName, it.value) },
            lean = lean.map { BodyValue(it.timeMs, it.sourceName, it.value) }
        )
    }

    /** A workout's heart-rate readings for its share card; throws when Apple Health can't be read. */
    suspend fun heartRate(sourceId: String, startMs: Long, endMs: Long): List<HeartSample>? =
        suspendCancellableCoroutine<List<Long>?> { c ->
            ios.heartRate(startMs, endMs, sourceId) { list, error ->
                if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(list)
            }
        }?.chunked(2)?.filter { it.size == 2 }?.map { HeartSample(it[0], it[1].toInt()) }

    /** The newest [kind] sample's value ("heightCm" or "weightKg"), for sign-up; null when there's none. */
    suspend fun latest(kind: String): Double? = samples(kind, 0L)?.maxByOrNull { it.timeMs }?.value

    private suspend fun samples(kind: String, sinceMs: Long): List<IosBodySample>? = suspendCancellableCoroutine { c ->
        ios.bodySamples(kind, sinceMs) { list, error ->
            if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(list)
        }
    }

    private suspend fun readIosWorkouts(fromMs: Long, toMs: Long): List<IosWorkout>? = suspendCancellableCoroutine { c ->
        ios.workouts(fromMs, toMs) { list, error ->
            if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(list)
        }
    }

    private suspend fun sum(kind: String, start: Long, end: Long): Double? = suspendCancellableCoroutine { c ->
        ios.sum(kind, start, end) { value, error ->
            if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(value)
        }
    }

    private fun range(date: LocalDate): Pair<Long, Long> =
        date.atStartOfDayIn(zone()).toEpochMilliseconds() to date.plus(DatePeriod(days = 1)).atStartOfDayIn(zone()).toEpochMilliseconds()
}

/** Apple Health workouts in the shape Android's Health Connect import saves. */
object AppleWorkouts {
    private const val DAY_MS = 24.0 * 3600 * 1000

    fun row(w: IosWorkout, bmr: Double): ImportedWorkoutEntity {
        // Shared code takes total calories and removes the resting part (BMR over the workout's
        // length) itself; Apple Health gives active calories, so that same part is added first and
        // the exercise calories shown are exactly what the watch or app recorded.
        val resting = bmr * (w.endMs - w.startMs) / DAY_MS
        return ImportedWorkoutEntity(
            id = w.id,
            sourcePackage = w.sourceId,
            exerciseType = AppleWorkoutTypes.exerciseType(w.appleType, w.indoor),
            startTime = w.startMs,
            endTime = w.endMs,
            distanceMeters = w.distanceMeters.takeIf { it > 0 },
            totalKcal = w.activeKcal.takeIf { it > 0 }?.plus(resting),
            avgHeartRate = w.avgHeartRate.takeIf { it > 0 }?.let { kotlin.math.round(it).toLong() },
            detailsRead = true,
            movingMillis = w.movingMs.takeIf { it > 0 && it < w.endMs - w.startMs }
        )
    }
}

/** Apple Health's past days and hours for the stats pages, read in day or hour buckets. */
@OptIn(ExperimentalTime::class)
class IosStatsHealth(private val ios: IosHealth, private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() }) : StatsHealth {
    override suspend fun daily(kind: StatsHealthKind, from: LocalDate, to: LocalDate): Map<LocalDate, Double>? {
        val name = name(kind)
        val tz = zone()
        val flat = sums(name, from.atStartOfDayIn(tz).toEpochMilliseconds(), to.plus(DatePeriod(days = 1)).atStartOfDayIn(tz).toEpochMilliseconds(), false)
            ?: return null
        return flat.chunked(2).filter { it.size == 2 && it[1] > 0 }
            .associate { kotlin.time.Instant.fromEpochMilliseconds(it[0].toLong()).toLocalDateTime(tz).date to it[1] }
    }

    override suspend fun hourly(kind: StatsHealthKind, date: LocalDate): List<Double>? {
        val name = name(kind)
        val tz = zone()
        val flat = sums(name, date.atStartOfDayIn(tz).toEpochMilliseconds(), date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz).toEpochMilliseconds(), true)
            ?: return null
        val hours = DoubleArray(24)
        flat.chunked(2).filter { it.size == 2 }.forEach {
            val t = kotlin.time.Instant.fromEpochMilliseconds(it[0].toLong()).toLocalDateTime(tz)
            if (t.date == date) hours[t.hour] += it[1]
        }
        return hours.toList()
    }

    override suspend fun sleepSpans(from: LocalDate, to: LocalDate): List<SleepSpan>? {
        val tz = zone()
        val flat = suspendCancellableCoroutine<List<Long>?> { c ->
            ios.sleepSpans(from.atStartOfDayIn(tz).toEpochMilliseconds(), to.plus(DatePeriod(days = 1)).atStartOfDayIn(tz).toEpochMilliseconds()) { spans, error ->
                if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(spans)
            }
        } ?: return null
        return flat.chunked(2).filter { it.size == 2 }.map { SleepSpan(it[0], it[1]) }
    }

    private suspend fun sums(kind: String, start: Long, end: Long, hourly: Boolean): List<Double>? = suspendCancellableCoroutine { c ->
        ios.sums(kind, start, end, hourly) { values, error ->
            if (error != null) c.resumeWithException(IosHealthException(error)) else c.resume(values)
        }
    }

    private fun name(kind: StatsHealthKind): String = when (kind) {
        StatsHealthKind.STEPS -> "steps"
        StatsHealthKind.DISTANCE_M -> "distanceM"
        StatsHealthKind.ACTIVE_KCAL -> "activeKcal"
        StatsHealthKind.EXERCISE_MIN -> "exerciseMin"
    }
}
