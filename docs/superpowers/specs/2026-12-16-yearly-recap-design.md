# Your 2026: the year recap

Asked for by Neetish on 2026-12-16 ("Lets get the yearly recap done"), on Android and iPhone. Plan page with mock-ups: https://claude.ai/artifact/8zBWmEbZLkL6wguWfj4A5C

## When and where
- It opens on 20 December at 10 am (Neetish: live by the 20th, don't wait for Christmas). `YearlyRecap.opensOn`.
- It is "out" from 20 December to 15 January (`RecapData.yearOut`).
- Home shows a "Your 2026 is ready" card while it's out, until the person closes it. 1 January stays the monthly recap's day, so December's card can sit on Home beside it. Neetish, 2026-12-16: both cards can be on Home, and each has a close button so people can focus on today. The monthly card got the same close button. Closing only hides the card on Home (`RecapData.closeOnHome`, key "2026" or "2026-12"); the recap stays in Progress.
- Progress shows the year card at the top while it's out. "Your recaps" lists it above the past months from 1 December (so it can be checked before it's out) and for the year after.
- One notification, "Your 2026 is ready": Android's daily 10 am worker posts it once from the 20th until it's opened; the iPhone sets it ahead for 10 am on the 20th (it takes the one recap reminder slot until then).

## What it covers
- 1 January to today, so it keeps counting until 31 December. The words are written again at most once a day, and only when the numbers changed (`RecapData.yearWords`).
- No recap with fewer than 14 days with a meal, a workout or an active day.
- People who joined this year are welcomed "since you joined on 14 September"; they are never told they did nothing before.

## Cards (in order; a card with nothing to say is left out)
1. Hello: days with something logged or moved, and since when.
2. In numbers: meals logged, workouts, km and steps (at least two of them).
3. Goal: kg done of the goal, the average weight month by month as a line, and the goal date at this pace.
4. Day by day: every day of the year as a dot, the busiest month and the longest meal-log streak.
5. Your plate: the year's top 5 foods by calories (30+ logged days).
6. Then and now: the first month with 8+ logged days against the latest: protein, fibre and meal rating. Only shown when at least one is better.
7. Distance: km in workouts as marathons (50 km or more) and active days.
8. Best moments: fastest run pace (3 km+), longest walk or run, biggest step day (10k+), longest workout (45 min+), most active week. Needs two.
9. Strength: sessions, weeks with strength, what was trained (4+ sessions).
10. Your 2026 type: one habit picked by the app, in this order: Iron Regular, Early Riser, Night Mover, Weekend Warrior, Strong Finisher, Protein Pro, Steady Stepper, Faithful Logger. Never about body or weight.
11. 2027: one focus from what held the year back most (missing leg or upper body days, weekends, the biggest treat in the top 5, protein, strength, fibre, logging, moving), else "Keep doing exactly this".
12. Get more from Superfit: never shared, as in the monthly recap.

The words come in the person's coach style, as in the monthly recap: no separate roast cards.

## Music and video
The year has its own original track, more celebratory than the monthly ones (Neetish, 2026-12-16): `recap_music_13` (ogg on Android, m4a on iPhone), made by `tools/music/recap_music.py` (track 13, four-on-the-floor). "Share as video" works the same as for a month.

## Analytics
`screen_opened` with `recap_year`, and `recap_closed` with kind `month` or `year`.
