package com.superfit.app.data

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.superfit.app.domain.SleepSpan
import java.time.Duration
import java.time.Period
import java.time.ZoneId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

/**
 * Past days and hours from Health Connect for the stats pages, read in buckets (a whole year of
 * days in one request per app). Like Today, each day's number comes from one app, a watch app
 * first ([HealthConnectManager.pickSource]), so a watch and a phone are never added together.
 */
class AndroidStatsHealth(private val manager: HealthConnectManager) : StatsHealth {

    override suspend fun daily(kind: StatsHealthKind, from: LocalDate, to: LocalDate): Map<LocalDate, Double>? {
        val client = manager.healthConnectClient?.takeIf { manager.isAvailable() } ?: return null
        val spec = spec(kind) ?: return null
        if (spec.permission !in client.permissionController.getGrantedPermissions()) return null
        val out = HashMap<LocalDate, Double>()
        // A year at a time keeps each request a sensible size.
        var start = from.toJavaLocalDate()
        val last = to.toJavaLocalDate()
        while (!start.isAfter(last)) {
            val end = minOf(start.plusDays(365), last)
            out.putAll(dailyChunk(client, spec, start, end))
            start = end.plusDays(1)
        }
        return out
    }

    private suspend fun dailyChunk(client: HealthConnectClient, spec: Spec<*>, from: java.time.LocalDate, to: java.time.LocalDate): Map<LocalDate, Double> {
        val range = TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
        val origins = client.aggregate(AggregateRequest(setOf(spec.metric), range)).dataOrigins
        if (origins.isEmpty()) return emptyMap()
        if (origins.size == 1) return byDay(client, spec, range, emptySet())
        // Several apps: each day's number from one of them, chosen the way Today chooses.
        val perApp = origins.map { origin -> origin.packageName to byDay(client, spec, range, setOf(origin)) }
        val days = perApp.flatMap { it.second.keys }.toSet()
        return days.mapNotNull { day ->
            HealthConnectManager.pickSource(perApp.map { (app, values) -> app to values[day] }) { it }?.let { day to it }
        }.toMap()
    }

    private suspend fun byDay(client: HealthConnectClient, spec: Spec<*>, range: TimeRangeFilter, origins: Set<DataOrigin>): Map<LocalDate, Double> =
        client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(spec.metric), range, Period.ofDays(1), origins))
            .mapNotNull { group -> spec.value(group.result)?.takeIf { it > 0 }?.let { group.startTime.toLocalDate().toKotlinLocalDate() to it } }
            .toMap()

    override suspend fun hourly(kind: StatsHealthKind, date: LocalDate): List<Double>? {
        val client = manager.healthConnectClient?.takeIf { manager.isAvailable() } ?: return null
        val spec = spec(kind) ?: return null
        if (spec.permission !in client.permissionController.getGrantedPermissions()) return null
        val zone = ZoneId.systemDefault()
        val day = date.toJavaLocalDate()
        val range = TimeRangeFilter.between(day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant())
        // The hours come from the same one app as the day's total.
        val origins = client.aggregate(AggregateRequest(setOf(spec.metric), range)).dataOrigins
        val origin = if (origins.size <= 1) {
            emptySet()
        } else {
            val totals = origins.map { o -> o.packageName to spec.value(client.aggregate(AggregateRequest(setOf(spec.metric), range, setOf(o)))) }
            val chosen = HealthConnectManager.pickSource(totals) { it }
            origins.firstOrNull { o -> totals.firstOrNull { it.first == o.packageName }?.second == chosen }?.let { setOf(it) } ?: emptySet()
        }
        val hours = DoubleArray(24)
        client.aggregateGroupByDuration(AggregateGroupByDurationRequest(setOf(spec.metric), range, Duration.ofHours(1), origin)).forEach { group ->
            val hour = group.startTime.atZone(zone).hour
            hours[hour] += spec.value(group.result) ?: 0.0
        }
        return hours.toList()
    }

    override suspend fun sleepSpans(from: LocalDate, to: LocalDate): List<SleepSpan>? {
        val client = manager.healthConnectClient?.takeIf { manager.isAvailable() } ?: return null
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) !in client.permissionController.getGrantedPermissions()) return null
        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(
            from.toJavaLocalDate().atStartOfDay(zone).toInstant(),
            to.toJavaLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        )
        val out = mutableListOf<SleepSpan>()
        var token: String? = null
        do {
            val response = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range, pageToken = token))
            out += response.records.map { SleepSpan(it.startTime.toEpochMilli(), it.endTime.toEpochMilli()) }
            token = response.pageToken
        } while (token != null && out.size < 20_000)
        return out
    }

    /** What to ask Health Connect for, and how to turn its answer into a plain number. */
    private class Spec<T : Any>(val metric: AggregateMetric<T>, val permission: String, val toDouble: (T) -> Double) {
        fun value(result: androidx.health.connect.client.aggregate.AggregationResult): Double? = result[metric]?.let(toDouble)
    }

    private fun spec(kind: StatsHealthKind): Spec<*>? = when (kind) {
        StatsHealthKind.STEPS -> Spec(StepsRecord.COUNT_TOTAL, HealthPermission.getReadPermission(StepsRecord::class)) { it.toDouble() }
        StatsHealthKind.DISTANCE_M -> Spec(DistanceRecord.DISTANCE_TOTAL, HealthPermission.getReadPermission(DistanceRecord::class)) { it.inMeters }
        StatsHealthKind.ACTIVE_KCAL -> Spec(
            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        ) { it.inKilocalories }
        // Health Connect has no exercise-minutes total; move time comes from workouts.
        StatsHealthKind.EXERCISE_MIN -> null
    }
}
