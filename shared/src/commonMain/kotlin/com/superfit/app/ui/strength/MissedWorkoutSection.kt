package com.superfit.app.ui.strength

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.Now
import com.superfit.app.domain.LocalFormat
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.components.SuperfitField
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * "Log a missed workout" for a day in History, like missed meals: type it ("30 min run"), or
 * pick a workout. Past days are saved at 6 pm; today at the current time.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun MissedWorkoutSection(day: LocalDate) {
    val service = LocalStrengthSets.current ?: return
    if (day > Now.today()) return
    val colors = SuperfitTheme.colors
    val scope = rememberCoroutineScope()
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    var text by remember(day) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember(day) { mutableStateOf<String?>(null) }
    var gymAt by remember { mutableStateOf<Long?>(null) }
    fun at(): Long = if (day == Now.today()) {
        Now.millis()
    } else {
        // 6 pm, plus a few seconds so two workouts added for the same day never replace each other.
        LocalDateTime(day, LocalTime(18, 0)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds() +
            Now.millis() % 60_000
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Log a missed workout", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textTertiary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuperfitField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("e.g. 30 min run, or 1 hour badminton", fontSize = 12.sp, color = colors.textTertiary) },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    busy = true
                    status = null
                    scope.launch {
                        val saved = service.addTypedWorkout(text, at())
                        busy = false
                        if (saved != null) {
                            text = ""
                            status = "Added: $saved"
                        } else {
                            status = "Couldn't read that as a workout. Try something like \"30 min run\"."
                        }
                    }
                },
                enabled = text.isNotBlank() && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent.copy(alpha = 0.15f), contentColor = colors.primaryAccent)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.primaryAccent, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Add, contentDescription = "Add workout", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        OutlinedButton(onClick = { gymAt = at() }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Log a workout for this day", color = colors.primaryAccent, fontWeight = FontWeight.SemiBold)
        }
        status?.let { Text(it, fontSize = 12.sp, color = colors.textSecondary) }
    }

    gymAt?.let { start ->
        AddSetsSheet(
            service = service,
            workoutStart = start,
            workoutEnd = start,
            title = if (day == Now.today()) "Today" else LocalFormat.longDay(day),
            saved = emptyList(),
            history = StrengthSetsService.history(logs),
            onDismiss = { gymAt = null },
            standalone = true
        )
    }
}
