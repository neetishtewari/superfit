package com.superfit.app.ui.strength

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.Now
import com.superfit.app.domain.AppLog
import com.superfit.app.domain.BodyArea
import com.superfit.app.domain.Felt
import com.superfit.app.domain.LoggedExercise
import com.superfit.app.domain.PastStrength
import com.superfit.app.domain.QuickLog
import com.superfit.app.domain.ReadSets
import com.superfit.app.domain.StrengthCatalog
import com.superfit.app.domain.StrengthDefaults
import com.superfit.app.domain.StrengthLog
import com.superfit.app.domain.StrengthProgress
import com.superfit.app.domain.StrengthSetsReader
import com.superfit.app.domain.WeightKind
import com.superfit.app.domain.WorkoutKind
import com.superfit.app.domain.WorkoutPlans
import com.superfit.app.domain.WorkoutSets
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.components.FieldActionButton
import com.superfit.app.ui.components.LocalVoiceTyping
import com.superfit.app.ui.components.MicButton
import com.superfit.app.ui.components.SuperfitField
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 * "Log a workout", or "What was this?" for a watch workout. Pick a kind (Strength, Cardio,
 * Hybrid, or Sport and Stretch & yoga under More), then open one of the person's own saved
 * workouts or a recommended one: everything starts ticked, filled in from last time, and they
 * untick what they skipped. Or say or type what they did, or build their own. Equipment and weight
 * are optional. Any workout can be saved under their own name, or renamed, and then logged again
 * by saying the name. Works for a watch workout ([standalone] false: the watch keeps its time,
 * heart rate and calories) and for a workout without any tracker ([standalone] true).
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
    standalone: Boolean = false,
    savedKind: WorkoutKind? = null,
    savedName: String = ""
) {
    val colors = SuperfitTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var list by remember(workoutStart) { mutableStateOf(saved) }
    var skipped by remember(workoutStart) { mutableStateOf(emptySet<String>()) }
    var kind by remember(workoutStart) { mutableStateOf(savedKind ?: WorkoutKind.STRENGTH) }
    var name by remember(workoutStart) { mutableStateOf(savedName) }
    var myId by remember(workoutStart) { mutableStateOf<String?>(null) }
    var building by remember { mutableStateOf(false) }
    // A new workout without a watch starts on the clean "just log it" screen; exercises are one tap away.
    var quick by remember(workoutStart) { mutableStateOf(standalone && saved.isEmpty() && savedName.isBlank()) }
    var showHyrox by remember { mutableStateOf(false) }
    // Editing a watch workout starts on its name, type and an "Add exercises" row; ready-made workouts stay folded.
    var showChoices by remember(workoutStart) { mutableStateOf(standalone) }
    var showMore by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<String?>(null) }
    var mostlySitting by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var area by remember { mutableStateOf<BodyArea?>(null) }
    var reading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var how by remember { mutableStateOf("picked") }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var typingReps by remember { mutableStateOf<Int?>(null) }
    var typingMinutes by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    // What was just logged: the sheet shows a clear "Logged" for a moment, then closes.
    var logged by remember { mutableStateOf<String?>(null) }
    val mine by remember(service) { service.savedWorkouts }.collectAsState(initial = emptyList())
    val logs by remember(service) { service.logs }.collectAsState(initial = emptyList())
    LaunchedEffect(service) { mostlySitting = service.mostlySitting() }
    val tabs = remember(logs) { WorkoutKind.tabs(StrengthSetsService.recentKinds(logs, Now.millis())) }

    val earlier = remember(history, workoutStart) { history.filter { it.start < workoutStart - WorkoutSets.SAME_START_MILLIS } }
    val before = workoutStart - WorkoutSets.SAME_START_MILLIS
    // The person's own dumbbells: starts from what they used before, follows any change they make.
    var dumbbellKg by remember(workoutStart) { mutableStateOf(StrengthDefaults.dumbbellKg(saved, earlier)) }
    val ownNames = remember(earlier) { earlier.sortedByDescending { it.start }.flatMap { p -> p.exercises.map { it.name } }.distinctBy { StrengthCatalog.key(it) } }

    val scroll = rememberScrollState()
    // Where the exercise picker sits on screen. Picking adds a card above it, so the sheet scrolls by the
    // same amount to keep the list under the finger, ready for the next pick from the same area.
    var pickerY by remember { mutableStateOf<Float?>(null) }
    var keepPickerAt by remember { mutableStateOf<Float?>(null) }

    /** Opens a saved or recommended workout: everything ticked, each exercise as it was last time. */
    fun open(exercises: List<LoggedExercise>, planName: String, planKind: WorkoutKind, id: String?) {
        list = exercises.map { StrengthDefaults.asLastTime(it, earlier, before, dumbbellKg) }
        // A name typed for a watch workout stays; otherwise it takes the picked workout's name.
        if (standalone || name.isBlank()) name = planName
        kind = planKind
        myId = id
        skipped = emptySet()
        building = false
        how = if (id != null) "repeat" else "recommended"
        note = null
    }

    fun add(exerciseName: String) {
        if (list.any { StrengthCatalog.same(it.name, exerciseName) }) return
        keepPickerAt = pickerY
        list = list + StrengthDefaults.fresh(exerciseName, area, list.filter { !it.timed }, earlier, before, dumbbellKg)
        search = ""
    }

    fun addTimed(e: LoggedExercise) {
        if (list.any { StrengthCatalog.same(it.name, e.name) }) return
        keepPickerAt = pickerY
        list = list + e
    }

    fun toggle(exerciseName: String) {
        val i = list.indexOfFirst { StrengthCatalog.same(it.name, exerciseName) }
        if (i < 0) {
            add(exerciseName)
        } else {
            keepPickerAt = pickerY
            list = list.toMutableList().apply { removeAt(i) }
        }
    }

    fun addedLine(exerciseName: String): String? = list.firstOrNull { StrengthCatalog.same(it.name, exerciseName) }?.let { e ->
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
        // The name of one of their workouts, or a recommended one, opens it.
        WorkoutPlans.named(words, mine) { it.name }?.let { w ->
            open(StrengthLog.decode(w.exercises), w.name, WorkoutKind.of(w.kind) ?: kind, w.cloudId)
            text = ""
            return
        }
        WorkoutPlans.named(words, WorkoutPlans.ALL) { it.name }?.let { p ->
            open(p.exercises, p.name, p.kind, null)
            text = ""
            return
        }
        // "Hyrox" opens the Hyrox workouts, kept folded away for everyone else.
        if ("hyrox" in WorkoutPlans.plain(words).split(' ')) {
            kind = WorkoutKind.HYBRID
            showHyrox = true
            list = emptyList()
            building = false
            text = ""
            return
        }
        reading = true
        note = null
        scope.launch {
            val read = service.read(words, earlier)
            reading = false
            if (read == null) {
                note = "Couldn't read that just now. Pick a workout below instead, or try again."
                return@launch
            }
            if (read.exercises.isEmpty() && !read.sameAsLast && read.areas.isEmpty()) {
                note = "Didn't catch any exercises. Try \"4 sets of 12 bench press and push-ups\"."
                return@launch
            }
            val last = earlier.maxByOrNull { it.start }?.exercises.orEmpty()
            list = AddSetsEdits.merge(list, read, last, earlier, before, dumbbellKg)
            StrengthDefaults.dumbbellKg(list, emptyList())?.let { dumbbellKg = it }
            read.areas.firstOrNull()?.let { area = it }
            how = if (spoken) "voice" else "typed"
            text = ""
            val noReps = list.filter { it.sets.isEmpty() && !it.timed }
            if (noReps.isNotEmpty()) note = "Add the sets for ${noReps.joinToString { it.name }} below."
        }
    }

    val startVoice = LocalVoiceTyping.current("Say a workout's name, or what you did, e.g. 4 sets of 12 bench press") { said ->
        text = said
        readWords(said, spoken = true)
    }
    val startSearchVoice = LocalVoiceTyping.current("Say an exercise") { said -> search = said }
    val kept = StrengthLog.cleaned(list.filter { StrengthCatalog.key(it.name) !in skipped })

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardBg,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.textSecondary) }
    ) {
        val done = logged
        if (done != null) {
            LoggedConfirmation(done, onClose = onDismiss)
        } else if (quick) {
            QuickStart(
                service = service,
                workoutStart = workoutStart,
                title = title,
                mostlySitting = mostlySitting,
                onMore = { k, words ->
                    kind = k
                    quick = false
                    if (words.isNotBlank()) {
                        text = words
                        readWords(words, spoken = false)
                    }
                },
                onDone = { label -> logged = label }
            )
        } else {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (list.isEmpty() || !standalone) {
                        Text(if (standalone) "Log a workout" else "Edit workout", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                name.ifBlank { if (standalone) "Your workout" else "Your sets" },
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { naming = name.ifBlank { StrengthLog.title(kept) } }
                                    .padding(6.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (name.isBlank()) "Name it" else "Rename", fontSize = 13.sp, color = colors.primaryAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Text(
                        if (standalone) title else "$title. Your watch's time, heart rate and calories stay as they are.",
                        fontSize = 13.sp,
                        color = colors.textSecondary
                    )
                    if (!standalone) {
                        // Rename the watch's "Workout" to "Push day", "Hyrox", "Badminton"...
                        Text("Name", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        SuperfitField(
                            value = name,
                            onValueChange = { name = it.take(40) },
                            singleLine = true,
                            placeholder = { Text("e.g. Push day, Badminton") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Type", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }

                    if (standalone || building || list.isNotEmpty()) {
                        SuperfitField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text("Say or type a workout, or its name") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { readWords(text, spoken = false) }),
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                                    if (reading) {
                                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = colors.primaryAccent)
                                        Spacer(Modifier.width(8.dp))
                                    } else if (text.isBlank() && startVoice != null) {
                                        MicButton(onClick = startVoice, contentDescription = "Say your workout")
                                    } else {
                                        FieldActionButton(Icons.Default.Check, "Add", enabled = text.isNotBlank(), onClick = { readWords(text, spoken = false) })
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    note?.let { Text(it, fontSize = 12.sp, color = colors.textSecondary) }

                    // Kinds: the main three, More for the rest. Picking one only filters what's offered.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val shown = if (showMore || kind !in tabs) WorkoutKind.entries else tabs
                        shown.forEach { k -> Pill(k.label, selected = kind == k) { kind = k } }
                        if (shown.size < WorkoutKind.entries.size) Pill("More") { showMore = true }
                    }

                    if (list.isEmpty() && !building && !showChoices) {
                        WorkoutChoiceRow("Add exercises", "Optional: sets, reps and weights, by voice or by picking", kind, build = true) {
                            building = true
                            how = "picked"
                        }
                        Text(
                            "Or fill it from My workouts or a recommended one",
                            fontSize = 13.sp,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showChoices = true }
                                .padding(vertical = 6.dp)
                        )
                    } else if (list.isEmpty() && !building) {
                        val myOfKind = mine.filter { (WorkoutKind.of(it.kind) ?: WorkoutKind.STRENGTH) == kind }
                        if (myOfKind.isNotEmpty()) {
                            Text("My workouts", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            myOfKind.forEach { w ->
                                val exercises = StrengthLog.decode(w.exercises)
                                WorkoutChoiceRow(w.name, exercises.joinToString(", ") { it.name }, kind, mine = true) {
                                    open(exercises, w.name, WorkoutKind.of(w.kind) ?: kind, w.cloudId)
                                }
                            }
                        }
                        if (kind == WorkoutKind.HYBRID && showHyrox) {
                            Text("${WorkoutPlans.HYROX} workouts", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            WorkoutPlans.collection(WorkoutPlans.HYROX).forEach { p -> WorkoutChoiceRow(p.name, p.line, kind) { open(p.exercises, p.name, p.kind, null) } }
                        }
                        Text("Recommended for you", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        WorkoutPlans.recommended(kind, mostlySitting).forEach { p -> WorkoutChoiceRow(p.name, p.line, kind) { open(p.exercises, p.name, p.kind, null) } }
                        if (kind == WorkoutKind.CARDIO) {
                            Text("Or pick one", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                WorkoutPlans.QUICK_CARDIO.forEach { e -> Pill(e.name) { open(listOf(e), e.name, WorkoutKind.CARDIO, null) } }
                            }
                        }
                        WorkoutChoiceRow("Build your own", "Pick any exercises, then name it if you like", kind, build = true) {
                            building = true
                            if (standalone) name = ""
                            how = "picked"
                        }
                    } else {
                        if (list.isNotEmpty()) {
                            Text("Untick what you skipped.", fontSize = 12.sp, color = colors.textSecondary)
                        }
                        list.forEachIndexed { i, e ->
                            val key = StrengthCatalog.key(e.name)
                            ExerciseCard(
                                exercise = e,
                                ticked = key !in skipped,
                                hint = if (e.timed || !StrengthProgress.earned(e.name, earlier, workoutStart)) null else StrengthProgress.hint(e.name, earlier, workoutStart),
                                dumbbellKg = dumbbellKg,
                                onTick = { skipped = if (key in skipped) skipped - key else skipped + key },
                                onChange = { changed -> change(i, changed) },
                                onRemove = { list = list.toMutableList().apply { removeAt(i) } },
                                onEditSet = { s -> editing = i to s },
                                onTypeReps = { typingReps = i },
                                onTypeMinutes = { typingMinutes = i }
                            )
                        }

                        Text(
                            if (list.isEmpty()) "Find exercises" else "Add more",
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
                        if (kind != WorkoutKind.STRENGTH) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                WorkoutPlans.QUICK_CARDIO.forEach { e -> Pill(e.name, selected = list.any { StrengthCatalog.same(it.name, e.name) }) { addTimed(e) } }
                            }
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
                        if (myId != null) {
                            Text(
                                "Delete \"$name\" from My workouts",
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val id = myId ?: return@clickable
                                        myId = null
                                        scope.launch { service.deleteMyWorkout(id) }
                                        note = "Deleted from My workouts. You can still log this one."
                                    }
                                    .padding(vertical = 6.dp)
                            )
                        }
                    }
                }

                // Always in view, so it's clear when everything is in and saving is one tap.
                val hadSaved = saved.isNotEmpty()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.cardBg)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (kept.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { naming = name.ifBlank { StrengthLog.title(kept) } },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (myId == null) "Save as my workout" else "Update \"$name\" in My workouts", color = colors.primaryAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = {
                            saving = true
                            scope.launch {
                                // Finishes even if the sheet closes meanwhile, and is checked before saying "Logged".
                                val ok = runCatching {
                                    withContext(NonCancellable) {
                                        if (standalone) service.logWorkout(workoutStart, kept, how, kind, name) else service.save(workoutStart, workoutEnd, kept, how, kind, name)
                                    }
                                }.onFailure { AppLog.d("SuperfitWorkouts", "saving failed: $it") }.isSuccess
                                saving = false
                                when {
                                    !ok -> note = "Couldn't save that. Please try again."
                                    kept.isEmpty() || !standalone -> onDismiss()
                                    service.hasWorkoutAt(workoutStart) -> logged = name.ifBlank { StrengthLog.title(kept) }
                                    else -> note = "That didn't save. Please try again."
                                }
                            }
                        },
                        enabled = !saving && !reading && (kept.isNotEmpty() || hadSaved || (!standalone && (name.isNotBlank() || savedName.isNotBlank()))),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) {
                        // Two lines, so the totals never get cut off.
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    kept.isEmpty() && hadSaved && standalone -> "Delete this workout"
                                    kept.isEmpty() && hadSaved && name.isBlank() -> "Remove sets"
                                    standalone -> "Log it"
                                    else -> "Save"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            if (kept.isNotEmpty()) Text(WorkoutSets.summary(kept), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    naming?.let { start ->
        NameDialog(
            initial = start,
            hint = "Next time, just say its name into any mic to log it.",
            onDone = { n ->
                naming = null
                name = n
                // Naming or renaming keeps it in My workouts; a recommended one becomes the person's own copy.
                scope.launch { myId = service.saveMyWorkout(myId, n, kind, kept.ifEmpty { list }) }
                note = "Saved to My workouts. Next time just say \"$n\"."
            },
            onDismiss = { naming = null }
        )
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

    typingMinutes?.let { i ->
        val e = list.getOrNull(i)
        if (e == null) {
            typingMinutes = null
        } else {
            RepsDialog(
                title = "${e.name}, minutes",
                reps = e.minutes ?: 30,
                label = "Minutes",
                onDone = { n ->
                    change(i, e.copy(minutes = n))
                    typingMinutes = null
                },
                onRemove = null,
                onDismiss = { typingMinutes = null }
            )
        }
    }
}

/** A saved or recommended workout to open, or "Build your own". */
@Composable
private fun WorkoutChoiceRow(title: String, line: String, kind: WorkoutKind, mine: Boolean = false, build: Boolean = false, onClick: () -> Unit) {
    val colors = SuperfitTheme.colors
    // "Build your own" is an action, not a workout: no fill, a green outline, green title.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (build) 6.dp else 0.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (build) {
                    Modifier.border(1.5.dp, colors.primaryAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                } else {
                    Modifier.background(if (mine) colors.brandSoft else colors.textPrimary.copy(alpha = 0.03f))
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (build) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(colors.brandSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
            }
        } else {
            WorkoutKindIcon(kind)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (build) colors.primaryAccent else colors.textPrimary)
            Text(line, fontSize = 12.sp, color = colors.textSecondary, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary)
    }
}

@Composable
private fun NameDialog(initial: String, hint: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf(initial) }
    val clean = typed.trim().take(40)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name this workout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SuperfitField(
                    value = typed,
                    onValueChange = { typed = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("e.g. Legs day") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (clean.isNotEmpty()) onDone(clean) })
                )
                Text(hint, fontSize = 12.sp, color = SuperfitTheme.colors.textSecondary)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(clean) }, enabled = clean.isNotEmpty()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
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

/** "Logged" with what it was and where to find it; closes on its own after a moment. */
@Composable
private fun LoggedConfirmation(what: String, onClose: () -> Unit) {
    val colors = SuperfitTheme.colors
    LaunchedEffect(what) {
        delay(1800)
        onClose()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .clickable(onClick = onClose)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(56.dp))
        Text("Logged", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
        Text(what.replaceFirstChar { it.uppercase() }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Text("You'll find it in today's Activity.", fontSize = 13.sp, color = colors.textSecondary)
    }
}

/**
 * The first screen of "Log a workout", kept as simple as possible: one box to type or say what
 * was done, with the person's own recent workouts suggested under it. A saved or recent workout
 * logs in one tap. Anything else asks how long, then how it felt, and that's it. Exercises and
 * recommended workouts sit behind one link at the bottom ([onMore]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickStart(
    service: StrengthSetsService,
    workoutStart: Long,
    title: String,
    mostlySitting: Boolean,
    onMore: (kind: WorkoutKind, text: String) -> Unit,
    onDone: (logged: String) -> Unit
) {
    val colors = SuperfitTheme.colors
    val scope = rememberCoroutineScope()
    var repeats by remember { mutableStateOf<List<StrengthSetsService.Repeat>>(emptyList()) }
    var names by remember { mutableStateOf<List<String>>(emptyList()) }
    val mine by remember(service) { service.savedWorkouts }.collectAsState(initial = emptyList())
    LaunchedEffect(service) {
        repeats = service.repeats(Now.millis())
        names = service.suggestionNames(Now.millis())
    }
    var text by remember { mutableStateOf("") }
    // Asked one at a time once something is entered: how long, then how it felt.
    var what by remember { mutableStateOf<String?>(null) }
    var minutes by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    /** Saves (finishing even if the screen closes), checks it's really there, then says "Logged". */
    fun finish(label: String, block: suspend () -> Unit) {
        saving = true
        problem = null
        scope.launch {
            val ok = runCatching { withContext(NonCancellable) { block() } }
                .onFailure { AppLog.d("SuperfitWorkouts", "logging $label failed: $it") }.isSuccess
            if (ok && service.hasWorkoutAt(workoutStart)) {
                onDone(label)
            } else {
                AppLog.d("SuperfitWorkouts", "$label not found after logging at $workoutStart (ok=$ok)")
                saving = false
                problem = "That didn't save. Please try again."
            }
        }
    }

    fun submit(words: String) {
        val w = words.trim()
        if (w.isEmpty() || saving) return
        // Their own saved workout, or one of the recent ones: logged as it was, in one tap.
        WorkoutPlans.named(w, mine) { it.name }?.let {
            finish(it.name) { service.logByName(it.name, workoutStart) }
            return
        }
        repeats.firstOrNull { WorkoutPlans.plain(it.entry.description) == WorkoutPlans.plain(w) }?.let { r ->
            finish(r.title) { service.repeat(r, workoutStart) }
            return
        }
        // Sets and reps ("3 sets of 12 squats") are read into exercises on the next screen.
        if (QuickLog.hasSets(w)) {
            onMore(WorkoutKind.STRENGTH, w)
            return
        }
        val typed = QuickLog.read(w)
        what = typed.what
        minutes = typed.minutes
        text = w
    }

    val startVoice = LocalVoiceTyping.current("Say what you did, e.g. 30 minute walk") { said -> submit(said) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Log a workout", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
        Text(title, fontSize = 13.sp, color = colors.textSecondary)

        SuperfitField(
            value = text,
            onValueChange = {
                text = it
                what = null
                minutes = null
            },
            placeholder = { Text("What did you do? e.g. walk, yoga, push day") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit(text) }),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                    if (text.isBlank() && startVoice != null) {
                        MicButton(onClick = startVoice, contentDescription = "Say your workout")
                    } else if (what == null) {
                        FieldActionButton(Icons.Default.Check, "Next", enabled = text.isNotBlank(), onClick = { submit(text) })
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        problem?.let { Text(it, fontSize = 13.sp, color = colors.textSecondary) }
        val picked = what
        if (picked == null) {
            // The person's own recent workouts first; while typing, the ones that match.
            val q = text.trim().lowercase()
            val shown = if (q.isEmpty()) {
                repeats.map { it.title }
            } else {
                names.filter { it.lowercase().contains(q) && !it.equals(text.trim(), ignoreCase = true) }
            }.take(3)
            if (shown.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEach { n -> Pill(n) { submit(n) } }
                }
            }
        } else {
            Text("How long?", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = (QuickLog.MINUTES + listOfNotNull(minutes)).distinct().sorted()
                options.forEach { m -> Pill("$m min", selected = minutes == m) { minutes = m } }
            }
            val m = minutes
            if (m != null) {
                Text("How did it feel?", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Felt.entries.forEach { f -> Pill(f.label) { if (!saving) finish("$m min $picked") { service.logTyped(workoutStart, picked, m, f) } } }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onMore(QuickLog.kindOf(what ?: text), "") }
                .padding(vertical = 10.dp)
        ) {
            Text(
                "Workouts picked for you and more",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryAccent,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.primaryAccent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(
    exercise: LoggedExercise,
    ticked: Boolean,
    hint: StrengthProgress.Hint?,
    dumbbellKg: Double?,
    onTick: () -> Unit,
    onChange: (LoggedExercise) -> Unit,
    onRemove: () -> Unit,
    onEditSet: (Int) -> Unit,
    onTypeReps: () -> Unit,
    onTypeMinutes: () -> Unit
) {
    val colors = SuperfitTheme.colors
    // Layer 1: a clean row (tick, name, "3 × 10"). Layer 2: tap › to change sets, reps or time,
    // and add a weight or equipment only if wanted.
    var open by remember(exercise.name) { mutableStateOf(false) }
    var perSet by remember(exercise.name) { mutableStateOf(!AddSetsEdits.even(exercise.sets)) }
    var weightOpen by remember(exercise.name) { mutableStateOf(exercise.weightLabelOrNull() != null) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (ticked) colors.brandSoft else colors.textPrimary.copy(alpha = 0.03f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (ticked) colors.primaryAccent else Color.Transparent)
                    .border(2.dp, if (ticked) colors.primaryAccent else colors.textTertiary, RoundedCornerShape(8.dp))
                    .clickable(onClick = onTick),
                contentAlignment = Alignment.Center
            ) {
                if (ticked) Icon(Icons.Default.Check, contentDescription = "Done. Tap if you skipped ${exercise.name}", tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = ticked) { open = !open }
                    .padding(vertical = 2.dp)
            ) {
                Text(exercise.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (ticked) colors.textPrimary else colors.textSecondary)
                Text(
                    if (!ticked) "Skipped today" else listOfNotNull(exercise.amountLine(), exercise.weightLabelOrNull()).joinToString(" · "),
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
            if (ticked) {
                Icon(
                    if (open) Icons.Default.KeyboardArrowUp else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (open) "Done changing ${exercise.name}" else "Change ${exercise.name}",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).clickable { open = !open }
                )
            } else {
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Remove ${exercise.name}", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (!ticked || !open) return@Column
        if (exercise.timed) {
            val minutes = exercise.minutes ?: 0
            Stepper(
                "Minutes",
                minutes.toString(),
                onMinus = { onChange(exercise.copy(minutes = (minutes - 5).coerceAtLeast(1))) },
                onPlus = { onChange(exercise.copy(minutes = (minutes + 5).coerceAtMost(600))) },
                onTapValue = onTypeMinutes
            )
        } else if (!perSet && AddSetsEdits.even(exercise.sets)) {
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
            QuietLink("Different reps in each set?") { perSet = true }
        } else {
            Text("Reps in each set · tap one to change it", fontSize = 12.sp, color = colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                exercise.sets.forEachIndexed { s, reps -> Pill("Set ${s + 1}: $reps", selected = true) { onEditSet(s) } }
                Pill("+ Add a set") { onChange(exercise.copy(sets = exercise.sets + (exercise.sets.lastOrNull() ?: 10))) }
            }
            if (AddSetsEdits.even(exercise.sets)) QuietLink("Same reps every set") { perSet = false }
        }
        if (!exercise.timed) {
            if (weightOpen) WeightRow(exercise, dumbbellKg, onChange) else QuietLink("+ Add weight") { weightOpen = true }
        }
        Text(
            "Remove from this workout",
            fontSize = 12.sp,
            color = colors.textSecondary,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onRemove).padding(vertical = 2.dp)
        )
        // Layer 3: next-step nudges only once this exercise was logged with a weight twice.
        hint?.let {
            Text("${it.last}. ${it.next}", fontSize = 12.sp, color = colors.primaryAccent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun QuietLink(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 12.sp,
        color = SuperfitTheme.colors.primaryAccent,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(vertical = 2.dp)
    )
}

/** "3 × 10", "12, 12, 9 reps" or "20 min". */
private fun LoggedExercise.amountLine(): String? = when {
    timed -> "${minutes ?: 0} min"
    sets.isEmpty() -> "Add sets"
    AddSetsEdits.even(sets) -> "${sets.size} × ${sets.first()}"
    else -> "$setsLabel reps"
}

/** "2 × 7 kg" or "Medium band" when a weight is set; null for body weight. */
private fun LoggedExercise.weightLabelOrNull(): String? = when {
    kind == WeightKind.BAND && band != null -> "${band.replaceFirstChar { it.uppercase() }} band"
    kind != WeightKind.BODY && kg != null -> weightLabel
    else -> null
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
private fun RepsDialog(title: String, reps: Int, onDone: (Int) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit, label: String = "Reps") {
    var typed by remember { mutableStateOf("$reps") }
    val n = typed.toIntOrNull()?.takeIf { it in 1..600 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SuperfitField(
                value = typed,
                onValueChange = { v -> typed = v.filter { it.isDigit() }.take(3) },
                singleLine = true,
                label = { Text(label) },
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
