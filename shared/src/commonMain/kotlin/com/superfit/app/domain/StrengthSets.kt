package com.superfit.app.domain

import com.superfit.app.json.JSONObject

/** What the AI read from the words: body areas named, and any exercises with their sets. */
data class ReadSets(
    val areas: Set<BodyArea>,
    val exercises: List<LoggedExercise>,
    val sameAsLast: Boolean = false,
    /** Names (StrengthCatalog.key) of exercises said without any weight or equipment. */
    val noWeightSaid: Set<String> = emptySet()
)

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
          Sets and reps said once for several exercises apply to each of them: "4 sets of 30 bench
          press and push-ups" = both [30,30,30,30]. A weight said once applies to each exercise
          named with it.
          kind: "pair" for two dumbbells or kettlebells ("two 7 kg dumbbells", "7 kg each hand"),
          "total" for a bar, machine or a single weight ("40 kg bench"), "body" when they say it was
          with body weight only, "band" for a resistance band, "" when they said nothing about
          weight or equipment for it.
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
        val noWeight = mutableSetOf<String>()
        val exercises = (0 until (list?.length() ?: 0)).mapNotNull { i ->
            val e = list!!.optJSONObject(i) ?: return@mapNotNull null
            val name = e.optString("name").trim().ifBlank { return@mapNotNull null }
            val sets = e.optJSONArray("sets")?.let { a -> (0 until a.length()).map { a.optInt(it, 0) }.filter { it in 1..500 } }.orEmpty()
            val saidKind = WeightKind.of(e.optString("kind"))
            if (saidKind == null) noWeight += StrengthCatalog.key(name)
            val kind = saidKind ?: WeightKind.BODY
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
        return ReadSets(areas, exercises, o.optBoolean("sameAsLast", false), noWeight)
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

    /**
     * Next-step nudges ("Try 8 kg") are earned: only once [name] was logged with a weight (or band)
     * at least twice before [before], so people who don't track weights never see them.
     */
    fun earned(name: String, history: List<PastStrength>, before: Long): Boolean =
        history.filter { it.start < before }
            .count { past -> past.exercises.any { StrengthCatalog.same(it.name, name) && it.sets.isNotEmpty() && (it.kg != null || it.band != null) } } >= 2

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

/**
 * Sensible starting numbers so the person types as little as possible: their own dumbbell
 * weight for anything that can be done with dumbbells, their own last weight for an exercise
 * they've done before, and the sets of the exercise above for a new one.
 */
object StrengthDefaults {
    /** Sets used when nothing better is known: 3 x 10. */
    val FIRST_SETS = listOf(10, 10, 10)

    /**
     * The weight of the person's own dumbbells: the newest one in this workout's list, else the
     * newest they used before. Null until they have entered one.
     */
    fun dumbbellKg(current: List<LoggedExercise>, history: List<PastStrength>): Double? =
        current.lastOrNull { it.kind == WeightKind.PAIR && it.kg != null }?.kg
            ?: history.sortedByDescending { it.start }.firstNotNullOfOrNull { p -> p.exercises.lastOrNull { it.kind == WeightKind.PAIR && it.kg != null }?.kg }

    /**
     * A new card for [name]: as it was last time when done before; otherwise the catalog's way
     * (dumbbells at the person's own weight when it can be done with them), with the sets of the
     * card above it, or 3 x 10.
     */
    fun fresh(name: String, area: BodyArea?, current: List<LoggedExercise>, history: List<PastStrength>, before: Long, dumbbellKg: Double?): LoggedExercise {
        val sets = current.lastOrNull { it.sets.isNotEmpty() }?.sets ?: FIRST_SETS
        StrengthProgress.lastTime(name, history, before)?.let { last ->
            return withDumbbells(last.copy(sets = last.sets.ifEmpty { sets }), dumbbellKg)
        }
        val entry = StrengthCatalog.find(name)
        val base = LoggedExercise(name = entry?.name ?: name.trim().replaceFirstChar { it.uppercase() }, area = area ?: entry?.area, kind = entry?.kind ?: WeightKind.BODY, sets = sets)
        return if (entry?.dumbbells == true && dumbbellKg != null) base.copy(kind = WeightKind.PAIR, kg = dumbbellKg) else withDumbbells(base, dumbbellKg)
    }

    /**
     * An exercise from a saved or recommended workout, as the person last did it (sets, weight),
     * else as given, with their own dumbbells where it can be done with them. Timed ones stay as given.
     */
    fun asLastTime(e: LoggedExercise, history: List<PastStrength>, before: Long, dumbbellKg: Double?): LoggedExercise {
        if (e.timed) return e
        StrengthProgress.lastTime(e.name, history, before)?.let { last ->
            return withDumbbells(last.copy(name = e.name, area = e.area ?: last.area, sets = last.sets.ifEmpty { e.sets }), dumbbellKg)
        }
        val entry = StrengthCatalog.find(e.name)
        return if (e.kg == null && entry?.dumbbells == true && dumbbellKg != null) e.copy(kind = WeightKind.PAIR, kg = dumbbellKg) else withDumbbells(e, dumbbellKg)
    }

    /** Dumbbells with no weight yet take the person's own. */
    fun withDumbbells(e: LoggedExercise, dumbbellKg: Double?): LoggedExercise =
        if (e.kind == WeightKind.PAIR && e.kg == null && dumbbellKg != null) e.copy(kg = dumbbellKg) else e

    /**
     * Fills what wasn't said for an exercise read from words: no weight said = as last time, or
     * the person's dumbbells when it can be done with them; dumbbells without a number = their own.
     */
    fun fillRead(e: LoggedExercise, noWeightSaid: Boolean, history: List<PastStrength>, before: Long, dumbbellKg: Double?): LoggedExercise {
        if (!noWeightSaid) {
            val last = StrengthProgress.lastTime(e.name, history, before)
            val kg = e.kg ?: if (e.kind == WeightKind.TOTAL && last?.kind == WeightKind.TOTAL) last.kg else null
            return withDumbbells(e.copy(kg = kg), dumbbellKg)
        }
        val last = StrengthProgress.lastTime(e.name, history, before)
        if (last != null) return withDumbbells(e.copy(kind = last.kind, kg = last.kg, band = last.band), dumbbellKg)
        val entry = StrengthCatalog.find(e.name)
        return when {
            entry?.dumbbells == true && dumbbellKg != null -> e.copy(kind = WeightKind.PAIR, kg = dumbbellKg)
            entry != null -> withDumbbells(e.copy(kind = entry.kind), dumbbellKg)
            else -> e
        }
    }

    /**
     * Workouts the person does often, each as it was last done: the last one first, then the
     * most repeated other mixes of exercises. Up to [limit].
     */
    fun usual(history: List<PastStrength>, before: Long, limit: Int = 3): List<List<LoggedExercise>> {
        val past = history.filter { it.start < before && it.exercises.isNotEmpty() }.sortedByDescending { it.start }
        val byMix = past.groupBy { p -> p.exercises.map { StrengthCatalog.key(it.name) }.distinct().sorted().joinToString("|") }
        val ordered = byMix.values.sortedWith(compareByDescending<List<PastStrength>> { it.size }.thenByDescending { it.first().start })
        val last = past.firstOrNull()
        val mixes = (listOfNotNull(last) + ordered.map { it.first() }).distinctBy { it.start }
        return mixes.take(limit).map { it.exercises }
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
        val minutes = StrengthLog.totalMinutes(exercises)
        val parts = listOfNotNull(
            if (sets > 0) "${StrengthLog.totalReps(exercises)} reps" else null,
            if (sets > 0) "$sets ${if (sets == 1) "set" else "sets"}" else null,
            if (minutes > 0) "$minutes min" else null,
            "$n ${if (n == 1) "exercise" else "exercises"}"
        )
        return parts.joinToString(" · ")
    }

    private val DISTANCE_TITLES = setOf("Walk", "Run", "Ride", "Hike", "Swim")
}
