package com.superfit.app.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric for the Android parts these tests touch.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CoachingEngineTest {

    private val today = LocalDate(2026, 10, 14)

    private fun finding(id: String, priority: Int, kind: FindingKind = FindingKind.CONCERN) = CoachFinding(
        id = id,
        area = CoachingEngine.areaOf(id),
        kind = kind,
        priority = priority,
        fact = "fact for $id",
        meaning = "meaning for $id",
        suggestion = "tip for $id"
    )

    private fun report(findings: List<CoachFinding>, checked: Set<String> = emptySet()) = CoachReport(
        findings = findings.sortedByDescending { it.priority },
        checkedAreas = checked,
        days = emptyList(),
        typicalDayCalories = 2000,
        completeDaysLastWeek = 5,
        loggedDaysLastWeek = 6,
        today = TodaySnapshot(800, 40, 90, listOf(MealSlot.BREAKFAST), emptyList(), 13),
        targetMeanings = listOf("Your 130g target is about 1.6g per kg of body weight.")
    )

    private fun said(daysAgo: Long, id: String, kind: FindingKind = FindingKind.CONCERN) =
        CoachMemoryEntry(today.minus(daysAgo.toInt(), DateTimeUnit.DAY), id, kind, "headline $id")

    @Test
    fun `the most important finding leads`() {
        val r = report(listOf(finding("veg_low", 60), finding("protein_low", 92)))
        assertEquals("protein_low", CoachingEngine.chooseFocus(r, emptyList(), today).id)
    }

    @Test
    fun `a subject gets a rest after the coach talks about it`() {
        val r = report(listOf(finding("protein_low", 92), finding("veg_low", 70)))
        assertEquals("veg_low", CoachingEngine.chooseFocus(r, listOf(said(1, "protein_low")), today).id)
        // Any finding in the same area rests, not just the same one.
        val sameArea = report(listOf(finding("protein_short_weekends", 92), finding("veg_low", 70)))
        assertEquals("veg_low", CoachingEngine.chooseFocus(sameArea, listOf(said(3, "protein_low")), today).id)
        // After the rest it can come back.
        assertEquals("protein_low", CoachingEngine.chooseFocus(r, listOf(said(5, "protein_low")), today).id)
    }

    @Test
    fun `an old cake isn't raised again, a new one is`() {
        val r = report(listOf(finding("treats_high", 72), finding("veg_low", 40)))
        val memory = listOf(said(2, "treats_high"), said(1, "habit_walk_after_meals", FindingKind.HABIT))
        // The cake was 3 days ago, before the coach mentioned treats.
        assertEquals("veg_low", CoachingEngine.chooseFocus(r, memory, today, lastTreatDay = today.minus(3, DateTimeUnit.DAY)).id)
        // A treat logged since then brings the subject back.
        assertEquals("treats_high", CoachingEngine.chooseFocus(r, memory, today, lastTreatDay = today).id)
    }

    @Test
    fun `quiet days get an everyday habit tip`() {
        val r = report(listOf(finding("protein_low", 92), finding("veg_low", 50)))
        val focus = CoachingEngine.chooseFocus(r, listOf(said(1, "protein_low")), today)
        assertEquals(FindingKind.HABIT, focus.kind)
        // The next one is a different habit, and an urgent pattern still wins over a habit.
        val next = CoachingEngine.chooseFocus(r, listOf(said(1, focus.id, FindingKind.HABIT), said(6, "protein_low")), today)
        assertEquals("protein_low", next.id)
        val after = CoachingEngine.habitFor(listOf(said(1, focus.id, FindingKind.HABIT)), today)
        assertTrue(after != null && after.id != focus.id)
        // A habit the user already keeps is never suggested.
        assertTrue(CoachingEngine.habitFor(emptyList(), today, kept = setOf("habit_walk_after_meals"))?.id != "habit_walk_after_meals")
    }

    @Test
    fun `habit tips never ask anyone to eat less`() {
        CoachingEngine.HABITS.forEach { h ->
            val text = "${h.fact} ${h.meaning} ${h.suggestion}".lowercase()
            listOf("eat less", "skip", "smaller portion", "cut calories", "fasting").forEach { assertTrue(h.id, !text.contains(it)) }
        }
    }

    @Test
    fun `a concern that cleared up becomes a follow-up win`() {
        val r = report(listOf(finding("protein_good", 50, FindingKind.WIN), finding("steps_down", 50)), checked = setOf("protein", "steps"))
        val focus = CoachingEngine.chooseFocus(r, listOf(said(3, "protein_low")), today)
        assertEquals("followup_protein", focus.id)
        assertEquals(FindingKind.WIN, focus.kind)
        assertTrue(focus.fact, focus.fact.startsWith("3 days ago I flagged your protein. fact for protein_good"))
    }

    @Test
    fun `a follow-up is only given once`() {
        val r = report(listOf(finding("steps_down", 50)), checked = setOf("protein", "steps"))
        val memory = listOf(said(1, "followup_protein", FindingKind.WIN), said(2, "habit_water", FindingKind.HABIT), said(3, "protein_low"))
        assertEquals("steps_down", CoachingEngine.chooseFocus(r, memory, today).id)
    }

    @Test
    fun `no follow-up while the area can't be judged`() {
        val r = report(listOf(finding("steps_down", 50)), checked = setOf("steps"))
        assertEquals("steps_down", CoachingEngine.chooseFocus(r, listOf(said(2, "habit_water", FindingKind.HABIT), said(3, "protein_low")), today).id)
    }

    @Test
    fun `with nothing to go on the coach helps the user get started`() {
        assertEquals("getting_started", CoachingEngine.chooseFocus(report(emptyList()), emptyList(), today).id)
    }

    @Test
    fun `another tip the same day is always on another subject`() {
        val r = report(listOf(finding("protein_low", 92), finding("veg_low", 60)))
        var memory = emptyList<CoachMemoryEntry>()
        val shown = (1..12).map {
            CoachingEngine.chooseFocus(r, memory, today).also { f ->
                memory = CoachMemory.remember(memory, CoachMemoryEntry(today, f.id, f.kind, "headline"))
            }.id
        }
        // Two findings and eight habits, then the one seen longest ago; never the same twice in a row.
        assertEquals(10, shown.take(10).distinct().size)
        assertEquals(shown.take(2), shown.takeLast(2))
        // A new coach style writes the same tip again.
        assertEquals("veg_low", CoachingEngine.chooseFocus(r, memory, today, keep = "veg_low").id)
    }

    @Test
    fun `the top subject does not come back every few days`() {
        val r = report(listOf(finding("protein_low", 92), finding("veg_low", 60), finding("topprotein_foods", 57, FindingKind.INSIGHT), finding("steps_good", 50, FindingKind.WIN)))
        var memory = emptyList<CoachMemoryEntry>()
        val days = (0..13).map { d ->
            val date = today.plus(d, DateTimeUnit.DAY)
            CoachingEngine.chooseFocus(r, memory, date).also { f -> memory = CoachMemory.remember(memory, CoachMemoryEntry(date, f.id, f.kind, "h")) }.id
        }
        assertTrue(days.toString(), days.count { it == "protein_low" } in 2..3)
        assertTrue(days.toString(), days.zipWithNext().none { (a, b) -> a == b })
        assertTrue(days.toString(), days.distinct().size >= 6)
    }

    @Test
    fun `gaps in the log only lead when there is nothing better to say`() {
        val r = report(listOf(finding("logging_gaps", 99, FindingKind.LOGGING), finding("steps_down", 50)))
        assertEquals("steps_down", CoachingEngine.chooseFocus(r, listOf(said(2, "habit_water", FindingKind.HABIT)), today).id)
    }

    @Test
    fun `reads the AI reply, with or without code fences`() {
        val focus = finding("protein_low", 92)
        val plain = CoachingEngine.parseResponse(
            """{"title":"Protein is short again.","body":"**72g** on most days. Eggs fix it.","action":"Add eggs at dinner."}""",
            focus,
            listOf("why"),
            "about 72g a day"
        )
        assertEquals("Protein is short again", plain.headline)
        assertEquals("**72g** on most days. Eggs fix it.", plain.body)
        assertEquals("Add eggs at dinner.", plain.action)
        assertEquals("protein_low", plain.focusId)

        val fenced = CoachingEngine.parseResponse("```json\n{\"title\":\"Hi\",\"body\":\"There\",\"action\":\"\"}\n```", focus, emptyList())
        assertEquals("Hi", fenced.headline)
        assertEquals("tip for protein_low", fenced.action)
    }

    @Test
    fun `falls back to the plain summary when the reply is unusable or makes up a number`() {
        val focus = finding("protein_low", 92)
        val why = listOf("fact", "meaning", "based on 5 days")
        val broken = CoachingEngine.parseResponse("{not json", focus, why)
        assertEquals("Protein has been running low", broken.headline)
        assertEquals("fact for protein_low meaning for protein_low", broken.body)
        assertEquals("tip for protein_low", broken.action)
        assertEquals(listOf("based on 5 days"), broken.why)

        fun reply(body: String, action: String) = CoachingEngine.parseResponse("""{"title":"T","body":"$body","action":"$action"}""", focus, why, "averaged 1,420 kcal")
        assertEquals("You averaged 1420 kcal.", reply("You averaged 1420 kcal.", "Eat well.").body)
        assertEquals(broken.body, reply("You averaged 1500 kcal.", "Eat well.").body)
        // A made-up number in the action only costs the action.
        assertEquals("You averaged 1,420 kcal.", reply("You averaged 1,420 kcal.", "Have 45g more.").body)
        assertEquals("tip for protein_low", reply("You averaged 1,420 kcal.", "Have 45g more.").action)
    }

    @Test
    fun `memory survives a round trip and keeps every subject of the day once`() {
        val first = CoachMemory.remember(emptyList(), CoachMemoryEntry(today, "veg_low", FindingKind.CONCERN, "Eat\tmore\nveg"))
        val second = CoachMemory.remember(first, CoachMemoryEntry(today, "protein_low", FindingKind.CONCERN, "Protein"))
        val again = CoachMemory.remember(second, CoachMemoryEntry(today, "protein_low", FindingKind.CONCERN, "Protein again"))
        val withOlder = CoachMemory.remember(again, CoachMemoryEntry(today.minus(1, DateTimeUnit.DAY), "sleep_low", FindingKind.CONCERN, "Sleep"))

        val decoded = CoachMemory.decode(CoachMemory.encode(withOlder))
        assertEquals(listOf("protein_low", "veg_low", "sleep_low"), decoded.map { it.focusId })
        assertEquals("Protein again", decoded.first().headline)
        assertEquals(today, decoded.first().date)
        assertEquals(FindingKind.CONCERN, decoded.first().focusKind)
        assertEquals("Eat more veg", CoachMemory.decode(CoachMemory.encode(first)).single().headline)
    }
}
