package com.superfit.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.superfit.app.data.Now
import com.superfit.app.data.UsageEvents
import com.superfit.app.domain.LogKind
import com.superfit.app.domain.PersonalBest
import com.superfit.app.domain.ShareCard
import com.superfit.app.domain.ShareCards
import com.superfit.app.domain.ShareOffer
import com.superfit.app.domain.WorkoutView
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.camera.PhotoCamera
import com.superfit.app.ui.camera.PhotoKind
import com.superfit.app.ui.camera.PhotoKindSheet
import com.superfit.app.ui.camera.PhotoLog
import com.superfit.app.ui.camera.PhotoLogOverlay
import com.superfit.app.ui.camera.PhotoLogState
import com.superfit.app.ui.share.LocalShareCardHost
import com.superfit.app.ui.share.ShareCardSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Today on the iPhone, with the same Food / Activity switch and shared cards Android shows.
 * Food: calorie rings, streak, nutrients, weigh-in and meals. Activity: steps and workouts next to
 * the usual, then sleep, from Apple Health once it's connected. [footer] holds what the iPhone still
 * adds for now.
 */
@Composable
fun TodayScreen(
    model: TodayModel,
    onOpenSettings: () -> Unit = {},
    /** Opens Superfit's page in the phone's own Settings, for turning the microphone back on. */
    onOpenPhoneSettings: () -> Unit = {},
    /** The camera for "Snap your plate", with what happens to its pictures; null hides the button. */
    camera: PhotoCamera? = null,
    photoLog: PhotoLog? = null,
    /** The widget's mic or camera, done once Today is showing; [onLaunchHandled] clears it. */
    launch: TodayLaunch? = null,
    onLaunchHandled: () -> Unit = {},
    /** Opens the coach chat (with a roast asked for, in Roast me style); null hides "Chat with coach". */
    onOpenCoach: ((roast: Boolean) -> Unit)? = null,
    /** Last month's recap card while Home offers it (from the 1st); null when there's none. */
    recapCard: (@Composable () -> Unit)? = null,
    /** Opens a stats page in Progress, by its name ("STEPS"); null hides the links to it. */
    onOpenStats: ((page: String) -> Unit)? = null,
    /** Adding the home-screen widget, offered on Today now and then (see WidgetTip); null never offers it. */
    widgetSetup: com.superfit.app.ui.widget.WidgetSetup? = null,
    footer: @Composable () -> Unit = {}
) {
    val state by model.state.collectAsState()
    val usualDay by model.usualDay.collectAsState()
    val yesterdayState by model.yesterdayState.collectAsState()
    val showYesterday by model.showYesterday.collectAsState()
    val stepGoal by model.stepGoal.collectAsState()
    val stepGoalNoteDismissedOn by model.stepGoalNoteDismissedOn.collectAsState()
    val coaching by model.coaching.collectAsState()
    val moreTipsLeft by model.moreTipsLeft.collectAsState()
    // Today's tip as soon as the numbers are in, and again once a new person logs their first meal.
    val nothingLogged = (state as? DashboardUiState.Success)?.nutritionList?.isEmpty()
    LaunchedEffect(model, nothingLogged) { if (nothingLogged != null) model.showCoachTip() }
    val healthAsked by model.healthAsked.collectAsState()
    val distanceKm by model.distanceKm.collectAsState()
    val exerciseMinutes by model.exerciseMinutes.collectAsState()
    val workoutImportEnabled by model.workoutImportEnabled.collectAsState()
    val workoutImportRunning by model.workoutImportRunning.collectAsState()
    val pendingScaleReading by model.pendingScaleReading.collectAsState()
    // The share screen, and the "ready to share" run or walk (as on Android).
    val shareHost = LocalShareCardHost.current
    var shareCard by remember { mutableStateOf<ShareCard?>(null) }
    var shareOfferWorkout by remember { mutableStateOf<WorkoutView?>(null) }
    var shareBest by remember { mutableStateOf<PersonalBest?>(null) }
    val bests by model.personalBests.collectAsState()
    var shareOffer by remember { mutableStateOf<WorkoutView?>(null) }
    var shareOfferCheck by remember { mutableStateOf(0) }
    val importedToday = (state as? DashboardUiState.Success)?.importedWorkouts
    LaunchedEffect(importedToday, shareOfferCheck) { shareOffer = model.shareOffer(shareHost.prefs) }
    var showStepGoalSheet by remember { mutableStateOf(false) }
    var side by rememberSaveable { mutableStateOf("MEAL") }
    var openWorkoutLogger by remember { mutableStateOf(false) }
    val parsing by model.parsing.collectAsState()
    val predictedFoods by model.predictedFoods.collectAsState()
    val mealSuggester by model.mealSuggester.collectAsState()
    var foodInput by remember { mutableStateOf("") }
    var showAllFoods by remember { mutableStateOf(false) }
    val voice = model.voiceLog?.takeIf { it.available }
    val noVoice = remember { VoiceIdle() }
    val voiceUi by (voice?.ui ?: noVoice.ui).collectAsState()
    val voiceNotice by (voice?.notice ?: noVoice.notice).collectAsState()
    val micOff by (voice?.micOff ?: noVoice.micOff).collectAsState()
    var banner by remember { mutableStateOf<LogBanner?>(null) }
    val photoCamera = camera?.takeIf { photoLog != null && it.isAvailable() }
    var showPhotoKinds by remember { mutableStateOf(false) }
    // The camera opens once the sheet has gone, so Apple's camera isn't shown on the closing sheet.
    var pendingCamera by remember { mutableStateOf<PhotoKind?>(null) }
    val idlePhoto = remember { MutableStateFlow<PhotoLogState>(PhotoLogState.Idle) }
    val photoState by (photoLog?.state ?: idlePhoto).collectAsState()
    val openCamera: (PhotoKind) -> Unit = { kind ->
        photoLog?.close()
        photoCamera?.take(
            kind,
            onPhoto = { photoLog?.onPhoto(kind, it) },
            onBarcode = { photoLog?.onBarcode(it) },
            onError = { banner = LogBanner(it, isError = true) }
        )
    }

    // What was logged, or why it couldn't be, slides in at the top for a few seconds, as on Android.
    LaunchedEffect(parsing) {
        when (val p = parsing) {
            is ParsingState.Success -> banner = LogBanner(p.message ?: "Logged: ${p.foodText}", isError = false)
            is ParsingState.Error -> banner = LogBanner(p.message, isError = true)
            else -> return@LaunchedEffect
        }
        model.resetParsing()
    }
    LaunchedEffect(voiceNotice) {
        voiceNotice?.let {
            banner = LogBanner(it, isError = true)
            voice?.dismissNotice()
        }
    }
    LaunchedEffect(pendingCamera) {
        pendingCamera?.let { kind ->
            delay(400)
            openCamera(kind)
            pendingCamera = null
        }
    }
    // The widget's mic or camera: on the Food side, once today's numbers are showing.
    val ready = state is DashboardUiState.Success
    LaunchedEffect(launch, ready) {
        if (launch == null || !ready) return@LaunchedEffect
        side = "MEAL"
        UsageEvents.widgetTap(
            when (launch) {
                TodayLaunch.VOICE -> "mic"
                TodayLaunch.CAMERA -> "camera"
                TodayLaunch.WORKOUT -> "workout"
                TodayLaunch.ACTIVITY -> "line"
            }
        )
        when (launch) {
            TodayLaunch.VOICE -> voice?.start(LogKind.MEAL)
            TodayLaunch.CAMERA -> if (photoCamera != null) pendingCamera = PhotoKind.MEAL
            TodayLaunch.WORKOUT -> {
                side = "WORKOUT"
                openWorkoutLogger = true
            }
            TodayLaunch.ACTIVITY -> side = "WORKOUT"
        }
        onLaunchHandled()
    }
    LaunchedEffect(banner) {
        if (banner != null) {
            delay(4000)
            banner = null
        }
    }
    // Leaving Today stops the mic without logging half a sentence.
    DisposableEffect(voice) { onDispose { voice?.cancel() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SuperfitTheme.colors.bgStart)
    ) {
        when (val s = state) {
            DashboardUiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = NeonGreen)
            DashboardUiState.NotInitialized -> Column(
                modifier = Modifier.systemBarsPadding().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "Setting up your profile…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = SuperfitTheme.colors.textPrimary
                )
                footer()
            }
            is DashboardUiState.Success -> Column(
                modifier = Modifier
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DashboardHeader(grantedPermissions = emptySet(), hasHealthConnectPermissions = true, onNavigateToSettings = onOpenSettings)
                FoodActivitySwitch(side = side, onSelect = {
                    voice?.cancel()
                    side = it
                })
                if (voice != null) {
                    val kind = if (side == "MEAL") LogKind.MEAL else LogKind.WORKOUT
                    // Only the mic that's listening shows it; the other side's waits.
                    val mine = voiceUi.listening && voiceUi.kind == kind
                    VoiceQuickLogCard(
                        logType = if (side == "MEAL") "MEAL" else "WORKOUT",
                        isListening = mine,
                        isChecking = mine && voiceUi.checking,
                        liveText = if (mine) voiceUi.liveText else "",
                        isProcessing = parsing is ParsingState.Loading,
                        onMicClick = { voice.start(kind) },
                        onStopClick = voice::stop,
                        onCameraClick = photoCamera?.let { { showPhotoKinds = true } },
                        openWorkoutLogger = openWorkoutLogger,
                        onWorkoutLoggerOpened = { openWorkoutLogger = false }
                    )
                }
                recapCard?.invoke()
                // The ready-to-share card waits while the recap or a new best is offered, as on Android.
                shareOffer?.takeIf { bests.toOffer == null && recapCard == null }?.let { workout ->
                    LaunchedEffect(workout.merged.primary.id) { UsageEvents.shareOffer("shown", offerType(workout)) }
                    ShareOfferCard(
                        workout = workout,
                        onShare = {
                            shareOfferWorkout = workout
                            shareCard = ShareCards.activity(workout)
                        },
                        onDismiss = {
                            UsageEvents.shareOffer("dismissed", offerType(workout))
                            shareHost.prefs.markOfferHandled(workout.merged.primary.id)
                            shareOfferCheck++
                        }
                    )
                }
                bests.toOffer?.let { best ->
                    NewBestCard(
                        best = best,
                        onShare = {
                            shareBest = best
                            shareCard = ShareCards.best(best, isNew = true, today = Now.today())
                        },
                        onDismiss = { model.acknowledgeBest(best) }
                    )
                }
                if (side == "MEAL") {
                    CalorieRingsCard(state = s, stepGoal = stepGoal, onStepsClick = { showStepGoalSheet = true })
                    val day = Now.today()
                    stepGoal?.takeIf { it.raisedOn(day) && stepGoalNoteDismissedOn != day.toString() }?.let { goal ->
                        StepGoalRaisedNote(goal = goal, onDismiss = model::dismissStepGoalNote)
                    }
                    // The home-screen widget, on a day with a meal (see WidgetTip for when).
                    var widgetTipHidden by remember { mutableStateOf(false) }
                    var widgetGuide by remember { mutableStateOf(false) }
                    val widgetTip = widgetSetup != null && !widgetTipHidden && remember(s.mealDaysLogged, s.nutritionList.isNotEmpty()) {
                        com.superfit.app.data.WidgetTip.shouldShow(model.prefs, s.mealDaysLogged, s.nutritionList.isNotEmpty(), widgetSetup.isPlaced(), Now.millis())
                    }
                    if (widgetTip && widgetSetup != null) {
                        WidgetTipCard(
                            addLabel = if (widgetSetup.canAdd) "Add" else "Show me how",
                            onAdd = {
                                if (widgetSetup.canAdd && widgetSetup.add()) {
                                    com.superfit.app.data.WidgetTip.added(model.prefs)
                                    widgetTipHidden = true
                                } else {
                                    widgetGuide = true
                                }
                            },
                            onNotNow = {
                                com.superfit.app.data.WidgetTip.notNow(model.prefs, Now.millis())
                                widgetTipHidden = true
                            }
                        )
                    }
                    if (widgetGuide && widgetSetup != null) {
                        com.superfit.app.ui.widget.WidgetGuideSheet(
                            setup = widgetSetup,
                            onDismiss = { widgetGuide = false },
                            onAdded = {
                                com.superfit.app.data.WidgetTip.added(model.prefs)
                                widgetGuide = false
                                widgetTipHidden = true
                            }
                        )
                    }
                    // "How is Superfit working for you?": once, after meals on 5 different days.
                    com.superfit.app.ui.settings.RateUsCard(
                        eligible = com.superfit.app.data.RateCard.shouldShow(
                            mealDays = s.mealDaysLogged,
                            done = false,
                            otherCardShowing = recapCard != null || bests.toOffer != null || shareOffer != null || widgetTip
                        ),
                        prefs = model.prefs
                    )
                    StreakHeaderCard(streakState = s.streakState, onShare = { shareCard = streakShareCard(s) })
                    NutrientLedgerCard(state = s)
                    WeightQuickRow(
                        currentWeightKg = s.weightMetrics.currentWeightKg,
                        weightEntries = s.weightEntries,
                        onLogWeight = model::logWeight
                    )
                    // Coach chat joins in a later step, so the card offers today's tip only for now.
                    CoachInsightsCard(
                        coachingState = coaching,
                        onAnother = model::anotherCoachTip,
                        moreLeft = moreTipsLeft,
                        onRetry = model::showCoachTip,
                        onOpenChat = onOpenCoach?.let { open -> { open(false) } },
                        onRoast = onOpenCoach?.let { open -> { open(true) } }
                    )
                    TrackMealsCard(
                        state = s,
                        predictedFoods = predictedFoods,
                        canRetryLastMeal = model.canRetryLastMeal,
                        onLogMeal = model::logMeal,
                        onRetryLastMeal = model::retryLastMeal,
                        onDeleteMeal = model::deleteMeal,
                        onUpdateMeal = model::updateMeal,
                        parsingState = parsing,
                        foodInputText = foodInput,
                        onFoodInputChange = { foodInput = it },
                        onViewAllFoods = { showAllFoods = true },
                        mealSuggester = mealSuggester
                    )
                } else {
                    if (model.healthAvailable && !healthAsked) ConnectHealthCard(onConnect = model::connectHealth)
                    // Between midnight and waking up, yesterday's numbers instead of an empty day.
                    val night = (yesterdayState as? DashboardUiState.Success)?.takeIf { showYesterday }
                    ActivityPerformanceCard(
                        state = night ?: s,
                        vsUsual = if (night == null) model.vsUsual(s, usualDay, distanceKm, exerciseMinutes) else null,
                        onDeleteWorkout = model::deleteWorkout,
                        onHideImportedWorkout = model::hideImportedWorkout,
                        workoutImportEnabled = workoutImportEnabled,
                        workoutImportRunning = workoutImportRunning,
                        onShareWorkout = { shareCard = it },
                        yesterday = night != null,
                        exerciseMinutes = exerciseMinutes
                    )
                    SleepRecoveryCard(state = night ?: s)
                }
                footer()
                Spacer(modifier = Modifier.height(48.dp))
            }
        }
        photoLog?.let { log ->
            PhotoLogOverlay(
                state = photoState,
                kind = log.kind,
                onLog = { entry, isPackaged ->
                    val method = if (log.kind == PhotoKind.MEAL) "photo" else log.kind.name.lowercase()
                    log.close()
                    model.addPhotoMeal(entry, isPackaged, method)
                },
                onRetake = { kind ->
                    // Closes the check sheet first; the camera opens once it has gone.
                    log.close()
                    pendingCamera = kind
                },
                onClose = log::close
            )
        }
        LogResultBanner(banner, modifier = Modifier.align(Alignment.TopCenter))
    }

    shareCard?.let { card ->
        ShareCardSheet(
            card = card,
            onDismiss = {
                shareCard = null
                shareOfferWorkout = null
                shareBest = null
            },
            onShared = {
                shareBest?.let(model::acknowledgeBest)
                shareOfferWorkout?.let {
                    UsageEvents.shareOffer("shared", offerType(it))
                    shareHost.prefs.markOfferHandled(it.merged.primary.id)
                    shareOfferCheck++
                }
            }
        )
    }

    if (showPhotoKinds) {
        PhotoKindSheet(
            onPick = { kind ->
                showPhotoKinds = false
                pendingCamera = kind
            },
            onDismiss = { showPhotoKinds = false }
        )
    }

    if (micOff) {
        MicOffDialog(
            onOpenSettings = {
                voice?.dismissMicOff()
                onOpenPhoneSettings()
            },
            onDismiss = { voice?.dismissMicOff() }
        )
    }

    if (showStepGoalSheet) {
        stepGoal?.let { goal ->
            StepGoalSheet(
                goal = goal,
                onSetOwn = model::setOwnStepGoal,
                onDismiss = { showStepGoalSheet = false },
                onOpenStats = onOpenStats?.let { open ->
                    {
                        showStepGoalSheet = false
                        open(com.superfit.app.domain.StatPage.STEPS.name)
                    }
                }
            )
        }
    }

    pendingScaleReading?.let { reading ->
        ScaleReadingDialog(
            reading = reading,
            onMe = { model.answerScaleReading(isMe = true) },
            onNotMe = { model.answerScaleReading(isMe = false) },
            onLater = model::postponeScaleReading
        )
    }

    if (showAllFoods) {
        FoodHistoryDialog(
            foods = predictedFoods,
            onDismiss = { showAllFoods = false },
            onFillInput = {
                foodInput = it
                showAllFoods = false
            },
            onLogNow = {
                model.logMeal(it)
                showAllFoods = false
            }
        )
    }
}

/** Food / Activity on Today, with icons; [unseenActivity] puts a dot on Activity until it's opened. */
@Composable
fun FoodActivitySwitch(side: String, onSelect: (String) -> Unit, unseenActivity: Boolean = false) {
    SegmentedPills(
        options = listOf("MEAL" to "Food", "WORKOUT" to "Activity"),
        selected = side,
        onSelect = onSelect,
        icons = mapOf(
            "MEAL" to (Icons.Rounded.Restaurant to Icons.Outlined.Restaurant),
            "WORKOUT" to (Icons.AutoMirrored.Rounded.DirectionsRun to Icons.AutoMirrored.Outlined.DirectionsRun)
        ),
        unseen = if (unseenActivity) setOf("WORKOUT") else emptySet()
    )
}

private fun offerType(workout: WorkoutView) = if (ShareOffer.isRun(workout)) "run" else "walk"
