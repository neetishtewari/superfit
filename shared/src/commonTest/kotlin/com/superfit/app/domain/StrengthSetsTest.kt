package com.superfit.app.domain

import com.superfit.app.ui.strength.AddSetsEdits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StrengthSetsTest {
    private val curls = LoggedExercise("Dumbbell curl", BodyArea.UPPER, WeightKind.PAIR, 7.0, listOf(12, 12, 9))
    private val pushUps = LoggedExercise("Push-ups", BodyArea.UPPER, WeightKind.BODY, null, listOf(20, 15))
    private val band = LoggedExercise("Band pull-apart", BodyArea.UPPER, WeightKind.BAND, null, listOf(15), "medium")

    @Test
    fun codecKeepsEverything() {
        val list = listOf(curls, pushUps, band)
        assertEquals(list, StrengthLog.decode(StrengthLog.encode(list)))
        assertEquals(emptyList(), StrengthLog.decode("not json"))
        assertEquals(emptyList(), StrengthLog.decode(null))
    }

    @Test
    fun labelsAndTotals() {
        assertEquals("2 × 7 kg", curls.weightLabel)
        assertEquals(14.0, curls.kgPerRep)
        assertEquals("12, 12, 9", curls.setsLabel)
        assertEquals(68, StrengthLog.totalReps(listOf(curls, pushUps)))
        assertEquals(5, StrengthLog.totalSets(listOf(curls, pushUps)))
        assertEquals("68 reps · 5 sets · 2 exercises", WorkoutSets.summary(listOf(curls, pushUps)))
        assertEquals("7.5", StrengthLog.kgText(7.5))
        assertEquals("22", StrengthLog.kgText(22.0))
    }

    @Test
    fun cleanedDropsEmptyExercisesAndSets() {
        val kept = StrengthLog.cleaned(listOf(curls.copy(sets = listOf(12, 0)), LoggedExercise("Plank"), LoggedExercise("  ", sets = listOf(5))))
        assertEquals(listOf(curls.copy(sets = listOf(12))), kept)
    }

    @Test
    fun namesMatchLoosely() {
        assertTrue(StrengthCatalog.same("Push ups", "push-up"))
        assertTrue(StrengthCatalog.same("Lunges", "lunge"))
        assertTrue(StrengthCatalog.same("Crunches", "crunch"))
        assertTrue(StrengthCatalog.same("Bench press", "bench presses"))
        assertEquals(BodyArea.LOWER, StrengthCatalog.find("squat")?.area)
    }

    @Test
    fun readerParsesTheAiAnswer() {
        val json = """```json
            {"areas":["upper"],"sameAsLast":false,"exercises":[
              {"name":"Dumbbell curl","area":"upper","kind":"pair","kg":7,"band":"","sets":[12,12,12]},
              {"name":"Push-ups","area":"upper","kind":"body","kg":5,"band":"","sets":[50]},
              {"name":"Band row","area":"upper","kind":"band","kg":0,"band":"Heavy","sets":[]},
              {"name":"","sets":[3]}
            ]}
            ```"""
        val read = StrengthSetsReader.parse(json)
        assertEquals(setOf(BodyArea.UPPER), read.areas)
        assertEquals(3, read.exercises.size)
        assertEquals(7.0, read.exercises[0].kg)
        assertEquals(listOf(12, 12, 12), read.exercises[0].sets)
        assertNull(read.exercises[1].kg, "body weight never keeps a kg")
        assertEquals("heavy", read.exercises[2].band)
        assertEquals(emptyList(), StrengthSetsReader.parse("sorry").exercises)
    }

    @Test
    fun nextStepHints() {
        val day = 86_400_000L
        val history = listOf(PastStrength(1 * day, listOf(curls)))
        assertEquals(StrengthProgress.Hint("Last time 12, 12, 9 at 2 × 7 kg", "Try one more rep at 7 kg."), StrengthProgress.hint("Dumbbell curl", history, 2 * day))

        val allTwelve = listOf(PastStrength(1 * day, listOf(curls.copy(sets = listOf(12, 12, 12)))))
        assertEquals("Try 8 kg, or one more rep.", StrengthProgress.hint("dumbbell curls", allTwelve, 2 * day)?.next)

        val bar = listOf(PastStrength(1 * day, listOf(LoggedExercise("Bench press", BodyArea.UPPER, WeightKind.TOTAL, 40.0, listOf(12, 12)))))
        assertEquals("Try 42.5 kg, or one more rep.", StrengthProgress.hint("Bench press", bar, 2 * day)?.next)

        val dipped = listOf(PastStrength(1 * day, listOf(curls.copy(sets = listOf(12, 12, 12)))), PastStrength(2 * day, listOf(curls)))
        assertEquals("Same as last time is fine.", StrengthProgress.hint("Dumbbell curl", dipped, 3 * day)?.next)

        assertEquals("Try one more rep.", StrengthProgress.hint("Push-ups", listOf(PastStrength(day, listOf(pushUps))), 2 * day)?.next)
        assertNull(StrengthProgress.hint("Deadlift", history, 2 * day))
        assertNull(StrengthProgress.hint("Dumbbell curl", history, day), "the workout itself isn't its own last time")
    }

    @Test
    fun suggestionsPutYourOwnFirst() {
        val history = listOf(PastStrength(1L, listOf(curls, LoggedExercise("Squats", BodyArea.LOWER, sets = listOf(20)))))
        val upper = StrengthProgress.suggestions(BodyArea.UPPER, history, 10L)
        assertEquals(curls, upper.first())
        assertTrue(upper.drop(1).all { it.sets.isEmpty() }, "catalog ones come after, with no made-up numbers")
        assertTrue(upper.none { it.name == "Squats" })
        assertEquals(1, upper.count { StrengthCatalog.same(it.name, "Dumbbell curl") })
        assertEquals(2, StrengthProgress.suggestions(null, history, 10L).size)
    }

    @Test
    fun mergeUpdatesAndAdds() {
        val read = ReadSets(emptySet(), listOf(curls.copy(kg = 8.0, sets = emptyList()), LoggedExercise("Plank", BodyArea.CORE, sets = listOf(60))))
        val merged = AddSetsEdits.merge(listOf(curls), read, emptyList())
        assertEquals(listOf(curls.copy(kg = 8.0), LoggedExercise("Plank", BodyArea.CORE, sets = listOf(60))), merged)

        val again = AddSetsEdits.merge(emptyList(), ReadSets(emptySet(), emptyList(), sameAsLast = true), listOf(curls, pushUps))
        assertEquals(listOf(curls, pushUps), again)
    }

    @Test
    fun onlyNonDistanceWorkoutsTakeSets() {
        assertTrue(WorkoutSets.forWorkout(listOf(1_000_000L, 5_000_000L), 1_060_000L) { it } == 1_000_000L)
        assertNull(WorkoutSets.forWorkout(listOf(1_000_000L), 1_500_000L) { it })
    }

    @Test
    fun ownDumbbellsAreTheDefault() {
        val history = listOf(PastStrength(1L, listOf(curls)))
        assertEquals(7.0, StrengthDefaults.dumbbellKg(emptyList(), history))
        assertEquals(9.0, StrengthDefaults.dumbbellKg(listOf(curls.copy(kg = 9.0)), history), "this workout's change wins")

        // Never done before, can be done with dumbbells: starts at their dumbbells, with 3 x 10.
        val raise = StrengthDefaults.fresh("Lateral raise", null, emptyList(), history, 10L, 7.0)
        assertEquals(WeightKind.PAIR, raise.kind)
        assertEquals(7.0, raise.kg)
        assertEquals(StrengthDefaults.FIRST_SETS, raise.sets)

        // A new one copies the sets of the card above it (4 x 30 for both).
        val pushUps = StrengthDefaults.fresh("Push-ups", null, listOf(curls.copy(sets = listOf(30, 30, 30, 30))), emptyList(), 10L, 7.0)
        assertEquals(listOf(30, 30, 30, 30), pushUps.sets)
        assertEquals(WeightKind.BODY, pushUps.kind, "push-ups aren't done with dumbbells")

        // Done before: as last time.
        assertEquals(curls, StrengthDefaults.fresh("dumbbell curls", null, emptyList(), history, 10L, 8.0))
    }

    @Test
    fun spokenExercisesTakeTheSameWeightUnlessSaid() {
        val history = listOf(PastStrength(1L, listOf(curls)))
        val read = ReadSets(
            emptySet(),
            listOf(LoggedExercise("Shoulder press", BodyArea.UPPER, sets = listOf(12, 12)), LoggedExercise("Lunges", BodyArea.LOWER, sets = listOf(20))),
            noWeightSaid = setOf(StrengthCatalog.key("Shoulder press"))
        )
        val merged = AddSetsEdits.merge(emptyList(), read, emptyList(), history, 10L, null)
        assertEquals(WeightKind.PAIR, merged[0].kind)
        assertEquals(7.0, merged[0].kg)
        assertEquals(WeightKind.BODY, merged[1].kind, "said as body weight, kept")
    }

    @Test
    fun usualWorkoutsLastFirstThenMostRepeated() {
        val bench = LoggedExercise("Bench press", BodyArea.UPPER, WeightKind.TOTAL, 40.0, listOf(10))
        val legs = LoggedExercise("Squats", BodyArea.LOWER, sets = listOf(20))
        val history = listOf(PastStrength(1L, listOf(bench, curls)), PastStrength(2L, listOf(curls, bench)), PastStrength(3L, listOf(legs)))
        val usual = StrengthDefaults.usual(history, 10L)
        assertEquals(listOf(legs), usual[0])
        assertEquals(2, usual.size)
        assertEquals(listOf(curls, bench), usual[1], "newest copy of the repeated mix")
    }

    @Test
    fun searchFindsCatalogAndOwn() {
        assertTrue(StrengthCatalog.search("incline", emptyList()).contains("Incline bench press"))
        assertEquals("Zottman curl", StrengthCatalog.search("zottman", listOf("Zottman curl")).first())
        assertTrue(StrengthCatalog.search("", emptyList()).isEmpty())
    }

    @Test
    fun evenSetsAndTitles() {
        assertTrue(AddSetsEdits.even(listOf(12, 12)))
        assertTrue(!AddSetsEdits.even(listOf(12, 10)))
        assertEquals(listOf(30, 30, 30, 30), AddSetsEdits.evenSets(4, 30))
        assertEquals("Bench press, Push-ups and 2 more", StrengthLog.title(listOf(curls, curls, curls, curls).mapIndexed { i, e -> e.copy(name = listOf("Bench press", "Push-ups", "Curl", "Row")[i]) }))
        assertEquals(98.0, StrengthLog.estimateKcal(8, 105.0))
    }
}
