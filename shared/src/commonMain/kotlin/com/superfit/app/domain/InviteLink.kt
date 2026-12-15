package com.superfit.app.domain

import kotlin.random.Random

/**
 * One invite link for both phones: a small page on Superfit's website that sends Android phones to
 * Google Play (with the inviter's code as Play's install referrer, so the new install knows it came
 * from an invite) and iPhones to the App Store. The code is random and says nothing about the person
 * (no name, email or account id). Used by "Invite family and friends" and by every shared card.
 */
object InviteLink {
    const val PAGE_URL = "https://superfit-cb643.web.app/get"
    const val SOURCE = "superfit_invite"
    const val CODE_LENGTH = 8

    // No 0/O, 1/I/L, so a code read aloud or retyped can't be mixed up.
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun newCode(random: Random = Random.Default): String = (1..CODE_LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    fun isValidCode(code: String?): Boolean = code != null && code.length == CODE_LENGTH && code.all { it in ALPHABET }

    /** The link for [code], or the plain page when there's no valid code. */
    fun url(code: String?): String = if (isValidCode(code)) "$PAGE_URL?i=$code" else PAGE_URL

    /** The invite code in a Google Play install referrer, or null when the install didn't come from an invite. */
    fun codeFromReferrer(referrer: String?): String? {
        if (referrer.isNullOrBlank()) return null
        val params = decode(referrer).split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else part.substring(0, eq) to decode(part.substring(eq + 1))
        }.toMap()
        if (params["utm_source"] != SOURCE) return null
        return params["utm_content"]?.takeIf { isValidCode(it) }
    }

    /** The message sent with "Invite family and friends". */
    fun inviteMessage(code: String?): String = "I'm using Superfit to keep up with food and workouts. You just say or snap what you ate. " +
        "Join me, it's more fun together: ${url(code)}"

    /** The line sent with share cards and the report. */
    fun shareText(code: String?): String = "Tracked with Superfit ${url(code)}"

    // Percent-decoding for referrer strings ("%3D" -> "="); anything malformed stays as it is.
    private fun decode(text: String): String {
        if ('%' !in text && '+' !in text) return text
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '%' && i + 2 < text.length) {
                val hex = text.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    out.append(hex.toChar())
                    i += 3
                    continue
                }
            }
            out.append(if (c == '+') ' ' else c)
            i++
        }
        return out.toString()
    }
}
