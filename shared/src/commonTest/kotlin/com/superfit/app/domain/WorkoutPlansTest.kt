package com.superfit.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutPlansTest {
    private val run = LoggedExercise("Easy run", minutes = 20)
    private val squats = LoggedExercise("Chair squats", BodyArea.LOWER, WeightKind.BODY, null, listOf(10, 10))

    @Test
    fun sayingTheNameFindsTheSavedWorkout() {
        val names = listOf("Legs day", "Hyrox + run", "Push day")
        assertEquals("Legs day", WorkoutPlans.named("log my legs day", names) { it })
        assertEquals("Legs day", WorkoutPlans.named("Legs Day workout done", names) { it })
        assertEquals("Hyrox + run", WorkoutPlans.named("hyrox plus run", names) { it })
        assertNull(WorkoutPlans.named("30 min run", names) { it })
        assertNull(WorkoutPlans.named("legs", names) { it })
        assertNull(WorkoutPlans.named("today", names) { it })
    }

    @Test
    fun metsPickTheMostSpecificWords() {
        assertEquals(8.5, WorkoutPlans.mets("Run fast, walk easy"))
        assertEquals(4.3, WorkoutPlans.mets("Brisk walk"))
        assertEquals(8.0, WorkoutPlans.mets("Easy run"))
        assertEquals(9.8, WorkoutPlans.mets("Run"))
        assertEquals(4.0, WorkoutPlans.mets("Table tennis"))
        assertEquals(6.0, WorkoutPlans.mets("Something new"))
    }

    @Test
    fun timedExercisesKeepTheirMinutesAndCalories() {
        val list = listOf(run, squats)
        assertEquals(list, StrengthLog.decode(StrengthLog.encode(list)))
        assertEquals(list, StrengthLog.cleaned(list))
        assertTrue(run.timed)
        assertEquals("20 reps · 2 sets · 20 min · 2 exercises", WorkoutSets.summary(list))
        assertEquals("20 min · 1 exercise", WorkoutSets.summary(listOf(run)))
        // 8 METs x 70 kg x 1/3 h = 186.7, plus 2 sets at 3.5 METs (about 8)
        val kcal = StrengthLog.estimateKcal(list, 70.0)
        assertTrue(kcal in 190.0..200.0, "kcal was $kcal")
    }

    @Test
    fun kindsAndTabs() {
        assertEquals(WorkoutKind.CARDIO, WorkoutKind.ofEntryType("Cardio"))
        assertEquals(WorkoutKind.HYBRID, WorkoutKind.ofEntryType("hybrid"))
        assertEquals(WorkoutKind.CARDIO, WorkoutKind.ofEntryType("Running"))
        assertEquals(WorkoutKind.MAIN, WorkoutKind.tabs(listOf(WorkoutKind.SPORT, WorkoutKind.SPORT)))
        assertEquals(WorkoutKind.MAIN + WorkoutKind.SPORT, WorkoutKind.tabs(List(3) { WorkoutKind.SPORT }))
    }

    @Test
    fun sittingPeopleSeeStarterWorkoutsFirst() {
        WorkoutKind.MAIN.forEach { kind ->
            assertTrue(WorkoutPlans.recommended(kind, mostlySitting = true).first().starter || kind == WorkoutKind.HYBRID)
        }
        assertEquals("Cardio 15", WorkoutPlans.recommended(WorkoutKind.CARDIO, mostlySitting = true).first().name)
        assertTrue(WorkoutPlans.collection(WorkoutPlans.HYROX).isNotEmpty())
    }

    @Test
    fun quickLogIsKindMinutesAndEffort() {
        assertEquals("15 min stretch & yoga", QuickLog.description(WorkoutKind.STRETCH, 15))
        // 5 METs x 70 kg x half an hour
        assertEquals(175.0, QuickLog.kcal(WorkoutKind.STRENGTH, Effort.MEDIUM, 30, 70.0))
        assertTrue(QuickLog.mets(WorkoutKind.CARDIO, Effort.HARD) > QuickLog.mets(WorkoutKind.CARDIO, Effort.EASY))
        assertEquals(Effort.HARD, Effort.of("HARD"))
        assertEquals(Effort.MEDIUM, Effort.of(null))
    }
}
