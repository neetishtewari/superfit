package com.superfit.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.superfit.app.data.DataRepository
import com.superfit.app.data.HealthConnectManager
import com.superfit.app.data.SuperfitDatabase
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.theme.ThemeConfig
import com.superfit.app.ui.components.LocalVoiceTyping
import com.superfit.app.ui.dashboard.androidVoiceTyping
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private lateinit var healthConnectManager: HealthConnectManager
    private lateinit var repository: DataRepository
    private val triggerVoiceLog = MutableStateFlow(false)
    private val triggerFavoritesLog = MutableStateFlow(false)
    private val triggerPhotoLog = MutableStateFlow(false)

    // The widget's second line or workout button: Today's Activity side ("ACTIVITY"), with the workout logger ("WORKOUT").
    private val triggerWidgetSide = MutableStateFlow<String?>(null)
    private val openRecap = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize database, manager and repository
        healthConnectManager = HealthConnectManager(applicationContext)
        repository = DataRepository(applicationContext, healthConnectManager)

        ThemeConfig.initialize(applicationContext)
        handleIntent(intent)

        enableEdgeToEdge()
        setContent {
            val systemDark = isSystemInDarkTheme()
            LaunchedEffect(systemDark) { ThemeConfig.onSystemDarkChanged(systemDark) }
            val isDark by ThemeConfig.isDarkTheme.collectAsState()
            // Status and nav bar icons follow the app's Light/Dark choice, not the phone's,
            // so the clock stays readable when the two differ.
            DisposableEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            SuperfitTheme(darkTheme = isDark) {
                // Shared screens use Android's voice typing for short answers.
                // Shared share cards use Android's photo picker and share sheet.
                val shareHost = remember { com.superfit.app.ui.share.AndroidShareCardHost(this@MainActivity) }
                // Rating and feedback use Google Play, the gallery picker and Firestore.
                val feedbackHost = remember { com.superfit.app.ui.settings.AndroidFeedbackHost(this@MainActivity) }
                CompositionLocalProvider(
                    LocalVoiceTyping provides { prompt, onText -> androidVoiceTyping(prompt, onText) },
                    com.superfit.app.ui.share.LocalShareCardHost provides shareHost,
                    com.superfit.app.ui.strength.LocalStrengthSets provides remember { com.superfit.app.ui.strength.StrengthSetsService(repository.log) },
                    com.superfit.app.ui.settings.LocalFeedbackHost provides feedbackHost
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        val triggerVoice by triggerVoiceLog.collectAsState()
                        val triggerFavs by triggerFavoritesLog.collectAsState()
                        val triggerPhoto by triggerPhotoLog.collectAsState()
                        val widgetSide by triggerWidgetSide.collectAsState()
                        val recapMonth by openRecap.collectAsState()
                        MainNavigation(
                            healthConnectManager = healthConnectManager,
                            repository = repository,
                            triggerVoiceLog = triggerVoice,
                            triggerFavoritesLog = triggerFavs,
                            triggerPhotoLog = triggerPhoto,
                            onVoiceLogTriggeredHandled = { triggerVoiceLog.value = false },
                            onFavoritesLogTriggeredHandled = { triggerFavoritesLog.value = false },
                            onPhotoLogTriggeredHandled = { triggerPhotoLog.value = false },
                            triggerWidgetSide = widgetSide,
                            onWidgetSideHandled = { triggerWidgetSide.value = null },
                            openRecapMonth = recapMonth,
                            onOpenRecapHandled = { openRecap.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == "com.superfit.app.ACTION_VOICE_LOG") {
            triggerVoiceLog.value = true
        } else if (intent?.action == "com.superfit.app.ACTION_FAVORITES_LOG") {
            triggerFavoritesLog.value = true
        } else if (intent?.action == "com.superfit.app.ACTION_PHOTO_LOG") {
            triggerPhotoLog.value = true
        } else if (intent?.action == com.superfit.app.widget.SuperfitWidget.ACTION_WORKOUT_LOG) {
            triggerWidgetSide.value = "WORKOUT"
            com.superfit.app.data.UsageEvents.widgetTap("workout")
        } else if (intent?.action == com.superfit.app.widget.SuperfitWidget.ACTION_ACTIVITY) {
            triggerWidgetSide.value = "ACTIVITY"
            com.superfit.app.data.UsageEvents.widgetTap("line")
        } else if (intent?.action == com.superfit.app.data.RecapNotificationWorker.ACTION_OPEN_RECAP) {
            openRecap.value = intent.getStringExtra(com.superfit.app.data.RecapNotificationWorker.EXTRA_MONTH)
        }
    }
}
