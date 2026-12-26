# Home coach tip that is useful on open

Status: Neetish liked the examples (25 Dec); built, waiting for a phone test and release OK. Plan with mock-ups: project file plans/coach-tip/index.html.

## Why
The Home AI coach card is empty until tapped, its tip is thin, refresh rewords the same subject, and some claims are wrong.

## Causes (main 02b34c4)
- Android `DashboardViewModel` and shared `TodayModel` start Idle; nothing requests a tip.
- `SYSTEM_INSTRUCTION` caps the headline at 40 words and passes one focus.
- `chooseFocus` ignores memory from today, so refresh repeats; memory holds one entry per day.
- `REST_PENALTY` is flat: when every area is resting, the highest priority wins on consecutive days.
- `slotOf` uses the logged time, so a day logged in one sitting looks like dinner only.

## Behaviour
- First open each day (when Today has loaded): show the rule-based tip at once, then the AI wording once. Never Idle for a user with data.
- Tip = title (<=9 words), body (2-3 sentences, <=55 words), action (<=25 words, labelled today/tomorrow), two app-written support lines from other areas (one win where there is one), Why? unchanged.
- Refresh ("Another tip · N left today", replaces the top icon): next-ranked subject not shown today, then habits. Always a different tip, even when today's was already read (Neetish, 25 Dec).
- Limit 3 refreshes a day, matching `RoastCard.AGAIN_PER_DAY` (Neetish, 25 Dec: limit it like roasts). At 0: "No more new tips today", not tappable; chat stays. Automatic updates, style changes and failed tries don't count. Counted per account per day, like `roastsAgain`.
- If every subject has been shown, the oldest returns with new wording, never the one on screen. Coach memory keeps all of today's subjects; the chat's "today's tip" is the latest one.
- Auto-update at most once in the afternoon and once in the evening, only if something was logged since the tip was written.
- Rank by priority, less a rest penalty that fades with days since last said. A subject returns early only when its fact changed.
- Logging findings are the main tip only when no other finding exists.
- Days whose meals were all logged within a short sitting are left out of missing-meal and per-meal protein checks.
- Any number in the AI text that is absent from the prompt rejects the AI text; the rule-based tip stays.
- New findings: top calorie foods, top protein foods, best/weakest rated meal, what the best protein days share, a new personal best (`CoachDiscoveries`). The goal's progress stays with the weight findings.
- Same shared code on Android and iPhone; evening notification uses title + action.

## Approaches
1. Rule-based tip at once, AI wording after (chosen: never empty, works offline).
2. Wait for AI with a loading state: card still blank for seconds, empty offline.
3. Write tips overnight in the background: unreliable on iPhone, stale by evening.

## Non-goals
No new permissions, notifications or database change.
