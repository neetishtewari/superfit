package com.superfit.app.ui.dashboard

import com.superfit.app.data.CoachInsightStore
import com.superfit.app.data.MemoryPrefs
import com.superfit.app.data.Now
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.UserProfileEntity
import com.superfit.app.data.WorkoutImportPrefs
import com.superfit.app.domain.Ai
import com.superfit.app.domain.AiText
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class CoachTipTest {

    private val prefs = MemoryPrefs()
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private var calls = 0
    private var meals = emptyList<NutritionEntryEntity>()

    /** Two weeks of low-protein days, three meals each. */
    private fun twoWeeks() = (1..14).flatMap { d ->
        listOf(0, 4, 11).map { h ->
            NutritionEntryEntity(
                foodText = "Rice and dal",
                timestamp = Now.millis() - d * 86_400_000L - h * 3_600_000L,
                calories = 650.0,
                proteinG = 15.0,
                carbsG = 90.0,
                fatG = 15.0
            )
        }
    }

    private fun data() = CoachTipData(
        state = TodayState.build(
            today = Now.today().toString(), zone = TimeZone.currentSystemDefault(),
            profile = UserProfileEntity(age = 35, heightCm = 175.0, weightKg = 80.0, isMale = true), activity = null, sleep = null,
            nutrition = emptyList(), workouts = emptyList(), weightEntries = emptyList(), habit = null, allNutritionHistory = meals,
            importedWorkouts = emptyList(), importedCount = 0, workoutPrefs = WorkoutImportPrefs(MemoryPrefs()), prefs = MemoryPrefs()
        ),
        nutrition = meals,
        workouts = emptyList(),
        activity = emptyList(),
        sleep = emptyList(),
        weights = emptyList(),
        stepGoal = null,
        notes = emptyList()
    )

    private fun tip() = CoachTip({ prefs }, scope) { data() }

    private fun CoachTip.shown() = assertIs<CoachingInsightState.Success>(state.value).insight

    @BeforeTest
    fun ai() {
        meals = twoWeeks()
        Ai.text = AiText { _, _, _ ->
            calls++
            """{"title":"Worded by the AI","body":"This is what it means for you.","action":"Do this."}"""
        }
    }

    @Test
    fun theTipIsThereOnOpenBeforeTheAiAnswers() = runTest {
        val answer = CompletableDeferred<String>()
        Ai.text = AiText { _, _, _ -> answer.await() }
        val tip = tip()
        tip.show()
        val plain = tip.shown()
        assertTrue(plain.headline.isNotBlank() && plain.body.isNotBlank() && plain.action.isNotBlank())
        answer.complete("""{"title":"Worded by the AI","body":"This is what it means for you.","action":"Do this."}""")
        assertEquals("Worded by the AI", tip.shown().headline)
        assertEquals(plain.focusId, tip.shown().focusId)
        assertEquals(3, tip.left.value)
    }

    @Test
    fun openingAgainKeepsTheTipWithoutAskingTheAi() {
        tip().show()
        assertEquals(1, calls)
        tip().show()
        assertEquals(1, calls)
    }

    @Test
    fun anotherTipIsAlwaysOnAnotherSubjectAndStopsAtThreeADay() {
        val tip = tip()
        tip.show()
        val subjects = mutableListOf(tip.shown().focusId)
        repeat(5) {
            tip.another()
            if (tip.shown().focusId != subjects.last()) subjects += tip.shown().focusId
        }
        assertEquals(4, subjects.size)
        assertEquals(4, subjects.distinct().size)
        assertEquals(4, calls)
        assertEquals(0, tip.left.value)
    }

    @Test
    fun aTryThatCannotReachTheAiIsNotCounted() {
        val tip = tip()
        tip.show()
        Ai.text = AiText { _, _, _ -> error("offline") }
        val before = tip.shown().focusId
        tip.another()
        assertTrue(tip.shown().focusId != before)
        assertTrue(tip.shown().note != null)
        assertEquals(3, tip.left.value)
    }

    @Test
    fun aNewStyleRewritesTheSameTipForFree() {
        val tip = tip()
        tip.show()
        val before = tip.shown().focusId
        tip.reword()
        assertEquals(before, tip.shown().focusId)
        assertEquals(2, calls)
        assertEquals(3, tip.left.value)
        assertEquals(1, CoachInsightStore.memory(prefs).size)
    }

    @Test
    fun aNewPersonSeesWhatTheCoachDoesInsteadOfATip() {
        meals = emptyList()
        val tip = tip()
        tip.show()
        assertEquals(CoachingInsightState.Idle, tip.state.value)
        assertEquals(0, calls)
        meals = twoWeeks()
        tip.show()
        assertEquals("Worded by the AI", tip.shown().headline)
    }
}
