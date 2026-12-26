# Roasts that don't repeat

Status: Neetish liked the examples (25 Dec); built, waiting for a phone test and release OK. Plan: project file plans/coach-tip/index.html, second half.

## Causes (main 02b34c4)
- `CardLines.ROAST_SYSTEM` names "the short distance, the gentle pace" as things to roast, and `CardLines.facts` gives pace with no usual pace, so every run is "slow".
- Chat roast (`CoachChatContext` rule 14) uses snacks and takeaways as examples; treats rank high in the findings it sees; sleep is last night only.
- Workout and streak roasts are never told about earlier ones; "Try another" sees only the last one. Chat may see earlier roasts in its recent conversation, but no rule says to avoid them.
- Good days have no angle.

## Design
- Shared `RoastAngles` (plain code, tested): finds angles from meals, workouts, sleep, steps, streak, goal. Families: faster/slower than usual, frequency, same time every day, sleep x workout, meals on repeat, weekday x weekend, trained x skipped areas, today x yesterday, streak, too perfect, sleep that swings, a comeback, treats, logging habit. Each has its facts, including the person's own usual.
- "Slow" or "short" only when clearly below the person's own 30-day usual for that workout type (needs 5+ earlier ones; otherwise pace isn't an angle).
- Shared memory of the last 20 roasts (angle + text) per account. An angle rests 7 days; treats at most weekly and only with a new treat.
- AI gets the chosen angle, its facts and recent roasts to avoid, and returns 3 options; the app keeps the first that passes `CardLines.accept` and isn't close to a recent one.
- Used by workout card, chat Roast, "Try another", streak card. The Home tip in Roast me style also gets the recent roasts to avoid.
- Meal times are logged times, so no joke relies on when a meal was eaten, except that one logged before a workout was eaten before it.
- Repeated foods (Neetish, 25 Dec: "do you plan to survive only on eggs", "you seem to think Parle-G is healthy"): a food on most logged days of the week, named as in their own log; a low-rated one is teased as misplaced faith, unless marked "Fine for me". Chat and "Try another" only.
- Roasts from the workout share card are about the workout, never a food roast (Neetish, 25 Dec). They may name, once, what was eaten before it ("a biryani-powered run"), only when it was logged before the workout started.

## Guardrails (unchanged)
Choices, never the person; nothing on body, weight or looks; never eating too little; never food as something to burn off; only given numbers; serious on pain, illness or low mood; 2 short sentences, 16 words. The fix is optional. "Too perfect" is about being predictable, never praise for eating less.

## Approaches
1. App picks the angle, AI writes (chosen: variety is guaranteed and testable).
2. Give the AI everything and ask for creativity: drifts back to pace and treats.
3. A bank of prewritten jokes: runs out and isn't about the person's data.
