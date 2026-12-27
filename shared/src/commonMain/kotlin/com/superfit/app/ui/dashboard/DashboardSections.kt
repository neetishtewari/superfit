package com.superfit.app.ui.dashboard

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.superfit.app.data.Now
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.PredictedFood
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.domain.CoachPatternEngine
import com.superfit.app.domain.DayActivityCard
import com.superfit.app.domain.DayNumber
import com.superfit.app.domain.Decimals
import com.superfit.app.domain.HealthApp
import com.superfit.app.domain.HealthTopic
import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.MealTags
import com.superfit.app.domain.currentAge
import com.superfit.app.theme.*
import com.superfit.app.ui.components.HealthSourcesLink
import com.superfit.app.ui.components.SuperfitField
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.minus

@Composable
fun DashboardHeader(
    grantedPermissions: Set<String>,
    hasHealthConnectPermissions: Boolean,
    onNavigateToSettings: () -> Unit
) {
    val today = Now.today()
    val dateText = remember(today) {
        LocalFormat.longDay(today)
    }
    val greeting = when (Now.hour()) {
        in 4..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    // Only point at Settings when Health Connect needs attention.
    val needsHealthConnect = grantedPermissions.isNotEmpty() && !hasHealthConnectPermissions

    // Date and the Settings button share the top line, so the greeting gets the full width under them.
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelLarge,
                color = ThemeTextSecondary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box {
                HeaderNavButton(icon = Icons.Default.Settings, label = "Settings", onClick = onNavigateToSettings)
                if (needsHealthConnect) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(ThemeErrorColor)
                    )
                }
            }
        }
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineMedium,
            color = ThemeTextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun HeaderNavButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    // Compact: icon over a small label, so the date beside it keeps its room.
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .widthIn(min = 52.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(ThemeCardBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = ThemeTextPrimary, modifier = Modifier.size(20.dp))
        }
        Text(text = label, fontSize = 11.sp, color = ThemeTextSecondary, maxLines = 1)
    }
}

@Composable
fun CalorieRingsCard(
    state: DashboardUiState.Success,
    stepGoal: com.superfit.app.domain.StepGoalResult? = null,
    onStepsClick: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(ThemeCardBgTranslucent)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ThemeGlassBorder,
                        ThemeGlassBorderGlow
                    )
                ),
                shape = RoundedCornerShape(24.dp)
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // The person's own step goal (see StepGoal); the age starter until it's worked out.
                val stepsTarget = (stepGoal?.goal ?: com.superfit.app.domain.StepGoal.starter(state.profile.currentAge())).toDouble()
                val caloriesTarget = state.macroTargets.calories

                val caloriesProgress = (state.caloriesEaten / caloriesTarget).toFloat().coerceIn(0f, 1f)
                val stepsProgress = (state.activity.steps.toDouble() / stepsTarget).toFloat().coerceIn(0f, 1f)
                val caloriesRemaining = (caloriesTarget - state.caloriesEaten).toInt()

                ConcentricActivityRings(
                    caloriesEatenProgress = caloriesProgress,
                    stepsProgress = stepsProgress,
                    caloriesRemaining = caloriesRemaining,
                    modifier = Modifier.size(150.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    fun fmt(n: Int) = LocalFormat.integer(n.toLong())
                    // How workouts raised today's target, shown only when the person taps to ask why.
                    val kcalMath = workoutTargetLine(caloriesTarget, state.workoutTargetKcal, state.workoutTargetSource)
                    var showKcalMath by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (kcalMath != null) {
                                    Modifier.clickable(onClickLabel = "Why this target", onClick = { showKcalMath = !showKcalMath })
                                } else {
                                    Modifier
                                }
                            ),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RingLegendItem(
                            label = "Eaten, kcal",
                            value = "${fmt(state.caloriesEaten.toInt())} of ${fmt(caloriesTarget.toInt())}",
                            color = NeonGreen
                        )
                        if (showKcalMath && kcalMath != null) {
                            Text(text = kcalMath, fontSize = 12.sp, color = ThemeTextSecondary)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = "About your step goal", onClick = onStepsClick)
                    ) {
                        RingLegendItem(
                            label = "Steps",
                            value = "${fmt(state.activity.steps)} of ${fmt(stepsTarget.toInt())}",
                            color = ElectricCyan
                        )
                    }
                }
            }
            // Where the calorie and step targets come from (App Store guideline 1.4.1: cite health information).
            HealthSourcesLink(topics = listOf(HealthTopic.CALORIES, HealthTopic.STEPS))
        }
    }
}

@Composable
fun NutrientLedgerCard(state: DashboardUiState.Success) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ThemeCardBgTranslucent)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ThemeGlassBorder,
                        ThemeGlassBorderGlow
                    )
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Today's nutrients",
            style = MaterialTheme.typography.titleLarge,
            color = ThemeTextPrimary
        )

        // Protein
        MacroProgressBar(
            label = "Protein",
            eaten = state.proteinEaten,
            target = state.macroTargets.proteinG,
            color = NeonGreen,
            unit = "g",
            entries = state.nutritionList,
            macroSelector = { it.proteinG }
        )

        // Carbs
        MacroProgressBar(
            label = "Carbohydrates",
            eaten = state.carbsEaten,
            target = state.macroTargets.carbsG,
            // Protein keeps the brand green; the others get quiet colours so Today isn't all green.
            color = SuperfitTheme.colors.carbs,
            unit = "g",
            entries = state.nutritionList,
            macroSelector = { it.carbsG }
        )

        // Fat
        MacroProgressBar(
            label = "Fats",
            eaten = state.fatEaten,
            target = state.macroTargets.fatG,
            color = SuperfitTheme.colors.fat,
            unit = "g",
            entries = state.nutritionList,
            macroSelector = { it.fatG }
        )

        // Fibre: estimated per meal from the AI's tags (or a guess from the name for older meals).
        val fibreEaten = remember(state.nutritionList) { state.nutritionList.sumOf { MealTags.of(it).fiberG } }
        MacroProgressBar(
            label = "Fibre",
            eaten = fibreEaten,
            target = CoachPatternEngine.fibreTargetG(state.macroTargets.calories),
            color = SuperfitTheme.colors.fibre,
            unit = "g",
            entries = state.nutritionList,
            macroSelector = { MealTags.of(it).fiberG }
        )
        HealthSourcesLink(topics = listOf(HealthTopic.PROTEIN, HealthTopic.FIBRE, HealthTopic.CALORIES))
    }
}

@Composable
fun CoachInsightsCard(
    coachingState: CoachingInsightState,
    /** Another tip, on a subject not shown today; [moreLeft] says how many more today. */
    onAnother: () -> Unit,
    moreLeft: Int,
    onRetry: () -> Unit,
    onOpenChat: (() -> Unit)?,
    onRoast: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ThemeCoachSoft)
            .border(1.dp, HyperViolet.copy(alpha = if (SuperfitTheme.isDark) 0.35f else 0.12f), RoundedCornerShape(20.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.superfit.app.ui.components.IconBadge(
                    icon = Icons.Default.AutoAwesome,
                    background = HyperViolet,
                    tint = Color.White
                )
                Text(
                    text = "AI coach",
                    style = MaterialTheme.typography.titleLarge,
                    color = ThemeTextPrimary
                )
            }
        }

        when (val cState = coachingState) {
            CoachingInsightState.Idle -> {
                Text(
                    text = "Your coach looks at your meals, steps, sleep and workouts and tells you what matters most right now. Log your first meal below and your first tip will show up here.",
                    color = ThemeTextTertiary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
            CoachingInsightState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = ThemeTertiaryAccent,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = "Looking over your last few weeks...",
                            color = ThemeTextTertiary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            is CoachingInsightState.Success -> {
                val insight = cState.insight
                var showWhy by remember(insight) { mutableStateOf(false) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (insight.body.isBlank()) {
                        // A tip saved by an older version: one text without a title.
                        Text(
                            text = boldMarkdown(insight.headline),
                            color = ThemeTextPrimary,
                            fontSize = 15.sp,
                            lineHeight = 21.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = insight.headline,
                                color = ThemeTextPrimary,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = boldMarkdown(insight.body),
                                color = ThemeTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                    if (insight.action.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ThemeCardBg)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (insight.forTomorrow) "Tomorrow" else "Today",
                                color = ThemeTertiaryAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = boldMarkdown(insight.action),
                                color = ThemeTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                    if (insight.also.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Also in your logs", color = ThemeTextTertiary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            insight.also.forEach { line ->
                                Text(text = "• $line", color = ThemeTextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                    if (insight.why.isNotEmpty()) {
                        Text(
                            text = if (showWhy) "Hide why" else "Why?",
                            color = ThemeTertiaryAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showWhy = !showWhy }
                                .padding(vertical = 4.dp)
                        )
                        if (showWhy) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                insight.why.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        color = ThemeTextTertiary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }
                    if (insight.note != null) {
                        Text(
                            text = "Couldn't reach the AI just now, so this is a plain summary. ${insight.note}",
                            color = ThemeTextTertiary,
                            fontSize = 12.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
            is CoachingInsightState.Error -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = EnergeticCoral
                        )
                        Text(
                            text = cState.message,
                            color = EnergeticCoral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EnergeticCoral.copy(alpha = 0.15f),
                            contentColor = EnergeticCoral
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 32.dp)
                    ) {
                        Text(
                            text = "Try again",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        // Chat is always one tap away, whatever state the tip is in. In Roast me style, so is the roast.
        // Wraps the roast button onto its own line when both don't fit, instead of cutting it off.
        @OptIn(ExperimentalLayoutApi::class)
        // Null while a phone has no coach chat yet (the iPhone, until chat moves over).
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onOpenChat != null) {
                Button(
                    onClick = onOpenChat,
                    colors = ButtonDefaults.buttonColors(containerColor = HyperViolet, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Chat with coach", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
            if (onRoast != null) {
                Button(
                    onClick = onRoast,
                    colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Roast", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
        if (coachingState is CoachingInsightState.Success) {
            if (moreLeft > 0) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAnother)
                        .heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = ThemeTertiaryAccent, modifier = Modifier.size(18.dp))
                    Text("Another tip · $moreLeft left today", color = ThemeTertiaryAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text("No more new tips today", color = ThemeTextTertiary, fontSize = 13.sp)
            }
        }
        HealthSourcesLink(topics = HealthTopic.entries, label = "Not medical advice · Sources")
    }
}

@Composable
fun ActivityPerformanceCard(
    state: DashboardUiState.Success,
    vsUsual: com.superfit.app.domain.TodayVsUsual? = null,
    onDeleteWorkout: (WorkoutEntryEntity) -> Unit,
    onHideImportedWorkout: (com.superfit.app.domain.WorkoutView) -> Unit = {},
    workoutImportEnabled: Boolean = false,
    workoutImportRunning: Boolean = false,
    onShareWorkout: (com.superfit.app.domain.ShareCard) -> Unit = {},
    // Between midnight and waking up the tab shows yesterday (ActivityDay).
    yesterday: Boolean = false,
    // Today's exercise minutes from the health app, to tell turned-off steps from a quiet morning.
    exerciseMinutes: Double? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ThemeCardBgTranslucent)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ThemeGlassBorder,
                        ThemeGlassBorderGlow
                    )
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (yesterday) "Yesterday's activity" else "Today's activity",
            style = MaterialTheme.typography.titleLarge,
            color = ThemeTextPrimary
        )
        if (yesterday) {
            Text(
                text = "Today starts when you wake up.",
                fontSize = 13.sp,
                color = ThemeTextSecondary
            )
        }

        // Without a comparison (yesterday shown overnight), the numbers still come from the day's own workouts.
        val today = vsUsual ?: TodayState.vsUsual(state, null, Now.today())
        val usual = today.usual
        // Tapping a tile shares the day with that number big; a tile still at zero has nothing to share.
        val shareDate = if (yesterday) Now.today().minus(DatePeriod(days = 1)) else Now.today()
        val shareable = DayActivityCard.available(today)
        val shareFrom: (DayNumber) -> (() -> Unit)? = { number ->
            if (number in shareable) ({ DayActivityCard.of(today, shareDate, number)?.let(onShareWorkout) }) else null
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TodayTile(
                    label = "Steps",
                    value = Decimals.grouped(today.steps.toLong()),
                    usual = usual?.let { Decimals.grouped(it.steps.toLong()) },
                    ahead = usual != null && usual.steps > 0 && today.steps >= usual.steps,
                    color = ElectricCyan,
                    modifier = Modifier.weight(1f),
                    onShare = shareFrom(DayNumber.STEPS)
                )
                TodayTile(
                    label = if (today.distanceEstimated) "Distance (est.)" else "Distance",
                    value = "${Decimals.one(today.distanceKm)} km",
                    usual = usual?.let { "${Decimals.one(it.distanceKm)} km" },
                    ahead = usual != null && usual.distanceKm > 0 && today.distanceKm >= usual.distanceKm,
                    color = ElectricCyan,
                    modifier = Modifier.weight(1f),
                    onShare = shareFrom(DayNumber.DISTANCE)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TodayTile(
                    label = "Move time",
                    value = "${today.moveMinutes} min",
                    usual = usual?.let { "${it.moveMinutes} min" },
                    ahead = usual != null && usual.moveMinutes > 0 && today.moveMinutes >= usual.moveMinutes,
                    color = ElectricCyan,
                    modifier = Modifier.weight(1f),
                    onShare = shareFrom(DayNumber.MOVE)
                )
                TodayTile(
                    label = "Workout burn",
                    value = "${today.workoutKcal.toInt()} kcal",
                    usual = usual?.let { "${it.workoutKcal.toInt()} kcal" },
                    ahead = usual != null && usual.workoutKcal > 0 && today.workoutKcal >= usual.workoutKcal,
                    color = ElectricCyan,
                    modifier = Modifier.weight(1f),
                    onShare = shareFrom(DayNumber.BURN)
                )
            }
            today.coachLine(Now.hour())?.takeUnless { yesterday }?.let { line ->
                Text(text = line, fontSize = 13.sp, color = ThemeTextPrimary, lineHeight = 18.sp)
            }
            if (usual == null && !yesterday) {
                Text(
                    text = "A couple more weeks of data and Superfit will compare each day with your usual for that weekday.",
                    fontSize = 12.sp,
                    color = ThemeTextSecondary
                )
            }
        }

        if (workoutImportEnabled) {
            // Some health data arrives but not the rest: those items were most likely left off in the health app.
            val gaps = if (HealthApp.accessFixSteps == null || workoutImportRunning || yesterday) {
                emptyList()
            } else {
                com.superfit.app.domain.HealthGaps.missing(
                    steps = today.steps,
                    exerciseMinutes = exerciseMinutes,
                    importedToday = state.importedWorkouts.size,
                    importedEver = state.importedWorkoutCount
                )
            }
            if (gaps.isNotEmpty()) {
                HealthAccessFix(gaps)
            } else {
                Text(
                    text = when {
                        workoutImportRunning -> "Bringing in your workouts from other apps…"
                        state.importedWorkoutCount == 0 -> "No workouts from other apps yet. They appear here once ${HealthApp.workoutApps} shares them with ${HealthApp.name}."
                        else -> "Workouts from other apps appear here on their own. Older ones are in History."
                    },
                    fontSize = 12.sp,
                    color = ThemeTextSecondary
                )
            }
        }

        if (state.workoutList.isNotEmpty() || state.importedWorkouts.isNotEmpty()) {
            HorizontalDivider(
                color = ThemeTextPrimary.copy(alpha = 0.05f),
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Text(
                text = if (yesterday) "Yesterday's workouts" else "Today's workouts",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ThemeTextTertiary,
                letterSpacing = 0.sp
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.importedWorkouts.forEach { workout ->
                    ImportedWorkoutRow(
                        workout = workout,
                        onHide = { onHideImportedWorkout(workout) },
                        onShare = { onShareWorkout(com.superfit.app.domain.ShareCards.activity(workout)) }
                    )
                }
                state.workoutList.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ThemeTextPrimary.copy(alpha = 0.03f))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        com.superfit.app.ui.strength.WorkoutKindIcon(com.superfit.app.domain.WorkoutKind.ofEntryType(entry.workoutType), 30.dp)
                        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(
                                text = entry.description.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ThemeTextPrimary
                            )
                            val subText = workoutEntryLine(entry) + " · you logged this"
                            Text(
                                text = subText,
                                fontSize = 12.sp,
                                color = ThemeTextTertiary
                            )
                            LoggedWorkoutSetsLine(entry)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Text(
                                text = "~${entry.caloriesBurned.toInt()} kcal",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ElectricCyan
                            )
                            IconButton(
                                onClick = { onShareWorkout(com.superfit.app.domain.ShareCards.activity(entry)) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share workout",
                                    tint = ThemeTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteWorkout(entry) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete workout",
                                    tint = DeleteRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (yesterday) GymWorkoutsSinceMidnight()
    }
}

@Composable
fun SleepRecoveryCard(state: DashboardUiState.Success) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ThemeCardBgTranslucent)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ThemeGlassBorder,
                        ThemeGlassBorderGlow
                    )
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Sleep",
                style = MaterialTheme.typography.titleLarge,
                color = ThemeTextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            // Status Pill: only when there's sleep to base it on, otherwise the score is a guess.
            if (state.sleep != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when (state.readinessScore) {
                                in 85..100 -> NeonGreen.copy(alpha = 0.2f)
                                in 70..84 -> ElectricCyan.copy(alpha = 0.2f)
                                else -> EnergeticCoral.copy(alpha = 0.2f)
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = when (state.readinessScore) {
                            in 85..100 -> "Ready to train"
                            in 70..84 -> "Normal day"
                            in 50..69 -> "Go easy"
                            else -> "Rest day"
                        },
                        color = when (state.readinessScore) {
                            in 85..100 -> NeonGreen
                            in 70..84 -> ElectricCyan
                            else -> EnergeticCoral
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        val readinessDesc = when (state.readinessScore) {
            in 85..100 -> "Well rested. A good day for a harder workout."
            in 70..84 -> "Rested enough for your usual training."
            in 50..69 -> "Short on sleep. A walk or light session is a better fit today."
            else -> "Very little sleep. Rest today if you can."
        }

        val sleep = state.sleep
        if (sleep != null) {
            Text(
                text = readinessDesc,
                fontSize = 13.sp,
                color = ThemeTextSecondary
            )

            val hours = sleep.sleepDurationSeconds / 3600
            val minutes = (sleep.sleepDurationSeconds % 3600) / 60
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SleepMetricPill(
                    label = "Slept",
                    value = "${hours}h ${minutes}m",
                    modifier = Modifier.weight(1.0f)
                )
                val deepHours = sleep.deepSleepDurationSeconds / 3600
                val deepMins = (sleep.deepSleepDurationSeconds % 3600) / 60
                SleepMetricPill(
                    label = "Est. deep sleep",
                    value = "${deepHours}h ${deepMins}m",
                    modifier = Modifier.weight(1.0f)
                )
            }
        } else {
            Text(
                text = "Your sleep shows here if you track it with a watch, ring or sleep app that saves to ${HealthApp.name}. " +
                    "Once it does, Superfit uses it to tell you when to push and when to take it easy.",
                fontSize = 13.sp,
                color = ThemeTextSecondary,
                lineHeight = 18.sp
            )
        }
        HealthSourcesLink(topics = listOf(HealthTopic.SLEEP))
    }
}

/** Gemini marks key phrases as **bold**; show them bold instead of with raw asterisks. */
fun boldMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    appendBold(text)
}

/**
 * Coach chat replies can also use markdown bullets ("* ", "- ") and headings ("## ");
 * show those as plain bullets and bold lines rather than raw symbols.
 */
fun chatMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    text.lines().forEachIndexed { i, rawLine ->
        if (i > 0) append("\n")
        val indent = rawLine.takeWhile { it == ' ' }
        val line = rawLine.trimStart()
        when {
            line.startsWith("#") -> {
                val heading = line.trimStart('#').trim().removeSurrounding("**")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(heading) }
            }
            line.startsWith("* ") || line.startsWith("- ") -> {
                append(indent)
                append("• ")
                appendBold(line.substring(2))
            }
            else -> appendBold(rawLine)
        }
    }
}

private fun AnnotatedString.Builder.appendBold(text: String) {
    val parts = text.split("**")
    parts.forEachIndexed { index, part ->
        // Odd-numbered parts sit between a pair of ** markers. A lone unmatched ** is dropped.
        if (index % 2 == 1 && index < parts.lastIndex) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
        } else {
            append(part)
        }
    }
}

/** One of Home's activity numbers, with this weekday's usual underneath. Tapping it shares it, when [onShare] is given. */
@Composable
private fun TodayTile(
    label: String,
    value: String,
    usual: String?,
    ahead: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onShare: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ThemeFieldBg)
            .then(if (onShare != null) Modifier.clickable(onClickLabel = "Share ${label.lowercase()}", onClick = onShare) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = ThemeTextSecondary, maxLines = 1, modifier = Modifier.weight(1f))
            if (onShare != null) {
                Icon(Icons.Default.Share, contentDescription = null, tint = ThemeTextSecondary, modifier = Modifier.size(16.dp))
            }
        }
        Text(text = value, style = MaterialTheme.typography.headlineSmall, color = color)
        if (usual != null) {
            Text(
                text = if (ahead) "↑ usual $usual" else "Usual $usual",
                fontSize = 12.sp,
                color = if (ahead) NeonMint else ThemeTextSecondary
            )
        }
    }
}

/** Says which health data isn't arriving and how to turn it on, with a button to the health app. */
@Composable
private fun HealthAccessFix(missing: List<String>) {
    val steps = HealthApp.accessFixSteps ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SolarAmber.copy(alpha = 0.10f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = SolarAmber, modifier = Modifier.size(18.dp))
            Text(
                text = "Some ${HealthApp.name} data is turned off",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = ThemeTextPrimary
            )
        }
        Text(
            text = com.superfit.app.domain.HealthGaps.line(missing, HealthApp.name),
            fontSize = 13.sp,
            color = ThemeTextPrimary,
            lineHeight = 18.sp
        )
        Text(text = steps, fontSize = 13.sp, color = ThemeTextSecondary, lineHeight = 18.sp)
        HealthApp.openHealthApp?.let { open ->
            TextButton(onClick = open, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text("Open the Health app", fontWeight = FontWeight.SemiBold, color = SolarAmber)
            }
        }
    }
}
