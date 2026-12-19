package com.superfit.app

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.google.firebase.auth.FirebaseAuth
import com.superfit.app.data.AccountDeletion
import com.superfit.app.data.DataRepository
import com.superfit.app.data.GeminiKeyStore
import com.superfit.app.data.HealthConnectManager
import com.superfit.app.data.ReminderNotifications
import com.superfit.app.data.UsageEvents
import com.superfit.app.data.getUserSharedPrefs
import com.superfit.app.ui.auth.AndroidLoginScreen
import com.superfit.app.ui.auth.LoginViewModel
import com.superfit.app.ui.dashboard.CoachTab
import com.superfit.app.ui.dashboard.DashboardScreen
import com.superfit.app.ui.dashboard.DashboardViewModel
import com.superfit.app.ui.dashboard.SettingsScreen
import com.superfit.app.ui.history.HistoryScreen
import com.superfit.app.ui.history.HistoryViewModel
import com.superfit.app.ui.onboarding.AndroidOnboardingScreen
import com.superfit.app.ui.onboarding.OnboardingViewModel
import com.superfit.app.ui.recap.RecapScreen
import com.superfit.app.ui.recap.RecapViewModel
import java.time.YearMonth
import kotlinx.coroutines.launch

@Composable
fun MainNavigation(
    healthConnectManager: HealthConnectManager,
    repository: DataRepository,
    triggerVoiceLog: Boolean = false,
    triggerFavoritesLog: Boolean = false,
    triggerPhotoLog: Boolean = false,
    onVoiceLogTriggeredHandled: () -> Unit = {},
    onFavoritesLogTriggeredHandled: () -> Unit = {},
    onPhotoLogTriggeredHandled: () -> Unit = {},
    triggerWidgetSide: String? = null,
    onWidgetSideHandled: () -> Unit = {},
    openRecapMonth: String? = null,
    onOpenRecapHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    var startDestination by remember { mutableStateOf<NavKey?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser == null) {
            startDestination = Login
        } else {
            val localProfile = repository.getProfile()
            if (localProfile != null) {
                startDestination = Dashboard
            } else {
                // If local database was wiped but user is logged in, attempt to restore from Firestore
                try {
                    repository.firebaseSyncManager.syncAllDown()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                val hasProfile = repository.getProfile() != null
                startDestination = if (hasProfile) Dashboard else Onboarding
            }
            // Re-upload meals, workouts and weights that older versions failed to back up.
            coroutineScope.launch {
                repository.firebaseSyncManager.repairEntryBackupsOnce()
            }
        }
    }

    val startDest = startDestination
    if (startDest == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val backStack = rememberNavBackStack(startDest)

    // Tapping the "Your October is ready" notification opens the recap over Home.
    LaunchedEffect(openRecapMonth) {
        val month = openRecapMonth ?: return@LaunchedEffect
        if (backStack.lastOrNull() !in listOf(Login, Onboarding) && (runCatching { YearMonth.parse(month) }.isSuccess || month.matches(Regex("\\d{4}")))) backStack.add(Recap(month))
        onOpenRecapHandled()
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<Login> {
                val loginViewModel: LoginViewModel = viewModel {
                    LoginViewModel(repository)
                }
                AndroidLoginScreen(
                    viewModel = loginViewModel,
                    onLoginSuccess = {
                        coroutineScope.launch {
                            try {
                                repository.firebaseSyncManager.syncAllDown()
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                            val hasProfile = repository.getProfile() != null
                            backStack.removeLastOrNull()
                            if (hasProfile) {
                                backStack.add(Dashboard)
                            } else {
                                backStack.add(Onboarding)
                            }
                        }
                    }
                )
            }
            entry<Onboarding> {
                val onboardingViewModel: OnboardingViewModel = viewModel {
                    OnboardingViewModel(repository)
                }
                AndroidOnboardingScreen(
                    healthConnectManager = healthConnectManager,
                    viewModel = onboardingViewModel,
                    onOnboardingComplete = {
                        backStack.removeLastOrNull()
                        backStack.add(Dashboard)
                    },
                    onBack = if (backStack.size > 1) {
                        { backStack.removeLastOrNull() }
                    } else {
                        null
                    }
                )
            }
            entry<Dashboard> {
                AskForNotificationPermissionOnce()
                val dashboardViewModel: DashboardViewModel = viewModel {
                    DashboardViewModel(repository, context.applicationContext)
                }
                val historyViewModel: HistoryViewModel = viewModel {
                    HistoryViewModel(repository, context.applicationContext)
                }
                MainTabs(
                    goToToday = triggerVoiceLog || triggerPhotoLog || triggerFavoritesLog || triggerWidgetSide != null,
                    today = { reselectCount, openCoach, openStats ->
                        DashboardScreen(
                            viewModel = dashboardViewModel,
                            triggerVoiceLog = triggerVoiceLog,
                            triggerFavoritesLog = triggerFavoritesLog,
                            onVoiceLogTriggeredHandled = onVoiceLogTriggeredHandled,
                            onFavoritesLogTriggeredHandled = onFavoritesLogTriggeredHandled,
                            triggerPhotoLog = triggerPhotoLog,
                            onPhotoLogTriggeredHandled = onPhotoLogTriggeredHandled,
                            triggerWidgetSide = triggerWidgetSide,
                            onWidgetSideHandled = onWidgetSideHandled,
                            onNavigateToOnboarding = {
                                backStack.removeLastOrNull()
                                backStack.add(Onboarding)
                            },
                            onNavigateToSettings = {
                                backStack.add(Settings)
                            },
                            onOpenRecap = { month -> backStack.add(Recap(month.toString())) },
                            onOpenYearRecap = { year -> backStack.add(Recap("$year")) },
                            onOpenCoach = { roast ->
                                if (roast) dashboardViewModel.sendChatMessage(DashboardViewModel.ROAST_MY_DAY, how = "chip")
                                openCoach("card")
                            },
                            onOpenStats = openStats,
                            reselectCount = reselectCount
                        )
                    },
                    progress = { reselectCount, openStats, onStatsOpened ->
                        HistoryScreen(
                            viewModel = historyViewModel,
                            dashboardViewModel = dashboardViewModel,
                            onBack = {},
                            onOpenRecap = { month -> backStack.add(Recap(month.toString())) },
                            onOpenYearRecap = { year -> backStack.add(Recap("$year")) },
                            asTab = true,
                            reselectCount = reselectCount,
                            openStats = openStats,
                            onStatsOpened = onStatsOpened
                        )
                    },
                    coach = { CoachTab(dashboardViewModel) }
                )
            }
            entry<Recap> { key ->
                // "2026-11" is a month's recap, "2026" the year's.
                val wholeYear = key.month.length == 4
                val month = if (wholeYear) YearMonth.of(key.month.toInt(), 12) else YearMonth.parse(key.month)
                val recapViewModel: RecapViewModel = viewModel(key = "recap_${key.month}") {
                    RecapViewModel(repository, context.applicationContext, month, wholeYear)
                }
                RecapScreen(
                    viewModel = recapViewModel,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenSettings = { backStack.add(Settings) }
                )
            }
            entry<Settings> {
                LaunchedEffect(Unit) { UsageEvents.screenOpened("settings") }
                val dashboardViewModel: DashboardViewModel = viewModel {
                    DashboardViewModel(repository, context.applicationContext)
                }
                SettingsScreen(
                    viewModel = dashboardViewModel,
                    onBack = {
                        backStack.removeLastOrNull()
                    },
                    onDeleteAccount = {
                        coroutineScope.launch {
                            Toast.makeText(context, "Deleting your account…", Toast.LENGTH_SHORT).show()
                            // Cloud data first: once the account is gone, its data can no longer be deleted.
                            if (!repository.clearAllCloudData()) {
                                Toast.makeText(
                                    context,
                                    "Couldn't finish deleting your data. Check your internet connection and try again.",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@launch
                            }
                            // Clear the phone's copy while still signed in: once the account is
                            // gone, the signed-in user's database, chat and settings can't be found.
                            repository.clearAllLocalData()
                            getUserSharedPrefs(context).edit().clear().commit()
                            val deletion = repository.deleteAccount()
                            GeminiKeyStore.forgetOldKeys(context)
                            FirebaseAuth.getInstance().signOut()
                            val message = when (deletion) {
                                AccountDeletion.DELETED -> "Your account and data are deleted."
                                AccountDeletion.NEEDS_RECENT_SIGN_IN ->
                                    "Your data is deleted. For your security, sign in once more and tap Delete account again to remove the account."
                                AccountDeletion.FAILED ->
                                    "Your data is deleted, but the account couldn't be removed. Sign in and tap Delete account again."
                            }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            backStack.removeLastOrNull() // pop Settings
                            backStack.removeLastOrNull() // pop Dashboard
                            backStack.add(Login)
                        }
                    },
                    onSignOut = {
                        coroutineScope.launch {
                            FirebaseAuth.getInstance().signOut()
                            backStack.removeLastOrNull() // pop Settings
                            backStack.removeLastOrNull() // pop Dashboard
                            backStack.add(Login)
                        }
                    },
                    onNavigateToOnboarding = {
                        backStack.add(Onboarding)
                    }
                )
            }
            entry<History> {
                val historyViewModel: HistoryViewModel = viewModel {
                    HistoryViewModel(repository, context.applicationContext)
                }
                val dashboardViewModel: DashboardViewModel = viewModel {
                    DashboardViewModel(repository, context.applicationContext)
                }
                HistoryScreen(
                    viewModel = historyViewModel,
                    dashboardViewModel = dashboardViewModel,
                    onBack = {
                        backStack.removeLastOrNull()
                    },
                    onOpenRecap = { month -> backStack.add(Recap(month.toString())) },
                    onOpenYearRecap = { year -> backStack.add(Recap("$year")) }
                )
            }
        }
    )
}

/**
 * Shows Android's "Allow notifications?" prompt the first time the home screen opens, so the
 * daily reminder (on by default) can actually appear.
 */
@Composable
private fun AskForNotificationPermissionOnce() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (ReminderNotifications.shouldAskOnLaunch(context)) {
            ReminderNotifications.markAsked(context)
            launcher.launch(ReminderNotifications.PERMISSION)
        }
    }
}
