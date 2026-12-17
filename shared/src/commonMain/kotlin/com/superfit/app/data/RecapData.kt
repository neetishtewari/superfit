package com.superfit.app.data

import com.superfit.app.domain.Ai
import com.superfit.app.domain.BodyTrend
import com.superfit.app.domain.CoachStyle
import com.superfit.app.domain.DayTotals
import com.superfit.app.domain.GoalForecast
import com.superfit.app.domain.MonthRecap
import com.superfit.app.domain.MonthlyRecap
import com.superfit.app.domain.PhysiologyEngine
import com.superfit.app.domain.RecapSetup
import com.superfit.app.domain.RecapWords
import com.superfit.app.domain.RecapWriter
import com.superfit.app.domain.ReminderNote
import com.superfit.app.domain.ScaleReading
import com.superfit.app.domain.StrengthSession
import com.superfit.app.domain.YearRecapWriter
import com.superfit.app.domain.YearlyRecap
import com.superfit.app.json.JSONObject
import com.superfit.app.ui.history.ProgressLog
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth

/**
 * A month's recap from the stored logs, and what the person has seen of it, worked out the same
 * way as Android's MonthlyRecapData (same settings keys, so a restored backup agrees). The words
 * come from one AI call per month and coach style, kept on the phone so reopening is free.
 */
@OptIn(ExperimentalTime::class)
object RecapData {
    private const val KEY_OPENED = "recap_opened_" // + yyyy-MM -> the date it was first opened
    private const val KEY_NOTIFIED = "recap_notified_month"
    private const val KEY_WORDS = "recap_words_v3_" // + yyyy-MM_STYLE -> JSON
    private const val LAST_HOME_DAY = 10
    private const val DAYS_AFTER_OPENING = 2

    /** The month whose recap is offered today: last month, from the 1st. */
    fun offeredMonth(today: LocalDate): YearMonth = today.minus(DatePeriod(months = 1)).yearMonth

    /** Home shows the recap card from the 1st until a couple of days after it was opened, never after the 10th. */
    fun showOnHome(prefs: Prefs, today: LocalDate): Boolean {
        if (today.day > LAST_HOME_DAY || closedOnHome(prefs, offeredMonth(today).toString())) return false
        val opened = openedOn(prefs, offeredMonth(today)) ?: return true
        return today <= opened.plus(DatePeriod(days = DAYS_AFTER_OPENING))
    }

    // The year recap ("Your 2026") and the close button on Home's recap cards.
    private const val KEY_YEAR_OPENED = "recap_year_opened_" // + yyyy -> the date it was first opened
    private const val KEY_YEAR_NOTIFIED = "recap_year_notified"
    private const val KEY_YEAR_WORDS = "recap_year_words_v1_" // + yyyy_STYLE -> {"day", "prompt", "json"}
    private const val KEY_HOME_CLOSED = "recap_home_closed_" // + yyyy-MM or yyyy -> true once closed on Home
    private const val YEAR_LAST_JANUARY_DAY = 15

    /**
     * The year whose recap is out today: from 20 December (see [YearlyRecap.opensOn]) until 15
     * January. Null the rest of the year.
     */
    fun yearOut(today: LocalDate): Int? = when {
        today >= YearlyRecap.opensOn(today.year) -> today.year
        today.month == kotlinx.datetime.Month.JANUARY && today.day <= YEAR_LAST_JANUARY_DAY -> today.year - 1
        else -> null
    }

    /** Home shows the year card while it's out, until it's closed there. It can sit beside the monthly card. */
    fun yearOnHome(prefs: Prefs, today: LocalDate): Int? = yearOut(today)?.takeIf { !closedOnHome(prefs, "$it") }

    /** Progress lists the year recap from 1 December (so it can be checked before it's out), and every past year. */
    fun years(today: LocalDate): List<Int> = buildList {
        if (today.month == kotlinx.datetime.Month.DECEMBER) add(today.year)
        add(today.year - 1)
    }

    /** The years Progress lists ([years]) that have enough logged or active days for a year recap. */
    fun recapYears(days: Map<LocalDate, DayTotals>, today: LocalDate): List<Int> =
        years(today).filter { y -> days.values.count { it.date.year == y && it.date <= today && (it.meals > 0 || it.active) } >= YearlyRecap.MIN_DAYS }

    /** Progress keeps the year card at the top while the year is out. */
    fun showYearAtTopOfProgress(today: LocalDate): Int? = yearOut(today)

    fun yearOpenedOn(prefs: Prefs, year: Int): LocalDate? =
        prefs.getString(KEY_YEAR_OPENED + year, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun markYearOpened(prefs: Prefs, year: Int, today: LocalDate) {
        if (yearOpenedOn(prefs, year) == null) prefs.edit { putString(KEY_YEAR_OPENED + year, today.toString()) }
    }

    /** True once per year: the "Your 2026 is ready" reminder goes out at most once. */
    fun claimYearNotification(prefs: Prefs, year: Int): Boolean {
        if (prefs.getString(KEY_YEAR_NOTIFIED, null) == year.toString()) return false
        prefs.edit { putString(KEY_YEAR_NOTIFIED, year.toString()) }
        return true
    }

    /** [key] is "2026-11" for a month's card or "2026" for the year's. */
    fun closeOnHome(prefs: Prefs, key: String) = prefs.edit { putBoolean(KEY_HOME_CLOSED + key, true) }

    fun closedOnHome(prefs: Prefs, key: String): Boolean = prefs.getBoolean(KEY_HOME_CLOSED + key, false)

    /**
     * The year card words in the current coach style. While the year is still going the numbers
     * change, so they're written again at most once a day, and only when the numbers changed.
     */
    suspend fun yearWords(prefs: Prefs, recap: MonthRecap, today: LocalDate): Map<String, RecapWords> {
        val key = KEY_YEAR_WORDS + recap.month.year + "_" + CoachStyle.current.name
        val prompt = YearRecapWriter.prompt(recap, today)
        val saved = prefs.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (saved != null && (saved.optString("prompt") == prompt.hashCode().toString() || saved.optString("day") == today.toString())) {
            return RecapWriter.parse(saved.optString("json"), recap)
        }
        val json = runCatching {
            Ai.generate(
                prompt = prompt,
                systemInstructionText = YearRecapWriter.SYSTEM_INSTRUCTION + CoachStyle.current.instruction(),
                isJson = true
            )
        }.getOrNull() ?: return recap.cards.associate { it.id to RecapWriter.plain(it) }
        if (runCatching { JSONObject(json) }.isSuccess) {
            prefs.edit { putString(key, JSONObject().put("day", today.toString()).put("prompt", prompt.hashCode().toString()).put("json", json).toString()) }
        }
        return RecapWriter.parse(json, recap)
    }

    /**
     * "Your 2026 is ready" for a phone that sets its reminder ahead (iPhone): 10 am on the day the
     * year opens, or 10 am today while it's out and hasn't been opened or reminded. Null otherwise.
     */
    fun yearReminder(prefs: Prefs, now: LocalDateTime, yearReady: Boolean): ReminderNote? {
        if (!yearReady) return null
        val today = now.date
        val opens = YearlyRecap.opensOn(today.year)
        val year = today.year
        if (today.month != kotlinx.datetime.Month.DECEMBER || yearOpenedOn(prefs, year) != null) return null
        if (prefs.getString(KEY_YEAR_NOTIFIED, null) == year.toString()) return null
        val at = if (today < opens) LocalDateTime(opens, LocalTime(REMINDER_HOUR, 0)) else LocalDateTime(today, LocalTime(REMINDER_HOUR, 0)).takeIf { now < it } ?: return null
        return ReminderNote(
            id = "recap-$year",
            atEpochSeconds = at.toInstant(TimeZone.currentSystemDefault()).epochSeconds,
            title = "Your $year is ready",
            body = "Your year in Superfit, in story cards worth sharing. Tap to see it."
        )
    }

    /** The past 12 months with enough logged (or active) days for a recap, newest first. */
    fun months(days: Map<LocalDate, DayTotals>, today: LocalDate): List<YearMonth> {
        val byMonth = days.values.groupBy { it.date.yearMonth }
        return (1..12).map { today.minus(DatePeriod(months = it)).yearMonth }.filter { hasEnough(byMonth[it].orEmpty()) }
    }

    /** Whether [month] has enough logged (or active) days for a recap so far. */
    fun hasEnough(days: Map<LocalDate, DayTotals>, month: YearMonth): Boolean = hasEnough(days.values.filter { it.date.yearMonth == month })

    private fun hasEnough(inMonth: List<DayTotals>): Boolean = inMonth.count { it.logged } >= 3 || inMonth.count { it.active } >= 3

    /**
     * The "Your October review is ready" reminder for a phone that has to set it ahead (iPhone):
     * 10 am on the 1st for this month once it has enough logged, or 10 am today for last month in
     * the first three days while it hasn't been opened. Null when there's nothing to remind about.
     * Same words as Android's RecapNotificationWorker.
     */
    fun reminder(prefs: Prefs, now: LocalDateTime, thisMonthReady: Boolean, lastMonthReady: Boolean, monthName: (YearMonth) -> String): ReminderNote? {
        val today = now.date
        val tenToday = LocalDateTime(today, LocalTime(REMINDER_HOUR, 0))
        val last = offeredMonth(today)
        val (month, at) = when {
            today.day <= 3 && now < tenToday && lastMonthReady && openedOn(prefs, last) == null -> last to tenToday
            thisMonthReady -> today.yearMonth to LocalDateTime(today.yearMonth.lastDay.plus(DatePeriod(days = 1)), LocalTime(REMINDER_HOUR, 0))
            else -> return null
        }
        return ReminderNote(
            id = "recap-$month",
            atEpochSeconds = at.toInstant(TimeZone.currentSystemDefault()).epochSeconds,
            title = "Your ${monthName(month)} review is ready",
            body = "Your month in a few cards worth sharing. Tap to see it."
        )
    }

    private const val REMINDER_HOUR = 10

    /** Progress keeps the new recap at the top for the first week of the month. */
    fun showAtTopOfProgress(today: LocalDate): Boolean = today.day <= 7

    fun openedOn(prefs: Prefs, month: YearMonth): LocalDate? =
        prefs.getString(KEY_OPENED + month, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun markOpened(prefs: Prefs, month: YearMonth, today: LocalDate) {
        if (openedOn(prefs, month) == null) prefs.edit { putString(KEY_OPENED + month, today.toString()) }
    }

    /** True once per month: the reminder on the 1st goes out at most once. */
    fun claimNotification(prefs: Prefs, month: YearMonth): Boolean {
        if (prefs.getString(KEY_NOTIFIED, null) == month.toString()) return false
        prefs.edit { putString(KEY_NOTIFIED, month.toString()) }
        return true
    }

    /** Builds [month]'s recap from everything stored. Null when there's too little to say. */
    suspend fun load(
        log: LogRepository,
        prefs: Prefs,
        month: YearMonth,
        today: LocalDate,
        setup: RecapSetup,
        scale: List<ScaleReading>,
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): MonthRecap? {
        val asOf = minOf(month.lastDay.plus(DatePeriod(days = 1)), today)
        val i = inputs(log, prefs, asOf, zone, strengthTagsFor = { it.yearMonth == month }) ?: return null
        val body = BodyTrend.month(scale, month.year, month.month.ordinal + 1, zone)
        return MonthlyRecap.build(month, i.days, i.nutrition, i.strength, i.weighIns, i.journey, i.goalSet, setup, zone, body)
    }

    /** Builds [year]'s recap ("Your 2026"), 1 January up to [today]. Null when there's too little to say. */
    suspend fun loadYear(
        log: LogRepository,
        prefs: Prefs,
        year: Int,
        today: LocalDate,
        setup: RecapSetup,
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): MonthRecap? {
        val asOf = minOf(LocalDate(year + 1, 1, 1), today)
        val i = inputs(log, prefs, asOf, zone, strengthTagsFor = { it.year == year }) ?: return null
        return YearlyRecap.build(year, today, i.days, i.nutrition, i.workoutDates, i.strength, i.weighIns, i.journey, i.goalSet, setup, zone)
    }

    /** What both recaps are built from. */
    class RecapInputs(
        val days: Map<LocalDate, DayTotals>,
        val nutrition: List<NutritionEntryEntity>,
        val workoutDates: List<LocalDate>,
        val strength: List<StrengthSession>,
        val weighIns: List<Pair<LocalDate, Double>>,
        val journey: com.superfit.app.domain.JourneyForecast?,
        val goalSet: Boolean
    )

    /** Everything stored, with the goal as it stood on [asOf]; strength logs on days matching [strengthTagsFor] get their AI tags. */
    private suspend fun inputs(log: LogRepository, prefs: Prefs, asOf: LocalDate, zone: TimeZone, strengthTagsFor: (LocalDate) -> Boolean): RecapInputs? {
        val profile = log.getProfile() ?: return null
        fun dateOf(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date
        val views = WorkoutSync.views(log.importedWorkouts.getAll(), WorkoutImportPrefs(prefs), HealthSourceNames(prefs), PhysiologyEngine.calculateBmr(profile), profile.weightKg)
        val imported = DayTotalsBuilder.byDate(views, zone)
        val nutrition = log.getAllNutritionEntries()
        val workouts = log.getAllWorkoutEntries()
        val workoutsByDate = workouts.groupBy { dateOf(it.timestamp) }
        val target = { date: LocalDate -> com.superfit.app.ui.history.HistoryLog.calorieTarget(profile, prefs, imported[date].orEmpty(), workoutsByDate[date].orEmpty()) }
        val days = DayTotalsBuilder.days(nutrition, workouts, log.getAllActivityTelemetry(), imported, target, PhysiologyEngine.proteinTargetG(profile), zone)
        val weighIns = ProgressLog.weighIns(log.getAllWeightEntries(), zone)

        val journey = GoalForecast.compute(
            startKg = profile.startingWeightKg,
            targetKg = profile.targetWeightKg,
            startDate = GoalForecast.startDate(
                profileStart = profile.startDateTimestamp.takeIf { it > 0 }?.let(::dateOf),
                weighIns = weighIns,
                firstLogged = nutrition.minOfOrNull { it.timestamp }?.let(::dateOf),
                today = asOf
            ),
            weighIns = weighIns.filter { it.first <= asOf },
            days = days,
            calorieOffset = profile.calorieOffset,
            targetDate = GoalDatePref.get(prefs),
            today = asOf,
            fallbackCurrentKg = profile.weightKg
        )
        val strengthLogs = workouts.filter { it.workoutType == "Strength" }
        val tags = StrengthTags.load(prefs, strengthLogs.filter { strengthTagsFor(dateOf(it.timestamp)) })
        val strength = strengthLogs.map { w ->
            val t = tags[StrengthTags.key(w)]
            StrengthSession(dateOf(w.timestamp), t?.second, t?.first.orEmpty())
        } + views.filter { it.title == "Strength workout" }.map { v ->
            StrengthSession(dateOf(v.startTime), v.minutes.toInt().takeIf { it > 0 })
        }
        return RecapInputs(days, nutrition, workouts.map { dateOf(it.timestamp) }, strength, weighIns, journey, GoalDatePref.hasGoal(prefs, profile))
    }

    /**
     * The card words in the current coach style: saved ones if this month was already written,
     * else one AI call. A month still in progress (the preview) is never saved.
     */
    suspend fun words(prefs: Prefs, recap: MonthRecap, today: LocalDate): Map<String, RecapWords> {
        val key = KEY_WORDS + recap.month + "_" + CoachStyle.current.name
        val finished = recap.month < today.yearMonth
        if (finished) prefs.getString(key, null)?.let { return RecapWriter.parse(it, recap) }
        val json = runCatching {
            Ai.generate(
                prompt = RecapWriter.prompt(recap),
                systemInstructionText = RecapWriter.SYSTEM_INSTRUCTION + CoachStyle.current.instruction(),
                isJson = true
            )
        }.getOrNull() ?: return recap.cards.associate { it.id to RecapWriter.plain(it) }
        if (finished && runCatching { JSONObject(json) }.isSuccess) prefs.edit { putString(key, json) }
        return RecapWriter.parse(json, recap)
    }
}
