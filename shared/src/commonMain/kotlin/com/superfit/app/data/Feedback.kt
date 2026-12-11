package com.superfit.app.data

import com.superfit.app.domain.AppLog
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/** What a piece of feedback is about, as the person picked it (optional). */
enum class FeedbackKind(val id: String, val label: String) {
    PROBLEM("problem", "Something's not working"),
    IDEA("idea", "Idea"),
    OTHER("other", "Other")
}

/** The phone and app details sent with feedback, listed on the form before anything is sent. */
data class FeedbackDevice(
    /** "Android" or "iPhone". */
    val platform: String,
    val appVersion: String,
    val versionCode: Long,
    /** e.g. "Samsung SM-S921B" or "iPhone16,2". */
    val model: String,
    /** e.g. "Android 15" or "iOS 18.1". */
    val os: String,
    /** e.g. "en-IN". */
    val locale: String
) {
    /** One line for the form: what will be sent along. */
    val summary: String get() = "Superfit $appVersion ($versionCode) · $model · $os · $locale"
}

/** What happened when feedback was sent. */
enum class FeedbackResult { SENT, QUEUED, FAILED }

/**
 * Feedback people send from Settings or the Today card. Saved to the person's own cloud folder
 * (users/{uid}/feedback/{id}); a Firebase server step (functions/index.js) emails each new one to the
 * support inbox. Deleting the account deletes these too (CloudBackup.USER_COLLECTIONS).
 */
object Feedback {
    const val MAX_TEXT = 3000

    /** A picked screenshot is shrunk until it fits under this, so the saved document stays well under Firestore's 1 MB. */
    const val MAX_SCREENSHOT_BYTES = 600_000

    /** Longest side of a screenshot, in pixels: plenty to read a screen. */
    const val SCREENSHOT_EDGE = 1280

    const val COLLECTION = "feedback"

    /** The saved document's fields. [email] only when the person agreed to be emailed back. */
    @OptIn(ExperimentalEncodingApi::class)
    fun doc(
        text: String,
        kind: FeedbackKind?,
        email: String?,
        device: FeedbackDevice,
        coachStyle: String?,
        screenshotJpeg: ByteArray?,
        nowMs: Long
    ): Map<String, Any> = buildMap {
        put("text", text.trim().take(MAX_TEXT))
        put("kind", kind?.id ?: "none")
        email?.trim()?.takeIf { it.isNotEmpty() }?.let { put("email", it) }
        put("platform", device.platform)
        put("appVersion", device.appVersion)
        put("versionCode", device.versionCode)
        put("model", device.model)
        put("os", device.os)
        put("locale", device.locale)
        coachStyle?.let { put("coachStyle", it) }
        put("createdAt", nowMs)
        put("status", "new")
        screenshotJpeg?.takeIf { it.isNotEmpty() && it.size <= MAX_SCREENSHOT_BYTES }?.let {
            put("screenshot", Base64.encode(it))
        }
    }

    /** A new document id: time first so they sort by when they were sent, then random letters. */
    fun newId(nowMs: Long, random: Random = Random.Default): String {
        val letters = "abcdefghijklmnopqrstuvwxyz0123456789"
        return "$nowMs-" + (1..8).map { letters[random.nextInt(letters.length)] }.joinToString("")
    }

    /** True when [text] says something worth sending. */
    fun canSend(text: String) = text.isNotBlank()

    /**
     * Saves the feedback. A save only completes once the server has it, so after [waitMs] it is
     * reported as [FeedbackResult.QUEUED]: the cloud database keeps it and sends it when the
     * phone is back online.
     */
    suspend fun send(store: CloudStore, uid: String?, data: Map<String, Any>, nowMs: Long, waitMs: Long = 8_000): FeedbackResult {
        val user = uid ?: return FeedbackResult.FAILED
        return try {
            withTimeout(waitMs) { store.set("users/$user/$COLLECTION/${newId(nowMs)}", data) }
            FeedbackResult.SENT
        } catch (e: TimeoutCancellationException) {
            FeedbackResult.QUEUED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Feedback", "Couldn't send feedback: ${e.message}", e)
            FeedbackResult.FAILED
        }
    }
}

/**
 * The one "How is Superfit working for you?" card on Today: shown once, after meals are logged on
 * [MEAL_DAYS] different days, and gone for good after any of its buttons. It is the app's only
 * rating ask (the old automatic Google Play pop-up was removed).
 */
object RateCard {
    const val MEAL_DAYS = 5
    private const val KEY_DONE = "rate_card_done"

    fun shouldShow(mealDays: Int, done: Boolean, otherCardShowing: Boolean): Boolean =
        mealDays >= MEAL_DAYS && !done && !otherCardShowing

    fun isDone(prefs: Prefs): Boolean = prefs.getBoolean(KEY_DONE, false)

    fun markDone(prefs: Prefs) = prefs.edit { putBoolean(KEY_DONE, true) }
}
