package com.superfit.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.BakeryDining
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.StatGoals
import com.superfit.app.data.StatsData
import com.superfit.app.domain.HealthApp
import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.ShareCard
import com.superfit.app.domain.SleepSpan
import com.superfit.app.domain.StatBar
import com.superfit.app.domain.StatFormat
import com.superfit.app.domain.StatKind
import com.superfit.app.domain.StatMetric
import com.superfit.app.domain.StatNumbers
import com.superfit.app.domain.StatPage
import com.superfit.app.domain.StatRange
import com.superfit.app.domain.StatWindow
import com.superfit.app.domain.StatsEngine
import com.superfit.app.theme.BrandGreenDeep
import com.superfit.app.theme.ElectricCyan
import com.superfit.app.theme.NeonMint
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.theme.ThemeCardBg
import com.superfit.app.theme.ThemeFieldBg
import com.superfit.app.theme.ThemeGlassBorder
import com.superfit.app.theme.ThemeTextPrimary
import com.superfit.app.theme.ThemeTextSecondary
import com.superfit.app.theme.ThemeTextTertiary
import com.superfit.app.ui.dashboard.SegmentedPills
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** Each number's colour: teal for moving, green for food, the macro colours, a calm blue for sleep. */
@Composable
internal fun metricColor(metric: StatMetric): Color {
    val c = SuperfitTheme.colors
    return when (metric) {
        StatMetric.STEPS, StatMetric.DISTANCE, StatMetric.ACTIVE, StatMetric.MOVE, StatMetric.WORKOUTS -> ElectricCyan
        StatMetric.EATEN, StatMetric.PROTEIN, StatMetric.DIET_QUALITY -> NeonMint
        StatMetric.CARBS -> c.carbs
        StatMetric.FAT -> c.fat
        StatMetric.FIBRE -> c.fibre
        StatMetric.SLEEP -> if (c.isDark) Color(0xFF8AA2D8) else Color(0xFF4F6FAF)
        StatMetric.WEIGHT, StatMetric.BODY_FAT -> if (c.isDark) Color(0xFF3FC79C) else BrandGreenDeep
    }
}

internal fun metricIcon(metric: StatMetric): ImageVector = when (metric) {
    StatMetric.STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    StatMetric.DISTANCE -> Icons.Rounded.Straighten
    StatMetric.ACTIVE -> Icons.Rounded.LocalFireDepartment
    StatMetric.EATEN -> Icons.Rounded.Restaurant
    StatMetric.PROTEIN -> Icons.Rounded.Egg
    StatMetric.CARBS -> Icons.Rounded.BakeryDining
    StatMetric.FAT -> Icons.Rounded.WaterDrop
    StatMetric.FIBRE -> Icons.Rounded.Grass
    StatMetric.MOVE -> Icons.Rounded.Timer
    StatMetric.WORKOUTS -> Icons.Rounded.FitnessCenter
    StatMetric.SLEEP -> Icons.Rounded.Bedtime
    StatMetric.WEIGHT -> Icons.Rounded.MonitorWeight
    StatMetric.BODY_FAT -> Icons.Rounded.Percent
    StatMetric.DIET_QUALITY -> Icons.Rounded.Eco
}

/** The page's row in the list: its first number, and for Calories, eaten. */
private val StatPage.lead: StatMetric get() = metrics.first()

/**
 * Progress › Stats: one row per page that has anything in the last 12 months, each with its
 * average for the chosen stretch and a small chart. Tapping a row opens its page.
 */
@Composable
fun StatsTab(
    data: StatsData,
    version: Int,
    onOpen: (StatPage, StatRange) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the share screen with a card's numbers; null leaves the share icons off. */
    onShare: ((ShareCard) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var range by rememberSaveable { mutableStateOf(StatRange.WEEK) }
    val pages by produceState<List<Pair<StatPage, StatWindow>>?>(null, version) {
        value = data.pages().map { page ->
            // Calories leads with eaten, or active calories for someone who doesn't log meals.
            val metric = page.metrics.firstOrNull { data.hasData(it) } ?: page.lead
            page to data.window(metric, StatRange.WEEK, 0)
        }
    }
    val windows by produceState<Map<StatPage, StatWindow>?>(null, version, range, pages) {
        val list = pages ?: return@produceState
        value = list.associate { (page, week) -> page to if (range == StatRange.WEEK) week else data.window(week.metric, range, 0) }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SegmentedPills(
            options = listOf(StatRange.WEEK, StatRange.MONTH, StatRange.YEAR).map { it.name to it.letter },
            selected = range.name,
            onSelect = { range = StatRange.valueOf(it) },
            modifier = Modifier.fillMaxWidth()
        )
        val list = pages
        val shown = windows
        if (list == null || shown == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NeonMint, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }
            return@Column
        }
        if (list.isEmpty()) {
            HintBox("Your stats appear here once you log a meal or a workout, or let Superfit read your steps from ${HealthApp.name}.")
            return@Column
        }
        list.forEach { (page, _) ->
            val w = shown[page] ?: return@forEach
            val share = onShare?.takeIf { (w.headline ?: 0.0) > 0 }
            StatsRow(
                page,
                w,
                onClick = { onOpen(page, range) },
                onShare = share?.let {
                    {
                        // The page's other numbers go on the card too, so they're read now.
                        scope.launch {
                            val all = page.metrics.filter { data.hasData(it) }.map { data.window(it, w.range, 0) }
                            StatNumbers.card(all, w.metric)?.let(it)
                        }
                    }
                }
            )
        }
        missingHint(list.map { it.first })?.let { HintBox(it) }
    }
}

/** One plain line naming what would add the pages that aren't there. */
private fun missingHint(shown: List<StatPage>): String? {
    val lines = mutableListOf<String>()
    if (StatPage.SLEEP !in shown) lines += "Sleep shows up once a watch or sleep app shares it with ${HealthApp.name}."
    if (StatPage.STEPS !in shown) lines += "Steps show up once Superfit can read them from ${HealthApp.name}."
    if (StatPage.BODY !in shown) lines += "Weight shows up after your first weigh-in."
    if (StatPage.WORKOUTS !in shown) lines += "Workouts show up once you log one or ${HealthApp.workoutApps} records one."
    return lines.takeIf { it.isNotEmpty() }?.joinToString(" ")
}

@Composable
private fun HintBox(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = ThemeTextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ThemeFieldBg)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    )
}

@Composable
private fun StatsRow(page: StatPage, w: StatWindow, onClick: () -> Unit, onShare: (() -> Unit)?) {
    val color = metricColor(w.metric)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ThemeCardBg)
            .border(1.dp, ThemeGlassBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(ThemeFieldBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(metricIcon(w.metric), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(page.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ThemeTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val headline = w.headline
            if (headline != null) {
                BigValue(w.metric, headline, averaged = w.metric.kind != StatKind.COUNT, size = 20)
                Text(
                    when (w.metric.kind) {
                        StatKind.COUNT -> "Total"
                        StatKind.READING, StatKind.SCORE -> "Average"
                        else -> if (w.metric == StatMetric.SLEEP) "Nightly average" else "Daily average"
                    },
                    fontSize = 12.sp,
                    color = ThemeTextTertiary
                )
            } else {
                Text("Nothing in these days", fontSize = 14.sp, color = ThemeTextTertiary)
            }
        }
        MiniChart(w, color, Modifier.width(if (onShare != null) 72.dp else 88.dp).height(36.dp))
        if (onShare != null) ShareIcon(page.title, onShare)
    }
}

@Composable
private fun ShareIcon(what: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(Icons.Filled.Share, contentDescription = "Share $what", tint = ThemeTextSecondary, modifier = Modifier.size(18.dp))
    }
}

/** The row's small chart: the last 7 bars of the window (all 12 in Year view). */
@Composable
private fun MiniChart(w: StatWindow, color: Color, modifier: Modifier) {
    val bars = if (w.range == StatRange.YEAR) w.bars else w.bars.takeLast(if (w.range == StatRange.MONTH) 30 else 7)
    val empty = ThemeFieldBg
    val dots = w.metric.kind == StatKind.READING
    Canvas(modifier) {
        val values = bars.mapNotNull { it.value }
        if (values.isEmpty()) return@Canvas
        val hi = values.max()
        val lo = if (dots) values.min() else 0.0
        val slot = size.width / bars.size
        val gap = if (bars.size > 12) 1.dp.toPx() else 2.dp.toPx()
        bars.forEachIndexed { i, b ->
            val v = b.value
            if (dots) {
                if (v != null) {
                    val y = size.height - 4.dp.toPx() - ((v - lo) / (hi - lo).takeIf { it > 0 }.let { it ?: 1.0 } * (size.height - 8.dp.toPx())).toFloat()
                    drawCircle(color, radius = 3.dp.toPx(), center = Offset(slot * i + slot / 2, y))
                }
            } else {
                val h = if (v == null || hi <= 0) 3.dp.toPx() else maxOf(2.dp.toPx(), (v / hi * size.height).toFloat())
                drawRoundRect(
                    color = if (v == null) empty else color,
                    topLeft = Offset(slot * i + gap / 2, size.height - h),
                    size = Size(slot - gap, h),
                    cornerRadius = CornerRadius(2.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun BigValue(metric: StatMetric, v: Double, averaged: Boolean, size: Int) {
    val value = StatsText.value(metric, v, averaged)
    Text(
        buildAnnotatedString {
            append(value.number)
            if (value.unit.isNotEmpty()) {
                withStyle(SpanStyle(fontSize = (size * 0.55).sp, fontWeight = FontWeight.Bold)) { append(" " + value.unit) }
            }
        },
        fontSize = size.sp,
        lineHeight = (size + 4).sp,
        fontWeight = FontWeight.ExtraBold,
        color = ThemeTextPrimary,
        maxLines = 1
    )
}

/**
 * One stats page: the Day / Week / Month / Year switch, the arrows to step back, and a card for
 * each of the page's numbers that has data.
 */
@Composable
fun StatsPageScreen(
    data: StatsData,
    page: StatPage,
    startRange: StatRange,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the share screen with a card's numbers; null leaves the share icons off. */
    onShare: ((ShareCard) -> Unit)? = null
) {
    var range by rememberSaveable(page) { mutableStateOf(startRange) }
    var offset by rememberSaveable(page) { mutableStateOf(0) }
    LaunchedEffect(page, range) { com.superfit.app.data.UsageEvents.statsOpened(page.name.lowercase(), range.letter) }
    val metrics by produceState<List<StatMetric>?>(null, page) { value = page.metrics.filter { data.hasData(it) } }
    val goals by produceState<StatGoals?>(null) { value = data.goals() }
    val windows by produceState<List<StatWindow>?>(null, page, range, offset, metrics) {
        val list = metrics ?: return@produceState
        value = null
        value = list.map { data.window(it, range, offset) }
    }
    val earliest by produceState<kotlinx.datetime.LocalDate?>(null, page, metrics) {
        value = metrics?.mapNotNull { data.earliest(it) }?.minOrNull()
    }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(
                onClick = onBack,
                colors = IconButtonDefaults.iconButtonColors(containerColor = ThemeFieldBg, contentColor = ThemeTextPrimary)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to stats")
            }
            Text(page.title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = ThemeTextPrimary)
        }
        SegmentedPills(
            options = StatRange.entries.map { it.name to it.letter },
            selected = range.name,
            onSelect = {
                range = StatRange.valueOf(it)
                offset = 0
            },
            modifier = Modifier.fillMaxWidth()
        )
        val shown = windows
        val first = shown?.firstOrNull()
        Row(verticalAlignment = Alignment.CenterVertically) {
            val canGoBack = first != null && StatsEngine.hasEarlier(first, earliest)
            IconButton(onClick = { offset++ }, enabled = canGoBack) {
                Icon(
                    Icons.Rounded.ChevronLeft,
                    contentDescription = "Earlier",
                    tint = if (canGoBack) ThemeTextSecondary else ThemeTextTertiary.copy(alpha = 0.4f)
                )
            }
            Text(
                first?.let { StatsText.window(it) } ?: "",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = ThemeTextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { if (offset > 0) offset-- }, enabled = offset > 0) {
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = "Later",
                    tint = if (offset > 0) ThemeTextSecondary else ThemeTextTertiary.copy(alpha = 0.4f)
                )
            }
        }
        if (shown == null) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NeonMint, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        } else {
            shown.forEach { w ->
                val share: (() -> Unit)? = onShare?.takeIf { (w.headline ?: 0.0) > 0 }?.let { open -> { StatNumbers.card(shown, w.metric)?.let(open) } }
                when {
                    w.metric == StatMetric.SLEEP && range == StatRange.DAY -> NightCard(data, w, share)
                    else -> StatCard(w, data.goal(goals, w.metric), share)
                }
            }
            shown.firstNotNullOfOrNull { StatsText.bestMonth(it) }?.let { HintBox(it) }
        }
        Text(StatsText.source(page, HealthApp.name), fontSize = 12.sp, lineHeight = 16.sp, color = ThemeTextTertiary)
        healthTopics(page).takeIf { it.isNotEmpty() }?.let { com.superfit.app.ui.components.HealthSourcesLink(topics = it) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CardShell(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ThemeCardBg)
            .border(1.dp, ThemeGlassBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) { content() }
}

@Composable
private fun CardTitle(metric: StatMetric, onShare: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(metricIcon(metric), contentDescription = null, tint = metricColor(metric), modifier = Modifier.size(18.dp))
        Text(metric.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ThemeTextSecondary, modifier = Modifier.weight(1f))
        if (onShare != null) ShareIcon(metric.title, onShare)
    }
}

/** A number's card: the big number, what it is, how it compares, and the chart with tappable bars. */
@Composable
private fun StatCard(w: StatWindow, goal: Double?, onShare: (() -> Unit)?) {
    var picked by remember(w) { mutableStateOf<Int?>(null) }
    val bar = picked?.let { w.bars.getOrNull(it) }
    CardShell {
        CardTitle(w.metric, onShare)
        val big = if (bar != null) bar.value else w.headline
        if (big != null) {
            BigValue(w.metric, big, averaged = bar?.month != null || (bar == null && w.metric.kind != StatKind.COUNT && w.range != StatRange.DAY), size = 30)
        } else {
            Text("–", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = ThemeTextTertiary)
        }
        Text(
            if (bar != null) StatsText.bar(w.metric, bar) else StatsText.headline(w),
            fontSize = 13.sp,
            color = ThemeTextTertiary,
            fontWeight = FontWeight.SemiBold
        )
        if (bar == null) {
            StatsText.compare(w)?.let { line ->
                val change = if (w.metric.kind == StatKind.READING) {
                    (w.headline ?: 0.0) - (w.previous ?: 0.0)
                } else {
                    StatsEngine.change(w) ?: 0.0
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        when {
                            line.startsWith("About") -> Icons.AutoMirrored.Rounded.TrendingFlat
                            change < 0 -> Icons.AutoMirrored.Rounded.TrendingDown
                            else -> Icons.AutoMirrored.Rounded.TrendingUp
                        },
                        contentDescription = null,
                        tint = ThemeTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(line, fontSize = 13.sp, color = ThemeTextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (w.bars.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            StatChart(w, goal, picked, onPick = { picked = if (picked == it) null else it })
        } else if (w.range == StatRange.DAY && w.metric == StatMetric.DIET_QUALITY) {
            Spacer(Modifier.height(4.dp))
            HintBox("Switch to W, M or Y to see your score over time.")
        }
    }
}

private fun nice(x: Double): Double {
    if (x <= 0) return 1.0
    val p = 10.0.pow(floor(log10(x)))
    return listOf(1.0, 1.2, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0).first { it * p >= x } * p
}

private fun axis(metric: StatMetric, v: Double): String = when (metric) {
    StatMetric.SLEEP -> "${LocalFormat.decimal(v, if (v % 1.0 == 0.0) 0 else 1)}h"
    StatMetric.WEIGHT, StatMetric.BODY_FAT, StatMetric.DISTANCE ->
        LocalFormat.decimal(v, if (v % 1.0 == 0.0) 0 else 1)
    else -> if (v >= 10_000) "${LocalFormat.decimal(v / 1000, if (v % 1000 == 0.0) 0 else 1)}k" else LocalFormat.integer(v.toLong())
}

/** Bars (dots for weigh-ins) with a scale on the right, the goal as a dashed line, and labels below. */
@Composable
private fun StatChart(w: StatWindow, goal: Double?, picked: Int?, onPick: (Int) -> Unit) {
    val color = metricColor(w.metric)
    val empty = ThemeFieldBg
    val grid = ThemeGlassBorder
    val goalColor = ThemeTextTertiary
    val dots = w.metric.kind == StatKind.READING
    val values = w.bars.mapNotNull { it.value }
    val showGoal = goal?.takeIf { w.range != StatRange.DAY && !dots }
    val (lo, hi) = if (dots && values.isNotEmpty()) {
        floor(values.min() - 0.5) to ceil(values.max() + 0.5)
    } else {
        0.0 to nice(maxOf(values.maxOrNull() ?: 0.0, showGoal ?: 0.0) * 1.08)
    }
    val chartHeight = 140.dp
    Row(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.weight(1f).height(chartHeight)) {
            val heightPx = with(LocalDensity.current) { chartHeight.toPx() }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = "${w.metric.title} chart. Tap a bar to see its value." }
                    .pointerInput(w) {
                        detectTapGestures { pos ->
                            val i = (pos.x / (size.width.toFloat() / w.bars.size)).toInt().coerceIn(0, w.bars.size - 1)
                            if (w.bars[i].value != null) onPick(i)
                        }
                    }
            ) {
                val slot = size.width / w.bars.size
                val gap = when {
                    w.bars.size > 24 -> 2.dp.toPx()
                    w.bars.size > 12 -> 3.dp.toPx()
                    else -> 6.dp.toPx()
                }
                fun y(v: Double) = (size.height - ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0) * size.height).toFloat()
                // Lines at the bottom, middle and top of the scale.
                listOf(lo, (lo + hi) / 2, hi).forEach { v ->
                    drawLine(grid, Offset(0f, y(v)), Offset(size.width, y(v)), strokeWidth = 1.dp.toPx())
                }
                w.bars.forEachIndexed { i, b ->
                    val v = b.value
                    val alpha = if (picked == null || picked == i) 1f else 0.35f
                    if (dots) {
                        if (v != null) drawCircle(color.copy(alpha = alpha), radius = 4.5.dp.toPx(), center = Offset(slot * i + slot / 2, y(v)))
                    } else if (v == null) {
                        if (!b.later) {
                            drawRoundRect(empty, Offset(slot * i + gap / 2, size.height - 3.dp.toPx()), Size(slot - gap, 3.dp.toPx()), CornerRadius(1.5f.dp.toPx()))
                        }
                    } else {
                        val top = minOf(y(v), size.height - 2.dp.toPx())
                        drawRoundRect(
                            color.copy(alpha = alpha),
                            Offset(slot * i + gap / 2, top),
                            Size(slot - gap, size.height - top),
                            CornerRadius(minOf(4.dp.toPx(), (slot - gap) / 2))
                        )
                    }
                }
                showGoal?.let { g ->
                    drawLine(
                        goalColor,
                        Offset(0f, y(g)),
                        Offset(size.width, y(g)),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                    )
                }
            }
            showGoal?.let { g ->
                val yDp = with(LocalDensity.current) { ((heightPx - ((g - lo) / (hi - lo)).coerceIn(0.0, 1.0) * heightPx).toFloat()).toDp() }
                Text(
                    "Goal ${StatsText.plain(w.metric, g)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = goalColor,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(y = yDp - 18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ThemeCardBg)
                        .padding(horizontal = 3.dp)
                )
            }
        }
        // The scale, on the right like Apple Health.
        Box(Modifier.width(40.dp).height(chartHeight)) {
            listOf(hi to Alignment.TopStart, (lo + hi) / 2 to Alignment.CenterStart, lo to Alignment.BottomStart).forEach { (v, align) ->
                Text(axis(w.metric, v), fontSize = 11.sp, color = ThemeTextTertiary, modifier = Modifier.align(align).padding(start = 6.dp))
            }
        }
    }
    // Labels under the bars, spaced so they never crowd.
    Row(Modifier.fillMaxWidth().padding(end = 40.dp, top = 4.dp)) {
        w.bars.indices.forEach { i ->
            Text(
                StatFormat.label(w, i),
                fontSize = 11.sp,
                color = ThemeTextTertiary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Sleep in Day view: the night drawn from falling asleep to waking, with wakes as gaps. */
@OptIn(ExperimentalTime::class)
@Composable
private fun NightCard(data: StatsData, w: StatWindow, onShare: (() -> Unit)?) {
    val date = w.from
    val spans by produceState<List<SleepSpan>?>(null, date) { value = data.night(date) ?: emptyList() }
    val color = metricColor(StatMetric.SLEEP)
    val track = ThemeFieldBg
    CardShell {
        CardTitle(StatMetric.SLEEP, onShare)
        val list = spans
        val asleep = list?.sumOf { it.endMs - it.startMs }?.let { it / 3_600_000.0 }?.takeIf { it > 0 } ?: w.headline
        if (asleep != null) BigValue(StatMetric.SLEEP, asleep, averaged = false, size = 30) else Text("–", fontSize = 30.sp, color = ThemeTextTertiary)
        val tz = TimeZone.currentSystemDefault()
        fun clock(ms: Long) = LocalFormat.shortClock(Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz).time)
        if (!list.isNullOrEmpty()) {
            val start = list.minOf { it.startMs }
            val end = list.maxOf { it.endMs }
            Text("${clock(start)} to ${clock(end)}", fontSize = 13.sp, color = ThemeTextTertiary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Canvas(Modifier.fillMaxWidth().height(30.dp)) {
                drawRoundRect(track, cornerRadius = CornerRadius(8.dp.toPx()))
                val span = (end - start).toFloat().coerceAtLeast(1f)
                list.forEach { s ->
                    val x0 = (s.startMs - start) / span * size.width
                    val x1 = (s.endMs - start) / span * size.width
                    drawRoundRect(color, Offset(x0, 0f), Size(maxOf(2f, x1 - x0), size.height), CornerRadius(8.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(clock(start), fontSize = 11.sp, color = ThemeTextTertiary, modifier = Modifier.weight(1f))
                Text(clock(end), fontSize = 11.sp, color = ThemeTextTertiary)
            }
            if (list.size > 1) {
                Text("Gaps are times you were awake.", fontSize = 12.sp, color = ThemeTextTertiary, modifier = Modifier.padding(top = 4.dp))
            }
        } else {
            Text(
                if (list == null) {
                    ""
                } else if (w.headline != null) {
                    "Night for ${LocalFormat.dayLine(date.minus(DatePeriod(days = 1)))}"
                } else {
                    "No sleep recorded for this night"
                },
                fontSize = 13.sp,
                color = ThemeTextTertiary
            )
        }
    }
}

/** Sources behind the goal lines and scores a page shows (App Store 1.4.1: cite every health number). */
private fun healthTopics(page: StatPage): List<com.superfit.app.domain.HealthTopic> = when (page) {
    StatPage.STEPS -> listOf(com.superfit.app.domain.HealthTopic.STEPS)
    StatPage.CALORIES -> listOf(com.superfit.app.domain.HealthTopic.CALORIES)
    StatPage.MACROS -> listOf(com.superfit.app.domain.HealthTopic.PROTEIN, com.superfit.app.domain.HealthTopic.FIBRE)
    StatPage.SLEEP -> listOf(com.superfit.app.domain.HealthTopic.SLEEP)
    StatPage.DIET_QUALITY -> listOf(com.superfit.app.domain.HealthTopic.DIET_QUALITY)
    StatPage.WORKOUTS, StatPage.BODY -> emptyList()
}
