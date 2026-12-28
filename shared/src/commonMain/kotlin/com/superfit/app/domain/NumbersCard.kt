package com.superfit.app.domain

import kotlin.math.floor

/**
 * Several numbers on one share card, any of which can be the big one: a day's activity
 * ([DayNumbers]), a week's report ([WeekNumbers]) or a stats page ([StatNumbers]). The card is a workout card underneath, so it
 * has the same photo, styles and add-ons.
 */
sealed interface NumbersCard {
    /** A number the person can make the big one, and its name on the share screen. */
    data class Choice(val key: String, val label: String)

    /** Only the numbers there are; one at zero is never offered. */
    val choices: List<Choice>

    /** [card] with the number [key] big, the others under it, and the stand-out line that goes with it. */
    fun withLead(card: ShareCard.Activity, key: String): ShareCard.Activity

    /** The facts the AI may use for its coach line or roast, one per line. */
    fun facts(dateLine: String): String

    /** False when the card has nothing the AI may be told, so Coach and Roast aren't offered. */
    val aiReady: Boolean get() = true

    val coachSystem: String
    val roastSystem: String

    /** The card's name in the usage counts and the roast memory. */
    val type: String

    companion object {
        /** A card with nothing on it yet, for [withLead] to fill in. */
        fun blank(dateLine: String, numbers: NumbersCard): ShareCard.Activity =
            ShareCard.Activity(dateLine = dateLine, heading = "", bigValue = "", bigUnit = "", subtitle = null, stats = emptyList(), numbers = numbers)

        /** "2.1" for 2.19 times as much, "43%" for 1.43: rounded down, so a card never claims more than was done. Null under 20% more. */
        fun more(value: Double, before: Double): More? {
            if (before <= 0) return null
            val times = value / before
            return when {
                times >= 2 -> {
                    val tenths = floor(times * 10 + 1e-9).toInt()
                    More(times = if (tenths % 10 == 0) "${tenths / 10}" else LocalFormat.decimal(tenths / 10.0, 1), percent = null)
                }
                times >= 1.2 -> More(times = null, percent = floor((times - 1) * 100 + 1e-9).toInt())
                else -> null
            }
        }
    }

    /** How much more: [times] from double up, else [percent]. */
    data class More(val times: String?, val percent: Int?)
}
