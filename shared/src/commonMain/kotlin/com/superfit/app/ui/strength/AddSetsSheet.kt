package com.superfit.app.ui.strength

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.domain.BodyArea
import com.superfit.app.domain.LoggedExercise
import com.superfit.app.domain.PastStrength
import com.superfit.app.domain.ReadSets
import com.superfit.app.domain.StrengthCatalog
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.StrengthProgress
import com.superfit.app.domain.StrengthSetsReader
import com.superfit.app.domain.WeightKind
import com.superfit.app.domain.WorkoutSets
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.components.FieldActionButton
import com.superfit.app.ui.components.LocalVoiceTyping
import com.superfit.app.ui.components.MicButton
import com.superfit.app.ui.components.SuperfitField
import kotlinx.coroutines.launch

/** What the sheet does with the words and the list; pure so it can be tested. */
object AddSetsEdits {
    /**
     * Adds what was read to the list: same-name exercises are updated (their sets added on when
     * new sets were said), new ones go at the end. A weight said replaces the old one.
     */
    fun merge(current: List<LoggedExercise>, read: ReadSets, lastTime: List<LoggedExercise>): List<LoggedExercise> {
        var list = if (read.sameAsLast && current.isEmpty()) lastTime else current
        read.exercises.forEach { e ->
            val at = list.indexOfFirst { StrengthCatalog.same(it.name, e.name) }
            list = if (at < 0) {
                list + e
            } else {
                val old = list[at]
                val weightSaid = e.kg != null || e.kind == WeightKind.BAND && e.band != null
                list.toMutableList().apply {
                    set(
                        at,
                        old.copy(
                            sets = if (e.sets.isEmpty()) old.sets else e.sets,
                            kind = if (weightSaid) e.kind else old.kind,
                            kg = if (weightSaid) e.kg else old.kg,
                            band = if (weightSaid) e.band else old.band,
                            area = old.area ?: e.area
                        )
                    )
                }
            }
        }
        return list
    }
}

/**
 * "Add your sets" for one watch workout: type or say it, tick exercises by body area (your own
 * first, as you did them last time), adjust reps and weights, and see the next small step.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSetsSheet(
    service: StrengthSetsService,
    workoutStart: Long,
    workoutEnd: Long,
    title: String,
    saved: List<LoggedExercise>,
    history: List<PastStrength>,
    onDismiss: () -> Unit
) {
    val colors = SuperfitTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var list by remember(workoutStart) { mutableStateOf(saved) }
    var text by remember { mutableStateOf("") }
    var area by remember { mutableStateOf<BodyArea?>(null) }
    var reading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var how by remember { mutableStateOf("picked") }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var saving by remember { mutableStateOf(false) }

    val earlier = remember(history, workoutStart) { history.filter { it.start < workoutStart - WorkoutSets.SAME_START_MILLIS } }
    val lastTime = remember(earlier) { earlier.maxByOrNull { it.start }?.exercises.orEmpty() }

    fun readWords(words: String, spoken: Boolean) {
        if (words.isBlank() || reading) return
        reading = true
        note = null
        scope.launch {
            val read = service.read(words, earlier)
            reading = false
            if (read == null) {
                note = "Couldn't read that just now. Tick exercises below instead, or try again."
                return@launch
            }
            if (read.exercises.isEmpty() && !read.sameAsLast && read.areas.isEmpty()) {
                note = "Didn't catch any exercises. Try \"curls 3 x 12 with two 7 kg dumbbells\"."
                return@launch
            }
            list = AddSetsEdits.merge(list, read, lastTime)
            read.areas.firstOrNull()?.let { area = it }
            how = if (spoken) "voice" else "typed"
            text = ""
            val noReps = list.filter { it.sets.isEmpty() }
            if (noReps.isNotEmpty()) note = "Add the reps for ${noReps.joinToString { it.name }} below."
        }
    }

    val startVoice = LocalVoiceTyping.current("Say what you did, e.g. curls 3 x 12 with two 7 kg dumbbells") { said ->
        text = said
        readWords(said, spoken = true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardBg,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.textSecondary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Add your sets", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(
                "$title. Type or say what you did, or pick exercises below. Your watch's time, heart rate and calories stay as they are.",
                fontSize = 13.sp,
                color = colors.textSecondary
            )

            SuperfitField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("e.g. upper body, curls 3 x 12 with two 7 kg dumbbells") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { readWords(text, spoken = false) }),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                        if (reading) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = colors.primaryAccent)
                            Spacer(Modifier.width(8.dp))
                        } else if (text.isBlank() && startVoice != null) {
                            MicButton(onClick = startVoice, contentDescription = "Say your sets")
                        } else {
                            FieldActionButton(Icons.Default.Check, "Add", enabled = text.isNotBlank(), onClick = { readWords(text, spoken = false) })
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            note?.let { Text(it, fontSize = 12.sp, color = colors.textSecondary) }

            if (lastTime.isNotEmpty() && list.isEmpty()) {
                OutlinedButton(
                    onClick = {
                        list = lastTime
                        how = "repeat"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Same as last time · ${WorkoutSets.summary(lastTime)}", color = colors.primaryAccent, fontWeight = FontWeight.SemiBold)
                }
            }

            list.forEachIndexed { i, e ->
                ExerciseCard(
                    exercise = e,
                    hint = StrengthProgress.hint(e.name, earlier, workoutStart),
                    onChange = { changed -> list = list.toMutableList().apply { set(i, changed) } },
                    onRemove = { list = list.toMutableList().apply { removeAt(i) } },
                    onEditSet = { s -> editing = i to s }
                )
            }

            Text("Pick exercises", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Mine", BodyArea.UPPER to "Upper body", BodyArea.LOWER to "Lower body", BodyArea.CORE to "Core", BodyArea.FULL to "Full body")
                    .filter { it.first != null || earlier.isNotEmpty() }
                    .forEach { (a, label) -> Pill(label, selected = area == a && (a != null || earlier.isNotEmpty())) { area = a } }
            }
            val showList = area != null || earlier.isNotEmpty()
            if (showList) {
                val picks = StrengthProgress.suggestions(area, history, workoutStart - WorkoutSets.SAME_START_MILLIS)
                    .filter { s -> list.none { StrengthCatalog.same(it.name, s.name) } }
                    .take(12)
                if (picks.isEmpty()) {
                    Text("Pick a body area to see exercises.", fontSize = 12.sp, color = colors.textSecondary)
                }
                picks.forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { list = list + p }
                            .background(colors.textPrimary.copy(alpha = 0.03f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 14.sp, color = colors.textPrimary)
                            if (p.sets.isNotEmpty()) {
                                val w = if (p.kind == WeightKind.BODY) "" else " at ${p.weightLabel}"
                                Text("Last time ${p.setsLabel}$w", fontSize = 12.sp, color = colors.textSecondary)
                            }
                        }
                        Icon(Icons.Default.Add, contentDescription = "Add ${p.name}", tint = colors.primaryAccent)
                    }
                }
            } else {
                Text("Pick a body area to see common exercises.", fontSize = 12.sp, color = colors.textSecondary)
            }

            val hadSaved = saved.isNotEmpty()
            val keep = StrengthLog.cleaned(list)
            Button(
                onClick = {
                    saving = true
                    scope.launch {
                        service.save(workoutStart, workoutEnd, list, how)
                        saving = false
                        onDismiss()
                    }
                },
                enabled = !saving && !reading && (keep.isNotEmpty() || hadSaved),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(
                    when {
                        keep.isEmpty() && hadSaved -> "Remove sets"
                        keep.isEmpty() -> "Save"
                        else -> "Save · ${WorkoutSets.summary(keep)}"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    editing?.let { (i, s) ->
        val e = list.getOrNull(i)
        val reps = e?.sets?.getOrNull(s)
        if (e == null || reps == null) {
            editing = null
        } else {
            RepsDialog(
                title = "${e.name}, set ${s + 1}",
                reps = reps,
                onDone = { n ->
                    list = list.toMutableList().apply { set(i, e.copy(sets = e.sets.toMutableList().apply { set(s, n) })) }
                    editing = null
                },
                onRemove = {
                    list = list.toMutableList().apply { set(i, e.copy(sets = e.sets.toMutableList().apply { removeAt(s) })) }
                    editing = null
                },
                onDismiss = { editing = null }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(
    exercise: LoggedExercise,
    hint: StrengthProgress.Hint?,
    onChange: (LoggedExercise) -> Unit,
    onRemove: () -> Unit,
    onEditSet: (Int) -> Unit
) {
    val colors = SuperfitTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.brandSoft)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(exercise.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Remove ${exercise.name}", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
        Text("Reps in each set", fontSize = 12.sp, color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            exercise.sets.forEachIndexed { s, reps -> Pill("$reps", selected = true) { onEditSet(s) } }
            val last = exercise.sets.lastOrNull()
            if (last != null) {
                Pill("+ $last") { onChange(exercise.copy(sets = exercise.sets + last)) }
            } else {
                QUICK_REPS.forEach { n -> Pill("+ $n") { onChange(exercise.copy(sets = exercise.sets + n)) } }
            }
        }
        WeightRow(exercise, onChange)
        hint?.let {
            Text("${it.last}. ${it.next}", fontSize = 12.sp, color = colors.primaryAccent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightRow(e: LoggedExercise, onChange: (LoggedExercise) -> Unit) {
    val colors = SuperfitTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WEIGHT_KINDS.forEach { (kind, label) ->
            Pill(label, selected = e.kind == kind) {
                onChange(e.copy(kind = kind, kg = if (kind == WeightKind.PAIR || kind == WeightKind.TOTAL) e.kg else null, band = if (kind == WeightKind.BAND) e.band ?: "medium" else null))
            }
        }
    }
    when (e.kind) {
        WeightKind.PAIR, WeightKind.TOTAL -> {
            var typed by remember(e.name, e.kind) { mutableStateOf(e.kg?.let(StrengthLog::kgText).orEmpty()) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuperfitField(
                    value = typed,
                    onValueChange = { v ->
                        val clean = v.replace(',', '.').filter { it.isDigit() || it == '.' }.take(6)
                        typed = clean
                        onChange(e.copy(kg = clean.toDoubleOrNull()?.takeIf { it > 0 && it < 1000 }))
                    },
                    singleLine = true,
                    placeholder = { Text("kg") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.width(110.dp)
                )
                Text(if (e.kind == WeightKind.PAIR) "kg each dumbbell" else "kg in total", fontSize = 12.sp, color = colors.textSecondary)
            }
        }
        WeightKind.BAND -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StrengthSetsReader.BANDS.forEach { b -> Pill(b.replaceFirstChar { it.uppercase() }, selected = e.band == b) { onChange(e.copy(band = b)) } }
        }
        WeightKind.BODY -> Unit
    }
}

@Composable
private fun Pill(label: String, selected: Boolean = false, onClick: () -> Unit) {
    val colors = SuperfitTheme.colors
    Text(
        label,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) Color.White else colors.textPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.primaryAccent else colors.textPrimary.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun RepsDialog(title: String, reps: Int, onDone: (Int) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("$reps") }
    val n = typed.toIntOrNull()?.takeIf { it in 1..500 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SuperfitField(
                value = typed,
                onValueChange = { v -> typed = v.filter { it.isDigit() }.take(3) },
                singleLine = true,
                label = { Text("Reps") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { n?.let(onDone) })
            )
        },
        confirmButton = { TextButton(onClick = { n?.let(onDone) }, enabled = n != null) { Text("Done") } },
        dismissButton = { TextButton(onClick = onRemove) { Text("Remove set") } }
    )
}

private val QUICK_REPS = listOf(8, 10, 12, 15)
private val WEIGHT_KINDS = listOf(
    WeightKind.PAIR to "2 dumbbells",
    WeightKind.TOTAL to "Bar or machine",
    WeightKind.BODY to "Body weight",
    WeightKind.BAND to "Band"
)
