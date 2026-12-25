package com.superfit.app.data

import com.superfit.app.domain.CoachInsight
import com.superfit.app.domain.CoachMemory
import com.superfit.app.domain.CoachMemoryEntry
import com.superfit.app.domain.FindingKind
import kotlinx.datetime.LocalDate

/**
 * Keeps today's coach message for the home screen, plus a short memory of past messages, in the
 * account's settings on the phone. The same on Android and iPhone.
 */
object CoachInsightStore {
    private const val KEY_DATE = "coaching_insight_date"
    private const val KEY_TEXT = "coaching_insight_text"
    private const val KEY_HEADLINE = "coaching_insight_headline"
    private const val KEY_ACTION = "coaching_insight_action"
    private const val KEY_WHY = "coaching_insight_why"
    private const val KEY_FOCUS = "coaching_insight_focus"
    private const val KEY_KIND = "coaching_insight_kind"
    private const val KEY_NOTE = "coaching_insight_note"
    private const val KEY_MEMORY = "coach_memory"
    private const val KEY_BODY = "coaching_insight_body"
    private const val KEY_ALSO = "coaching_insight_also"
    private const val KEY_TOMORROW = "coaching_insight_tomorrow"
    private const val KEY_WRITTEN = "coaching_insight_written"
    private const val KEY_PLAIN = "coaching_insight_plain"
    private const val KEY_MORE_DAY = "coach_more_day"
    private const val KEY_MORE_COUNT = "coach_more_count"

    /** How many more tips a person can ask for in a day, like fresh roasts. */
    const val MORE_PER_DAY = 3

    fun moreLeft(prefs: Prefs, day: LocalDate): Int = (MORE_PER_DAY - more(prefs, day)).coerceAtLeast(0)

    fun countMore(prefs: Prefs, day: LocalDate) {
        val next = more(prefs, day) + 1
        prefs.edit {
            putString(KEY_MORE_DAY, day.toString())
            putInt(KEY_MORE_COUNT, next)
        }
    }

    private fun more(prefs: Prefs, day: LocalDate): Int =
        if (prefs.getString(KEY_MORE_DAY, null) == day.toString()) prefs.getInt(KEY_MORE_COUNT, 0) else 0

    /** When the saved tip was written. */
    fun writtenAt(prefs: Prefs): Long = prefs.getLong(KEY_WRITTEN, 0L)

    /** True while the saved tip is the app's own summary, waiting for the AI's wording. */
    fun isPlain(prefs: Prefs): Boolean = prefs.getBoolean(KEY_PLAIN, false)

    fun loadForDay(prefs: Prefs, date: LocalDate): CoachInsight? {
        if (prefs.getString(KEY_DATE, "") != date.toString()) return null
        val headline = prefs.getString(KEY_HEADLINE, null)
        if (headline.isNullOrBlank()) {
            // Saved by an older version of the app: plain text only.
            val text = prefs.getString(KEY_TEXT, null)
            if (text.isNullOrBlank()) return null
            return CoachInsight(text, "", emptyList(), "legacy", FindingKind.LOGGING)
        }
        return CoachInsight(
            headline = headline,
            action = prefs.getString(KEY_ACTION, "").orEmpty(),
            why = prefs.getString(KEY_WHY, "").orEmpty().lines().filter { it.isNotBlank() },
            focusId = prefs.getString(KEY_FOCUS, "").orEmpty(),
            focusKind = runCatching { FindingKind.valueOf(prefs.getString(KEY_KIND, "").orEmpty()) }
                .getOrDefault(FindingKind.LOGGING),
            note = prefs.getString(KEY_NOTE, null),
            body = prefs.getString(KEY_BODY, "").orEmpty(),
            also = prefs.getString(KEY_ALSO, "").orEmpty().lines().filter { it.isNotBlank() },
            forTomorrow = prefs.getBoolean(KEY_TOMORROW, false)
        )
    }

    fun memory(prefs: Prefs): List<CoachMemoryEntry> =
        CoachMemory.decode(prefs.getString(KEY_MEMORY, null))

    fun save(prefs: Prefs, date: LocalDate, insight: CoachInsight, plain: Boolean = false) {
        val memory = CoachMemory.remember(
            memory(prefs),
            CoachMemoryEntry(date, insight.focusId, insight.focusKind, insight.headline)
        )
        prefs.edit {
            putString(KEY_DATE, date.toString())
            putString(KEY_TEXT, insight.asText())
            putString(KEY_HEADLINE, insight.headline)
            putString(KEY_ACTION, insight.action)
            putString(KEY_WHY, insight.why.joinToString("\n"))
            putString(KEY_FOCUS, insight.focusId)
            putString(KEY_KIND, insight.focusKind.name)
            putString(KEY_NOTE, insight.note)
            putString(KEY_BODY, insight.body)
            putString(KEY_ALSO, insight.also.joinToString("\n"))
            putBoolean(KEY_TOMORROW, insight.forTomorrow)
            putLong(KEY_WRITTEN, Now.millis())
            putBoolean(KEY_PLAIN, plain)
            putString(KEY_MEMORY, CoachMemory.encode(memory))
        }
    }
}
