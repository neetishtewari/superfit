package com.superfit.app.ui.dashboard

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.Now
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.WorkoutKind
import com.superfit.app.domain.WorkoutSets
import com.superfit.app.domain.WorkoutView
import com.superfit.app.theme.ElectricCyan
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.strength.AddSetsSheet
import com.superfit.app.ui.strength.LocalStrengthSets
import com.superfit.app.ui.strength.StrengthSetsService
import com.superfit.app.ui.strength.WorkoutKindIcon

/** One-time card on the Activity view offering to bring in workouts from other apps. */
@Composable
fun WorkoutConnectCard(onConnect: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SuperfitTheme.colors.cardBgTranslucent),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                Brush.linearGradient(listOf(ElectricCyan.copy(alpha = 0.5f), SuperfitTheme.colors.glassBorderGlow)),
                RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Bring in your workouts from ${com.superfit.app.domain.HealthApp.workoutApps}.",
                fontWeight = FontWeight.Bold,
                color = SuperfitTheme.colors.textPrimary,
                fontSize = 14.sp
            )
            Text(
                text = "Runs, walks, rides and swims appear here on their own, each counted once, " +
                    "and your calorie target grows on workout days.",
                fontSize = 12.sp,
                color = SuperfitTheme.colors.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onNotNow) {
                    Text("Not now", color = SuperfitTheme.colors.textSecondary)
                }
                Button(
                    onClick = onConnect,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Connect", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A workout from another app. Long-press to hide it in Superfit (it stays in the other app). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImportedWorkoutRow(workout: WorkoutView, onHide: () -> Unit, showDay: Boolean = false, onShare: (() -> Unit)? = null) {
    var menuOpen by remember { mutableStateOf(false) }
    // Watch workouts are logged as they sync; a quiet Edit link lets people rename them or add details.
    var editing by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SuperfitTheme.colors.textPrimary.copy(alpha = 0.03f))
                .combinedClickable(onClick = {}, onLongClick = { menuOpen = true })
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            WorkoutKindIcon(importedKind(workout), 30.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                Text(
                    text = "${givenName(workout) ?: workout.title} · ${if (showDay) dayAndTimeOf(workout.startTime) else timeOf(workout.startTime)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = SuperfitTheme.colors.textPrimary
                )
                Text(text = "${workout.detailLine} · ${workout.sourceName}", fontSize = 12.sp, color = SuperfitTheme.colors.textSecondary)
                WorkoutSetsLine(workout, editing, onOpen = { editing = true }, onClose = { editing = false })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                workout.shownKcal?.let {
                    Text(
                        // "~" when worked out from distance and weight because the app saved none.
                        text = "${if (workout.kcalEstimated) "~" else ""}${it.toInt()} kcal",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan
                    )
                }
                if (onShare != null) {
                    IconButton(onClick = onShare, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share workout",
                            tint = SuperfitTheme.colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Hide") },
                onClick = {
                    menuOpen = false
                    onHide()
                }
            )
        }
    }
}

/** Asked after a voice-logged workout when another app recorded one in the last few hours. */
@Composable
fun DuplicateWorkoutDialog(prompt: DuplicateWorkoutPrompt, onKeepImported: () -> Unit, onKeepBoth: () -> Unit) {
    val imported = prompt.imported
    AlertDialog(
        onDismissRequest = onKeepBoth,
        title = { Text("Same workout as your ${imported.sourceName} ${imported.noun}?") },
        text = {
            Text(
                "You just logged \"${prompt.voiceDescription}\". ${imported.sourceName} recorded a " +
                    "${imported.noun} at ${timeOf(imported.startTime)} (${imported.detailLine}). " +
                    "If they're the same, keep just one so it isn't counted twice."
            )
        },
        confirmButton = {
            TextButton(onClick = onKeepImported) { Text("Keep ${imported.sourceName}'s") }
        },
        dismissButton = {
            TextButton(onClick = onKeepBoth) { Text("Keep both") }
        }
    )
}

/** "2,100 + 275 from your run = 2,375 today", so the target never changes without a reason. */
fun workoutTargetLine(targetCalories: Double, workoutKcal: Double, source: String): String? {
    val added = workoutKcal.toInt()
    if (added < 1) return null
    val total = targetCalories.toInt()
    fun fmt(n: Int) = LocalFormat.integer(n.toLong())
    return "${fmt(total - added)} + ${fmt(added)} $source = ${fmt(total)} today"
}

private fun dayAndTimeOf(millis: Long): String = "${LocalFormat.weekday(Now.local(millis).date)} ${timeOf(millis)}"

private fun timeOf(millis: Long): String = LocalFormat.shortClock(Now.local(millis).time)

/** "Strength · 3 sets × 10 reps", "Cardio", "Hybrid". */
fun workoutEntryLine(entry: WorkoutEntryEntity): String {
    val kind = WorkoutKind.ofEntryType(entry.workoutType)
    return if (entry.setsCount > 0 && entry.repsCount > 0) "${kind.label} · ${entry.setsCount} sets × ${entry.repsCount} reps" else kind.label
}

/** A watch workout's kind: what the person said it was, else Cardio for distance ones; null = not known. */
@Composable
private fun importedKind(workout: WorkoutView): WorkoutKind? {
    val service = LocalStrengthSets.current
    val logs = service?.let { s -> remember(s) { s.logs }.collectAsState(initial = emptyList()).value }.orEmpty()
    val mine = WorkoutSets.forWorkout(logs, workout.startTime) { it.workoutStart }
    return WorkoutKind.of(mine?.kind) ?: if (!WorkoutSets.canAddSets(workout)) WorkoutKind.CARDIO else null
}

/** "Push day · 312 reps · 18 sets · 5 exercises", or the kind when the workout has no name. */
private fun loggedLine(name: String, kind: String, saved: List<com.superfit.app.domain.LoggedExercise>): String =
    // The name is already the row's title, so only the kind leads when there's no name.
    listOfNotNull(if (name.isBlank()) WorkoutKind.of(kind)?.label else null, WorkoutSets.summary(saved)).joinToString(" · ")

/** The name the person gave this watch workout with Edit ("Push day"), or null. */
@Composable
private fun givenName(workout: WorkoutView): String? {
    val service = LocalStrengthSets.current ?: return null
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    return WorkoutSets.forWorkout(logs, workout.startTime) { it.workoutStart }?.name?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * Under a watch workout that isn't about distance: "What was this?", or what the person said
 * ("Push day · 312 reps · 18 sets · 5 exercises"), which opens it to change.
 */
@Composable
private fun WorkoutSetsLine(workout: WorkoutView, open: Boolean, onOpen: () -> Unit, onClose: () -> Unit) {
    val service = LocalStrengthSets.current ?: return
    if (!WorkoutSets.canAddSets(workout)) return
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    val mine = WorkoutSets.forWorkout(logs, workout.startTime) { it.workoutStart }
    val saved = mine?.let { StrengthLog.decode(it.exercises) }.orEmpty()
    // Nothing to ask: a quiet Edit link, or what was added with Edit after it.
    Text(
        text = if (saved.isEmpty()) "Edit" else loggedLine(mine?.name.orEmpty(), mine?.kind.orEmpty(), saved) + " · Edit",
        fontSize = 12.sp,
        fontWeight = if (saved.isEmpty()) FontWeight.Medium else FontWeight.Bold,
        color = if (saved.isEmpty()) SuperfitTheme.colors.textSecondary else SuperfitTheme.colors.primaryAccent,
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 4.dp)
    )
    if (open) {
        AddSetsSheet(
            service = service,
            // Saved sets keep the start they were saved with, so editing never makes a second copy.
            workoutStart = mine?.workoutStart ?: workout.startTime,
            workoutEnd = mine?.workoutEnd ?: workout.merged.primary.endTime,
            title = "${workout.title} · ${dayAndTimeOf(workout.startTime)} · ${workout.minutes} min",
            saved = saved,
            history = StrengthSetsService.history(logs),
            onDismiss = onClose,
            savedKind = WorkoutKind.of(mine?.kind),
            savedName = mine?.name.orEmpty()
        )
    }
}

/**
 * "Log gym sets": sets, reps and weights without any watch or tracker, saved as its own workout
 * starting now. Returns what opens the sheet, or null where sets can't be logged.
 */
@Composable
fun rememberGymWorkoutLauncher(): (() -> Unit)? {
    val service = LocalStrengthSets.current ?: return null
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    var openAt by remember { mutableStateOf<Long?>(null) }
    openAt?.let { start ->
        AddSetsSheet(
            service = service,
            workoutStart = start,
            workoutEnd = start,
            title = "Today ${timeOf(start)}",
            saved = emptyList(),
            history = StrengthSetsService.history(logs),
            onDismiss = { openAt = null },
            standalone = true
        )
    }
    return { openAt = Now.millis() }
}

/**
 * Under a gym workout logged without a watch: its sets ("312 reps · 18 sets · 5 exercises · Edit"),
 * which opens them to change. Nothing for workouts logged by voice before sets existed.
 */
@Composable
fun LoggedWorkoutSetsLine(entry: WorkoutEntryEntity) {
    val service = LocalStrengthSets.current ?: return
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    val mine = logs.firstOrNull { it.workoutStart == entry.timestamp && it.workoutEnd == entry.timestamp } ?: return
    val saved = StrengthLog.decode(mine.exercises)
    if (saved.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Text(
        text = WorkoutSets.summary(saved) + " · Edit",
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = SuperfitTheme.colors.primaryAccent,
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { open = true }
            .padding(vertical = 4.dp)
    )
    if (open) {
        AddSetsSheet(
            service = service,
            workoutStart = entry.timestamp,
            workoutEnd = entry.timestamp,
            title = dayAndTimeOf(entry.timestamp),
            saved = saved,
            history = StrengthSetsService.history(logs),
            onDismiss = { open = false },
            standalone = true,
            savedKind = WorkoutKind.of(mine.kind) ?: WorkoutKind.ofEntryType(entry.workoutType),
            savedName = mine.name
        )
    }
}

/**
 * After midnight Activity still shows yesterday; gym workouts logged since midnight are listed
 * too, so a late-night session doesn't seem to vanish once saved.
 */
@Composable
fun GymWorkoutsSinceMidnight() {
    val service = LocalStrengthSets.current ?: return
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    val midnight = Now.millis() - Now.local().time.toSecondOfDay() * 1000L
    val tonight = logs.filter { it.workoutStart >= midnight && it.workoutStart == it.workoutEnd }.sortedBy { it.workoutStart }
    if (tonight.isEmpty()) return
    Text("Since midnight", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SuperfitTheme.colors.textSecondary)
    tonight.forEach { l ->
        val saved = StrengthLog.decode(l.exercises)
        var open by remember(l.cloudId) { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SuperfitTheme.colors.textPrimary.copy(alpha = 0.03f))
                .clickable { open = true }
                .padding(8.dp)
        ) {
            Text("${l.name.ifBlank { StrengthLog.title(saved) }} · ${timeOf(l.workoutStart)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SuperfitTheme.colors.textPrimary)
            Text(WorkoutSets.summary(saved) + " · Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SuperfitTheme.colors.primaryAccent)
        }
        if (open) {
            AddSetsSheet(
                service = service,
                workoutStart = l.workoutStart,
                workoutEnd = l.workoutEnd,
                title = dayAndTimeOf(l.workoutStart),
                saved = saved,
                history = StrengthSetsService.history(logs),
                onDismiss = { open = false },
                standalone = true,
                savedKind = WorkoutKind.of(l.kind),
                savedName = l.name
            )
        }
    }
}
