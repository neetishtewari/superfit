package com.superfit.app.ui.dashboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.data.userPrefs
import com.superfit.app.domain.LogKind
import com.superfit.app.domain.SpokenInput
import com.superfit.app.theme.*
import com.superfit.app.ui.camera.FoodCameraController
import com.superfit.app.ui.camera.FoodCameraScreen
import com.superfit.app.widget.WidgetPin
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinYearMonth

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the Coach tab; with [roast] it first asks the coach to roast the day. */
    onOpenCoach: (roast: Boolean) -> Unit = {},
    /** Opens a stats page in Progress, by its name ("STEPS"). */
    onOpenStats: (page: String) -> Unit = {},
    /** Goes up by one each time the Today tab is tapped while already on it: scroll back to the top. */
    reselectCount: Int = 0,
    onOpenRecap: (java.time.YearMonth) -> Unit = {},
    onOpenYearRecap: (Int) -> Unit = {},
    triggerVoiceLog: Boolean = false,
    triggerFavoritesLog: Boolean = false,
    onVoiceLogTriggeredHandled: () -> Unit = {},
    onFavoritesLogTriggeredHandled: () -> Unit = {},
    triggerPhotoLog: Boolean = false,
    onPhotoLogTriggeredHandled: () -> Unit = {},
    /** The widget's second line or workout button: "ACTIVITY", or "WORKOUT" to open the workout logger too. */
    triggerWidgetSide: String? = null,
    onWidgetSideHandled: () -> Unit = {}
) {
    val dashboardState by viewModel.dashboardState.collectAsState()
    val parsingState by viewModel.parsingState.collectAsState()
    val workoutParsingState by viewModel.workoutParsingState.collectAsState()
    val hasHealthConnectPermissions by viewModel.hasHealthConnectPermissions.collectAsState()
    val grantedPermissions by viewModel.grantedPermissions.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val coachingState by viewModel.coachingState.collectAsState()
    val recapOffer by viewModel.recapOffer.collectAsState()
    val yearOffer by viewModel.yearOffer.collectAsState()
    // Back from the recap, or the app left open overnight into the 1st: check the offer again.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        viewModel.refreshRecapOffer()
        onPauseOrDispose { }
    }
    val scrollState = rememberScrollState()
    LaunchedEffect(reselectCount) {
        if (reselectCount > 0) scrollState.animateScrollTo(0)
    }

    var logType by rememberSaveable { mutableStateOf("MEAL") }
    // Hidden for the rest of the visit once Add or Not now is tapped, even across tab switches.
    var widgetTipHidden by rememberSaveable { mutableStateOf(false) }

    var foodInputText by remember { mutableStateOf("") }

    var showFavoritesDialog by remember { mutableStateOf(false) }
    // Saveable so turning the phone while taking a photo keeps the camera open.
    var showFoodCamera by rememberSaveable { mutableStateOf(false) }
    val foodCameraController: FoodCameraController = viewModel()

    LaunchedEffect(triggerFavoritesLog) {
        if (triggerFavoritesLog) {
            showFavoritesDialog = true
        }
    }

    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    // Voice Quick-Log State variables
    var isListening by remember { mutableStateOf(false) }
    var voiceMessage by remember { mutableStateOf<String?>(null) }
    var voiceBannerColor by remember { mutableStateOf(Color.Transparent) }
    var showVoiceBanner by remember { mutableStateOf(false) }

    // Which mic started listening: Food's, Activity's, or the widget's and reminders' (either).
    var voiceKind by remember { mutableStateOf(LogKind.ANY) }

    // The phone's own voice-typing dialog, used when the in-app recognizer can't run on this phone.
    val systemSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        SpokenInput.fromGuesses(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS))
            ?.let { viewModel.smartLog(it.text, it.otherVersions, voiceKind) }
    }
    var showMicOffDialog by remember { mutableStateOf(false) }
    var voiceLiveText by remember { mutableStateOf("") }
    var voiceChecking by remember { mutableStateOf(false) }

    // Speech recognizer helper instantiation
    val speechHelper = remember {
        SpeechRecognizerHelper(
            context = context,
            onResult = { heard ->
                // Food's mic logs meals and Activity's workouts; the widget and reminders log either.
                viewModel.smartLog(heard.text, heard.otherVersions, voiceKind)
            },
            onError = { error ->
                voiceMessage = error
                voiceBannerColor = EnergeticCoral
                showVoiceBanner = true
            },
            onListeningStateChange = { listening ->
                isListening = listening
            },
            onLiveText = { voiceLiveText = it },
            onChecking = { voiceChecking = it },
            onNeedsSystemDialog = {
                try {
                    systemSpeechLauncher.launch(SpeechRecognizerHelper.systemDialogIntent(context))
                } catch (e: Exception) {
                    voiceMessage = "Voice input isn't available on this phone. Type your meal or use the camera instead."
                    voiceBannerColor = EnergeticCoral
                    showVoiceBanner = true
                }
            }
        )
    }

    // Permission launcher for microphone
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            speechHelper.startListening()
        } else {
            // Explain first. Jumping straight to system Settings looked like the app had closed.
            showMicOffDialog = true
        }
    }

    if (showMicOffDialog) {
        AlertDialog(
            onDismissRequest = { showMicOffDialog = false },
            title = { Text("Microphone is off for Superfit") },
            text = {
                Text(
                    "Superfit needs the microphone to hear what you ate or did. Nothing is recorded or kept. " +
                        "You can turn it on in Settings, or type your meal or use the camera instead."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMicOffDialog = false
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(context, "Please open Settings and allow the microphone for Superfit.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showMicOffDialog = false }) { Text("Not now") }
            }
        )
    }

    // Auto-dismiss voice feedback banner
    LaunchedEffect(showVoiceBanner) {
        if (showVoiceBanner) {
            kotlinx.coroutines.delay(4000)
            showVoiceBanner = false
        }
    }

    // Listen to parsing updates for success/error popups
    LaunchedEffect(parsingState) {
        val state = parsingState
        when (state) {
            is ParsingState.Success -> {
                voiceMessage = state.message ?: "Logged: ${state.foodText}"
                voiceBannerColor = NeonGreen
                showVoiceBanner = true
                viewModel.resetParsingState()
            }
            is ParsingState.Error -> {
                voiceMessage = state.message
                voiceBannerColor = EnergeticCoral
                showVoiceBanner = true
                viewModel.resetParsingState()
            }
            else -> {}
        }
    }

    LaunchedEffect(workoutParsingState) {
        val state = workoutParsingState
        when (state) {
            is ParsingState.Success -> {
                voiceMessage = state.message ?: "Logged: ${state.foodText}"
                voiceBannerColor = NeonGreen
                showVoiceBanner = true
                viewModel.resetWorkoutParsingState()
            }
            is ParsingState.Error -> {
                voiceMessage = state.message
                voiceBannerColor = EnergeticCoral
                showVoiceBanner = true
                viewModel.resetWorkoutParsingState()
            }
            else -> {}
        }
    }

    // Clean up voice listener on dispose
    DisposableEffect(Unit) {
        onDispose {
            speechHelper.destroy()
        }
    }

    // Health Connect Permission Launcher
    val requestPermissionsLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        viewModel.checkPermissions()
        viewModel.syncTelemetry()
    }

    // Health Connect's screen for workouts from other apps (Connect on the Activity card)
    val workoutPermissionsLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        viewModel.onWorkoutPermissionsResult(granted)
    }
    val workoutImportEnabled by viewModel.workoutImportEnabled.collectAsState()
    val workoutCardDismissed by viewModel.workoutCardDismissed.collectAsState()
    val usualDay by viewModel.usualDay.collectAsState()
    val yesterdayState by viewModel.yesterdayState.collectAsState()
    val showYesterday by viewModel.showYesterday.collectAsState()
    val todayDistance by viewModel.todayDistance.collectAsState()
    val workoutPermissionMissing by viewModel.workoutPermissionMissing.collectAsState()
    val workoutImportRunning by viewModel.workoutImportRunning.collectAsState()
    val duplicateWorkoutPrompt by viewModel.duplicateWorkoutPrompt.collectAsState()
    val pendingScaleReading by viewModel.pendingScaleReading.collectAsState()
    val personalBests by viewModel.personalBests.collectAsState()
    val stepGoal by viewModel.stepGoal.collectAsState()
    val stepGoalNoteDismissedOn by viewModel.stepGoalNoteDismissedOn.collectAsState()
    var showStepGoalSheet by remember { mutableStateOf(false) }
    // The card in the share preview, and the new best it shows (remembered once it's shared).
    var shareCard by remember { mutableStateOf<com.superfit.app.domain.ShareCard?>(null) }
    var shareBest by remember { mutableStateOf<com.superfit.app.domain.PersonalBest?>(null) }
    // The workout from the ready-to-share card, marked done once its card is shared.
    var shareOfferWorkout by remember { mutableStateOf<com.superfit.app.domain.WorkoutView?>(null) }
    val shareOffer by viewModel.shareOffer.collectAsState()

    // Auto sync on entry
    LaunchedEffect(Unit) {
        viewModel.syncTelemetry()
    }

    // Camera button on the home-screen widget
    LaunchedEffect(triggerPhotoLog) {
        if (triggerPhotoLog) {
            foodCameraController.reset()
            showFoodCamera = true
            onPhotoLogTriggeredHandled()
        }
    }

    // The widget's second line or workout button: the Activity side, with the workout logger for WORKOUT
    var openWorkoutLogger by remember { mutableStateOf(false) }
    LaunchedEffect(triggerWidgetSide) {
        if (triggerWidgetSide != null) {
            logType = "WORKOUT"
            if (triggerWidgetSide == "WORKOUT") openWorkoutLogger = true
            onWidgetSideHandled()
        }
    }

    // Trigger voice log from notifications and the widget mic
    LaunchedEffect(triggerVoiceLog) {
        if (triggerVoiceLog) {
            voiceKind = LogKind.ANY
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (hasPermission) {
                speechHelper.startListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            onVoiceLogTriggeredHandled()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ThemeBgStart)
    ) {
        if (showStepGoalSheet) {
            stepGoal?.let { goal ->
                StepGoalSheet(
                    goal = goal,
                    onSetOwn = { viewModel.setOwnStepGoal(it) },
                    onDismiss = { showStepGoalSheet = false },
                    onOpenStats = {
                        showStepGoalSheet = false
                        onOpenStats(com.superfit.app.domain.StatPage.STEPS.name)
                    }
                )
            }
        }

        if (showFoodCamera) {
            Dialog(
                onDismissRequest = { showFoodCamera = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                FoodCameraScreen(
                    controller = foodCameraController,
                    onLogged = { entry, isPackaged ->
                        com.superfit.app.data.UsageEvents.mealLogged(
                            when (foodCameraController.mode) {
                                com.superfit.app.ui.camera.CameraMode.BARCODE -> "barcode"
                                com.superfit.app.ui.camera.CameraMode.LABEL -> "label"
                                else -> "photo"
                            }
                        )
                        viewModel.addPhotoMeal(entry, isPackaged)
                        showFoodCamera = false
                    },
                    onClose = { showFoodCamera = false }
                )
            }
        }

        if (showFavoritesDialog) {
            val predictedFoods by viewModel.predictedFoods.collectAsState()
            FoodHistoryDialog(
                foods = predictedFoods,
                onDismiss = {
                    showFavoritesDialog = false
                    onFavoritesLogTriggeredHandled()
                },
                onFillInput = { foodText ->
                    foodInputText = foodText
                    showFavoritesDialog = false
                    onFavoritesLogTriggeredHandled()
                },
                onLogNow = { foodText ->
                    viewModel.parseAndAddMeal(foodText)
                    showFavoritesDialog = false
                    onFavoritesLogTriggeredHandled()
                }
            )
        }
        // Floating Success/Error Notification Banner
        AnimatedVisibility(
            visible = showVoiceBanner,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp, start = 16.dp, end = 16.dp)
                .zIndex(99f)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = ThemeCardBg),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, voiceBannerColor, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(voiceBannerColor)
                    )
                    Text(
                        text = voiceMessage ?: "",
                        color = ThemeTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        when (val state = dashboardState) {
            DashboardUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonGreen)
                }
            }
            DashboardUiState.NotInitialized -> {
                LaunchedEffect(Unit) {
                    onNavigateToOnboarding()
                }
            }
            is DashboardUiState.Success -> {
                // Pull down to sync with Health Connect (it also syncs on its own when Home opens).
                var refreshing by remember { mutableStateOf(false) }
                val refreshScope = rememberCoroutineScope()
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        refreshing = true
                        viewModel.syncTelemetry()
                        refreshScope.launch {
                            kotlinx.coroutines.delay(1200)
                            refreshing = false
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .verticalScroll(scrollState)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header Bar
                        DashboardHeader(
                            grantedPermissions = grantedPermissions,
                            hasHealthConnectPermissions = hasHealthConnectPermissions,
                            onNavigateToSettings = onNavigateToSettings
                        )

                        // Food / Activity: which part of today the cards below are about.
                        TodaySwitch(logType = logType, onSelect = { logType = it })

                        // Voice Quick Log Card (MEAL / WORKOUT tab switcher)
                        val isProcessing = parsingState is ParsingState.Loading || workoutParsingState is ParsingState.Loading
                        VoiceQuickLogCard(
                            openWorkoutLogger = openWorkoutLogger,
                            onWorkoutLoggerOpened = { openWorkoutLogger = false },
                            logType = logType,
                            isListening = isListening,
                            isProcessing = isProcessing,
                            isChecking = voiceChecking,
                            liveText = voiceLiveText,
                            onMicClick = {
                                voiceKind = if (logType == "MEAL") LogKind.MEAL else LogKind.WORKOUT
                                val hasPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED

                                if (hasPermission) {
                                    speechHelper.startListening()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onStopClick = {
                                speechHelper.stopListening()
                            },
                            onCameraClick = if (hasCamera) {
                                {
                                    foodCameraController.reset()
                                    showFoodCamera = true
                                }
                            } else {
                                null
                            }
                        )

                        // The year and the month can both be on Home (1 January); each closes on its own.
                        yearOffer?.let { year ->
                            com.superfit.app.ui.recap.YearRecapReadyCard(year, onOpen = { onOpenYearRecap(year) }, onClose = { viewModel.closeRecapOnHome("$year") })
                        }
                        recapOffer?.let { month ->
                            com.superfit.app.ui.recap.RecapReadyCard(month.toKotlinYearMonth(), onOpen = { onOpenRecap(month) }, onClose = { viewModel.closeRecapOnHome(month.toString()) })
                        }

                        // The ready-to-share card waits while the recap or a new best is offered.
                        shareOffer?.takeIf { recapOffer == null && yearOffer == null && personalBests.toOffer == null }?.let { workout ->
                            LaunchedEffect(workout.merged.primary.id) {
                                com.superfit.app.data.UsageEvents.shareOffer("shown", if (com.superfit.app.domain.ShareOffer.isRun(workout)) "run" else "walk")
                            }
                            ShareOfferCard(
                                workout = workout,
                                onShare = {
                                    shareOfferWorkout = workout
                                    shareCard = com.superfit.app.domain.ShareCards.activity(workout)
                                },
                                onDismiss = { viewModel.handleShareOffer(workout, shared = false) }
                            )
                        }

                        personalBests.toOffer?.let { best ->
                            NewBestCard(
                                best = best,
                                onShare = {
                                    shareBest = best
                                    shareCard = com.superfit.app.domain.ShareCards.best(best, isNew = true, today = LocalDate.now().toKotlinLocalDate())
                                },
                                onDismiss = { viewModel.acknowledgeBest(best) }
                            )
                        }

                        if (logType == "MEAL") {
                            // MEAL VIEW: Concentric Rings, Streak, Macros, Coach, and Track Your Meals
                            // 1. Concentric Activity & Target Rings (ABOVE THE FOLD)
                            CalorieRingsCard(state = state, stepGoal = stepGoal, onStepsClick = { showStepGoalSheet = true })

                            val stepDay = LocalDate.now().toKotlinLocalDate()
                            stepGoal?.takeIf { it.raisedOn(stepDay) && stepGoalNoteDismissedOn != stepDay.toString() }?.let { goal ->
                                StepGoalRaisedNote(goal = goal, onDismiss = viewModel::dismissStepGoalNote)
                            }

                            // Offers the home-screen widget on a day with a meal (see WidgetTip for when)
                            val widgetPrefs = remember { com.superfit.app.data.userPrefs(context) }
                            val widgetTipEligible = remember(state.mealDaysLogged, state.nutritionList.isNotEmpty()) {
                                com.superfit.app.data.WidgetTip.shouldShow(
                                    prefs = widgetPrefs,
                                    mealDays = state.mealDaysLogged,
                                    mealToday = state.nutritionList.isNotEmpty(),
                                    placed = WidgetPin.isPlaced(context),
                                    nowMillis = System.currentTimeMillis()
                                )
                            }
                            var showWidgetGuide by remember { mutableStateOf(false) }
                            // Once the widget is on the home screen, ask Health Connect (once) to let
                            // Superfit read while closed, so the widget's numbers stay fresh.
                            var askBackgroundAfterPin by remember { mutableStateOf(false) }
                            LaunchedEffect(askBackgroundAfterPin) {
                                if (!askBackgroundAfterPin) return@LaunchedEffect
                                repeat(60) {
                                    kotlinx.coroutines.delay(1000)
                                    if (WidgetPin.isPlaced(context)) {
                                        if (viewModel.healthConnectManager.needsBackgroundPermission()) {
                                            requestPermissionsLauncher.launch(setOf(com.superfit.app.data.HealthConnectManager.BACKGROUND_PERMISSION))
                                        }
                                        askBackgroundAfterPin = false
                                        return@LaunchedEffect
                                    }
                                }
                                askBackgroundAfterPin = false
                            }
                            if (widgetTipEligible && !widgetTipHidden) {
                                val canPin = remember { WidgetPin.canPin(context) }
                                WidgetTipCard(
                                    addLabel = if (canPin) "Add" else "Show me how",
                                    onAdd = {
                                        if (canPin && WidgetPin.requestPin(context)) {
                                            com.superfit.app.data.WidgetTip.added(widgetPrefs)
                                            widgetTipHidden = true
                                            askBackgroundAfterPin = true
                                        } else {
                                            showWidgetGuide = true
                                        }
                                    },
                                    onNotNow = {
                                        com.superfit.app.data.WidgetTip.notNow(widgetPrefs, System.currentTimeMillis())
                                        widgetTipHidden = true
                                    }
                                )
                            }
                            // People who added the widget before it could update in the background:
                            // explain once, then ask Health Connect on their tap.
                            var askFresh by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                askFresh = !widgetPrefs.getBoolean(WIDGET_FRESH_ASKED, false) &&
                                    WidgetPin.isPlaced(context) &&
                                    viewModel.healthConnectManager.needsBackgroundPermission()
                            }
                            if (askFresh) {
                                WidgetTipCard(
                                    title = "Keep your widget up to date",
                                    body = "Let Superfit read your steps, calories burned and workouts while it's closed, so the widget never shows old numbers.",
                                    addLabel = "Allow",
                                    countAsWidgetTip = false,
                                    onAdd = {
                                        com.superfit.app.data.UsageEvents.widgetTip("fresh_allow")
                                        widgetPrefs.putBoolean(WIDGET_FRESH_ASKED, true)
                                        askFresh = false
                                        requestPermissionsLauncher.launch(setOf(com.superfit.app.data.HealthConnectManager.BACKGROUND_PERMISSION))
                                    },
                                    onNotNow = {
                                        com.superfit.app.data.UsageEvents.widgetTip("fresh_not_now")
                                        widgetPrefs.putBoolean(WIDGET_FRESH_ASKED, true)
                                        askFresh = false
                                    }
                                )
                            }
                            if (showWidgetGuide) {
                                val setup = remember { com.superfit.app.widget.AndroidWidgetSetup(context.applicationContext) }
                                com.superfit.app.ui.widget.WidgetGuideSheet(
                                    setup = setup,
                                    onDismiss = { showWidgetGuide = false },
                                    onAdded = {
                                        com.superfit.app.data.WidgetTip.added(widgetPrefs)
                                        showWidgetGuide = false
                                        widgetTipHidden = true
                                    }
                                )
                            }

                            // "How is Superfit working for you?": once, after meals on 5 different days
                            val userPrefsForRate = remember { com.superfit.app.data.userPrefs(context) }
                            com.superfit.app.ui.settings.RateUsCard(
                                eligible = com.superfit.app.data.RateCard.shouldShow(
                                    mealDays = state.mealDaysLogged,
                                    done = false,
                                    otherCardShowing = (widgetTipEligible && !widgetTipHidden) || personalBests.toOffer != null
                                ),
                                prefs = userPrefsForRate
                            )

                            // 2. Daily Streak Header Card (Narrow Band)
                            StreakHeaderCard(
                                streakState = state.streakState,
                                onShare = { shareCard = streakShareCard(state) }
                            )

                            // 3. Daily Nutrient Ledger
                            NutrientLedgerCard(state = state)

                            // Quick weigh-in, so weight logging doesn't need the History tab
                            WeightQuickRow(
                                currentWeightKg = state.weightMetrics.currentWeightKg,
                                weightEntries = state.weightEntries,
                                onLogWeight = { weight, note -> viewModel.logWeight(weight, note) }
                            )

                            // 4. AI Daily Coach Insights Card
                            CoachInsightsCard(
                                coachingState = coachingState,
                                onRefresh = { viewModel.refreshCoachingInsight() },
                                onOpenChat = { onOpenCoach(false) },
                                onRoast = { onOpenCoach(true) }
                            )

                            // Diet Quality (a 7-day score) lives in Insights; Home stays about today.

                            // 5. Track Your Meals Card (With Text Box, Chips, and Logged List)
                            TrackMealsCard(
                                state = state,
                                predictedFoods = viewModel.predictedFoods.collectAsState().value,
                                canRetryLastMeal = viewModel.canRetryLastMeal,
                                onLogMeal = viewModel::parseAndAddMeal,
                                onRetryLastMeal = viewModel::retryLastMeal,
                                onDeleteMeal = viewModel::deleteMeal,
                                onUpdateMeal = viewModel::updateMeal,
                                parsingState = parsingState,
                                foodInputText = foodInputText,
                                onFoodInputChange = { foodInputText = it },
                                onViewAllFoods = { showFavoritesDialog = true },
                                mealSuggester = viewModel.mealSuggester.collectAsState().value
                            )
                        } else {
                            // WORKOUT VIEW: Activity & Performance, Sleep & Recovery
                            // One-time offer to bring in workouts from other apps
                            val offerWorkoutConnect = workoutPermissionMissing || (!workoutImportEnabled && !workoutCardDismissed)
                            if (offerWorkoutConnect && viewModel.healthConnectManager.isAvailable()) {
                                WorkoutConnectCard(
                                    onConnect = {
                                        workoutPermissionsLauncher.launch(com.superfit.app.data.WorkoutImporter.permissions)
                                    },
                                    onNotNow = { viewModel.dismissWorkoutCard() }
                                )
                            }

                            // 1. Activity & Performance Card
                            // Between midnight and waking up, yesterday's numbers instead of an empty day.
                            val night = (yesterdayState as? DashboardUiState.Success)?.takeIf { showYesterday }
                            ActivityPerformanceCard(
                                state = night ?: state,
                                vsUsual = if (night == null) viewModel.todayVsUsual(state, usualDay, todayDistance) else null,
                                onDeleteWorkout = { viewModel.deleteWorkout(it) },
                                onHideImportedWorkout = { viewModel.hideWorkout(it) },
                                workoutImportEnabled = workoutImportEnabled,
                                workoutImportRunning = workoutImportRunning,
                                onShareWorkout = { shareCard = it },
                                yesterday = night != null
                            )

                            // 2. Sleep & Readiness Recovery Dashboard
                            SleepRecoveryCard(state = night ?: state)
                        }

                        Spacer(modifier = Modifier.height(48.dp))
                    }
                }
            }
        }

        // Once, for people who signed up before "Pick your coach" existed.
        var askCoachStyle by remember { mutableStateOf(!com.superfit.app.data.CoachStyleStore.hasChosen(userPrefs(context))) }
        if (askCoachStyle) {
            CoachStyleChooserDialog(
                onChoose = { style ->
                    viewModel.setCoachStyle(style)
                    askCoachStyle = false
                }
            )
        }

        shareCard?.let { card ->
            com.superfit.app.ui.share.ShareCardSheet(
                card = card,
                onDismiss = {
                    shareCard = null
                    shareBest = null
                    shareOfferWorkout = null
                },
                onShared = {
                    shareBest?.let { viewModel.acknowledgeBest(it) }
                    shareOfferWorkout?.let { viewModel.handleShareOffer(it, shared = true) }
                }
            )
        }

        pendingScaleReading?.let { reading ->
            ScaleReadingDialog(
                reading = reading,
                onMe = { viewModel.answerScaleReading(isMe = true) },
                onNotMe = { viewModel.answerScaleReading(isMe = false) },
                onLater = { viewModel.postponeScaleReading() }
            )
        }

        duplicateWorkoutPrompt?.let { prompt ->
            DuplicateWorkoutDialog(
                prompt = prompt,
                onKeepImported = { viewModel.keepImportedWorkout() },
                onKeepBoth = { viewModel.keepBothWorkouts() }
            )
        }
    }
}

/** Food / Activity on Today, with icons, and a dot on Activity until it has been opened once. */
@Composable
private fun TodaySwitch(logType: String, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    var unseen by remember { mutableStateOf(com.superfit.app.data.SeenTabs.unseen(context, listOf("today_activity"))) }
    FoodActivitySwitch(
        side = logType,
        onSelect = { key ->
            if (key == "WORKOUT" && unseen.isNotEmpty()) {
                com.superfit.app.data.SeenTabs.markSeen(context, "today_activity")
                unseen = emptySet()
            }
            onSelect(key)
        },
        unseenActivity = unseen.isNotEmpty()
    )
}

/** Asked once whether Superfit may read while closed, for people who already had the widget. */
private const val WIDGET_FRESH_ASKED = "widget_fresh_asked"
