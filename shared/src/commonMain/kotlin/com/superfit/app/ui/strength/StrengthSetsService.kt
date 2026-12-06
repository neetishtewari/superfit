package com.superfit.app.ui.strength

import androidx.compose.runtime.staticCompositionLocalOf
import com.superfit.app.data.LogRepository
import com.superfit.app.data.StrengthLogEntity
import com.superfit.app.data.UsageEvents
import com.superfit.app.domain.Ai
import com.superfit.app.domain.LoggedExercise
import com.superfit.app.domain.PastStrength
import com.superfit.app.domain.ReadSets
import com.superfit.app.domain.StrengthCatalog
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.StrengthSetsReader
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

    companion object {
        fun history(logs: List<StrengthLogEntity>): List<PastStrength> =
            logs.map { PastStrength(it.workoutStart, StrengthLog.decode(it.exercises)) }.filter { it.exercises.isNotEmpty() }
    }
}

/** Null where sets can't be added (the row then shows no "Add your sets"). */
val LocalStrengthSets = staticCompositionLocalOf<StrengthSetsService?> { null }
