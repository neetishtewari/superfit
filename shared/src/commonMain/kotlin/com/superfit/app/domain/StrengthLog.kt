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
    val band: String? = null
) {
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
    fun totalSets(exercises: List<LoggedExercise>): Int = exercises.sumOf { it.sets.size }

    /** The body areas the exercises worked. */
    fun areas(exercises: List<LoggedExercise>): Set<BodyArea> = exercises.mapNotNull { it.area }.toSet()

    /** Only exercises with at least one set of at least one rep are kept. */
    fun cleaned(exercises: List<LoggedExercise>): List<LoggedExercise> =
        exercises.map { e -> e.copy(name = e.name.trim(), sets = e.sets.filter { it > 0 }) }
            .filter { it.name.isNotBlank() && it.sets.isNotEmpty() }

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
                band = o.optString("b").ifBlank { null }
            )
        }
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
    data class Entry(val name: String, val area: BodyArea, val kind: WeightKind)

    val ALL: List<Entry> = listOf(
        Entry("Bench press", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Push-ups", BodyArea.UPPER, WeightKind.BODY),
        Entry("Shoulder press", BodyArea.UPPER, WeightKind.PAIR),
        Entry("Dumbbell curl", BodyArea.UPPER, WeightKind.PAIR),
        Entry("Lateral raise", BodyArea.UPPER, WeightKind.PAIR),
        Entry("Front raise", BodyArea.UPPER, WeightKind.PAIR),
        Entry("Dumbbell row", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Lat pulldown", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Pull-ups", BodyArea.UPPER, WeightKind.BODY),
        Entry("Triceps extension", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Triceps dips", BodyArea.UPPER, WeightKind.BODY),
        Entry("Chest fly", BodyArea.UPPER, WeightKind.PAIR),
        Entry("Barbell shoulder press", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Seated row", BodyArea.UPPER, WeightKind.TOTAL),
        Entry("Squats", BodyArea.LOWER, WeightKind.BODY),
        Entry("Barbell squat", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Lunges", BodyArea.LOWER, WeightKind.BODY),
        Entry("Deadlift", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Leg press", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Leg curl", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Leg extension", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Hip thrust", BodyArea.LOWER, WeightKind.TOTAL),
        Entry("Calf raise", BodyArea.LOWER, WeightKind.BODY),
        Entry("Step-ups", BodyArea.LOWER, WeightKind.BODY),
        Entry("Glute bridge", BodyArea.LOWER, WeightKind.BODY),
        Entry("Crunches", BodyArea.CORE, WeightKind.BODY),
        Entry("Sit-ups", BodyArea.CORE, WeightKind.BODY),
        Entry("Plank", BodyArea.CORE, WeightKind.BODY),
        Entry("Leg raises", BodyArea.CORE, WeightKind.BODY),
        Entry("Russian twist", BodyArea.CORE, WeightKind.BODY),
        Entry("Mountain climbers", BodyArea.CORE, WeightKind.BODY),
        Entry("Back extension", BodyArea.CORE, WeightKind.BODY),
        Entry("Burpees", BodyArea.FULL, WeightKind.BODY),
        Entry("Kettlebell swing", BodyArea.FULL, WeightKind.TOTAL),
        Entry("Jumping jacks", BodyArea.FULL, WeightKind.BODY),
        Entry("Clean and press", BodyArea.FULL, WeightKind.TOTAL)
    )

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
