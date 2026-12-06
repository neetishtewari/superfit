package com.superfit.app.data

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException

/**
 * Dev app check for richer strength cards: for each recent workout that isn't a walk, run or ride,
 * what does the recording app share with Health Connect? Segments (exercise + reps), laps, title,
 * notes, and active vs total calories. Reads only; nothing is saved.
 */
object StrengthCheck {
    data class Segment(val start: Instant, val end: Instant, val type: Int, val reps: Int)

    data class Row(
        val start: Instant,
        val end: Instant,
        val type: Int,
        val sourcePackage: String,
        val title: String?,
        val notes: String?,
        val segments: List<Segment>,
        val laps: Int,
        val totalKcal: Double?,
        val activeKcal: Double?,
        val totalRecords: Int?,
        val activeRecords: Int?
    )

    private val cardio = setOf(
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING
    )

    suspend fun run(client: HealthConnectClient, days: Long = 30, now: Instant = Instant.now()): Result<List<Row>> = try {
        val sessions = client.readRecords(
            ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(now.minus(Duration.ofDays(days)), now))
        ).records.filter { it.exerciseType !in cardio }.sortedByDescending { it.startTime }
        Result.success(
            sessions.map { s ->
                val range = TimeRangeFilter.between(s.startTime, s.endTime)
                val origin = setOf(DataOrigin(s.metadata.dataOrigin.packageName))
                Row(
                    start = s.startTime,
                    end = s.endTime,
                    type = s.exerciseType,
                    sourcePackage = s.metadata.dataOrigin.packageName,
                    title = s.title,
                    notes = s.notes,
                    segments = s.segments.map { Segment(it.startTime, it.endTime, it.segmentType, it.repetitions) },
                    laps = s.laps.size,
                    totalKcal = quietly {
                        client.aggregate(AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), range, origin))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories
                    },
                    activeKcal = quietly {
                        client.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), range, origin))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
                    },
                    totalRecords = quietly { client.readRecords(ReadRecordsRequest(TotalCaloriesBurnedRecord::class, range, origin)).records.size },
                    activeRecords = quietly { client.readRecords(ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, range, origin)).records.size }
                )
            }
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private inline fun <T> quietly(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Health Connect's number for the segment's exercise (see ExerciseSegment.EXERCISE_SEGMENT_TYPE_*). */
    fun segmentName(type: Int): String = "type $type"
}
