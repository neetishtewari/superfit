package com.superfit.app.data

/**
 * Anonymous usage counts and handled-error reports, from any screen on either phone. Each app plugs
 * in its own reporter (Android: AppAnalytics; iPhone: IosUsageReports), which stays off in the dev
 * app and when the person turns usage reports off in Settings › Privacy.
 * Events carry only how something was done (voice, photo, ...) or which screen was opened: never
 * food, numbers, health data, names or email.
 */
object UsageEvents {
    var report: (event: String, params: Map<String, String>) -> Unit = { _, _ -> }

    /** Sends a handled error (never a crash) so it can be fixed. */
    var error: (Throwable) -> Unit = {}

    /** A detail attached to any later crash report, such as which speech service was used. */
    var key: (name: String, value: String) -> Unit = { _, _ -> }

    private fun log(event: String, vararg params: Pair<String, String>) = report(event, mapOf(*params))

    /** Sets added to a watch workout ([how]: typed, voice, repeat, picked). No numbers are sent. */
    fun strengthSetsSaved(how: String) = log("strength_sets_saved", "how" to how)
    fun workoutSaved(kind: String) = log("workout_saved", "kind" to kind)

    /** A meal item swapped for a different food, by picking a choice or typing/saying a name. */
    fun mealItemChanged(typed: Boolean) = log("meal_item_changed", "how" to if (typed) "typed" else "choice")

    /** A meal item's amount typed in, or switched between household units and g/ml ([how]: typed, switch). */
    fun mealAmountChanged(how: String) = log("meal_amount_changed", "how" to how)

    /** A suggestion under the meal box picked while typing ([kind]: meal, food). */
    fun mealSuggestionUsed(kind: String) = log("meal_suggestion_used", "kind" to kind)

    /** [method]: voice, typed, photo, barcode or label. */
    fun mealLogged(method: String) = log("meal_logged", "method" to method)
    fun mealEdited() = log("meal_edited")

    fun workoutLogged(method: String = "voice") = log("workout_logged", "method" to method)
    fun workoutsConnected() = log("workouts_connected")

    /**
     * [type]: day, activity, day_activity (Today's four numbers), week (Insights), stat (a stats page), best, roast or a recap card. For workout and best cards also: whether a
     * photo was used and zoomed/moved, numbers only or with the stand-out line, where the stats sat,
     * and whether the heart-rate line was on it.
     */
    fun cardShared(
        type: String,
        photo: Boolean? = null,
        adjusted: Boolean? = null,
        chips: String? = null,
        statsPlace: String? = null,
        heartLine: Boolean? = null,
        style: String? = null
    ) = log(
        "share_card_shared",
        *listOfNotNull(
            "type" to type,
            photo?.let { "photo" to yesNo(it) },
            adjusted?.let { "adjusted" to yesNo(it) },
            chips?.let { "chips" to it },
            statsPlace?.let { "stats_place" to it },
            heartLine?.let { "heart_line" to yesNo(it) },
            style?.let { "style" to it }
        ).toTypedArray()
    )

    /** The monthly recap played through to its last story card. */
    fun recapWatched(cards: Int) = log("recap_watched", "cards" to "$cards")

    /** A recap card closed on Home: [kind] is "month" or "year". */
    fun recapClosed(kind: String) = log("recap_closed", "kind" to kind)

    /** [how] for the bottom menu tabs: menu, card (the coach card on Today), back or start. */
    fun screenOpened(screen: String, how: String? = null) =
        log("screen_opened", *listOfNotNull("screen" to screen, how?.let { "how" to it }).toTypedArray())

    /** A stats page opened or switched: [page] like "steps", [range] D, W, M or Y. */
    fun statsOpened(page: String, range: String) = log("stats_opened", "page" to page, "range" to range)
    fun goalSet(withDate: Boolean) = log("goal_set", "target_date" to yesNo(withDate))
    fun weighIn() = log("weigh_in")
    fun profileEdited() = log("profile_edited")
    fun widgetAdded() = log("widget_added")

    /** The Home card about the widget: [action] shown, add or not_now. */
    fun widgetTip(action: String) = log("widget_tip", "action" to action)

    /** The onboarding widget step: [choice] added or skipped. */
    fun onboardingWidget(choice: String) = log("onboarding_widget", "choice" to choice)

    /** A tap on the widget: [what] mic, camera, workout, line or open. */
    fun widgetTap(what: String) = log("widget_tap", "what" to what)

    /** "Invite family and friends" opened the share sheet. */
    fun inviteSent() = log("invite_sent")

    /** This install came from someone's invite link (Android; no code or person in the event). */
    fun inviteJoined() = log("invite_joined")
    fun coachMessageSent(how: String) = log("coach_message_sent", "how" to how)
    fun coachNoteSaved(byUser: Boolean) = log("coach_note_saved", "by" to if (byUser) "user" else "coach")
    fun coachNoteRemoved(how: String) = log("coach_note_removed", "how" to how)
    fun coachMealLogged() = log("coach_meal_logged")

    /** The coach turned a question down as outside food, fitness and health. */
    fun coachOffTopic() = log("coach_off_topic")

    fun coachStyleChanged(style: String) = log("coach_style_changed", "style" to style)
    fun stepGoalChanged(direction: String, mode: String) = log("step_goal_changed", "direction" to direction, "mode" to mode)

    /** The "ready to share" card on Today: [action] shown, shared or dismissed; [type] run or walk. */
    fun shareOffer(action: String, type: String) = log("share_offer", "action" to action, "type" to type)

    /** Google refused a Gemini model as not found (retired or misspelled): only the model's name. */
    fun aiModelUnavailable(model: String) = log("ai_model_unavailable", "model" to model)

    fun reportShared(weeks: Int) = log("coach_report_shared", "weeks" to "$weeks")

    /** "How is Superfit working for you?": [action] rate, feedback or not_now; [where] settings or today. */
    fun rateOrFeedback(action: String, where: String) = log("rate_or_feedback", "action" to action, "where" to where)

    /** Feedback sent: only its kind and whether a screenshot was added, never the words. */
    fun feedbackSent(kind: String, screenshot: Boolean) = log("feedback_sent", "kind" to kind, "screenshot" to yesNo(screenshot))

    /** Which speech service voice logging used, attached to any later crash report. */
    fun setSpeechService(name: String) = key("speech_service", name)

    /** A handled error worth seeing in the crash reports, such as a background job failing. */
    fun recordError(e: Throwable) = error(e)

    private fun yesNo(value: Boolean) = if (value) "yes" else "no"
}
