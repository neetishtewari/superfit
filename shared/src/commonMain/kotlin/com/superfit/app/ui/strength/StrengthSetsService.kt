package com.superfit.app.ui.strength

import androidx.compose.runtime.staticCompositionLocalOf
import com.superfit.app.data.LogRepository
import com.superfit.app.data.Now
import com.superfit.app.data.SavedWorkoutEntity
import com.superfit.app.data.StrengthLogEntity
import com.superfit.app.data.UsageEvents
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.domain.Ai
import com.superfit.app.domain.AppLog
import com.superfit.app.domain.Felt
import com.superfit.app.domain.LoggedExercise
import com.superfit.app.domain.PastStrength
import com.superfit.app.domain.QuickLog
import com.superfit.app.domain.ReadSets
import com.superfit.app.domain.StrengthCatalog
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.StrengthSetsReader
import com.superfit.app.domain.WorkoutKind
import com.superfit.app.domain.WorkoutParser
import com.superfit.app.domain.WorkoutPlans
import kotlin.math.abs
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

    val savedWorkouts: Flow<List<SavedWorkoutEntity>> get() = log.savedWorkoutsFlow

    /**
     * Saves what was done in the watch workout from [start] to [end], with its [kind] and [name]
     * when the person said them; an empty list removes it. [how]: typed, voice, repeat, picked.
     */
    suspend fun save(start: Long, end: Long, exercises: List<LoggedExercise>, how: String, kind: WorkoutKind? = null, name: String = "") {
        // A name alone is kept: the watch workout is shown under that name, with or without sets.
        log.saveStrengthLog(start, end, exercises, kind = kind?.key.orEmpty(), name = name.trim(), keepEmpty = name.isNotBlank())
        if (StrengthLog.cleaned(exercises).isNotEmpty()) UsageEvents.strengthSetsSaved(how)
    }

    /** A gym workout without any tracker, as before: Strength, named after its exercises. */
    suspend fun saveStandalone(start: Long, exercises: List<LoggedExercise>, how: String) =
        logWorkout(start, exercises, how, WorkoutKind.STRENGTH, "")

    /**
     * Saves a workout logged without any tracker: the exercises, plus a workout entry so it shows
     * with the day's workouts, in History and the recap, with rough calories. Saving again replaces
     * the workout saved with the same start; an empty list deletes it.
     */
    suspend fun logWorkout(start: Long, exercises: List<LoggedExercise>, how: String, kind: WorkoutKind, name: String) {
        val kept = StrengthLog.cleaned(exercises)
        val types = WorkoutKind.entries.map { it.entryType }.toSet()
        val description = name.trim().ifBlank { StrengthLog.title(kept) }
        val all = log.getAllWorkoutEntries()
        val replacing = all.filter { it.timestamp == start && it.workoutType in types }
        replacing.forEach { log.deleteWorkoutEntry(it) }
        // The same workout tapped again within two minutes is one workout, not two.
        if (kept.isNotEmpty() && all.any { it.timestamp != start && it.description == description && abs(it.timestamp - start) < DOUBLE_TAP_MS }) {
            AppLog.d("SuperfitWorkouts", "$description already logged moments ago")
            return
        }
        AppLog.d("SuperfitWorkouts", "logging $description at $start, ${kept.size} of ${exercises.size} exercises kept")
        log.saveStrengthLog(start, start, kept, kind = kind.key, name = name.trim())
        if (kept.isEmpty()) return
        val sets = StrengthLog.totalSets(kept)
        val bodyKg = log.getProfile()?.weightKg?.takeIf { it > 0 } ?: StrengthLog.DEFAULT_BODY_KG
        log.addWorkoutEntry(
            WorkoutEntryEntity(
                description = description,
                caloriesBurned = StrengthLog.estimateKcal(kept, bodyKg),
                workoutType = kind.entryType,
                setsCount = sets,
                repsCount = if (sets > 0) (StrengthLog.totalReps(kept).toDouble() / sets).toInt().coerceAtLeast(1) else 0,
                timestamp = start
            )
        )
        if (replacing.isEmpty()) UsageEvents.strengthSetsSaved("$how-no-watch")
    }

    /**
     * "Just log it" for people building the habit: a [kind], [minutes] and [effort], no exercises.
     * Rough calories from METs; tapping twice within two minutes logs it once.
     */
    suspend fun logQuick(start: Long, kind: WorkoutKind, minutes: Int, effort: Felt, activity: String? = null, km: Double? = null) {
        val description = QuickLog.description(kind, minutes, activity, km)
        if (log.getAllWorkoutEntries().any { it.description == description && abs(it.timestamp - start) < DOUBLE_TAP_MS }) return
        val bodyKg = log.getProfile()?.weightKg?.takeIf { it > 0 } ?: StrengthLog.DEFAULT_BODY_KG
        log.addWorkoutEntry(
            WorkoutEntryEntity(
                description = description,
                caloriesBurned = QuickLog.kcal(kind, effort, minutes, bodyKg, activity),
                workoutType = kind.entryType,
                setsCount = 0,
                repsCount = 0,
                timestamp = start,
                difficultyRating = effort.rating
            )
        )
        UsageEvents.workoutLogged("quick")
    }

    /**
     * The simplest log: what they typed or said ("walk", "badminton"), the minutes and how it felt.
     * The kind and rough calories come from the words; tapping twice within two minutes logs it once.
     */
    suspend fun logTyped(start: Long, what: String, minutes: Int, felt: Felt) {
        val description = "$minutes min ${what.trim().replaceFirstChar { it.lowercase() }}"
        if (log.getAllWorkoutEntries().any { it.description == description && abs(it.timestamp - start) < DOUBLE_TAP_MS }) return
        val bodyKg = log.getProfile()?.weightKg?.takeIf { it > 0 } ?: StrengthLog.DEFAULT_BODY_KG
        log.addWorkoutEntry(
            WorkoutEntryEntity(
                description = description,
                caloriesBurned = QuickLog.kcal(what, felt, minutes, bodyKg),
                workoutType = QuickLog.kindOf(what).entryType,
                setsCount = 0,
                repsCount = 0,
                timestamp = start,
                difficultyRating = felt.rating
            )
        )
        UsageEvents.workoutLogged("typed")
    }

    /** Names to suggest while typing: the person's saved workouts, then what they logged before, newest first. */
    suspend fun suggestionNames(now: Long): List<String> {
        val saved = log.getSavedWorkouts().map { it.name }
        val past = log.getAllWorkoutEntries().filter { it.timestamp in (now - 90L * DAY_MS)..now }
            .sortedByDescending { it.timestamp }
            .map { QuickLog.read(it.description).what.replaceFirstChar { c -> c.uppercase() } }
        return (saved + past).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    }

    /** A workout the person logged before, offered again as one tap ("Do it again"). */
    data class Repeat(val entry: WorkoutEntryEntity, val exercises: List<LoggedExercise>, val kind: WorkoutKind) {
        val title: String get() = entry.description.replaceFirstChar { it.uppercase() }
    }

    /** Up to [max] different workouts logged by hand in the last 60 days, newest first. */
    suspend fun repeats(now: Long, max: Int = 3): List<Repeat> {
        val own = log.getStrengthLogs().filter { it.workoutStart == it.workoutEnd }.associateBy { it.workoutStart }
        return log.getAllWorkoutEntries()
            .filter { it.timestamp in (now - 60L * DAY_MS)..now && it.description.isNotBlank() }
            .sortedByDescending { it.timestamp }
            .distinctBy { it.description.trim().lowercase() }
            .take(max)
            .map { e ->
                val l = own[e.timestamp]
                Repeat(e, l?.let { StrengthLog.decode(it.exercises) }.orEmpty(), WorkoutKind.of(l?.kind) ?: WorkoutKind.ofEntryType(e.workoutType))
            }
    }

    /** Logs [r] again at [at], exactly as it was. */
    suspend fun repeat(r: Repeat, at: Long) {
        if (r.exercises.isNotEmpty()) {
            logWorkout(at, r.exercises, "repeat", r.kind, r.entry.description)
            return
        }
        if (log.getAllWorkoutEntries().any { it.description == r.entry.description && abs(it.timestamp - at) < DOUBLE_TAP_MS }) return
        log.addWorkoutEntry(r.entry.copy(id = 0, cloudId = com.superfit.app.data.CloudIds.newId(), timestamp = at))
        UsageEvents.workoutLogged("repeat")
    }

    /** Saves a workout under the person's own name; [id] given = renames or changes that one. Returns its id. */
    suspend fun saveMyWorkout(id: String?, name: String, kind: WorkoutKind, exercises: List<LoggedExercise>): String {
        val entity = SavedWorkoutEntity(
            cloudId = id ?: com.superfit.app.data.CloudIds.newId(),
            name = name.trim(),
            kind = kind.key,
            exercises = StrengthLog.encode(StrengthLog.cleaned(exercises)),
            updatedAt = Now.millis()
        )
        log.saveSavedWorkout(entity)
        if (id == null) UsageEvents.workoutSaved(kind.key)
        return entity.cloudId
    }

    suspend fun deleteMyWorkout(id: String) = log.deleteSavedWorkout(id)

    /** True for people who said they are mostly sitting, who get the short starter workouts first. */
    suspend fun mostlySitting(): Boolean = (log.getProfile()?.activityMultiplier ?: 1.375) < 1.3

    /**
     * "Say the name to log it": when [said] is the name of one of the person's saved workouts, logs
     * it at [at] as it was saved (with Undo by [undoLogged]) and returns its name. Null otherwise,
     * so the words are read as a normal workout.
     */
    suspend fun logByName(said: String, at: Long): String? {
        val saved = log.getSavedWorkouts()
        val match = WorkoutPlans.named(said, saved) { it.name } ?: return null
        val kind = WorkoutKind.of(match.kind) ?: WorkoutKind.STRENGTH
        logWorkout(at, StrengthLog.decode(match.exercises), "said-name", kind, match.name)
        // The saved workout moves to the top of My workouts.
        log.saveSavedWorkout(match.copy(updatedAt = Now.millis()))
        return match.name
    }

    /** Whether a workout is saved at [at] (or the same one moments before), to confirm a log really landed. */
    suspend fun hasWorkoutAt(at: Long): Boolean = log.getAllWorkoutEntries().any { abs(it.timestamp - at) < DOUBLE_TAP_MS }

    /** Takes back a workout logged at [at] (the Undo after saying its name). */
    suspend fun undoLogged(at: Long) = logWorkout(at, emptyList(), "undo", WorkoutKind.STRENGTH, "")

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
        const val DOUBLE_TAP_MS = 2 * 60 * 1000L
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        fun history(logs: List<StrengthLogEntity>): List<PastStrength> =
            logs.map { PastStrength(it.workoutStart, StrengthLog.decode(it.exercises)) }.filter { it.exercises.isNotEmpty() }

        /** The kinds logged in the last 30 days before [now], for putting Sport or Stretch & yoga up front. */
        fun recentKinds(logs: List<StrengthLogEntity>, now: Long): List<WorkoutKind> =
            logs.filter { it.workoutStart > now - 30L * 24 * 60 * 60 * 1000 }.mapNotNull { WorkoutKind.of(it.kind) }
    }
}

/** Null where sets can't be added (the row then shows no "Add your sets"). */
val LocalStrengthSets = staticCompositionLocalOf<StrengthSetsService?> { null }
