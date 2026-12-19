package com.superfit.app.widget

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.superfit.app.MainActivity
import com.superfit.app.R
import com.superfit.app.data.getUserSharedPrefs
import java.time.LocalDate
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/** Home-screen widget: calories left today, plus mic and camera buttons that open Superfit ready to log. */
class SuperfitWidget : GlanceAppWidget() {

    // Real size, so a narrow widget can stack the number above "kcal left".
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        provideContent {
            // Read inside the composition so a running widget session redraws when the snapshot changes.
            // The saved lines travel with the snapshot: a new line alone must still redraw.
            val saved by remember { snapshotChanges(context) }
                .collectAsState(initial = WidgetSnapshotStore.load(context) to WidgetSnapshotStore.loadLines(context))
            val snapshot = saved.first
            val today = LocalDate.now().toString()
            // The second line for now; none before the app has written today's (or with no numbers yet).
            val line = snapshot?.let { com.superfit.app.domain.WidgetLines.at(saved.second, System.currentTimeMillis()) }
            WidgetContent(context, widgetText(snapshot, today), line, hasCamera)
        }
    }

    companion object {
        const val ACTION_VOICE_LOG = "com.superfit.app.ACTION_VOICE_LOG"
        const val ACTION_PHOTO_LOG = "com.superfit.app.ACTION_PHOTO_LOG"
        const val ACTION_WORKOUT_LOG = "com.superfit.app.ACTION_WORKOUT_LOG"
        const val ACTION_ACTIVITY = "com.superfit.app.ACTION_WIDGET_ACTIVITY"

        /** Redraws every placed Superfit widget with the latest snapshot. */
        suspend fun refresh(context: Context) {
            runCatching { SuperfitWidget().updateAll(context) }
                .onFailure { android.util.Log.w("SuperfitWidget", "Widget refresh failed", it) }
        }
    }
}

/** Emits the saved snapshot each time the dashboard or a meal change writes a new one. */
private fun snapshotChanges(context: Context): Flow<Pair<WidgetSnapshot?, List<com.superfit.app.domain.TimedWidgetLine>>> = callbackFlow {
    val prefs = getUserSharedPrefs(context)
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != null && key.startsWith("widget_")) trySend(WidgetSnapshotStore.load(context) to WidgetSnapshotStore.loadLines(context))
    }
    prefs.registerOnSharedPreferenceChangeListener(listener)
    awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
}

class SuperfitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SuperfitWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        com.superfit.app.data.UsageEvents.widgetAdded()
        // A freshly placed widget has no second line yet: work it out now rather than waiting
        // for the next meal, workout or hourly health sync.
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                WidgetLineRefresher.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

private val TextPrimary = ColorProvider(Color.White)
private val TextSecondary = ColorProvider(Color(0xFFB4B4C8))
private val LineText = ColorProvider(Color(0xFFE8E8F0))
private val LineNudge = ColorProvider(Color(0xFF9FF0CF))

@Composable
private fun WidgetContent(context: Context, text: WidgetText, line: com.superfit.app.domain.WidgetLine?, hasCamera: Boolean) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_background))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clickable(actionStartActivity(openIntent(context, null))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val size = LocalSize.current
        val narrow = size.width < 250.dp
        // Wide enough (4 cells): a third button to log a workout.
        val workoutButton = size.width >= 300.dp
        Column(modifier = GlanceModifier.defaultWeight()) {
            when {
                text.subline == null -> Text(
                    text = text.headline,
                    style = TextStyle(color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    maxLines = 2
                )
                line != null -> {
                    Text(
                        text = text.headline,
                        style = TextStyle(color = TextPrimary, fontSize = if (narrow) 16.sp else 18.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    MoveLine(context, line, maxLines = if (size.height >= 100.dp) 3 else 2)
                }
                narrow -> {
                    // "1,240" on its own line, "kcal left" under it.
                    Text(
                        text = text.headline.substringBefore(' '),
                        style = TextStyle(color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = text.headline.substringAfter(' '),
                        style = TextStyle(color = TextSecondary, fontSize = 12.sp),
                        maxLines = 1
                    )
                }
                else -> {
                    Text(text = "Today", style = TextStyle(color = TextSecondary, fontSize = 12.sp))
                    Text(
                        text = text.headline,
                        style = TextStyle(color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(text = text.subline, style = TextStyle(color = TextSecondary, fontSize = 12.sp), maxLines = 1)
                }
            }
        }
        RoundButton(context, R.drawable.ic_widget_mic, "Log by voice", SuperfitWidget.ACTION_VOICE_LOG)
        if (hasCamera) {
            Spacer(modifier = GlanceModifier.width(8.dp))
            RoundButton(context, R.drawable.ic_widget_camera, "Log with camera", SuperfitWidget.ACTION_PHOTO_LOG)
        }
        if (workoutButton) {
            Spacer(modifier = GlanceModifier.width(8.dp))
            RoundButton(context, R.drawable.ic_widget_workout, "Log a workout", SuperfitWidget.ACTION_WORKOUT_LOG)
        }
    }
}

/** Today against a good day, or a moment to share; a tap opens the Activity side (or the workout logger). */
@Composable
private fun MoveLine(context: Context, line: com.superfit.app.domain.WidgetLine, maxLines: Int) {
    val icon = when (line.icon) {
        com.superfit.app.domain.WidgetIcon.DONE -> R.drawable.ic_widget_line_done
        com.superfit.app.domain.WidgetIcon.WALK -> R.drawable.ic_widget_line_walk
        com.superfit.app.domain.WidgetIcon.WORKOUT -> R.drawable.ic_widget_line_workout
        com.superfit.app.domain.WidgetIcon.TIME -> R.drawable.ic_widget_line_time
    }
    val action = if (line.tap == com.superfit.app.domain.WidgetTap.WORKOUT_LOG) SuperfitWidget.ACTION_WORKOUT_LOG else SuperfitWidget.ACTION_ACTIVITY
    Row(
        modifier = GlanceModifier.padding(top = 2.dp).clickable(actionStartActivity(openIntent(context, action))),
        verticalAlignment = Alignment.Top
    ) {
        Image(provider = ImageProvider(icon), contentDescription = null, modifier = GlanceModifier.size(14.dp).padding(top = 1.dp))
        Spacer(modifier = GlanceModifier.width(4.dp))
        Text(
            text = line.text,
            style = TextStyle(color = if (line.nudge) LineNudge else LineText, fontSize = 12.sp),
            maxLines = maxLines
        )
    }
}

@Composable
private fun RoundButton(context: Context, icon: Int, description: String, action: String) {
    Box(
        modifier = GlanceModifier
            .size(44.dp)
            .background(ImageProvider(R.drawable.widget_button_background))
            .clickable(actionStartActivity(openIntent(context, action))),
        contentAlignment = Alignment.Center
    ) {
        Image(provider = ImageProvider(icon), contentDescription = description, modifier = GlanceModifier.size(24.dp))
    }
}

/**
 * Mic and camera use the reminder notification's flags, so Superfit opens on Home and handles the action.
 * A plain tap on the numbers just brings Superfit forward without losing the screen the user was on.
 */
private fun openIntent(context: Context, action: String?): Intent =
    Intent(context, MainActivity::class.java).apply {
        if (action != null) {
            this.action = action
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        } else {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }
