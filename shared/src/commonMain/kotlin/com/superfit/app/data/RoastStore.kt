package com.superfit.app.data

import com.superfit.app.domain.Ai
import com.superfit.app.domain.AppLog
import com.superfit.app.domain.RoastAngle
import com.superfit.app.domain.RoastEntry
import com.superfit.app.domain.RoastLines
import com.superfit.app.domain.RoastMemory
import com.superfit.app.domain.RoastPicker
import com.superfit.app.json.JSONArray
import com.superfit.app.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate

/**
 * The roasts this account already got, across the chat, workout cards and streak cards, so no
 * screen repeats another. Kept in the account's settings on the phone.
 */
class RoastStore(private val prefs: Prefs) {

    fun memory(): List<RoastEntry> = RoastMemory.decode(prefs.getString(KEY_MEMORY, null))

    fun remember(date: LocalDate, family: String, text: String) {
        if (text.isBlank()) return
        val next = RoastMemory.remember(memory(), RoastEntry(date, family, text))
        prefs.edit { putString(KEY_MEMORY, RoastMemory.encode(next)) }
    }

    /** The day's angles in the order to use them, kept for "Try another" on the roast's share card. */
    fun saveAngles(date: LocalDate, angles: List<RoastAngle>) {
        val list = JSONArray()
        angles.take(MAX_ANGLES).forEach { a ->
            list.put(
                JSONObject().apply {
                    put("f", a.family)
                    put("b", a.brief)
                    put("w", a.weight)
                    put("x", JSONArray(a.facts))
                }
            )
        }
        prefs.edit {
            putString(KEY_ANGLES_DAY, date.toString())
            putString(KEY_ANGLES, list.toString())
        }
    }

    fun angles(date: LocalDate): List<RoastAngle> {
        if (prefs.getString(KEY_ANGLES_DAY, null) != date.toString()) return emptyList()
        val list = runCatching { JSONArray(prefs.getString(KEY_ANGLES, null) ?: "[]") }.getOrNull() ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val facts = o.optJSONArray("x")
            RoastAngle(
                family = o.optString("f", ""),
                facts = facts?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
                brief = o.optString("b", ""),
                weight = o.optInt("w", 0)
            )
        }
    }

    /** The next saved angle for [date] that hasn't been used. */
    fun nextAngle(date: LocalDate): RoastAngle? = RoastPicker.pick(angles(date), memory(), date)

    /**
     * Asks the AI for a roast about [angle], keeping the first of its options that passes the checks
     * and isn't close to an earlier roast. Null when it can't be reached or nothing passes.
     */
    suspend fun write(system: String, facts: String, angle: RoastAngle?, maxWords: Int): String? {
        val recent = memory()
        repeat(2) {
            val raw = try {
                Ai.generate(
                    prompt = RoastLines.prompt(facts, angle, recent),
                    systemInstructionText = system + "\n" + RoastLines.OPTIONS.trimIndent(),
                    isJson = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("RoastStore", "Writing the roast failed", e)
                return null
            }
            RoastLines.choose(raw, facts, angle, recent, maxWords)?.let { return it }
        }
        return null
    }

    private companion object {
        const val KEY_MEMORY = "roast_memory"
        const val KEY_ANGLES = "roast_angles"
        const val KEY_ANGLES_DAY = "roast_angles_day"
        const val MAX_ANGLES = 12
    }
}
