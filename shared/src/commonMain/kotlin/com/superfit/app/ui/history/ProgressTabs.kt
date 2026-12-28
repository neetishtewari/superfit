package com.superfit.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.superfit.app.data.Now
import com.superfit.app.data.UsageEvents
import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.PersonalBest
import com.superfit.app.domain.ShareCard
import com.superfit.app.domain.ShareCards
import com.superfit.app.domain.StatPage
import com.superfit.app.domain.StatRange
import com.superfit.app.theme.ElectricCyan
import com.superfit.app.theme.NeonMint
import com.superfit.app.theme.SolarAmber
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.theme.ThemeTextPrimary
import com.superfit.app.ui.dashboard.DashboardUiState
import com.superfit.app.ui.dashboard.FoodQualityCard
import com.superfit.app.ui.dashboard.FoodSwapCard
import com.superfit.app.ui.dashboard.PersonalBestsList
import com.superfit.app.ui.dashboard.SegmentedPills
import com.superfit.app.ui.dashboard.WeighInDialog
import com.superfit.app.ui.share.ShareCardSheet
import com.superfit.app.ui.stats.StatsPageScreen
import com.superfit.app.ui.stats.StatsTab
import kotlinx.coroutines.launch

/**
 * Progress on the iPhone: Insights, Stats, Journey and History, with the same cards as Android.
 * [today] supplies the streak and food quality that Today already works out.
 */
@Composable
fun ProgressTabs(
    model: HistoryModel,
    today: DashboardUiState,
    /** "Share my report" for the last 2 or 4 weeks; null hides it. */
    onShareReport: ((weeks: Int) -> Unit)? = null,
    /** Every personal best (from Today's model); null hides them. */
    bests: List<PersonalBest>? = null,
    /** Opens a month's recap; null hides the recap cards. */
    onOpenRecap: ((kotlinx.datetime.YearMonth) -> Unit)? = null,
    onOpenYearRecap: (Int) -> Unit = {},
    /** A stats page to open straight away (asked for from Today), then [onStatsOpened]. */
    openStats: String? = null,
    onStatsOpened: () -> Unit = {},
    /** The phone's back gesture while a stats page is open (the iPhone's swipe from the left edge). */
    backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> }
) {
    var shareCard by remember { mutableStateOf<ShareCard?>(null) }
    shareCard?.let { card -> ShareCardSheet(card = card, onDismiss = { shareCard = null }) }
    val pager = rememberPagerState(pageCount = { 4 })
    val pagerScope = rememberCoroutineScope()
    val tab = pager.currentPage
    fun openTab(page: Int) {
        pagerScope.launch { pager.animateScrollToPage(page) }
    }
    var showWeighIn by remember { mutableStateOf(false) }
    var showGoalEdit by remember { mutableStateOf(false) }
    val progress by model.progress.collectAsState()
    // Each page keeps its own scroll place, as on Android.
    val scrolls = listOf(rememberScrollState(), rememberScrollState(), rememberScrollState(), rememberScrollState())
    LaunchedEffect(tab) { UsageEvents.screenOpened(listOf("insights", "stats", "journey", "log")[tab]) }
    // A stats page open over Progress, with the switch it opened on.
    var statsPage by rememberSaveable { mutableStateOf<String?>(null) }
    var statsRange by rememberSaveable { mutableStateOf(StatRange.WEEK.name) }
    var statsVersion by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        // Meals or workouts may have changed since Stats last read them.
        model.stats.clear()
        statsVersion++
    }
    backHandler(statsPage != null) { statsPage = null }
    LaunchedEffect(openStats) {
        if (openStats != null) {
            statsRange = StatRange.WEEK.name
            statsPage = openStats
            pager.scrollToPage(1)
            onStatsOpened()
        }
    }
    Box(Modifier.fillMaxSize().background(SuperfitTheme.colors.bgStart)) {
        Column(Modifier.statusBarsPadding()) {
            Text(
                "Progress",
                style = MaterialTheme.typography.titleLarge,
                color = ThemeTextPrimary,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
            )
            SegmentedPills(
                options = listOf("0" to "Insights", "1" to "Stats", "2" to "Journey", "3" to "History"),
                selected = tab.toString(),
                onSelect = { openTab(it.toInt()) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                icons = mapOf(
                    "0" to (Icons.Rounded.Lightbulb to Icons.Outlined.Lightbulb),
                    "1" to (Icons.Rounded.BarChart to Icons.Outlined.BarChart),
                    "2" to (Icons.Rounded.Flag to Icons.Outlined.Flag),
                    "3" to (Icons.Rounded.History to Icons.Outlined.History)
                )
            )
            val p = progress
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { page ->
                if ((page == 0 || page == 2) && p == null) {
                    Box(Modifier.fillMaxSize()) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = NeonMint)
                    }
                    return@HorizontalPager
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrolls[page])
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when {
                        page == 0 && p != null -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            // The new monthly recap sits at the top of Progress for the first week of the month.
                            val todayDate = Now.today()
                            val newRecap = com.superfit.app.data.RecapData.offeredMonth(todayDate).takeIf {
                                onOpenRecap != null && com.superfit.app.data.RecapData.showAtTopOfProgress(todayDate) && it in p.recapMonths
                            }
                            // The year recap sits at the top while it's out (20 December to 15 January).
                            val newYear = com.superfit.app.data.RecapData.showYearAtTopOfProgress(todayDate)?.takeIf { onOpenRecap != null && it in p.recapYears }
                            if (newYear != null) {
                                com.superfit.app.ui.recap.YearRecapReadyCard(newYear, onOpen = { onOpenYearRecap(newYear) })
                            }
                            if (newRecap != null && onOpenRecap != null) {
                                com.superfit.app.ui.recap.RecapReadyCard(newRecap, onOpen = { onOpenRecap(newRecap) })
                            }
                            InsightsTab(
                                report = p.progress.report,
                                onOpenJourney = { openTab(2) },
                                onShare = { shareCard = it },
                                bodyNow = {
                                    BodyNowCard(
                                        body = p.progress.body,
                                        weightKg = p.progress.latestWeightKg,
                                        weightChange4w = p.progress.weightChange4w,
                                        goalKgChange = p.progress.goalKgChange
                                    )
                                },
                                onShareWithCoach = onShareReport,
                                bests = bests?.let { list ->
                                    {
                                        PersonalBestsList(bests = list, onShare = { best ->
                                            shareCard = ShareCards.best(best, isNew = false, today = Now.today())
                                        })
                                    }
                                },
                                foodQuality = {
                                    if (today is DashboardUiState.Success) {
                                        FoodQualityCard(
                                            metrics = today.dietQualityMetrics,
                                            onFineForMe = { item, fine -> model.setFineForMe(item.approvalKey, fine) }
                                        )
                                        today.dietQualityMetrics.swapSuggestions.forEach { FoodSwapCard(swap = it) }
                                    }
                                },
                                trends = { Trends(p, today) }
                            )
                            if (onOpenRecap != null) {
                                com.superfit.app.ui.recap.PastMonthsList(p.recapMonths - setOfNotNull(newRecap), onOpenRecap, years = p.recapYears - setOfNotNull(newYear), onOpenYear = onOpenYearRecap)
                            }
                        }
                        page == 1 -> StatsTab(
                            data = model.stats,
                            version = statsVersion,
                            onOpen = { sp, r ->
                                statsRange = r.name
                                statsPage = sp.name
                            },
                            onShare = { shareCard = it }
                        )
                        page == 2 && p != null -> JourneyTab(
                            j = p.progress.journey,
                            goalSet = p.progress.goalSet,
                            onWeighIn = { showWeighIn = true },
                            onEditGoal = { showGoalEdit = true },
                            bodyTrends = {
                                BodyTrendsCard(
                                    series = p.progress.bodySeries,
                                    period = p.period,
                                    onPeriod = model::choosePeriod,
                                    insight = p.progress.body.insight,
                                    // Body readings from a scale come with Apple Health.
                                    canAskBodyAccess = false,
                                    onAllowBody = {},
                                    hasHistory = p.progress.bodyHasHistory,
                                    onOpenStats = {
                                        statsRange = com.superfit.app.domain.StatRange.MONTH.name
                                        statsPage = com.superfit.app.domain.StatPage.BODY.name
                                    }
                                )
                            }
                        )
                        else -> HistoryPageContent(model)
                    }
                    if (page < 3) {
                        ProgressNextLink(
                            text = listOf("Next: your Stats", "Next: your Journey", "Next: History")[page],
                            onClick = { openTab(page + 1) }
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        statsPage?.let { name ->
            Box(Modifier.fillMaxSize().background(SuperfitTheme.colors.bgStart).statusBarsPadding()) {
                StatsPageScreen(
                    data = model.stats,
                    page = StatPage.valueOf(name),
                    startRange = StatRange.valueOf(statsRange),
                    onBack = { statsPage = null },
                    onShare = { shareCard = it }
                )
            }
        }
        val p = progress
        if (showWeighIn && p != null) {
            WeighInDialog(
                currentWeight = p.progress.journey.currentKg,
                onDismiss = { showWeighIn = false },
                onConfirm = { kg ->
                    model.logWeight(kg)
                    showWeighIn = false
                }
            )
        }
        if (showGoalEdit && p != null) {
            GoalEditDialog(
                startingWeight = p.progress.journey.startKg,
                targetWeight = p.progress.journey.targetKg,
                targetDate = p.progress.goalDate,
                onDismiss = { showGoalEdit = false },
                onConfirm = { start, target, date ->
                    model.updateGoal(start, target, date)
                    showGoalEdit = false
                }
            )
        }
    }
}

@Composable
private fun Trends(p: ProgressPage, today: DashboardUiState) {
    if (today is DashboardUiState.Success) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val streak = today.streakState
            TrendItem(
                label = "Current streak",
                value = "${streak.currentStreak} ${if (streak.currentStreak == 1) "day" else "days"}",
                valueColor = SolarAmber,
                modifier = Modifier.weight(1f)
            )
            TrendItem(
                label = "Longest streak",
                value = "${streak.longestStreak} ${if (streak.longestStreak == 1) "day" else "days"}",
                valueColor = ElectricCyan,
                modifier = Modifier.weight(1f)
            )
        }
    }
    ConsistencyScoreGauge(
        deficitScore = p.consistency.score,
        deficitDays = p.consistency.deficitDays,
        loggedDays = p.consistency.loggedDays,
        trainingScore = p.consistency.trainingScore
    )
    WeeklyTrendsCard(trends = p.trends)
}

/** History: the week's chart, the month calendar and the picked day, as on Android. */
@Composable
private fun HistoryPageContent(model: HistoryModel) {
    val page by model.page.collectAsState()
    val parsing by model.parsing.collectAsState()
    val predictedFoods by model.predictedFoods.collectAsState()
    var shareCard by remember { mutableStateOf<ShareCard?>(null) }
    val mealSuggester by model.mealSuggester.collectAsState()
    val p = page
    if (p == null) {
        CircularProgressIndicator(color = NeonMint)
        return
    }
    CalorieTrendChart(days = HistoryLog.chartWeek(p.days, p.selected))
    CalendarCard(
        currentMonthName = LocalFormat.monthYear(p.monthStart),
        daysInMonth = p.days,
        selectedDate = p.selected,
        onDateSelected = model::select,
        onPrevMonth = model::prevMonth,
        onNextMonth = model::nextMonth,
        canGoNext = p.canGoNext
    )
    DayBalanceCard(
        summary = p.summary,
        parsingState = parsing,
        predictedFoods = predictedFoods,
        onAddMeal = model::addMeal,
        onResetParsing = model::resetParsing,
        onUpdateMeal = model::updateMeal,
        onDeleteMeal = model::deleteMeal,
        onDeleteWorkout = model::deleteWorkout,
        // Hiding a workout from another app comes with the rest of Settings.
        onHideImported = {},
        onShare = { shareCard = it },
        mealSuggester = mealSuggester
    )
    shareCard?.let { card -> ShareCardSheet(card = card, onDismiss = { shareCard = null }) }
}
