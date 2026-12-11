package com.superfit.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.pm.PackageInfoCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.superfit.app.data.AndroidCloudStore
import com.superfit.app.data.CloudStore
import com.superfit.app.data.Feedback
import com.superfit.app.data.FeedbackDevice
import com.superfit.app.domain.CoachStyle
import com.superfit.app.ui.share.loadPhoto
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Android's side of "How is Superfit working for you?": Google Play, the gallery picker and Firestore. */
class AndroidFeedbackHost(private val context: Context) : FeedbackHost {
    override val storeName = "Play Store"

    override fun openStoreForRating() {
        // The dev app has its own package name; ratings always go to the Play Store app.
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PLAY_PACKAGE"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PLAY_PACKAGE"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    override fun device(): FeedbackDevice {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val maker = Build.MANUFACTURER.replaceFirstChar { it.titlecase() }
        val model = if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL else "$maker ${Build.MODEL}"
        return FeedbackDevice(
            platform = "Android",
            appVersion = info.versionName ?: "?",
            versionCode = PackageInfoCompat.getLongVersionCode(info),
            model = model,
            os = "Android ${Build.VERSION.RELEASE}",
            locale = Locale.getDefault().toLanguageTag()
        )
    }

    override fun signedInEmail(): String? = FirebaseAuth.getInstance().currentUser?.email

    override fun coachStyle(): String = CoachStyle.current.name

    override val store: CloudStore by lazy { AndroidCloudStore(FirebaseFirestore.getInstance()) }

    override fun uid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    @Composable
    override fun rememberScreenshotPicker(onPicked: (PickedScreenshot?) -> Unit): () -> Unit {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    val picked = withContext(Dispatchers.IO) {
                        loadPhoto(context, uri, Feedback.SCREENSHOT_EDGE)?.let { bitmap ->
                            jpegUnder(bitmap, Feedback.MAX_SCREENSHOT_BYTES)?.let { PickedScreenshot(it, bitmap.asImageBitmap()) }
                        }
                    }
                    onPicked(picked)
                }
            }
        }
        return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    private companion object {
        const val PLAY_PACKAGE = "com.superfit.aifitness"
    }
}

/** The picture as a JPEG no bigger than [maxBytes], lowering the quality as needed; null if it can't fit. */
internal fun jpegUnder(bitmap: Bitmap, maxBytes: Int): ByteArray? {
    for (quality in listOf(75, 60, 45, 30)) {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= maxBytes) return out.toByteArray()
    }
    return null
}
