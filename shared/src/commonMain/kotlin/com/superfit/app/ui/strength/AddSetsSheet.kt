package com.superfit.app.ui.strength

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.superfit.app.domain.StrengthDefaults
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
     * Adds what was read to the list: same-name exercises are updated (their sets replaced when
     * new sets were said), new ones go at the end. A weight said replaces the old one. What wasn't
     * said is filled in from the person's own history (their dumbbells, their last weight) and, for
     * a new exercise with no reps, the sets of the one above it.
     */
    fun merge(
        current: List<LoggedExercise>,
        read: ReadSets,
        lastTime: List<LoggedExercise>,
        history: List<PastStrength> = emptyList(),
        before: Long = Long.MAX_VALUE,
        dumbbellKg: Double? = null
    ): List<LoggedExercise> {
        var list = if (read.sameAsLast && current.isEmpty()) lastTime else current
        read.exercises.forEach { raw ->
            val unsaid = StrengthCatalog.key(raw.name) in read.noWeightSaid
            val at = list.indexOfFirst { StrengthCatalog.same(it.name, raw.name) }
            list = if (at < 0) {
                val filled = StrengthDefaults.fillRead(raw, unsaid, history, before, dumbbellKg ?: StrengthDefaults.dumbbellKg(list, history))
                val sets = filled.sets.ifEmpty {
                    StrengthProgress.lastTime(filled.name, history, before)?.sets ?: list.lastOrNull { it.sets.isNotEmpty() }?.sets ?: emptyList()
                }
                list + filled.copy(sets = sets)
            } else {
                val old = list[at]
                val weightSaid = !unsaid && (raw.kg != null || raw.kind == WeightKind.BAND && raw.band != null || raw.kind == WeightKind.BODY)
                list.toMutableList().apply {
                    set(
                        at,
                        old.copy(
                            sets = if (raw.sets.isEmpty()) old.sets else raw.sets,
                            kind = if (weightSaid) raw.kind else old.kind,
                            kg = if (weightSaid) raw.kg else old.kg,
                            band = if (weightSaid) raw.band else old.band,
                            area = old.area ?: raw.area
                        )
                    )
                }
            }
        }
        return list
    }

    /** Every set has the same reps (or there are none yet): shown as "sets x reps". */
    fun even(sets: List<Int>): Boolean = sets.isEmpty() || sets.all { it == sets.first() }

    /** [n] sets of [reps]. */
    fun evenSets(n: Int, reps: Int): List<Int> = List(n.coerceIn(0, 20)) { reps.coerceIn(1, 500) }
}

/**
 * "Add your sets": type or say what you did, repeat a usual workout in one tap, or find and tick
 * exercises. Each exercise is "sets x reps" at a weight that starts from what the person used
 * before. Works for a watch workout ([standalone] false) and for a gym session logged without
 * any tracker ([standalone] true, saved as its own workout).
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
    onDismiss: () -> Unit,
    standalone: Boolean = false
) {
    val colors = SuperfitTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var list by remember(workoutStart) { mutableStateOf(saved) }
    var text by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var area by remember { mutableStateOf<BodyArea?>(null) }
    var reading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var how by remember { mutableStateOf("picked") }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var typingReps by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }

    val earlier = remember(history, workoutStart) { history.filter { it.start < workoutStart - WorkoutSets.SAME_START_MILLIS } }
    val before = workoutStart - WorkoutSets.SAME_START_MILLIS
    val usual = remember(earlier) { StrengthDefaults.usual(earlier, before) }
    // The person's own dumbbells: starts from what they used before, follows any change they make.
    var dumbbellKg by remember(workoutStart) { mutableStateOf(StrengthDefaults.dumbbellKg(saved, earlier)) }
    val ownNames = remember(earlier) { earlier.sortedByDescending { it.start }.flatMap { p -> p.exercises.map { it.name } }.distinctBy { StrengthCatalog.key(it) } }

    val scroll = rememberScrollState()
    // Where the exercise picker sits on screen. Picking adds a card above it, so the sheet scrolls by the
    // same amount to keep the list under the finger, ready for the next pick from the same area.
    var pickerY by remember { mutableStateOf<Float?>(null) }
    var keepPickerAt by remember { mutableStateOf<Float?>(null) }

    fun add(name: String) {
        if (list.any { StrengthCatalog.same(it.name, name) }) return
        keepPickerAt = pickerY
        list = list + StrengthDefaults.fresh(name, area, list, earlier, before, dumbbellKg)
        search = ""
    }

    fun toggle(name: String) {
        val i = list.indexOfFirst { StrengthCatalog.same(it.name, name) }
        if (i < 0) {
            add(name)
        } else {
            keepPickerAt = pickerY
            list = list.toMutableList().apply { removeAt(i) }
        }
    }

    fun addedLine(name: String): String? = list.firstOrNull { StrengthCatalog.same(it.name, name) }?.let { e ->
        val sets = if (e.sets.isNotEmpty() && AddSetsEdits.even(e.sets)) "${e.sets.size} × ${e.sets.first()}" else "${e.sets.size} sets"
        "Added above: $sets" + (if (e.kind == WeightKind.BODY || e.kg == null) "" else " at ${e.weightLabel}")
    }

    fun change(i: Int, changed: LoggedExercise) {
        val old = list.getOrNull(i) ?: return
        var next = list.toMutableList().apply { set(i, changed) }.toList()
        if (changed.kind == WeightKind.PAIR && changed.kg != null && changed.kg != old.kg) {
            dumbbellKg = changed.kg
            // Other dumbbell exercises still waiting for a weight take the same one.
            next = next.map { if (it.kind == WeightKind.PAIR && it.kg == null) it.copy(kg = changed.kg) else it }
        }
        list = next
    }

    fun readWords(words: String, spoken: Boolean) {
        if (words.isBlank() || reading) return
        reading = true
        note = null
        scope.launch {
            val read = service.read(words, earlier)
            reading = false
            if (read == null) {
                note = "Couldn't read that just now. Find exercises below instead, or try again."
                return@launch
            }
            if (read.exercises.isEmpty() && !read.sameAsLast && read.areas.isEmpty()) {
                note = "Didn't catch any exercises. Try \"4 sets of 12 bench press and push-ups\"."
                return@launch
            }
            list = AddSetsEdits.merge(list, read, usual.firstOrNull().orEmpty(), earlier, before, dumbbellKg)
            StrengthDefaults.dumbbellKg(list, emptyList())?.let { dumbbellKg = it }
            read.areas.firstOrNull()?.let { area = it }
            how = if (spoken) "voice" else "typed"
            text = ""
            val noReps = list.filter { it.sets.isEmpty() }
            if (noReps.isNotEmpty()) note = "Add the sets for ${noReps.joinToString { it.name }} below."
        }
    }

    val startVoice = LocalVoiceTyping.current("Say what you did, e.g. 4 sets of 12 bench press and push-ups") { said ->
        text = said
        readWords(said, spoken = true)
    }
    val startSearchVoice = LocalVoiceTyping.current("Say an exercise") { said -> search = said }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardBg,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.textSecondary) }
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(if (standalone) "Log a gym workout" else "Add your sets", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(
                    if (standalone) {
                        "$title. Say or type what you did, repeat a usual workout, or find exercises below."
                    } else {
                        "$title. Say or type what you did, repeat a usual workout, or find exercises below. Your watch's time, heart rate and calories stay as they are."
                    },
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )

                SuperfitField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("e.g. 4 sets of 12 bench press and push-ups with 7 kg dumbbells") },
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

                if (usual.isNotEmpty() && list.isEmpty()) {
                    Text("Your usual workouts", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    usual.forEachIndexed { n, workout ->
                        UsualWorkoutRow(
                            label = if (n == 0) "Same as last time" else null,
                            workout = workout,
                            onClick = {
                                list = workout.map { StrengthDefaults.withDumbbells(it, dumbbellKg) }
                                how = "repeat"
                            }
                        )
                    }
                }

                if (list.isNotEmpty()) {
                    Text("Your workout", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text("Check the sets, reps and weight for each exercise. Then add more below, or Save.", fontSize = 12.sp, color = colors.textSecondary)
                }
                list.forEachIndexed { i, e ->
                    ExerciseCard(
                        exercise = e,
                        hint = StrengthProgress.hint(e.name, earlier, workoutStart),
                        dumbbellKg = dumbbellKg,
                        onChange = { changed -> change(i, changed) },
                        onRemove = { list = list.toMutableList().apply { removeAt(i) } },
                        onEditSet = { s -> editing = i to s },
                        onTypeReps = { typingReps = i }
                    )
                }

                Text(
                    if (list.isEmpty()) "Find exercises" else "Add more exercises",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.onGloballyPositioned { c ->
                        val y = c.positionInRoot().y
                        keepPickerAt?.let { was ->
                            keepPickerAt = null
                            scope.launch { scroll.scrollBy(y - was) }
                        }
                        pickerY = y
                    }
                )
                if (list.isNotEmpty() && search.isBlank()) {
                    Text("Tap as many as you did. Tap a ticked one to take it off.", fontSize = 12.sp, color = colors.textSecondary)
                }
                SuperfitField(
                    value = search,
                    onValueChange = { search = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("Search, e.g. incline press") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary) },
                    trailingIcon = {
                        if (search.isBlank() && startSearchVoice != null) {
                            Row(Modifier.padding(end = 6.dp)) { MicButton(onClick = startSearchVoice, contentDescription = "Say an exercise") }
                        } else if (search.isNotBlank()) {
                            IconButton(onClick = { search = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear search", tint = colors.textSecondary) }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (search.isNotBlank()) add(StrengthCatalog.search(search, ownNames).firstOrNull() ?: search) }),
                    modifier = Modifier.fillMaxWidth()
                )

                if (search.isNotBlank()) {
                    val found = StrengthCatalog.search(search, ownNames).take(8)
                    found.forEach { n -> PickRow(n, addedLine(n), added = addedLine(n) != null) { toggle(n) } }
                    if (found.none { StrengthCatalog.same(it, search) }) {
                        PickRow("Add \"${search.trim()}\"", "A new exercise, saved to your list") { add(search.trim()) }
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to "Mine", BodyArea.UPPER to "Upper body", BodyArea.LOWER to "Lower body", BodyArea.CORE to "Core", BodyArea.FULL to "Full body")
                            .filter { it.first != null || earlier.isNotEmpty() }
                            .forEach { (a, label) -> Pill(label, selected = area == a && (a != null || earlier.isNotEmpty())) { area = a } }
                    }
                    if (area != null || earlier.isNotEmpty()) {
                        val picks = StrengthProgress.suggestions(area, history, before).take(14)
                        if (picks.isEmpty()) Text("Pick a body area to see exercises.", fontSize = 12.sp, color = colors.textSecondary)
                        picks.forEach { p ->
                            val sub = if (p.sets.isNotEmpty()) "Last time ${p.setsLabel}" + (if (p.kind == WeightKind.BODY) "" else " at ${p.weightLabel}") else null
                            val added = addedLine(p.name)
                            PickRow(p.name, added ?: sub, added = added != null) { toggle(p.name) }
                        }
                    } else {
                        Text("Pick a body area to see common exercises, or search above.", fontSize = 12.sp, color = colors.textSecondary)
                    }
                }
            }

            // Always in view, so it's clear when everything is in and saving is one tap.
            val hadSaved = saved.isNotEmpty()
            val keep = StrengthLog.cleaned(list)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.cardBg)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (keep.isEmpty() && !hadSaved) {
                    Text(
                        "Add each exercise you did, with its sets and reps. Then save.",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                Button(
                    onClick = {
                        saving = true
                        scope.launch {
                            if (standalone) service.saveStandalone(workoutStart, list, how) else service.save(workoutStart, workoutEnd, list, how)
                            saving = false
                            onDismiss()
                        }
                    },
                    enabled = !saving && !reading && (keep.isNotEmpty() || hadSaved),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    // Two lines, so the totals never get cut off.
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when {
                                keep.isEmpty() && hadSaved -> if (standalone) "Delete this workout" else "Remove sets"
                                else -> "Save"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        if (keep.isNotEmpty()) Text(WorkoutSets.summary(keep), fontSize = 12.sp, maxLines = 1)
                    }
                }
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
                    change(i, e.copy(sets = e.sets.toMutableList().apply { set(s, n) }))
                    editing = null
                },
                onRemove = {
                    change(i, e.copy(sets = e.sets.toMutableList().apply { removeAt(s) }))
                    editing = null
                },
                onDismiss = { editing = null }
            )
        }
    }

    typingReps?.let { i ->
        val e = list.getOrNull(i)
        if (e == null) {
            typingReps = null
        } else {
            RepsDialog(
                title = "${e.name}, reps in each set",
                reps = e.sets.firstOrNull() ?: 10,
                onDone = { n ->
                    change(i, e.copy(sets = AddSetsEdits.evenSets(e.sets.size.coerceAtLeast(1), n)))
                    typingReps = null
                },
                onRemove = null,
                onDismiss = { typingReps = null }
            )
        }
    }
}

@Composable
private fun UsualWorkoutRow(label: String?, workout: List<LoggedExercise>, onClick: () -> Unit) {
    val colors = SuperfitTheme.colors
    val names = workout.take(3).joinToString(", ") { it.name } + if (workout.size > 3) " + ${workout.size - 3} more" else ""
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.brandSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label ?: names, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(if (label != null) "$names · ${WorkoutSets.summary(workout)}" else WorkoutSets.summary(workout), fontSize = 12.sp, color = colors.textSecondary)
        }
        Text("Use", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.primaryAccent)
    }
}

@Composable
private fun PickRow(name: String, sub: String?, added: Boolean = false, onClick: () -> Unit) {
    val colors = SuperfitTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .background(if (added) colors.brandSoft else colors.textPrimary.copy(alpha = 0.03f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 14.sp, color = colors.textPrimary, fontWeight = if (added) FontWeight.SemiBold else FontWeight.Normal)
            sub?.let { Text(it, fontSize = 12.sp, color = if (added) colors.primaryAccent else colors.textSecondary) }
        }
        if (added) {
            Icon(Icons.Default.Check, contentDescription = "Added. Tap to take $name off", tint = colors.primaryAccent)
        } else {
            Icon(Icons.Default.Add, contentDescription = "Add $name", tint = colors.primaryAccent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(
    exercise: LoggedExercise,
    hint: StrengthProgress.Hint?,
    dumbbellKg: Double?,
    onChange: (LoggedExercise) -> Unit,
    onRemove: () -> Unit,
    onEditSet: (Int) -> Unit,
    onTypeReps: () -> Unit
) {
    val colors = SuperfitTheme.colors
    var perSet by remember(exercise.name) { mutableStateOf(!AddSetsEdits.even(exercise.sets)) }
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
        if (!perSet && AddSetsEdits.even(exercise.sets)) {
            val n = exercise.sets.size
            val reps = exercise.sets.firstOrNull() ?: 10
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Stepper("Sets", n.toString(), onMinus = { onChange(exercise.copy(sets = AddSetsEdits.evenSets(n - 1, reps))) }, onPlus = { onChange(exercise.copy(sets = AddSetsEdits.evenSets(n + 1, reps))) })
                Text("×", fontSize = 18.sp, color = colors.textSecondary)
                Stepper(
                    "Reps each",
                    reps.toString(),
                    onMinus = { onChange(exercise.copy(sets = AddSetsEdits.evenSets(n.coerceAtLeast(1), reps - 1))) },
                    onPlus = { onChange(exercise.copy(sets = AddSetsEdits.evenSets(n.coerceAtLeast(1), reps + 1))) },
                    onTapValue = onTypeReps
                )
            }
            Text(
                "Different reps in each set?",
                fontSize = 12.sp,
                color = colors.primaryAccent,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { perSet = true }.padding(vertical = 2.dp)
            )
        } else {
            Text("Reps in each set · tap one to change it", fontSize = 12.sp, color = colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                exercise.sets.forEachIndexed { s, reps -> Pill("Set ${s + 1}: $reps", selected = true) { onEditSet(s) } }
                Pill("+ Add a set") { onChange(exercise.copy(sets = exercise.sets + (exercise.sets.lastOrNull() ?: 10))) }
            }
            if (AddSetsEdits.even(exercise.sets)) {
                Text(
                    "Same reps every set",
                    fontSize = 12.sp,
                    color = colors.primaryAccent,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { perSet = false }.padding(vertical = 2.dp)
                )
            }
        }
        WeightRow(exercise, dumbbellKg, onChange)
        hint?.let {
            Text("${it.last}. ${it.next}", fontSize = 12.sp, color = colors.primaryAccent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, onTapValue: (() -> Unit)? = null) {
    val colors = SuperfitTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 12.sp, color = colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMinus, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Fewer ${label.lowercase()}", tint = colors.primaryAccent)
            }
            Text(
                value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (onTapValue != null) Modifier.clickable(onClick = onTapValue).background(colors.textPrimary.copy(alpha = 0.06f)) else Modifier)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            IconButton(onClick = onPlus, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "More ${label.lowercase()}", tint = colors.primaryAccent)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightRow(e: LoggedExercise, dumbbellKg: Double?, onChange: (LoggedExercise) -> Unit) {
    val colors = SuperfitTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WEIGHT_KINDS.forEach { (kind, label) ->
            Pill(label, selected = e.kind == kind) {
                val kg = when (kind) {
                    WeightKind.PAIR -> if (e.kind == WeightKind.PAIR) e.kg else dumbbellKg
                    WeightKind.TOTAL -> if (e.kind == WeightKind.TOTAL) e.kg else null
                    else -> null
                }
                onChange(e.copy(kind = kind, kg = kg, band = if (kind == WeightKind.BAND) e.band ?: "medium" else null))
            }
        }
    }
    when (e.kind) {
        WeightKind.PAIR, WeightKind.TOTAL -> {
            var typed by remember(e.name, e.kind, e.kg == null) { mutableStateOf(e.kg?.let(StrengthLog::kgText).orEmpty()) }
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
private fun RepsDialog(title: String, reps: Int, onDone: (Int) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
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
        dismissButton = {
            if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove set") } else TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private val WEIGHT_KINDS = listOf(
    WeightKind.PAIR to "2 dumbbells",
    WeightKind.TOTAL to "Bar or machine",
    WeightKind.BODY to "Body weight",
    WeightKind.BAND to "Band"
)
