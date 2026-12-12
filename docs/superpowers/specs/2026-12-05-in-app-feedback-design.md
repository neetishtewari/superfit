# In-app feedback: design

Status: APPROVED by Neetish 2026-12-11 ("go build"). Built on branch claude/project-thread-6tq0ol.

Neetish 2026-12-07: feedback from inside the app (approach 1); never show Neetish's name in the app;
combine with rating: one option "How is Superfit working for you?" with "Rate us on Play Store/App Store"
and "Share feedback with the developers".

## Why
Today feedback only comes from friends. Neetish wants any Superfit user (Android and iPhone)
to be able to send feedback from inside the app, and wants it to reach them in a sensible way:
one place, with enough context to act on, and easy to reply to.

## Goals
- Anyone can send feedback in under a minute, by typing or speaking, from an obvious place.
- Each message reaches Neetish quickly (email to the support inbox) and is also kept in one list.
- Each message carries the context needed to act: app version, phone, OS, language, platform,
  and an optional screenshot the person chose.
- Neetish can reply by email when the person allowed it.
- Same feature on Android and iPhone (shared Compose code).

## Non-goals (v1)
- In-app replies or a chat with Neetish.
- Public idea board or voting.
- AI sorting or summaries (possible later: a weekly digest).
- Sending happy people to the store and unhappy people to feedback (store rules forbid it).

## Anti-goals
- Collecting anything the person didn't see before pressing Send.
- Nagging: no repeated prompts.
- Losing a message because the email step failed.

## Approaches considered
1. **In-app form -> saved in Firestore -> instant email to ntlabssupport@gmail.com (RECOMMENDED).**
   Low friction for users, nothing lost (Firestore keeps every message), Neetish gets an email per
   message with screenshot attached and Reply-To set to the user. Cost: one small Cloud Function
   and a one-time Gmail "app password" set up by Neetish.
2. **Button that opens the phone's email app, pre-filled.** No backend at all, but many people drop
   off (no mail app set up, or they don't want to show their personal address), device details are
   just pasted text, and nothing is kept in one place.
3. **In-app form -> Firestore only.** No email set-up, but Neetish has to remember to look in the
   Firebase console (or wait for a digest), so messages go stale.

## Design (approach 1)

### Where it lives
- Settings: new group "Help & feedback" above the account buttons, one row
  "How is Superfit working for you?" ("Rate us or share feedback"). Tapping opens a small sheet with
  two equal buttons: "Rate us on Play Store" (iPhone: "Rate us on App Store") and
  "Share feedback with the developers". Support email shown as text below.
- "Rate us" opens the store listing directly (Android market://details?id=com.superfit.aifitness with
  https fallback; iPhone https://apps.apple.com/app/id<APP_ID>?action=write-review). It does NOT use
  the in-app review API (Google advises against triggering that from a button; it may not appear).
  The old automatic ReviewPrompt is removed (see Today card).
- No sentiment gating: both buttons are always shown together (Play and App Store rules).
- Later, not v1: a "Send feedback" chip when the AI coach gets an app question (left out now so it
  doesn't clash with the coach changes in 1.0.63).
- One gentle, one-time Today card after the person has logged meals on 5 different days (same count as ReviewPrompt.daysWithMeals):
  "How is Superfit working for you?" with "Rate us on Play Store/App Store" as the PRIMARY (filled)
  button, "Share feedback with the developers" as SECONDARY (outlined), plus "Not now" (Neetish 2026-12-07).
  This card is the ONLY rating ask (Neetish 2026-12-07 "one reminder only, 5 days"): remove the automatic
  ReviewPrompt / Play in-app review sheet and its call in DashboardScreen. Phones that already got the old
  ask (review_prompt_asked) still see the card once. Gone for good after any button.

### The form (bottom sheet)
- Title "Share feedback with the developers".
- Pills: "Something's not working" / "Idea" / "Other" (default none selected; optional).
- Big text box (SuperfitField) with the shared MicButton, up to 3,000 characters.
- "Add a screenshot" (pick one image from the gallery; shrunk to max 1280 px, JPEG ~70%, under 600 KB).
  Thumbnail with a remove (x) button.
- Switch "You can email me back" with the signed-in email shown; on by default when the account
  has an email. Anonymous accounts get an optional "Your email (optional)" field instead.
- Small line: "Also sends: app version, phone model, Android/iOS version, language." (tap to see values).
- Send button disabled until there is text. After sending: "Thanks! The Superfit team reads every message."
- Offline: Firestore's offline queue sends it later; the confirmation still shows.
- Analytics: events `feedback_sent` (kind only, no text) and `rate_us_tapped`.
- The app never shows Neetish's name.

### Storage
- Firestore `users/{uid}/feedback/{timeMs-random}` (built: the person's own folder, so the existing
  owner-only rules already cover it and no rules change is needed):
  text, kind, email (only if allowed), appVersion, versionCode, platform, os, model, locale,
  coachStyle, createdAt (phone time, ms), screenshot (base64 JPEG, max 600 KB, optional), status "new".
- Delete account also deletes that person's feedback (added to CloudBackup.USER_COLLECTIONS).
- No new Firebase product (no Cloud Storage); screenshot rides inside the doc.
- Read all feedback in the Firebase console (Firestore, collection group "feedback").

### Getting it to Neetish
- Cloud Function (2nd gen, Node 22, functions/index.js) `onFeedbackCreated` on users/{uid}/feedback/{id}
  sends one email (more than 10 from one account in a day are kept but not emailed, status "too_many"):
  To ntlabssupport@gmail.com, Subject "Superfit feedback: Idea · 1.0.64 · Android",
  body with the message and the details, screenshot attached, Reply-To = the person's email when allowed.
- Sent through Gmail SMTP using an app password stored as a Firebase secret (GMAIL_APP_PASSWORD).
- If sending fails, the doc gets status "email_failed" and stays in Firestore (no automatic retry).
- Neetish can always see every message in Firebase console > Firestore > feedback.

### Privacy and store forms (action for Neetish at release)
- Google Play Data safety: feedback text is "User-generated content" (already declared); add
  "Photos" (optional, user-provided) for screenshots; email address is "Personal info > Email"
  if not already declared. Purpose: App functionality / Customer support. Not shared.
- Apple App Privacy: add Email address, Other user content, Photos, purpose "App functionality".
- Privacy policy (public/): one paragraph on feedback.
- No new phone permissions (photo picker needs none on Android 13+ or iOS).

### Abuse and cost
- Text and image caps in rules; App Check already on AI Logic, not on Firestore (unchanged).
- Cost: a few emails a day; well inside free tiers.

## One-time set-up by Neetish
1. On the ntlabssupport Google account: turn on 2-Step Verification, create an app password
   ("Superfit feedback").
2. Paste it once when the Mac session runs `firebase functions:secrets:set GMAIL_APP_PASSWORD`
   (never in chat).
3. Mac session deploys the function (`firebase deploy --only functions`). Region must match the Firestore
   database location (check `firebase firestore:databases:list`; set FEEDBACK_REGION if not us-central1).

## Left to the builder
- Exact copy polish, sheet layout details, function region, retry policy, test coverage.
