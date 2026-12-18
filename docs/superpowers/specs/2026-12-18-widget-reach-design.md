# Widget reach and smart move line (design v3)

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

## Part 2: widget balance line (v2, Neetish 2026-12-18: no workout names; compare with a good day)
Snapshot gains `activeKcal` (steps + workouts burned so far, same number as Today), `goodDayBurn`, `weightKg`, `usualWorkoutDay` (bool), `activityAsOf` (time of the health read). Written where calories are saved today, plus `TelemetrySyncWorker` and after any workout change. iPhone mirrors the keys in `WidgetKeys`.

**Good day** = own days in the last 28 with meals logged and eaten <= target. `goodDayBurn` = median active kcal of those days (needs >= 5 such days; else estimate from personal step goal). Pace: `bar(now) = goodDayBurn * clamp((now - 07:00) / 15 h, 0, 1)`.

Line, first match wins (pure shared `widgetBalanceLine(snapshot, now)`, unit tested):
1. burned >= 1.3 x goodDayBurn -> "Big moving day · 650 kcal burned" (check_circle).
2. eaten > target -> "320 kcal over · a 40 min walk burns about that" (or "a workout" if > 45 min). After 21:00: "320 kcal over today", no suggestion.
3. eaten > target x pace AND burned < bar -> "Eaten ahead of moving · a 30 min walk evens it".
4. burned < 0.8 x bar -> "Less moving than a good day · a 20 min walk catches up"; if walk > 45 min or usual workout weekday -> "... · a workout would catch up" (fitness_center, opens workout logger).
5. else -> "In balance · 420 kcal burned, like a good day" (check_circle).
Walk minutes = gap / (3.5 MET x kg x 3.5 / 200), rounded to 5, 5-45. Nothing logged yet = movement only (never read an empty log as eating little). Data > 2 h old -> "420 kcal burned · as of 14:20", no nudge. Nudges 10:00-21:00 only. No health data and no workouts -> "Log a workout". No new notifications.

Layout: Android 3x1 keeps mic + camera, the line replaces the "of 2,100" subline; widths of 4+ cells add a Log workout button (`TodayLaunch.WORKOUT`, new `ACTION_WORKOUT_LOG`). iPhone small: number, line, mic + camera; medium adds the workout button; Lock Screen rectangular shows the line instead of "of".

## Moments (v3, Neetish 2026-12-18)
Take over the line, in this order, before the balance rules:
1. New personal best today -> "New personal best · longest walk, 12.4 km" (whole day). Tap: share card.
2. Ready-to-share workout (same rule as the Home share offer: run, or walk >= 30 min) -> "Your 5.2 km run is ready to share", until shared or ~3 h. Tap: share card.

## Freshness (v3: background reading APPROVED by Neetish 2026-12-18 19:27Z)
- Android: request `android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND` together with the existing Health Connect permissions (HC shows it as an extra switch; user may leave it off). Users who connected HC earlier are asked once after adding the widget, or from Settings. `TelemetrySyncWorker` (hourly) then succeeds while closed and refreshes the widget snapshot. Play Console: declare the permission with reason "keeps your home-screen widget's steps, calories burned and workouts up to date". CI new-permission check must be updated; security checklist note.
- iPhone: `HKObserverQuery` + `enableBackgroundDelivery` for workouts (immediate) and active energy/steps (hourly), entitlement `com.apple.developer.healthkit.background-delivery`; on wake, recompute snapshot and `WidgetCenter.reloadAllTimelines()`. No user prompt. Not delivered if the app was force-quit.
- Without the switch, rule: data > 2 h old shows "as of" time, no nudges.

## Out of scope
Workout reminders (workouts step 2), new notifications, Lock Screen nudges.
