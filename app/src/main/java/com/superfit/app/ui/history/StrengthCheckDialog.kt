package com.superfit.app.ui.history

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import com.superfit.app.data.SourceAppNames
import com.superfit.app.data.StrengthCheck
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Dev app only: lists the last 30 days of non-cardio workouts and what the recording app shared
 * about each (sets as segments with reps, laps, active vs total calories), so we know what a
 * richer strength card can show. Each result also goes to logcat under the tag StrengthCheck.
 */
@Composable
fun StrengthCheckDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("Checking…") }
    LaunchedEffect(Unit) {
        val client = try {
            HealthConnectClient.getOrCreate(context)
        } catch (e: Exception) {
            text = "Health Connect isn't available on this phone."
            return@LaunchedEffect
        }
        val fmt = DateTimeFormatter.ofPattern("d MMM HH:mm")
        text = StrengthCheck.run(client).fold(
            onSuccess = { rows ->
                if (rows.isEmpty()) {
                    "No strength or other non-cardio workouts in the last 30 days."
                } else {
                    rows.joinToString("\n\n") { r ->
                        val mins = Duration.between(r.start, r.end).toMinutes()
                        val reps = r.segments.sumOf { it.reps }
                        val segs = if (r.segments.isEmpty()) {
                            "no sets shared"
                        } else {
                            "${r.segments.size} segments, $reps reps: " + r.segments.groupBy { it.type }
                                .entries.joinToString { (t, list) -> "${StrengthCheck.segmentName(t)} x${list.size} (${list.sumOf { it.reps }} reps)" }
                        }
                        val kcal = "total ${r.totalKcal?.toInt() ?: "-"} kcal (${r.totalRecords ?: "?"} rec), active ${r.activeKcal?.toInt() ?: "-"} kcal (${r.activeRecords ?: "?"} rec)"
                        val name = listOfNotNull(r.title, r.notes?.take(60)).joinToString(" / ").ifBlank { "no title" }
                        (
                            "${r.start.atZone(ZoneId.systemDefault()).format(fmt)} · type ${r.type} · $mins min · ${SourceAppNames.label(context, r.sourcePackage)}\n" +
                                "$name\n$segs; laps ${r.laps}\n$kcal"
                            )
                            .also { Log.i("StrengthCheck", "${r.sourcePackage} | " + it.replace('\n', ' ')) }
                    }
                }
            },
            onFailure = { e -> "Couldn't read workouts: ${e.message}" }
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Strength check (dev app)") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
