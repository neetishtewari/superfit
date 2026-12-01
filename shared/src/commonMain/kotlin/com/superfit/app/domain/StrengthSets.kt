package com.superfit.app.domain

import com.superfit.app.json.JSONObject

/** What the AI read from the words: body areas named, and any exercises with their sets. */
data class ReadSets(val areas: Set<BodyArea>, val exercises: List<LoggedExercise>, val sameAsLast: Boolean = false)

/**
 * Reads typed or spoken words ("upper body, curls 3x12 with two 7 kg dumbbells") into exercises,
 * sets and weights. The AI only reads the words; the list of exercises to pick from is the
 * person's own and the standard catalog, never the AI's.
 */
object StrengthSetsReader {

    val SYSTEM = """
        You read what someone did at the gym, typed or spoken (it may be speech-to-text with small
        mistakes, Hinglish, or numbers as words), into exercises with sets, reps and weights.
        Return only JSON: {"areas":[...], "sameAsLast":false, "exercises":[{"name":"...", "area":"...",
        "kind":"...", "kg":0, "band":"", "sets":[12,12,10]}]}
        - areas: any of "upper", "lower", "core", "full" the person named ("upper body", "legs" = lower,
          "abs" = core, "full body" = full). Empty when none named.
        - sameAsLast: true only when they say it was the same as last time.
        - exercises: only exercises they actually named. Never add any they didn't say.
          name: use the exact name from KNOWN NAMES when it is the same exercise, else a short plain
          name in title case ("Dumbbell curl").
          area: "upper", "lower", "core" or "full".
          sets: reps of each set. "3x12" or "3 sets of 12" = [12,12,12]. "12, 10, 8" = [12,10,8].
          If only a total is said ("50 push-ups"), one set with that number. If no reps are said, [].
          kind: "pair" for two dumbbells or kettlebells ("two 7 kg dumbbells", "7 kg each hand"),
          "total" for a bar, machine or a single weight ("40 kg bench"), "body" for no weight,
          "band" for a resistance band.
          kg: the number of kilograms (each one for "pair"). Pounds: convert to kg. 0 when none.
          band: "light", "medium" or "heavy" for a band, else "".
    """.trimIndent()

    fun prompt(said: String, knownNames: List<String>): String =
        "KNOWN NAMES: ${knownNames.take(80).joinToString(", ")}\nWHAT THEY SAID: \"${said.trim()}\""

    fun parse(json: String): ReadSets {
        val clean = json.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val o = runCatching { JSONObject(clean) }.getOrNull() ?: return ReadSets(emptySet(), emptyList())
        val areas = o.optJSONArray("areas")?.let { a -> (0 until a.length()).mapNotNull { BodyArea.of(a.optString(it)) } }.orEmpty().toSet()
        val list = o.optJSONArray("exercises")
        val exercises = (0 until (list?.length() ?: 0)).mapNotNull { i ->
            val e = list!!.optJSONObject(i) ?: return@mapNotNull null
            val name = e.optString("name").trim().ifBlank { return@mapNotNull null }
            val sets = e.optJSONArray("sets")?.let { a -> (0 until a.length()).map { a.optInt(it, 0) }.filter { it in 1..500 } }.orEmpty()
            val kind = WeightKind.of(e.optString("kind")) ?: WeightKind.BODY
            val kg = e.optDouble("kg", 0.0).takeIf { it > 0 && it < 1000 && (kind == WeightKind.PAIR || kind == WeightKind.TOTAL) }
            LoggedExercise(
                name = name,
                area = BodyArea.of(e.optString("area")) ?: StrengthCatalog.find(name)?.area,
                kind = kind,
                kg = kg,
                sets = sets,
                band = e.optString("band").trim().lowercase().takeIf { kind == WeightKind.BAND && it in BANDS }
            )
        }
        return ReadSets(areas, exercises, o.optBoolean("sameAsLast", false))
    }

    val BANDS = listOf("light", "medium", "heavy")
}

/** One past strength workout: when, and what was done. */
data class PastStrength(val start: Long, val exercises: List<LoggedExercise>)

/**
 * The small "what next" under each exercise: what was done last time and the next small step,
 * so every workout can be a little better than the last (one more rep, or a little more weight).
 */
object StrengthProgress {
    /** Reps per set at which the weight can go up. */
    const val TOP_REPS = 12

    data class Hint(val last: String, val next: String)

    /** The most recent time [name] was done before [before], newest first in [history] or not. */
    fun lastTime(name: String, history: List<PastStrength>, before: Long): LoggedExercise? =
        history.filter { it.start < before }
            .sortedByDescending { it.start }
            .firstNotNullOfOrNull { past -> past.exercises.firstOrNull { StrengthCatalog.same(it.name, name) && it.sets.isNotEmpty() } }

    fun hint(name: String, history: List<PastStrength>, before: Long): Hint? {
        val sorted = history.filter { it.start < before }.sortedByDescending { it.start }
        val times = sorted.mapNotNull { past -> past.exercises.firstOrNull { StrengthCatalog.same(it.name, name) && it.sets.isNotEmpty() } }
        val last = times.firstOrNull() ?: return null
        val before2 = times.getOrNull(1)
        val weight = last.kg?.takeIf { last.kind == WeightKind.PAIR || last.kind == WeightKind.TOTAL }
        val lastLine = "Last time ${last.setsLabel}" + (weight?.let { " at ${last.weightLabel}" } ?: "")
        // A harder day than the one before: repeating it is a fine goal.
        val dipped = before2 != null && score(last) < score(before2)
        val next = when {
            dipped -> "Same as last time is fine."
            weight != null && last.sets.all { it >= TOP_REPS } -> "Try ${StrengthLog.kgText(weight + step(last.kind, weight))} kg, or one more rep."
            weight != null -> "Try one more rep at ${StrengthLog.kgText(weight)} kg."
            last.kind == WeightKind.BAND && last.sets.all { it >= TOP_REPS } -> "Try a heavier band, or one more rep."
            else -> "Try one more rep."
        }
        return Hint(lastLine, next)
    }

    /** Reps times weight, or just reps without a weight. */
    fun score(e: LoggedExercise): Double = e.reps * (e.kgPerRep ?: 1.0)

    /** Small dumbbells go up 1 kg; heavier ones and bars 2.5 kg. */
    fun step(kind: WeightKind, kg: Double): Double = if (kind == WeightKind.PAIR && kg < 10) 1.0 else 2.5

    /**
     * The person's own exercises for [area], most recently done first, each as it was last time
     * (sets and weight), followed by catalog ones they haven't done. [area] null = all of theirs.
     */
    fun suggestions(area: BodyArea?, history: List<PastStrength>, before: Long): List<LoggedExercise> {
        val mine = history.filter { it.start < before }.sortedByDescending { it.start }
            .flatMap { it.exercises }
            .distinctBy { StrengthCatalog.key(it.name) }
            .filter { area == null || area == BodyArea.FULL || (it.area ?: StrengthCatalog.find(it.name)?.area) == area }
        if (area == null) return mine
        val known = mine.map { StrengthCatalog.key(it.name) }.toSet()
        val catalog = StrengthCatalog.forArea(area)
            .filter { StrengthCatalog.key(it.name) !in known }
            .map { LoggedExercise(name = it.name, area = it.area, kind = it.kind) }
        return mine + catalog
    }
}

/** Which watch workouts take sets, and finding a workout's own sets among the saved ones. */
object WorkoutSets {
    /** Walks, runs, rides, hikes and swims are about distance; every other watch workout can take sets. */
    fun canAddSets(w: WorkoutView): Boolean = w.distanceKm == null && w.title !in DISTANCE_TITLES

    /** Two copies of a workout from different apps can start a little apart. */
    const val SAME_START_MILLIS = 2 * 60_000L

    fun <T> forWorkout(logs: List<T>, start: Long, startOf: (T) -> Long): T? =
        logs.filter { kotlin.math.abs(startOf(it) - start) <= SAME_START_MILLIS }.minByOrNull { kotlin.math.abs(startOf(it) - start) }

    /** "312 reps · 18 sets · 5 exercises" */
    fun summary(exercises: List<LoggedExercise>): String {
        val n = exercises.size
        val sets = StrengthLog.totalSets(exercises)
        return "${StrengthLog.totalReps(exercises)} reps · $sets ${if (sets == 1) "set" else "sets"} · $n ${if (n == 1) "exercise" else "exercises"}"
    }

    private val DISTANCE_TITLES = setOf("Walk", "Run", "Ride", "Hike", "Swim")
}
