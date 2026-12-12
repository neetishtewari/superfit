package com.superfit.app.ui.strength

import androidx.compose.runtime.staticCompositionLocalOf
import com.superfit.app.data.LogRepository
import com.superfit.app.data.StrengthLogEntity
import com.superfit.app.data.UsageEvents
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.domain.Ai
import com.superfit.app.domain.LoggedExercise
import com.superfit.app.domain.PastStrength
import com.superfit.app.domain.ReadSets
import com.superfit.app.domain.StrengthCatalog
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.StrengthSetsReader
import com.superfit.app.domain.WorkoutParser
import kotlinx.coroutines.flow.Flow

/**
 * Sets, reps and weights for watch workouts, the same on Android and iPhone: the saved ones, the
 * AI reading typed or spoken words into exercises, and saving (backed up like meals).
 */
class StrengthSetsService(
    private val log: LogRepository,
    private val readWords: suspend (prompt: String, system: String) -> String = { p, s -> Ai.generate(p, s, isJson = true) }
) {
    val logs: Flow<List<StrengthLogEntity>> get() = log.strengthLogsFlow

    /** What the words say; null when the AI couldn't be reached. */
    suspend fun read(said: String, history: List<PastStrength>): ReadSets? {
        val known = (history.sortedByDescending { it.start }.flatMap { p -> p.exercises.map { it.name } } + StrengthCatalog.ALL.map { it.name })
            .distinctBy { StrengthCatalog.key(it) }
        val raw = runCatching { readWords(StrengthSetsReader.prompt(said, known), StrengthSetsReader.SYSTEM) }.getOrNull() ?: return null
        return StrengthSetsReader.parse(raw)
    }

    /** Saves the sets for the workout from [start] to [end]; an empty list removes them. [how]: typed, voice, repeat, picked. */
    suspend fun save(start: Long, end: Long, exercises: List<LoggedExercise>, how: String) {
        log.saveStrengthLog(start, end, exercises)
        if (StrengthLog.cleaned(exercises).isNotEmpty()) UsageEvents.strengthSetsSaved(how)
    }

    /**
     * Saves a gym workout logged without any tracker: the sets, plus a workout entry so it shows
     * with the day's workouts, in History and the recap. Saving again replaces the workout saved
     * with the same start; an empty list deletes it.
     */
    suspend fun saveStandalone(start: Long, exercises: List<LoggedExercise>, how: String) {
        val kept = StrengthLog.cleaned(exercises)
        val replacing = log.getAllWorkoutEntries().filter { it.timestamp == start && it.workoutType == "Strength" }
        replacing.forEach { log.deleteWorkoutEntry(it) }
        log.saveStrengthLog(start, start, kept)
        if (kept.isEmpty()) return
        val sets = StrengthLog.totalSets(kept)
        val bodyKg = log.getProfile()?.weightKg?.takeIf { it > 0 } ?: StrengthLog.DEFAULT_BODY_KG
        log.addWorkoutEntry(
            WorkoutEntryEntity(
                description = StrengthLog.title(kept),
                caloriesBurned = StrengthLog.estimateKcal(sets, bodyKg),
                workoutType = "Strength",
                setsCount = sets,
                repsCount = (StrengthLog.totalReps(kept).toDouble() / sets).toInt().coerceAtLeast(1),
                timestamp = start
            )
        )
        if (replacing.isEmpty()) UsageEvents.strengthSetsSaved("$how-no-watch")
    }

    /**
     * A workout typed for a past day ("30 min run"): read by the AI like the workout mic, saved at
     * [at]. Returns what was saved, or null when it wasn't a workout or the AI couldn't be reached.
     */
    suspend fun addTypedWorkout(text: String, at: Long): String? {
        val result = runCatching { WorkoutParser().parseWorkoutInput(text) }.getOrNull() ?: return null
        if (result.workoutText.equals("invalid", ignoreCase = true)) return null
        log.addWorkoutEntry(
            WorkoutEntryEntity(
                description = result.workoutText,
                caloriesBurned = result.caloriesBurned,
                workoutType = result.workoutType,
                setsCount = result.setsCount,
                repsCount = result.repsCount,
                timestamp = at,
                difficultyRating = "JUST_RIGHT"
            )
        )
        UsageEvents.workoutLogged()
        return result.workoutText
    }

    companion object {
        fun history(logs: List<StrengthLogEntity>): List<PastStrength> =
            logs.map { PastStrength(it.workoutStart, StrengthLog.decode(it.exercises)) }.filter { it.exercises.isNotEmpty() }
    }
}

/** Null where sets can't be added (the row then shows no "Add your sets"). */
val LocalStrengthSets = staticCompositionLocalOf<StrengthSetsService?> { null }
