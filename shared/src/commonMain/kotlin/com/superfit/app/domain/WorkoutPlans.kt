package com.superfit.app.domain

/** What kind of workout it was. Strength, Cardio and Hybrid lead; Sport and Stretch & yoga are under More. */
enum class WorkoutKind(val key: String, val label: String, val entryType: String) {
    STRENGTH("strength", "Strength", "Strength"),
    CARDIO("cardio", "Cardio", "Cardio"),
    HYBRID("hybrid", "Hybrid", "Hybrid"),
    SPORT("sport", "Sport", "Sport"),
    STRETCH("stretch", "Stretch & yoga", "Stretch");

    companion object {
        val MAIN = listOf(STRENGTH, CARDIO, HYBRID)
        val MORE = listOf(SPORT, STRETCH)

        fun of(key: String?): WorkoutKind? = entries.firstOrNull { it.key == key?.trim()?.lowercase() }

        /** From a logged workout's type ("Strength", "Cardio", ...). Unknown types count as Cardio, as before. */
        fun ofEntryType(type: String?): WorkoutKind = entries.firstOrNull { it.entryType.equals(type?.trim(), ignoreCase = true) } ?: CARDIO

        /**
         * The tabs to show, in order: the three main kinds, plus Sport or Stretch & yoga for people
         * who log them often (3 or more of [recent]), so they don't have to look under More.
         */
        fun tabs(recent: List<WorkoutKind>): List<WorkoutKind> = MAIN + MORE.filter { k -> recent.count { it == k } >= 3 }
    }
}

/**
 * A ready-picked workout: its exercises with sets and reps (or minutes). [starter] ones are short
 * and easy, recommended first to people who are mostly sitting. [collection] groups some, such as
 * the Hyrox ones inside Hybrid.
 */
data class WorkoutPlan(
    val name: String,
    val kind: WorkoutKind,
    val exercises: List<LoggedExercise>,
    val starter: Boolean = false,
    val collection: String? = null
) {
    /** "Bench press, Shoulder press, Push-ups and Triceps dips" */
    val line: String get() = exercises.joinToString(", ") { it.name }
}

/**
 * The workouts Superfit recommends, the quick one-tap cardio picks, and calories per minute for
 * timed exercises. Calories use METs from the 2024 Adult Compendium of Physical Activities.
 */
object WorkoutPlans {
    private fun reps(name: String, sets: Int, reps: Int) =
        LoggedExercise(name = name, area = StrengthCatalog.find(name)?.area, kind = StrengthCatalog.find(name)?.kind ?: WeightKind.BODY, sets = List(sets) { reps })

    private fun timed(name: String, minutes: Int) = LoggedExercise(name = name, minutes = minutes)

    const val HYROX = "Hyrox"

    val ALL: List<WorkoutPlan> = listOf(
        WorkoutPlan("Strength 10", WorkoutKind.STRENGTH, listOf(reps("Chair squats", 2, 10), reps("Wall push-ups", 2, 10), reps("Glute bridge", 2, 10)), starter = true),
        WorkoutPlan("Push day", WorkoutKind.STRENGTH, listOf(reps("Bench press", 3, 10), reps("Shoulder press", 3, 10), reps("Push-ups", 3, 12), reps("Triceps dips", 3, 10))),
        WorkoutPlan("Pull day", WorkoutKind.STRENGTH, listOf(reps("Dumbbell row", 3, 10), reps("Lat pulldown", 3, 10), reps("Pull-ups", 3, 6), reps("Dumbbell curl", 3, 12))),
        WorkoutPlan("Legs day", WorkoutKind.STRENGTH, listOf(reps("Squats", 3, 12), reps("Lunges", 3, 10), reps("Romanian deadlift", 3, 10), reps("Calf raise", 3, 15))),
        WorkoutPlan("Upper body", WorkoutKind.STRENGTH, listOf(reps("Bench press", 3, 10), reps("Dumbbell row", 3, 10), reps("Shoulder press", 3, 10), reps("Dumbbell curl", 3, 12), reps("Triceps extension", 3, 12))),
        WorkoutPlan("Lower body", WorkoutKind.STRENGTH, listOf(reps("Goblet squat", 3, 10), reps("Romanian deadlift", 3, 10), reps("Lunges", 3, 10), reps("Glute bridge", 3, 12), reps("Calf raise", 3, 15))),
        WorkoutPlan("Full body 15", WorkoutKind.STRENGTH, listOf(reps("Squats", 2, 12), reps("Push-ups", 2, 10), reps("Dumbbell row", 2, 10), reps("Glute bridge", 2, 12), reps("Dead bug", 2, 10))),
        WorkoutPlan("Cardio 15", WorkoutKind.CARDIO, listOf(timed("Brisk walk", 10), timed("Step-ups", 5)), starter = true),
        WorkoutPlan("Cardio 30", WorkoutKind.CARDIO, listOf(timed("Easy run", 20), timed("Skipping", 10))),
        WorkoutPlan("Intervals 20", WorkoutKind.CARDIO, listOf(timed("Run fast, walk easy", 20))),
        WorkoutPlan("Hybrid 30", WorkoutKind.HYBRID, listOf(timed("Easy run", 20), reps("Kettlebell swing", 3, 15), reps("Burpees", 3, 10))),
        WorkoutPlan("Run plus stations", WorkoutKind.HYBRID, listOf(timed("Running", 24), reps("Wall balls", 4, 20), reps("Lunges", 4, 20)), collection = HYROX),
        WorkoutPlan("Sled and carry day", WorkoutKind.HYBRID, listOf(timed("Sled push", 8), timed("Sled pull", 8), timed("Farmer's carry", 6)), collection = HYROX),
        WorkoutPlan("Engine builder", WorkoutKind.HYBRID, listOf(timed("Rowing", 10), timed("Ski erg", 10), reps("Burpee broad jumps", 4, 10)), collection = HYROX),
        WorkoutPlan(
            "Race simulation",
            WorkoutKind.HYBRID,
            listOf(
                timed("Running", 48), timed("Ski erg", 5), timed("Sled push", 3), timed("Sled pull", 4), timed("Burpee broad jumps", 5),
                timed("Rowing", 5), timed("Farmer's carry", 2), timed("Sandbag lunges", 4), timed("Wall balls", 6)
            ),
            collection = HYROX
        ),
        WorkoutPlan("Badminton", WorkoutKind.SPORT, listOf(timed("Badminton", 45))),
        WorkoutPlan("Football", WorkoutKind.SPORT, listOf(timed("Football", 60))),
        WorkoutPlan("Cricket", WorkoutKind.SPORT, listOf(timed("Cricket", 60))),
        WorkoutPlan("Tennis", WorkoutKind.SPORT, listOf(timed("Tennis", 45))),
        WorkoutPlan("Basketball", WorkoutKind.SPORT, listOf(timed("Basketball", 45))),
        WorkoutPlan("Table tennis", WorkoutKind.SPORT, listOf(timed("Table tennis", 30))),
        WorkoutPlan("Neck and back stretch", WorkoutKind.STRETCH, listOf(timed("Neck and back stretch", 5)), starter = true),
        WorkoutPlan("Yoga", WorkoutKind.STRETCH, listOf(timed("Yoga", 30))),
        WorkoutPlan("Stretching", WorkoutKind.STRETCH, listOf(timed("Stretching", 10))),
        WorkoutPlan("Mobility flow", WorkoutKind.STRETCH, listOf(timed("Mobility flow", 15))),
        WorkoutPlan("Pilates", WorkoutKind.STRETCH, listOf(timed("Pilates", 30)))
    )

    /** One-tap cardio: a single timed activity, its minutes then changed with a stepper. */
    val QUICK_CARDIO: List<LoggedExercise> = listOf(
        timed("Run", 30),
        timed("Walk", 30),
        timed("Cycle", 30),
        timed("Swim", 30),
        timed("Row", 20),
        timed("Other cardio", 30)
    )

    /**
     * Recommended for [kind], outside any collection: short starter ones first for people who are
     * [mostlySitting], and last for everyone else.
     */
    fun recommended(kind: WorkoutKind, mostlySitting: Boolean): List<WorkoutPlan> =
        ALL.filter { it.kind == kind && it.collection == null }.sortedBy { if (it.starter == mostlySitting) 0 else 1 }

    fun collection(name: String): List<WorkoutPlan> = ALL.filter { it.collection == name }

    /** METs for a timed exercise, by name; 6 (moderate cardio) when not known. */
    fun mets(name: String): Double = metsOrNull(name) ?: 6.0

    fun metsOrNull(name: String): Double? {
        val n = name.lowercase()
        return METS.firstOrNull { (words, _) -> words.any { n.contains(it) } }?.second
    }

    // Checked in order: more specific words first ("easy run" before "run").
    private val METS: List<Pair<List<String>, Double>> = listOf(
        listOf("run fast", "interval") to 8.5,
        listOf("brisk walk") to 4.3,
        listOf("walk", "march") to 3.5,
        listOf("easy run", "jog") to 8.0,
        listOf("run") to 9.8,
        listOf("cycl", "bike", "ride") to 7.5,
        listOf("swim") to 6.0,
        listOf("row") to 7.0,
        listOf("skipping", "jump rope") to 10.0,
        listOf("step-up", "step up") to 4.0,
        listOf("ski erg", "sled", "burpee", "wall ball") to 8.0,
        listOf("carry", "lunge") to 6.0,
        listOf("badminton") to 5.5,
        listOf("football", "soccer") to 7.0,
        listOf("cricket") to 4.8,
        listOf("table tennis") to 4.0,
        listOf("tennis") to 7.3,
        listOf("basketball") to 6.5,
        listOf("yoga", "mobility") to 2.5,
        listOf("stretch") to 2.3,
        listOf("pilates") to 3.0
    )

    /**
     * The saved workout the words name, for "say the name to log it": the same name once filler
     * words ("log", "did", "my", "today", "workout"...) are left out. Null when none matches, so
     * other words ("30 min run") go to the normal workout reading.
     */
    fun <T> named(said: String, items: List<T>, nameOf: (T) -> String): T? {
        val words = plain(said)
        if (words.isBlank()) return null
        return items.firstOrNull { plain(nameOf(it)) == words }
    }

    /** Lowercase letters, digits and single spaces, without filler words; "+" and "&" read as "plus" and "and". */
    fun plain(text: String): String = text.lowercase()
        .replace("+", " plus ").replace("&", " and ")
        .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
        .split(' ').filter { it.isNotBlank() && it !in FILLER }.joinToString(" ")

    private val FILLER = setOf("log", "logged", "did", "done", "do", "my", "i", "today", "just", "the", "a", "workout", "finished", "completed", "please")
}

/** How hard a quick-logged workout felt; stored as the workout's difficulty. */
enum class Felt(val label: String, val rating: String) {
    EASY("Easy", "EASY"),
    MEDIUM("Medium", "JUST_RIGHT"),
    HARD("Hard", "HARD");

    companion object {
        fun of(rating: String?): Felt = entries.firstOrNull { it.rating == rating } ?: MEDIUM
    }
}

/** "Just log it": a kind, minutes and effort, with no exercises. */
object QuickLog {
    val MINUTES = listOf(10, 15, 20, 30, 45, 60)

    /** Cardio picks on the quick screen. */
    val CARDIO = listOf("Walk", "Run", "Cycle", "Swim", "Row", "Other")

    /** METs (2024 Adult Compendium ranges) for a kind of workout at an effort. */
    fun mets(kind: WorkoutKind, effort: Felt): Double = when (kind) {
        WorkoutKind.STRENGTH -> listOf(3.5, 5.0, 6.0)
        WorkoutKind.CARDIO -> listOf(4.0, 7.0, 9.8)
        WorkoutKind.HYBRID -> listOf(5.0, 7.5, 9.0)
        WorkoutKind.SPORT -> listOf(4.5, 6.5, 8.0)
        WorkoutKind.STRETCH -> listOf(2.3, 2.8, 3.5)
    }[effort.ordinal]

    /** METs for a cardio [activity] ("Run"), a little lower when easy and higher when hard. */
    fun mets(activity: String, effort: Felt): Double =
        (if (activity == "Other") 6.0 else WorkoutPlans.mets(activity)) * listOf(0.8, 1.0, 1.2)[effort.ordinal]

    fun kcal(kind: WorkoutKind, effort: Felt, minutes: Int, bodyKg: Double, activity: String? = null): Double =
        kotlin.math.round((activity?.let { mets(it, effort) } ?: mets(kind, effort)) * bodyKg * minutes / 60.0)

    /** Typed or said words ("30 min walk", "badminton for an hour"): what was done and the minutes, if said. */
    data class Typed(val what: String, val minutes: Int?)

    fun read(text: String): Typed {
        val t = text.trim()
        val hours = Regex("""(\d+(?:\.\d+)?)\s*(?:h|hr|hrs|hour|hours)\b""", RegexOption.IGNORE_CASE).find(t)
        val mins = Regex("""(\d+)\s*(?:m|min|mins|minute|minutes)\b""", RegexOption.IGNORE_CASE).find(t)
        val minutes = (hours?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 60).toInt() } ?: 0) + (mins?.groupValues?.get(1)?.toIntOrNull() ?: 0)
        var what = t
        listOfNotNull(hours, mins).forEach { what = what.replace(it.value, " ") }
        what = what.replace(Regex("""\b(for|of|an|a|did|i|today)\b""", RegexOption.IGNORE_CASE), " ").replace(Regex("\\s+"), " ").trim(' ', ',', '.')
        return Typed(what.ifBlank { t }, minutes.takeIf { it in 1..600 })
    }

    /** Words that sound like sets and reps ("3 sets of 12", "4x10") are read into exercises instead. */
    fun hasSets(text: String): Boolean = Regex("""\b(sets?|reps?)\b|\d+\s*[x×]\s*\d+""", RegexOption.IGNORE_CASE).containsMatchIn(text)

    /** The kind the words suggest: running and walking are cardio, yoga is a stretch, and so on. */
    fun kindOf(what: String): WorkoutKind {
        val w = what.lowercase()
        fun has(vararg words: String) = words.any { w.contains(it) }
        return when {
            has("hyrox", "crossfit", "hiit", "circuit", "bootcamp", "hybrid") -> WorkoutKind.HYBRID
            has("yoga", "stretch", "pilates", "mobility") -> WorkoutKind.STRETCH
            has("badminton", "football", "soccer", "cricket", "tennis", "basketball", "volleyball", "squash", "pickleball", "golf", "hockey") -> WorkoutKind.SPORT
            has("run", "jog", "walk", "cycl", "bike", "ride", "swim", "row", "hike", "trek", "skip", "jump rope", "dance", "zumba", "elliptical", "treadmill", "cardio", "stairs") -> WorkoutKind.CARDIO
            else -> WorkoutKind.STRENGTH
        }
    }

    /** Rough kcal for what was typed: by the activity when known, else by its kind, scaled by how it felt. */
    fun kcal(what: String, felt: Felt, minutes: Int, bodyKg: Double): Double {
        val m = WorkoutPlans.metsOrNull(what)?.let { it * listOf(0.8, 1.0, 1.2)[felt.ordinal] } ?: mets(kindOf(what), felt)
        return kotlin.math.round(m * bodyKg * minutes / 60.0)
    }

    /** "30 min strength", "15 min stretch & yoga"; cardio "30 min run", or "5 km run · 30 min". */
    fun description(kind: WorkoutKind, minutes: Int, activity: String? = null, km: Double? = null): String {
        val what = (if (activity == null || activity == "Other") kind.label else activity).lowercase()
        return if (km != null) "${StrengthLog.kgText(km)} km $what · $minutes min" else "$minutes min $what"
    }
}
