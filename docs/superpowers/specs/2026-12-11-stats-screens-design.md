# Stats screens: Day / Week / Month / Year for everything tracked

Status: APPROVED by Neetish 2026-12-11 ("lets go", all four recommendations). Built on branch claude/project-thread-g6p606. Plan page with clickable mock-ups:
see the thread "Add day, week, month, year stats for everything tracked".

## Ask
Neetish (2026-12-11): "we need to have stats like these for everything we track, comparing
days, weeks, months and years as selected" (reference: Apple Health Steps, Year view: D/W/M/Y
switch, daily-average headline, one bar per period).

## What the person sees
- Progress gets a **Stats** tab: Insights · Stats · Journey · History (recommended; option B is a
  list at the bottom of Insights). The tab is a list of pages, each row = icon, name, average
  for the chosen window, mini chart. A W/M/Y switch at the top changes every row.
- Only pages with data in the last 12 months are listed. One plain line at the bottom names what
  would add the missing ones (e.g. "Sleep shows up once a watch or sleep app shares it").
- Tapping a row, or a number elsewhere (Today steps, Journey weight), opens that page.
- A page: back arrow + title, D/W/M/Y segmented switch (SegmentedPills style, solid green
  selected), window line with ‹ › arrows (and sideways swipe) to step back, then one card per
  number on the page.
- Card: icon + name, big number, "when" line, comparison line, chart.

### Pages and numbers
| Page | Numbers | Source | Big number |
|---|---|---|---|
| Steps | steps, distance | HC / Apple Health | daily average (+ total for W/M) |
| Calories | eaten, active burned | meals; HC / AH | daily average, goal line at calorie target |
| Protein and macros | protein, carbs, fat, fibre | meals | average over **logged days only**, protein goal line |
| Workouts | move time, number of workouts | imported + logged workouts | daily average (+ total) |
| Sleep | hours asleep (deep sleep shading on D) | HC / AH | nightly average |
| Body | weight, body fat (+ lean mass, BMR if present) | scale via HC / AH + weigh-ins | average; drawn as dots |
| Diet Quality | daily score /100 | FoodQualityEngine per day | average over logged days |

### The switch (rolling windows ending today, recommended)
- **D**: 24 hourly bars for the day; big number = total so far. Meals at the hour logged.
  Sleep D = last night as a bedtime-to-wake bar with deep-sleep parts. Diet Quality D = today's
  score, no chart. Weight D = that day's weigh-in.
- **W**: last 7 days, one bar per day.
- **M**: last 30 days, one bar per day.
- **Y**: last 12 months, one bar per month = that month's daily average.
- No 6M view (recommended; easy later).

### Interaction
- Tap a bar (or drag along bars): bar highlighted, others dimmed, big number + "when" line show
  that bar ("Tue 9 Dec", "Jun 2026 daily average"). Tap again returns to the average.
- Comparison under the big number vs the previous window ("12% more than the 7 days before";
  weight/body fat in units: "0.4 kg lower than ..."). Neutral grey, no red/green.
- Dashed goal line only where a goal exists (personal step goal, calorie target, protein target,
  fibre 30 g). None for sleep, km, weight.
- Year view adds one app-computed fact ("Your best month was June: 9,140 steps a day"). No AI.

## Rules (from standing decisions)
- Show only what exists; hide empty pages; no made-up scores.
- Blank (unlogged) days are excluded from food averages, never counted as zero; the "when" line
  says "N logged days".
- Same single-source (watch-first) rule as Today for steps, distance, active calories, sleep, so
  stats never re-inflate counts.
- Colours: teal = activity, green = food/brand, carbs/fat/fibre theme colours, a muted blue for
  sleep, deep green for body. No red. Purple stays AI-coach only. Material icons only.

## Data
- New `StatsSource` in commonMain: `dailyTotals(metric, from, to)` and
  `hourlyTotals(metric, date)` returning per-bucket values or null.
  - Android: Health Connect `aggregateGroupByPeriod` (days) / `aggregateGroupByDuration` (hours)
    with the existing largest-single-source origin choice. READ_HEALTH_DATA_HISTORY is already
    requested, so a new user gets past data on day one. No new permissions.
  - iPhone: `HKStatisticsCollectionQuery` (cumulative sum per day/hour; sleep from sleep
    analysis samples; body mass discrete samples).
  - Logged data (meals, macros, Diet Quality, voice workouts) from Room via LogRepository.
- Per-day results cached locally (new small table `daily_stats(metric, date, value)`; today
  and yesterday always re-read) so pages open instantly and work offline. Cache is a copy, safe to
  drop; not backed up to Firestore.
- Stats math (windows, averages over days with data, month averages, comparison, best month)
  in a pure `StatsEngine` in commonMain with unit tests.

## Build
- UI in shared Compose (`ui/stats/`): StatsTab, StatsPage, StatCard, BarChart (Canvas, tap +
  drag), DotChart.
- Event `stats_opened(page, range)` for usage (anonymous, like other events).
- One release: Android 1.0.65 + next iPhone build. R8 dev-app test on Neetish's phone first.
- No Data safety / App privacy change; no AI cost.

## Open choices for Neetish (recommendation first)
1. Place: Stats tab in Progress (rec.) vs list in Insights.
2. Windows: rolling (rec.) vs calendar weeks/months.
3. 6M view: no (rec.).
4. AI comment on charts: not now (rec.); later "Ask coach about this" chip.

## As built (2026-12-11)
- `domain/StatsEngine.kt`: windows, averages, comparison, best month (tests in StatsEngineTest).
- `data/StatsData.kt`: `StatsHealth` (platform), `StatsLocal` (meals, workouts, weigh-ins, scale,
  saved days, goals) and `StatsData` (per-day values per metric, kept in memory while Progress is
  open; health days read 2 years at a time, more when stepping further back). No database table:
  grouped health reads are quick, so the planned `daily_stats` cache was left out (no migration).
- Android `AndroidStatsHealth`: `aggregateGroupByPeriod` per app, `pickSource` per day (watch
  first); hours from the day's chosen app with `aggregateGroupByDuration`; sleep sessions paged.
- iPhone: new `IosHealth.sums` (Swift `HKStatisticsCollectionQuery`, day or hour buckets) and
  `IosStatsHealth`. Move time on iPhone = larger of workouts and Apple exercise minutes, as Today.
- Diet Quality bars: each day's 7-day score as Insights showed it that day (no per-day score is
  invented). Sleep Day view draws the asleep stretches only: deep sleep is an estimate in Superfit,
  so it isn't drawn.
- UI `ui/stats/`: StatsTab, StatsPageScreen, StatCard, StatChart (tap a bar), NightCard.
  Progress tabs are now Insights · Stats · Journey · History on both phones (Stats has the "new" dot).
