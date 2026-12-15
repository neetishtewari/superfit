package com.superfit.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.Now
import com.superfit.app.domain.LocalFormat
import com.superfit.app.domain.PersonalBest
import com.superfit.app.domain.ShareCard
import com.superfit.app.domain.ShareCards
import com.superfit.app.domain.StreakAsk
import com.superfit.app.domain.StreakCard
import com.superfit.app.domain.WorkoutView
import com.superfit.app.theme.SuperfitTheme
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The daily card from what Home is showing right now. Never calls the AI. */
fun dailyShareCard(state: DashboardUiState.Success, coaching: CoachingInsightState): ShareCard.Daily =
    ShareCards.daily(
        date = Now.today(),
        streakDays = state.streakState.currentStreak,
        mealsToday = state.nutritionList.size,
        proteinEatenG = state.proteinEaten,
        proteinGoalG = state.macroTargets.proteinG,
        dietScore = state.dietQualityMetrics.overallScore.takeIf { state.dietQualityMetrics.hasEnoughData },
        steps = state.activity.steps,
        workout = ShareCards.dayWorkout(state.importedWorkouts, state.workoutList),
        coachLine = (coaching as? CoachingInsightState.Success)?.insight?.headline,
        sleepSeconds = state.sleep?.sleepDurationSeconds ?: 0L
    )

/** The streak card: the streak's own numbers are read when the share screen opens. Never calls the AI. */
fun streakShareCard(state: DashboardUiState.Success): ShareCard.Daily {
    val today = Now.today()
    val days = state.streakState.currentStreak
    return ShareCard.Daily(
        dateLine = if (days > 1) "Since ${LocalFormat.dayMonth(StreakCard.since(today, days))}" else LocalFormat.dayLine(today),
        streakDays = days,
        tiles = emptyList(),
        coachLine = null,
        streak = StreakAsk(kcalTarget = state.macroTargets.calories, proteinTargetG = state.macroTargets.proteinG)
    )
}

/**
 * "New personal best: Longest run, 12.40 km" with Share and a close button. Shows once per best.
 * Solid purple, so Today's three moments each have their own colour: teal for a workout to share,
 * purple for a personal best, amber for the monthly review.
 */
@Composable
fun NewBestCard(best: PersonalBest, onShare: () -> Unit, onDismiss: () -> Unit) {
    val card = ShareCards.best(best, isNew = true, today = Now.today())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(BestPurple)
            .clickable(onClick = onShare)
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (best.rank == 1) "New personal best" else "New top 3 run",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.9f),
                fontWeight = FontWeight.Bold
            )
            Text(
                "${card.label}, ${card.bigValue} ${card.bigUnit}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            card.previous?.let {
                Text("Previous best $it", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            }
        }
        RoundShareButton(tint = BestPurple, onShare = onShare)
        IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White.copy(alpha = 0.85f))
        }
    }
}

/** White round Share button for the solid Today cards; leaves room for the text beside it. */
@Composable
private fun RoundShareButton(tint: Color, onShare: () -> Unit) {
    Box(
        Modifier
            .padding(start = 8.dp)
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(onClickLabel = "Share", onClick = onShare),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Share, contentDescription = "Share", tint = tint, modifier = Modifier.size(22.dp))
    }
}

// Deep purple: the personal best colour, dark enough for white text in light and dark mode.
private val BestPurple = Color(0xFF5B3FC4)

/**
 * "Your run is ready to share" on Today, for the newest run or long walk from today or yesterday.
 * A solid teal card (teal is the app's activity colour) so it stands apart from the green page, the
 * way the monthly review card is solid amber. Share opens the workout card; the close button hides
 * it for good.
 */
@Composable
fun ShareOfferCard(workout: WorkoutView, onShare: () -> Unit, onDismiss: () -> Unit) {
    val run = com.superfit.app.domain.ShareOffer.isRun(workout)
    val yesterday = startDay(workout.startTime) != Now.today()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ShareTeal)
            .clickable(onClick = onShare)
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (run) Icons.AutoMirrored.Rounded.DirectionsRun else Icons.AutoMirrored.Rounded.DirectionsWalk,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (run) "Your run is ready to share" else "Nice long walk",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.9f),
                fontWeight = FontWeight.Bold
            )
            Text(
                // Distance, time and pace are enough here; heart rate and the rest are on the card itself.
                (workout.detailLine.split(" · ").filter { it.isNotBlank() }.take(3) + listOfNotNull("yesterday".takeIf { yesterday })).joinToString(" · "),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        RoundShareButton(tint = ShareTeal, onShare = onShare)
        IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Don't suggest this one", tint = Color.White.copy(alpha = 0.85f))
        }
    }
}

@OptIn(ExperimentalTime::class)
private fun startDay(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault()).date

// Deep teal: the activity colour, dark enough for white text in light and dark mode.
private val ShareTeal = Color(0xFF0B6E87)

/** Every personal best, each shareable any time. The 2nd and 3rd best runs sit under the best. */
@Composable
fun PersonalBestsList(bests: List<PersonalBest>, onShare: (PersonalBest) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (bests.isEmpty()) {
            Text(
                "Your bests appear here once your steps or workouts from other apps come in through your phone's health app.",
                fontSize = 12.sp,
                color = SuperfitTheme.colors.textSecondary
            )
        }
        bests.forEach { best ->
            BestRow(best, onShare)
            best.runnersUp.forEach { BestRow(it, onShare, Modifier.padding(start = 16.dp)) }
        }
    }
}

@Composable
private fun BestRow(best: PersonalBest, onShare: (PersonalBest) -> Unit, modifier: Modifier = Modifier) {
    val card = ShareCards.best(best, isNew = false, today = Now.today())
    val main = best.rank == 1
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                card.label,
                fontSize = if (main) 13.sp else 12.sp,
                fontWeight = if (main) FontWeight.Bold else FontWeight.SemiBold,
                color = if (main) SuperfitTheme.colors.textPrimary else SuperfitTheme.colors.textSecondary
            )
            Text(
                "${card.bigValue} ${card.bigUnit} · ${card.dateLine}",
                fontSize = 12.sp,
                color = SuperfitTheme.colors.textSecondary
            )
        }
        TextButton(onClick = { onShare(best) }) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share")
        }
    }
}
