package com.superfit.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.superfit.app.data.CloudStore
import com.superfit.app.data.Feedback
import com.superfit.app.data.FeedbackDevice
import com.superfit.app.domain.AppLog
import com.superfit.app.domain.CoachStyle
import com.superfit.app.ui.settings.FeedbackHost
import com.superfit.app.ui.settings.PickedScreenshot
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.posix.memcpy
import platform.posix.uname
import platform.posix.utsname

/** The iPhone's side of "How is Superfit working for you?": the App Store, Apple's photo picker and Firestore. */
class IosFeedbackHost(
    private val shareCards: IosShareCards,
    override val store: CloudStore,
    private val uidOf: () -> String?,
    private val emailOf: () -> String?
) : FeedbackHost {
    override val storeName = "App Store"

    override fun openStoreForRating() {
        // Opens the App Store straight on the "Write a Review" page.
        val url = NSURL.URLWithString("https://apps.apple.com/app/id$APP_STORE_ID?action=write-review") ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    override fun device(): FeedbackDevice {
        val info = NSBundle.mainBundle.infoDictionary
        return FeedbackDevice(
            platform = "iPhone",
            appVersion = info?.get("CFBundleShortVersionString") as? String ?: "?",
            versionCode = (info?.get("CFBundleVersion") as? String)?.toLongOrNull() ?: 0,
            model = machine() ?: UIDevice.currentDevice.model,
            os = "iOS ${UIDevice.currentDevice.systemVersion}",
            locale = NSLocale.currentLocale.localeIdentifier.replace('_', '-')
        )
    }

    override fun signedInEmail(): String? = emailOf()

    override fun coachStyle(): String = CoachStyle.current.name

    override fun uid(): String? = uidOf()

    @Composable
    override fun rememberScreenshotPicker(onPicked: (PickedScreenshot?) -> Unit): () -> Unit {
        val latest by rememberUpdatedState(onPicked)
        return remember(shareCards) {
            {
                shareCards.pickPhoto(Feedback.SCREENSHOT_EDGE) { jpeg ->
                    latest(jpeg?.let { screenshot(it.bytesCopy()) })
                }
            }
        }
    }

    private fun screenshot(bytes: ByteArray): PickedScreenshot? = try {
        val image = Image.makeFromEncoded(bytes)
        // Apple's picker gives a high-quality JPEG; lower the quality until it fits.
        val jpeg = if (bytes.size <= Feedback.MAX_SCREENSHOT_BYTES) {
            bytes
        } else {
            listOf(75, 60, 45, 30).firstNotNullOfOrNull { q ->
                image.encodeToData(EncodedImageFormat.JPEG, q)?.bytes?.takeIf { it.size <= Feedback.MAX_SCREENSHOT_BYTES }
            }
        }
        jpeg?.let { PickedScreenshot(it, image.toComposeImageBitmap()) }
    } catch (e: Exception) {
        AppLog.w("IosFeedbackHost", "Couldn't read the picked screenshot", e)
        null
    }

    /** The phone's model code, such as "iPhone16,2" (UIDevice only says "iPhone"). */
    @OptIn(ExperimentalForeignApi::class)
    private fun machine(): String? = memScoped {
        val name = alloc<utsname>()
        if (uname(name.ptr) == 0) name.machine.toKString().takeIf { it.isNotBlank() } else null
    }

    private companion object {
        const val APP_STORE_ID = "6834018727"
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.bytesCopy(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return out
}
