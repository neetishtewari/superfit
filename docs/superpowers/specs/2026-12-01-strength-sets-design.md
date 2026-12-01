# Strength sets, reps and weights (step 1)

Approved by Neetish on 2026-12-01 ("lets go"). Plan page with mock-ups:
https://claude.ai/artifact/9Wf18RdDFLpgM6UN3m3VRG

Goal: the easiest app to track strength workouts, easier than Hevy and Strong, by needing almost no typing.

## What we learned

- Samsung Health shares a gym session with Health Connect as a generic workout (exercise type 0), with
  its length, heart rate and one total-calories record. No sets, reps, exercise names, laps or title.
  (Dev-app strength check on Neetish's phone, 2026-12-01.)
- So sets, reps and weights can only come from the person. The watch still gives time, heart rate and calories.

## Step 1 (this change)

1. **Add your sets** on any watch workout that isn't a walk, run, ride, hike or swim (Activity and History).
   - One box: type or say it. "Upper body, curls 3x12 with two 7 kg dumbbells".
   - The AI reads the words into exercises, sets, reps and weights. It never decides what's on the list.
   - Body-area chips (Upper body, Lower body, Core, Full body) list exercises to tick: the person's own past
     exercises for that area first (filled in from last time), then common ones from Android's standard gym
     exercise list.
   - Each exercise: sets as reps chips (tap to change, "+ set"), one weight for all sets.
   - Weight kinds: two dumbbells (2 x 7 kg, counts 14 kg a rep), bar or machine (total kg), body weight, band.
2. **Same as last time**: one tap fills in the last strength log, numbers included.
3. **Next step per exercise**: "Last time 12, 12, 9 at 7 kg. Try one more rep." If every set reached 12 or
   more reps last time: "Try 8 kg, or one more rep." Weights step 1 kg for dumbbells under 10 kg, else 2.5 kg.
4. **Share card**: a workout with sets leads with total reps, adds Sets next to time, heart rate and calories,
   and lists the top three exercises.

Sets attach to the watch workout by its start time. No second workout, no extra calories.

## Storage

- New table `strength_logs` (database version 11): one row per workout with sets, the exercises as JSON.
- Backed up under `users/{uid}/strength/{cloudId}` like meals and workouts; restored and merged the same way.
- Nothing is written to Samsung or Health Connect.

## Later (not in this change)

- Coach mentions an exercise stuck for 3 workouts; personal bests per exercise; Progress "Getting stronger"
  chart; monthly recap line.
- Gym mode: lock-screen mic, "12 at 8" between sets, automatic rest timer.
- Photo of a notebook or whiteboard.
- Sets for workouts without a watch (voice-logged only).
