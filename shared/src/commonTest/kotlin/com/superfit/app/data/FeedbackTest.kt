package com.superfit.app.data

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest

class FeedbackTest {

    private val device = FeedbackDevice("Android", "1.0.65", 69, "Samsung SM-S921B", "Android 15", "en-IN")

    private class Store(private val behaviour: suspend () -> Unit = {}) : CloudStore {
        val docs = mutableMapOf<String, Map<String, Any>>()
        override suspend fun get(path: String) = docs[path]
        override suspend fun list(collectionPath: String) = emptyList<CloudDoc>()
        override suspend fun set(path: String, data: Map<String, Any>) {
            behaviour()
            docs[path] = data
        }
        override suspend fun setAll(writes: List<Pair<String, Map<String, Any>>>) = Unit
        override suspend fun delete(path: String) = Unit
        override suspend fun waitForPendingWrites() = Unit
    }

    @Test
    fun docHasTheWordsAndPhoneDetails() {
        val doc = Feedback.doc("  Love it  ", FeedbackKind.IDEA, null, device, "ROAST", null, 1_000L)
        assertEquals("Love it", doc["text"])
        assertEquals("idea", doc["kind"])
        assertEquals("1.0.65", doc["appVersion"])
        assertEquals(69L, doc["versionCode"])
        assertEquals("Android", doc["platform"])
        assertEquals("ROAST", doc["coachStyle"])
        assertEquals(1_000L, doc["createdAt"])
        assertEquals("new", doc["status"])
        assertNull(doc["email"])
        assertNull(doc["screenshot"])
    }

    @Test
    fun emailOnlyWhenGiven() {
        assertEquals("a@b.com", Feedback.doc("x", null, " a@b.com ", device, null, null, 0)["email"])
        assertNull(Feedback.doc("x", null, "  ", device, null, null, 0)["email"])
        assertEquals("none", Feedback.doc("x", null, null, device, null, null, 0)["kind"])
    }

    @Test
    fun textIsCapped() {
        val doc = Feedback.doc("a".repeat(Feedback.MAX_TEXT + 50), null, null, device, null, null, 0)
        assertEquals(Feedback.MAX_TEXT, (doc["text"] as String).length)
    }

    @Test
    fun screenshotIsBase64AndOversizeIsDropped() {
        val small = Feedback.doc("x", null, null, device, null, byteArrayOf(1, 2, 3), 0)
        assertEquals("AQID", small["screenshot"])
        val big = Feedback.doc("x", null, null, device, null, ByteArray(Feedback.MAX_SCREENSHOT_BYTES + 1), 0)
        assertNull(big["screenshot"])
    }

    @Test
    fun idsSortByTime() {
        val a = Feedback.newId(1_000L, Random(1))
        val b = Feedback.newId(2_000L, Random(1))
        assertTrue(a.startsWith("1000-") && a.length == 13)
        assertTrue(a < b)
    }

    @Test
    fun canSendNeedsWords() {
        assertFalse(Feedback.canSend("   "))
        assertTrue(Feedback.canSend("hi"))
    }

    @Test
    fun sentIntoTheUsersOwnFolder() = runTest {
        val store = Store()
        assertEquals(FeedbackResult.SENT, Feedback.send(store, "u1", mapOf("text" to "hi"), 5L))
        assertTrue(store.docs.keys.single().startsWith("users/u1/feedback/5-"))
    }

    @Test
    fun signedOutCantSend() = runTest {
        assertEquals(FeedbackResult.FAILED, Feedback.send(Store(), null, mapOf("text" to "hi"), 5L))
    }

    @Test
    fun offlineIsQueuedAndErrorsFail() = runTest {
        assertEquals(FeedbackResult.QUEUED, Feedback.send(Store { awaitCancellation() }, "u1", mapOf(), 5L, waitMs = 100))
        assertEquals(FeedbackResult.FAILED, Feedback.send(Store { error("denied") }, "u1", mapOf(), 5L))
    }

    @Test
    fun rateCardOnceAfterFiveMealDays() {
        assertFalse(RateCard.shouldShow(mealDays = 4, done = false, otherCardShowing = false))
        assertTrue(RateCard.shouldShow(mealDays = 5, done = false, otherCardShowing = false))
        assertFalse(RateCard.shouldShow(mealDays = 9, done = true, otherCardShowing = false))
        assertFalse(RateCard.shouldShow(mealDays = 9, done = false, otherCardShowing = true))
        val prefs = MemoryPrefs()
        assertFalse(RateCard.isDone(prefs))
        RateCard.markDone(prefs)
        assertTrue(RateCard.isDone(prefs))
    }
}
