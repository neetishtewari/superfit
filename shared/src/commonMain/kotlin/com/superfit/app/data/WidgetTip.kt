package com.superfit.app.data

/**
 * When Home offers the home-screen widget: from the second day with a meal logged, on a day a
 * meal has been logged (a moment it helps). "Not now" brings it back after 5 days, at most 3
 * times; adding it ends it. Gone whenever a widget is already on the home screen.
 */
object WidgetTip {
    const val MIN_MEAL_DAYS = 2
    const val SNOOZE_DAYS = 5
    const val MAX_NOT_NOW = 3

    private const val KEY_SNOOZED_UNTIL = "widget_tip_snoozed_until"
    private const val KEY_NOT_NOW = "widget_tip_not_now_count"
    private const val KEY_DONE = "widget_tip_done"
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun shouldShow(prefs: Prefs, mealDays: Int, mealToday: Boolean, placed: Boolean, nowMillis: Long): Boolean =
        !placed &&
            mealDays >= MIN_MEAL_DAYS &&
            mealToday &&
            !prefs.getBoolean(KEY_DONE, false) &&
            prefs.getInt(KEY_NOT_NOW, 0) < MAX_NOT_NOW &&
            nowMillis >= prefs.getLong(KEY_SNOOZED_UNTIL, 0L)

    fun notNow(prefs: Prefs, nowMillis: Long) {
        val count = prefs.getInt(KEY_NOT_NOW, 0) + 1
        prefs.edit {
            putInt(KEY_NOT_NOW, count)
            putLong(KEY_SNOOZED_UNTIL, nowMillis + SNOOZE_DAYS * DAY_MILLIS)
        }
        UsageEvents.widgetTip("not_now")
    }

    /** Added, or the person said they added it: never offered again. */
    fun added(prefs: Prefs) {
        prefs.edit { putBoolean(KEY_DONE, true) }
    }
}
