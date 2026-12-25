package com.superfit.app.ui.dashboard

import com.superfit.app.data.ActivityTelemetryEntity
import com.superfit.app.data.Prefs
import com.superfit.app.data.StepGoalStore
import com.superfit.app.data.UserProfileEntity
import com.superfit.app.domain.StepGoal
import com.superfit.app.domain.StepGoalReason
import com.superfit.app.domain.StepGoalResult
import com.superfit.app.domain.currentAge
import kotlinx.datetime.LocalDate

/**
 * Today's step goal, worked out the same way on Android and iPhone from the account's own history
 * and settings. The coach's tip is in [CoachTip].
 */
object TodayCoach {

    /**
     * Today's step goal from the step history, saved when it moves. [onAutoChange] hears whether
     * a worked-out goal went up, for usage counts. An own number is kept apart, so switching back
     * to automatic starts from the steps again.
     */
    fun stepGoal(
        profile: UserProfileEntity,
        activity: List<ActivityTelemetryEntity>,
        prefs: Prefs,
        today: LocalDate,
        onAutoChange: (up: Boolean) -> Unit = {}
    ): StepGoalResult {
        val steps = activity.mapNotNull { row -> runCatching { LocalDate.parse(row.date) to row.steps }.getOrNull() }.toMap()
        val saved = StepGoalStore.load(prefs)
        val result = StepGoal.update(steps, profile.currentAge(), saved, StepGoalStore.ownGoal(prefs), today)
        if (result.reason != StepGoalReason.OWN && result.saved != saved) {
            StepGoalStore.save(prefs, result.saved)
            if (saved != null && result.goal != saved.goal) onAutoChange(result.goal > saved.goal)
        }
        return result
    }
}
