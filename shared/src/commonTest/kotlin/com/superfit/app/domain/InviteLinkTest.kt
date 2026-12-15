package com.superfit.app.domain

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InviteLinkTest {
    @Test
    fun codesAreEightEasyToReadCharacters() {
        val code = InviteLink.newCode(Random(7))
        assertEquals(8, code.length)
        assertTrue(InviteLink.isValidCode(code))
        assertTrue(code.none { it in "01OIL" })
    }

    @Test
    fun oneLinkForBothPhones() {
        assertEquals("https://superfit-cb643.web.app/get?i=ABCD2345", InviteLink.url("ABCD2345"))
        assertEquals("https://superfit-cb643.web.app/get", InviteLink.url("bad"))
        assertEquals("Tracked with Superfit https://superfit-cb643.web.app/get?i=ABCD2345", InviteLink.shareText("ABCD2345"))
    }

    @Test
    fun readsTheCodeFromPlaysReferrerEncodedOrNot() {
        val plain = "utm_source=superfit_invite&utm_medium=share&utm_campaign=friend_invite&utm_content=ABCD2345"
        assertEquals("ABCD2345", InviteLink.codeFromReferrer(plain))
        val encoded = "utm_source%3Dsuperfit_invite%26utm_content%3DABCD2345"
        assertEquals("ABCD2345", InviteLink.codeFromReferrer(encoded))
    }

    @Test
    fun ignoresOtherInstalls() {
        assertNull(InviteLink.codeFromReferrer("utm_source=google-play&utm_medium=organic"))
        assertNull(InviteLink.codeFromReferrer("utm_source=superfit_invite&utm_content=lowercase"))
        assertNull(InviteLink.codeFromReferrer(null))
    }
}
