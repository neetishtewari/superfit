# Share Today's activity

Asked by Neetish (2026-12-27): the four numbers in Today's activity (steps, distance, move time,
workout burn) should be shareable like workouts and personal bests, with a photo and the same options.

- Each tile has a share icon; tapping the tile opens the share screen with that number big and the
  day's other numbers under it. A tile at zero has no icon and is left off the card.
- "Big number" on the share screen switches which number leads.
- Everything else is the workout card's: photo (zoom, move, stats top or bottom, blur or colour
  fill), colours, styles, Stand-out, Coach, Roast, Journey, and the saved defaults.
- Stand-out compares with the person's usual for that weekday, from 20% above it, rounded down.
- The AI gets only the day's numbers, and the usual only where the day beat it. No new permissions.

## Approaches

- **A day version of the workout card (chosen):** every present and future workout-card option comes with it.
- A new card type of its own: the same options would have to be built and kept in step twice.
- One share button for the section: less clutter, but doesn't say each number can be shared.

## Added the same day: "Your week" in Insights

- Neetish asked for the same on the weekly cards. Each tile (moving, km, kcal net, protein goal; or
  workouts and active days in a week without meals) opens the same share screen with its number big.
- Calories against the target appear only when they are the big number, never under another one, and
  the AI lines are never told them.
- Stand-out compares with last week, rounded down.
- A day's card and a week's card share one interface (`NumbersCard`), so the share screen treats them alike.

## Added 2026-12-28: the cards in Progress > Stats

- Neetish: "make stats card shareable too". Every card on a stats page, and every row in the Stats
  list, has a share icon that opens the same share screen for the days on show (day, week, month,
  year, and earlier ones). A card with nothing in it has no icon.
- The card carries its chart. "Chart" under "Add to card" turns it off, and the choice is remembered.
- Under the big number: the page's other numbers, then the total and best day where they mean something.
- Weight, body fat and calories eaten show only when they are the big number, and the AI is never told
  them. Pages with nothing the AI may hear (Body, Diet Quality) don't offer Coach or Roast.
- Stand-out compares with the stretch before, only for numbers where more is plainly good, rounded down.
- `StatFormat` writes the numbers for both the stats page and the card, so they always match.
