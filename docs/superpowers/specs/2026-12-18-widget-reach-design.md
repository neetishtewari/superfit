# Widget reach and smart move line (design, awaiting approval)

Plan page with mock-ups: https://claude.ai/artifact/HkhXsXfL1nEZFPVd2LXPC9

## Why
The home-screen widget (Android Glance `SuperfitWidget`, iPhone WidgetKit `CaloriesWidget`) is hard to find:
- Android: one-time `WidgetTipCard` on Home after 3 meals (`WidgetPin.TIP_MIN_MEALS`); "Not now" hides it forever. Settings has an Add button; monthly recap setup list offers it.
- iPhone: only a text line in Settings (`widgetHelp`). No Home card, no detection of a placed widget.
- Neither phone mentions it in onboarding. Only `widget_added` (Android) is tracked.
The widget shows only calories left plus mic/camera.

## Part 1: discovery (both phones)
1. **Onboarding step** `STEP_WIDGET` between `STEP_COACH` and `STEP_ALL_SET`. Preview widget with the user's own target.
   Android: "Add to home screen" -> `WidgetPin.requestPin`; if `canPin` is false, show the long-press guide. iPhone: 3-step picture guide + "I've added it". "Maybe later" skips. Skip the step if a widget is already placed.
2. **Home card** (shared `WidgetTipCard`): eligible from the 2nd day with a logged meal, shown right after a meal is logged that day. "Not now" snoozes 5 days, max 3 times (prefs `widget_tip_snoozed_until`, `widget_tip_count`); users with old `widget_tip_dismissed` get one more round. Hidden once placed: Android `WidgetPin.isPlaced`, iPhone `WidgetCenter.shared.getCurrentConfigurations` via a Swift bridge.
3. **Settings**: widget row moves to a top "Get more from Superfit" group; Android "Add", iPhone "Show me how" (guide sheet).
4. **Recap setup list**: iPhone gets the widget item too.
5. **Events** (anonymous, existing App interactions category): `widget_tip_shown`, `widget_tip_add`, `widget_tip_not_now`, `onboarding_widget` (added/skipped), `widget_tap` (mic/camera/workout/line/open), `widget_added` on iPhone (first configuration seen).

## Part 2: widget move line
Snapshot gains `moveMinutes`, `steps`, `stepGoal`, `activityAsOf` (time of the health read), `workoutsToday` (count, minutes, first name), `usualWorkout` (name + usual hour for today's weekday, or null). Written where calories are saved today, plus `TelemetrySyncWorker` and after any workout log/edit/delete. iPhone mirrors the keys in `WidgetKeys`.

Line rules, first match wins (pure shared function `widgetMoveLine(snapshot, now)`, unit tested):
1. Workout today -> "Push day done · 42 min" / "2 workouts · 75 min" (check_circle). Tap: Activity.
2. Usual workout day (>= 2 of last 4 same weekdays), now >= usual hour + 1 h, within 10:00-21:00, none today -> "Push day today? Tap to log" (fitness_center). Tap: workout logger with that workout.
3. 13:00-20:00, activity data < 2 h old, steps < 40% of personal step goal -> "2,140 steps · a 10 min walk adds ~1,000" (directions_walk). Tap: Activity.
4. Fresh data -> "38 min moved · 6,200 steps" (same Move time as the Today tile).
5. Data > 2 h old -> "6,200 steps · as of 14:20" (schedule), never a nudge.
6. No health data and no workouts ever -> "Log a workout" (fitness_center), opens the logger.
No nudges before 10:00 or after 21:00. No new notifications.

Layout: Android 3x1 keeps mic + camera, the line replaces the "of 2,100" subline; widths of 4+ cells add a Log workout button (`TodayLaunch.WORKOUT`, new `ACTION_WORKOUT_LOG`). iPhone small: number, line, mic + camera; medium adds the workout button; Lock Screen rectangular shows the line instead of "of".

## Freshness
No new permission. Android background Health Connect reads may be refused without READ_HEALTH_DATA_IN_BACKGROUND; we rely on app opens and the hourly worker where allowed, and rule 5 keeps the line honest. Option (not recommended for v1): add the background permission (Play health declaration change). iPhone: the app pushes on every change/open; HealthKit background delivery later if needed.

## Out of scope
Workout reminders (workouts step 2), new notifications, Lock Screen nudges.
