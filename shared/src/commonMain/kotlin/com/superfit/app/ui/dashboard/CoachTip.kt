package com.superfit.app.ui.dashboard

import com.superfit.app.data.ActivityTelemetryEntity
import com.superfit.app.data.CoachInsightStore
import com.superfit.app.data.Now
import com.superfit.app.data.NutritionEntryEntity
import com.superfit.app.data.Prefs
import com.superfit.app.data.RoastStore
import com.superfit.app.data.SleepTelemetryEntity
import com.superfit.app.data.WeightEntryEntity
import com.superfit.app.data.WorkoutEntryEntity
import com.superfit.app.domain.AiFailover
import com.superfit.app.domain.AppLog
import com.superfit.app.domain.CoachInsight
import com.superfit.app.domain.CoachNote
import com.superfit.app.domain.CoachStyle
import com.superfit.app.domain.CoachingEngine
import com.superfit.app.domain.PersonalBest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Everything the tip is worked out from, read fresh each time. */
class CoachTipData(
    val state: DashboardUiState.Success,
    val nutrition: List<NutritionEntryEntity>,
    val workouts: List<WorkoutEntryEntity>,
    val activity: List<ActivityTelemetryEntity>,
    val sleep: List<SleepTelemetryEntity>,
    val weights: List<WeightEntryEntity>,
    val stepGoal: Int?,
    val notes: List<CoachNote>,
    val bests: List<PersonalBest> = emptyList()
) {
    /** Nothing logged and nothing from a watch or phone: there is nothing to say yet. */
    val isEmpty: Boolean get() = nutrition.isEmpty() && workouts.isEmpty() && sleep.isEmpty() && activity.none { it.steps > 0 }

    fun loggedSince(ms: Long): Boolean = nutrition.any { it.timestamp > ms } || workouts.any { it.timestamp > ms }
}

/**
 * The coach card on Home, the same on Android and iPhone. A tip is there as soon as Home opens: the
 * app's own summary at once, then the AI's wording of it. The person can ask for a few more a day,
 * each on another subject. [data] is null until Today has loaded.
 */
class CoachTip(
    private val prefs: () -> Prefs,
    private val scope: CoroutineScope,
    private val engine: CoachingEngine = CoachingEngine(),
    private val data: suspend () -> CoachTipData?
) {
    private enum class Ask { FIRST_OR_UPDATE, REWORD, ANOTHER }

    private val _state = MutableStateFlow<CoachingInsightState>(saved()?.let { CoachingInsightState.Success(it) } ?: CoachingInsightState.Loading)
    val state: StateFlow<CoachingInsightState> = _state.asStateFlow()

    private val _left = MutableStateFlow(CoachInsightStore.moreLeft(prefs(), Now.today()))

    /** How many more tips the person can ask for today. */
    val left: StateFlow<Int> = _left.asStateFlow()

    private var job: Job? = null

    /** Today's tip, whichever is newest. */
    val current: CoachInsight? get() = (_state.value as? CoachingInsightState.Success)?.insight ?: saved()

    /**
     * Home is on screen: makes sure there's a tip for today. One that is already there stays, unless
     * its AI wording is still missing, or it's from an earlier part of the day and something was logged since.
     */
    fun show() {
        if (job?.isActive == true) return
        _left.value = CoachInsightStore.moreLeft(prefs(), Now.today())
        val tip = saved()
        // Also picks up a tip the evening notification wrote, and clears yesterday's.
        if (tip != null) _state.value = CoachingInsightState.Success(tip)
        val written = CoachInsightStore.writtenAt(prefs())
        when {
            tip == null -> run(Ask.FIRST_OR_UPDATE)
            CoachInsightStore.isPlain(prefs()) -> run(Ask.REWORD)
            partOfDay(Now.local(written).hour) < partOfDay(Now.hour()) -> run(Ask.FIRST_OR_UPDATE, onlyIfLoggedSince = written)
        }
    }

    /** "Another tip": always on a subject not shown today. Counts only once the AI has answered. */
    fun another() {
        if (job?.isActive == true || CoachInsightStore.moreLeft(prefs(), Now.today()) <= 0) return
        run(Ask.ANOTHER)
    }

    /** The coach style changed: the same tip in the new voice. */
    fun reword() {
        if (saved() == null) return
        job?.cancel()
        run(Ask.REWORD)
    }

    private fun run(ask: Ask, onlyIfLoggedSince: Long? = null) {
        job = scope.launch {
            val before = _state.value
            try {
                val d = data()
                if (d == null) {
                    // Not loaded yet; Home asks again when it is.
                    return@launch
                }
                if (d.isEmpty) {
                    _state.value = CoachingInsightState.Idle
                    return@launch
                }
                if (onlyIfLoggedSince != null && !d.loggedSince(onlyIfLoggedSince)) return@launch
                if (ask == Ask.ANOTHER) _state.value = CoachingInsightState.Loading
                write(ask, d)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("CoachTip", "Coach tip failed", e)
                _state.value = before as? CoachingInsightState.Success ?: CoachingInsightState.Error(AiFailover.sanitizeError(e))
            }
        }
    }

    private suspend fun write(ask: Ask, d: CoachTipData) {
        val prefs = prefs()
        val today = Now.today()
        val customMacros = prefs.getBoolean("custom_macro_enabled", false)
        val draft = engine.draft(
            profile = d.state.profile,
            macroTargets = d.state.macroTargets,
            maintenanceCalories = if (customMacros) null else d.state.tdee,
            historyNutrition = d.nutrition,
            historyWorkouts = d.workouts,
            historyActivity = d.activity,
            historySleep = d.sleep,
            historyWeights = d.weights,
            memory = CoachInsightStore.memory(prefs),
            notes = d.notes,
            stepGoal = d.stepGoal,
            bests = d.bests,
            recentRoasts = if (CoachStyle.current == CoachStyle.ROAST) RoastStore(prefs).memory() else emptyList(),
            keep = if (ask == Ask.REWORD) saved()?.focusId else null,
            today = today
        )
        // The app's own summary is there at once; asking for another shows it only if the AI can't be reached.
        if (ask == Ask.FIRST_OR_UPDATE) {
            CoachInsightStore.save(prefs, today, draft.plain, plain = true)
            _state.value = CoachingInsightState.Success(draft.plain)
        }
        val worded = engine.word(draft)
        val reached = worded.note == null
        val shown = when {
            reached || ask == Ask.ANOTHER -> worded
            // Nobody asked, so a failed try stays quiet; the next visit tries again.
            ask == Ask.FIRST_OR_UPDATE -> draft.plain
            else -> saved() ?: draft.plain
        }
        CoachInsightStore.save(prefs, today, shown, plain = !reached)
        if (ask == Ask.ANOTHER && reached) CoachInsightStore.countMore(prefs, today)
        _left.value = CoachInsightStore.moreLeft(prefs, today)
        _state.value = CoachingInsightState.Success(shown)
    }

    private fun saved(): CoachInsight? = CoachInsightStore.loadForDay(prefs(), Now.today())

    companion object {
        /** Morning, afternoon, evening. */
        fun partOfDay(hour: Int): Int = when {
            hour < 12 -> 0
            hour < 17 -> 1
            else -> 2
        }
    }
}
