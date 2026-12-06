package com.superfit.app.ui.history

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.theme.*
import com.superfit.app.ui.dashboard.DashboardUiState
import com.superfit.app.ui.dashboard.DashboardViewModel
import com.superfit.app.ui.dashboard.FoodQualityCard
import com.superfit.app.ui.dashboard.FoodSwapCard
import com.superfit.app.ui.dashboard.PersonalBestsList
import com.superfit.app.ui.dashboard.WeighInDialog
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.datetime.toJavaYearMonth
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinYearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    dashboardViewModel: DashboardViewModel? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenRecap: (java.time.YearMonth) -> Unit = {},
    /** Shown as a tab of the bottom menu: no back arrow, and the menu handles the bottom edge. */
    asTab: Boolean = false,
    /** Goes up by one each time the Progress tab is tapped while already on it: scroll back to the top. */
    reselectCount: Int = 0
) {
    // One scroll position per page, so swiping between them keeps each one's place.
    val scrollStates = listOf(rememberScrollState(), rememberScrollState(), rememberScrollState())
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 3 })
    val pagerScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val bodyPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()
    ) { viewModel.onBodyAccessResult() }
    // 0 = Insights, 1 = Journey, 2 = History (was "Log"; the analytics name stays "log")
    val selectedTab = pagerState.currentPage
    fun openTab(page: Int) {
        pagerScope.launch { pagerState.animateScrollToPage(page) }
    }
    var unseen by remember { mutableStateOf(com.superfit.app.data.SeenTabs.unseen(context, listOf("progress_1", "progress_2"))) }
    LaunchedEffect(selectedTab) {
        com.superfit.app.data.UsageEvents.screenOpened(listOf("insights", "journey", "log")[selectedTab])
        if ("progress_$selectedTab" in unseen) {
            com.superfit.app.data.SeenTabs.markSeen(context, "progress_$selectedTab")
            unseen = unseen - "progress_$selectedTab"
        }
    }
    LaunchedEffect(reselectCount) {
        if (reselectCount > 0) scrollStates[pagerState.currentPage].animateScrollTo(0)
    }
    val dashboardState = dashboardViewModel?.dashboardState?.collectAsState()?.value
    val bests = dashboardViewModel?.personalBests?.collectAsState()?.value
    val dietNote = dashboardViewModel?.dietNote?.collectAsState()?.value
    var showWeighIn by remember { mutableStateOf(false) }
    var showGoalEdit by remember { mutableStateOf(false) }
    var shareCard by remember { mutableStateOf<com.superfit.app.domain.ShareCard?>(null) }

    // Refresh data when navigating to this screen
    LaunchedEffect(Unit) {
        viewModel.loadData()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                ThemeBgStart
            )
    ) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "Progress",
                            style = MaterialTheme.typography.titleLarge,
                            color = ThemeTextPrimary
                        )
                    },
                    navigationIcon = {
                        if (!asTab) {
                            IconButton(
                                onClick = onBack,
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = ThemeCardBg,
                                    contentColor = ThemeTextPrimary
                                )
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            },
            containerColor = Color.Transparent,
            // As a tab, the bottom menu below already keeps clear of the phone's navigation bar.
            contentWindowInsets = if (asTab) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Insights | Journey | History
                com.superfit.app.ui.dashboard.SegmentedPills(
                    options = listOf("0" to "Insights", "1" to "Journey", "2" to "History"),
                    selected = selectedTab.toString(),
                    onSelect = { openTab(it.toInt()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    icons = mapOf(
                        "0" to (Icons.Rounded.Lightbulb to Icons.Outlined.Lightbulb),
                        "1" to (Icons.Rounded.Flag to Icons.Outlined.Flag),
                        "2" to (Icons.Rounded.History to Icons.Outlined.History)
                    ),
                    unseen = unseen.map { it.removePrefix("progress_") }.toSet()
                )
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.Top
                ) { page ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollStates[page])
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // The new monthly recap sits at the top of Progress for the first week of the month.
                        val newRecap = com.superfit.app.data.MonthlyRecapData.offeredMonth(LocalDate.now()).takeIf {
                            com.superfit.app.data.MonthlyRecapData.showAtTopOfProgress(LocalDate.now()) && it in viewModel.recapMonths
                        }
                        if (page == 0 && newRecap != null) {
                            com.superfit.app.ui.recap.RecapReadyCard(newRecap.toKotlinYearMonth(), onOpen = { onOpenRecap(newRecap) })
                        }

                        when (page) {
                            0 -> viewModel.weekReport?.let { report ->
                                InsightsTab(
                                    report = report,
                                    onOpenJourney = { openTab(1) },
                                    bodyNow = {
                                        BodyNowCard(
                                            body = viewModel.body,
                                            weightKg = viewModel.latestWeightKg,
                                            weightChange4w = viewModel.weightChange4w,
                                            goalKgChange = viewModel.goalKgChange
                                        )
                                    },
                                    onShareWithCoach = { weeks -> viewModel.shareWithCoach(context, weeks) },
                                    foodQuality = {
                                        if (dashboardState is DashboardUiState.Success) {
                                            FoodQualityCard(
                                                metrics = dashboardState.dietQualityMetrics,
                                                note = dietNote,
                                                onFineForMe = { item, fine -> dashboardViewModel?.setFineForMe(item.approvalKey, fine) }
                                            )
                                            dashboardState.dietQualityMetrics.swapSuggestions.forEach { swap ->
                                                FoodSwapCard(swap = swap)
                                            }
                                        }
                                    },
                                    bests = {
                                        PersonalBestsList(bests = bests?.all.orEmpty(), onShare = { best ->
                                            shareCard = com.superfit.app.domain.ShareCards.best(best, isNew = false, today = LocalDate.now().toKotlinLocalDate())
                                        })
                                    },
                                    trends = {
                                        if (dashboardState is DashboardUiState.Success) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                TrendItem(
                                                    label = "Current streak",
                                                    value = "${dashboardState.streakState.currentStreak} ${if (dashboardState.streakState.currentStreak == 1) "day" else "days"}",
                                                    valueColor = SolarAmber,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TrendItem(
                                                    label = "Longest streak",
                                                    value = "${dashboardState.streakState.longestStreak} ${if (dashboardState.streakState.longestStreak == 1) "day" else "days"}",
                                                    valueColor = ElectricCyan,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        ConsistencyScoreGauge(
                                            deficitScore = viewModel.consistencyScore,
                                            deficitDays = viewModel.deficitDaysCount,
                                            loggedDays = viewModel.loggedDaysCount,
                                            trainingScore = viewModel.workoutConsistencyScore
                                        )
                                        viewModel.weeklyTrends?.let { trends -> WeeklyTrendsCard(trends = trends) }
                                    }
                                )
                                Spacer(Modifier.height(8.dp))
                                com.superfit.app.ui.recap.PastMonthsList((viewModel.recapMonths - setOfNotNull(newRecap)).map { it.toKotlinYearMonth() }) { onOpenRecap(it.toJavaYearMonth()) }
                                if (context.packageName.endsWith(".debug")) {
                                    // Dev app only: see this month's recap so far, to check the cards before the 1st.
                                    androidx.compose.material3.TextButton(onClick = { onOpenRecap(java.time.YearMonth.now()) }) {
                                        Text("Preview this month's recap (dev app)")
                                    }
                                    // Dev app only: what apps share about strength workouts (sets, reps, calories).
                                    var showStrengthCheck by remember { mutableStateOf(false) }
                                    androidx.compose.material3.TextButton(onClick = { showStrengthCheck = true }) {
                                        Text("Check strength workouts (dev app)")
                                    }
                                    if (showStrengthCheck) StrengthCheckDialog(onDismiss = { showStrengthCheck = false })
                                }
                            }
                            1 -> viewModel.journey?.let { journey ->
                                JourneyTab(
                                    j = journey,
                                    goalSet = viewModel.goalSet,
                                    onWeighIn = { showWeighIn = true },
                                    onEditGoal = { showGoalEdit = true },
                                    bodyTrends = {
                                        BodyTrendsCard(
                                            series = viewModel.bodySeries,
                                            period = viewModel.bodyPeriod,
                                            onPeriod = { viewModel.chooseBodyPeriod(it) },
                                            insight = viewModel.body?.insight,
                                            canAskBodyAccess = viewModel.canAskBodyAccess,
                                            onAllowBody = {
                                                com.superfit.app.ui.launchHealthConnectPermissions(context, bodyPermissionLauncher, viewModel.bodyPermissions)
                                            },
                                            hasHistory = viewModel.bodyHasHistory
                                        )
                                    }
                                )
                            }
                            else -> {
                                // Calorie Trend Chart for the week up to the chosen day
                                val daysInMonth = viewModel.daysInMonth
                                if (daysInMonth.isNotEmpty()) {
                                    val selectedDate = viewModel.selectedDate
                                    val chartDays = remember(daysInMonth, selectedDate) { HistoryLog.chartWeek(daysInMonth, selectedDate) }
                                    CalorieTrendChart(days = chartDays)
                                }

                                CalendarCard(
                                    currentMonthName = viewModel.currentMonth.month.getDisplayName(TextStyle.FULL, Locale.US) + " " + viewModel.currentMonth.year,
                                    daysInMonth = viewModel.daysInMonth,
                                    selectedDate = viewModel.selectedDate,
                                    onDateSelected = { viewModel.selectDate(it) },
                                    onPrevMonth = { viewModel.prevMonth() },
                                    onNextMonth = { viewModel.nextMonth() },
                                    canGoNext = viewModel.canGoToNextMonth
                                )

                                viewModel.selectedSummary?.let { summary ->
                                    DayBalanceCard(
                                        summary = summary,
                                        parsingState = viewModel.parsingState.collectAsState().value,
                                        predictedFoods = viewModel.predictedFoods,
                                        onAddMeal = viewModel::parseAndAddMeal,
                                        onResetParsing = viewModel::resetParsingState,
                                        onUpdateMeal = viewModel::updateMeal,
                                        onDeleteMeal = viewModel::deleteMeal,
                                        onDeleteWorkout = viewModel::deleteWorkout,
                                        onHideImported = viewModel::hideImportedWorkout,
                                        onShare = { shareCard = it },
                                        mealSuggester = viewModel.mealSuggester
                                    )
                                }
                            }
                        }

                        if (page < 2) {
                            NextTabLink(
                                text = if (page == 0) "Next: your Journey" else "Next: History",
                                onClick = { openTab(page + 1) }
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
        if (showWeighIn) {
            WeighInDialog(
                currentWeight = viewModel.journey?.currentKg ?: 70.0,
                onDismiss = { showWeighIn = false },
                onConfirm = { kg ->
                    viewModel.logWeight(kg)
                    showWeighIn = false
                }
            )
        }
        if (showGoalEdit) {
            viewModel.journey?.let { j ->
                GoalEditDialog(
                    startingWeight = j.startKg,
                    targetWeight = j.targetKg,
                    targetDate = viewModel.goalTargetDate,
                    onDismiss = { showGoalEdit = false },
                    onConfirm = { start, target, date ->
                        viewModel.updateGoal(start, target, date)
                        showGoalEdit = false
                    }
                )
            }
        }
        shareCard?.let { card ->
            com.superfit.app.ui.share.ShareCardSheet(card = card, onDismiss = { shareCard = null })
        }
    }
}

/** At the bottom of Insights and Journey, so scrolling down also finds the next switch option. */
@Composable
private fun NextTabLink(text: String, onClick: () -> Unit) {
    val colors = com.superfit.app.theme.SuperfitTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, colors.selectedLine, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = colors.primaryAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.primaryAccent)
    }
}
