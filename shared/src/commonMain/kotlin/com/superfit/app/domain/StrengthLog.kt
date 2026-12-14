package com.superfit.app.domain

import com.superfit.app.json.JSONArray
import com.superfit.app.json.JSONObject
import kotlin.math.roundToInt

/** How an exercise's weight is written. */
enum class WeightKind(val key: String) {
    /** Two dumbbells (or kettlebells): [LoggedExercise.kg] is each one, so a rep lifts twice that. */
    PAIR("pair"),

    /** A bar, a machine stack or one dumbbell: [LoggedExercise.kg] is the whole weight. */
    TOTAL("total"),

    /** Push-ups, pull-ups, squats without weight: progress is counted in reps. */
    BODY("body"),

    /** A resistance band: [LoggedExercise.band] says which one. */
    BAND("band");

    companion object {
        fun of(key: String?): WeightKind? = entries.firstOrNull { it.key == key?.trim()?.lowercase() }
    }
}

/** One exercise in a strength workout: its sets as reps, and one weight for all of them. */
data class LoggedExercise(
    val name: String,
    val area: BodyArea? = null,
    val kind: WeightKind = WeightKind.BODY,
    /** Kilograms for [WeightKind.PAIR] (each) and [WeightKind.TOTAL]; null for body weight and bands. */
    val kg: Double? = null,
    /** Reps of each set, in order. */
    val sets: List<Int> = emptyList(),
    /** "light", "medium" or "heavy" for [WeightKind.BAND]. */
    val band: String? = null,
    /** For timed exercises (a run, a walk, a yoga class): minutes, and then [sets] is empty. */
    val minutes: Int? = null
) {
    /** Done for a time rather than in sets of reps. */
    val timed: Boolean get() = minutes != null

    val reps: Int get() = sets.sum()

    /** What one rep lifts: both dumbbells of a pair, the whole bar or stack; null without a weight. */
    val kgPerRep: Double? get() = kg?.takeIf { it > 0 }?.let { if (kind == WeightKind.PAIR) it * 2 else it }

    /** "2 × 7 kg", "40 kg", "body weight", "medium band". */
    val weightLabel: String
        get() = when (kind) {
            WeightKind.PAIR -> kg?.let { "2 × ${StrengthLog.kgText(it)} kg" } ?: "2 dumbbells"
            WeightKind.TOTAL -> kg?.let { "${StrengthLog.kgText(it)} kg" } ?: "kg"
            WeightKind.BODY -> "body weight"
            WeightKind.BAND -> band?.let { "$it band" } ?: "band"
        }

    /** "12, 12, 10" */
    val setsLabel: String get() = sets.joinToString(", ")
}

/** Everything said or ticked about one strength workout, and how it is stored and backed up. */
object StrengthLog {

    fun totalReps(exercises: List<LoggedExercise>): Int = exercises.sumOf { it.reps }

    /** Weight × reps over every set (both dumbbells of a pair); null when no weight was logged. */
    fun volumeKg(exercises: List<LoggedExercise>): Double? =
        exercises.sumOf { e -> (e.kgPerRep ?: 0.0) * e.reps }.takeIf { it > 0 }

    /** "3 × 10", "12, 12, 9 reps" or "20 min", for cards. */
    fun amount(e: LoggedExercise): String = when {
        e.timed -> "${e.minutes ?: 0} min"
        e.sets.isEmpty() -> ""
        e.sets.all { it == e.sets.first() } -> "${e.sets.size} × ${e.sets.first()}"
        else -> "${e.setsLabel} reps"
    }

    /** "2 × 7 kg", "40 kg" or "Medium band"; null for body weight or when no weight was logged. */
    fun gear(e: LoggedExercise): String? = when {
        e.kind == WeightKind.BAND && e.band != null -> "${e.band.replaceFirstChar { it.uppercase() }} band"
        e.kind != WeightKind.BODY && e.kg != null && e.kg > 0 -> e.weightLabel
        else -> null
    }
    fun totalSets(exercises: List<LoggedExercise>): Int = exercises.sumOf { it.sets.size }

    /** The body areas the exercises worked. */
    fun areas(exercises: List<LoggedExercise>): Set<BodyArea> = exercises.mapNotNull { it.area }.toSet()

    /** Only exercises with at least one set of at least one rep, or at least a minute, are kept. */
    fun cleaned(exercises: List<LoggedExercise>): List<LoggedExercise> =
        exercises.map { e -> e.copy(name = e.name.trim(), sets = e.sets.filter { it > 0 }, minutes = e.minutes?.takeIf { it > 0 }) }
            .filter { it.name.isNotBlank() && (it.sets.isNotEmpty() || it.minutes != null) }

    /** Minutes of the timed exercises. */
    fun totalMinutes(exercises: List<LoggedExercise>): Int = exercises.sumOf { it.minutes ?: 0 }

    fun encode(exercises: List<LoggedExercise>): String {
        val list = JSONArray()
        exercises.forEach { e ->
            val o = JSONObject()
                .put("n", e.name)
                .put("k", e.kind.key)
                .put("s", JSONArray().also { a -> e.sets.forEach { a.put(it) } })
            e.area?.let { o.put("a", it.key) }
            e.kg?.let { o.put("kg", it) }
            e.band?.let { o.put("b", it) }
            e.minutes?.let { o.put("m", it) }
            list.put(o)
        }
        return list.toString()
    }

    fun decode(json: String?): List<LoggedExercise> {
        if (json.isNullOrBlank()) return emptyList()
        val list = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val sets = o.optJSONArray("s")?.let { a -> (0 until a.length()).map { a.optInt(it, 0) } }.orEmpty()
            LoggedExercise(
                name = o.optString("n").ifBlank { return@mapNotNull null },
                area = BodyArea.of(o.optString("a")),
                kind = WeightKind.of(o.optString("k")) ?: WeightKind.BODY,
                kg = o.optDouble("kg", Double.NaN).takeIf { !it.isNaN() && it > 0 },
                sets = sets,
                band = o.optString("b").ifBlank { null },
                minutes = o.optInt("m", 0).takeIf { it > 0 }
            )
        }
    }

    /** "Bench press, Push-ups and Chest fly", "Bench press, Push-ups and 3 more". */
    fun title(exercises: List<LoggedExercise>): String {
        val names = exercises.map { it.name }
        return when {
            names.size <= 1 -> names.firstOrNull() ?: "Gym workout"
            names.size <= 3 -> names.dropLast(1).joinToString(", ") + " and " + names.last()
            else -> names.take(2).joinToString(", ") + " and ${names.size - 2} more"
        }
    }

    /** Used for the calorie estimate when no weight is known. */
    const val DEFAULT_BODY_KG = 70.0

    /**
     * Rough calories for a gym session logged without a watch: about 2 minutes per set with its
     * rest, at 3.5 METs (resistance training, multiple exercises, 8 to 15 reps; 2024 Adult
     * Compendium of Physical Activities). kcal = METs x kg x hours.
     */
    fun estimateKcal(sets: Int, bodyKg: Double): Double = (3.5 * bodyKg * (sets * 2.0 / 60.0)).roundToInt().toDouble()

    /**
     * Rough calories for a whole workout logged without a watch: sets as in [estimateKcal], plus
     * each timed exercise at its own METs (2024 Adult Compendium). kcal = METs x kg x hours.
     */
    fun estimateKcal(exercises: List<LoggedExercise>, bodyKg: Double): Double {
        val sets = estimateKcal(totalSets(exercises.filter { !it.timed }), bodyKg)
        val timed = exercises.filter { it.timed }.sumOf { WorkoutPlans.mets(it.name) * bodyKg * (it.minutes ?: 0) / 60.0 }
        return (sets + timed).roundToInt().toDouble()
    }

    /** 7 -> "7", 7.5 -> "7.5", 22.25 -> "22.3" */
    fun kgText(kg: Double): String {
        val tenths = (kg * 10).roundToInt()
        return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    }
}

/**
 * Common gym exercises, from the standard list Android's Health Connect uses for strength sets,
 * with the part of the body each one mostly works. Shown under a body-area chip after the
 * person's own past exercises.
 */
object StrengthCatalog {
    /** [dumbbells]: can also be done with two dumbbells, so it starts at the person's own dumbbell weight. */
    data class Entry(val name: String, val area: BodyArea, val kind: WeightKind, val dumbbells: Boolean = false)

    val ALL: List<Entry> = listOf(
        Entry("Bench press", BodyArea.UPPER, WeightKind.TOTAL, dumbbells = true),
        Entry("Push-ups", BodyArea.UPPER, WeightKind.BODY),
        Entry("Wall push-ups", BodyArea.UPPER, WeightKind.BODY),
        Entry("Shoulder press", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Dumbbell curl", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Hammer curl", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Lateral raise", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Front raise", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Dumbbell row", BodyArea.UPPER, WeightKind.TOTAL, dumbbells = true),
        Entry("Lat pulldown", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Pull-ups", BodyArea.UPPER, WeightKind.BODY),
        Entry("Chin-ups", BodyArea.UPPER, WeightKind.BODY),
        Entry("Triceps extension", BodyArea.UPPER, WeightKind.TOTAL, dumbbells = true),
        Entry("Triceps kickback", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Triceps pushdown", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Triceps dips", BodyArea.UPPER, WeightKind.BODY),
        Entry("Chest fly", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Incline bench press", BodyArea.UPPER, WeightKind.TOTAL, dumbbells = true),
        Entry("Chest press machine", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Pec deck", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Barbell shoulder press", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Arnold press", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Shrugs", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Upright row", BodyArea.UPPER, WeightKind.TOTAL, dumbbells = true),
        Entry("Rear delt fly", BodyArea.UPPER, WeightKind.PAIR, dumbbells = true),
        Entry("Barbell curl", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Barbell row", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Seated row", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Face pull", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Squats", BodyArea.LOWER, WeightKind.BODY),
        Entry("Chair squats", BodyArea.LOWER, WeightKind.BODY),
        Entry("Goblet squat", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Barbell squat", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Lunges", BodyArea.LOWER, WeightKind.BODY, dumbbells = true),
        Entry("Bulgarian split squat", BodyArea.LOWER, WeightKind.BODY, dumbbells = true),
        Entry("Deadlift", BodyArea.LOWER, WeightKind.TOTAL, dumbbells = true),
        Entry("Romanian deadlift", BodyArea.LOWER, WeightKind.TOTAL, dumbbells = true),
        Entry("Leg press", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Leg curl", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Leg extension", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Hip thrust", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Calf raise", BodyArea.LOWER, WeightKind.BODY, dumbbells = true),
        Entry("Step-ups", BodyArea.LOWER, WeightKind.BODY, dumbbells = true),
        Entry("Glute bridge", BodyArea.LOWER, WeightKind.BODY),
        Entry("Hip abduction", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Wall sit", BodyArea.LOWER, WeightKind.BODY),
        Entry("Crunches", BodyArea.CORE, WeightKind.BODY),
        Entry("Sit-ups", BodyArea.CORE, WeightKind.BODY),
        Entry("Plank", BodyArea.CORE, WeightKind.BODY),
        Entry("Side plank", BodyArea.CORE, WeightKind.BODY),
        Entry("Leg raises", BodyArea.CORE, WeightKind.BODY),
        Entry("Hanging leg raise", BodyArea.CORE, WeightKind.BODY),
        Entry("Russian twist", BodyArea.CORE, WeightKind.BODY),
        Entry("Bicycle crunch", BodyArea.CORE, WeightKind.BODY),
        Entry("Dead bug", BodyArea.CORE, WeightKind.BODY),
        Entry("Cable crunch", BodyArea.CORE, WeightKind.TOTAL),
        Entry("Mountain climbers", BodyArea.CORE, WeightKind.BODY),
        Entry("Back extension", BodyArea.CORE, WeightKind.BODY),
        Entry("Burpees", BodyArea.FULL, WeightKind.BODY),
        Entry("Kettlebell swing", BodyArea.FULL, WeightKind.TOTAL),
        Entry("Jumping jacks", BodyArea.FULL, WeightKind.BODY),
        Entry("Clean and press", BodyArea.FULL, WeightKind.TOTAL),
        Entry("Thrusters", BodyArea.FULL, WeightKind.PAIR, dumbbells = true),
        Entry("Farmer's walk", BodyArea.FULL, WeightKind.PAIR, dumbbells = true),
        Entry("Box jumps", BodyArea.FULL, WeightKind.BODY),
        Entry("Skipping", BodyArea.FULL, WeightKind.BODY)
    )

    /** Catalog and own exercises whose name contains [query] (loosely), best matches first. */
    fun search(query: String, own: List<String>): List<String> {
        val q = key(query)
        if (q.isBlank()) return emptyList()
        val words = query.lowercase().split(' ', '-').filter { it.isNotBlank() }
        return (own + ALL.map { it.name })
            .distinctBy { key(it) }
            .filter { n -> key(n).contains(q) || words.all { w -> n.lowercase().contains(w) } }
            .sortedBy { n -> if (key(n).startsWith(q)) 0 else 1 }
    }

    /** Catalog exercises for [area]; Full body lists the full-body ones first, then one of each area. */
    fun forArea(area: BodyArea): List<Entry> = when (area) {
        BodyArea.FULL -> ALL.filter { it.area == BodyArea.FULL } + ALL.filter { it.area != BodyArea.FULL }
        else -> ALL.filter { it.area == area }
    }

    fun find(name: String): Entry? = ALL.firstOrNull { same(it.name, name) }

    /** Names match ignoring case, spaces, dashes and a plural "s" ("Push ups" = "push-up"). */
    fun same(a: String, b: String): Boolean = key(a) == key(b)

    fun key(name: String): String {
        val k = name.lowercase().filter { it.isLetterOrDigit() }
        // "crunches" = "crunch", "lunges" = "lunge", "squats" = "squat".
        return when {
            ES_PLURAL.any { k.endsWith(it + "es") } -> k.removeSuffix("es")
            k.endsWith("ss") -> k
            else -> k.removeSuffix("s")
        }
    }

    private val ES_PLURAL = listOf("ch", "sh", "x", "ss")
}
