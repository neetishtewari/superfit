package com.superfit.app.ui.dashboard

/**
 * What Today should do as it opens, when the person tapped the home-screen widget's mic or camera
 * (Android's ACTION_VOICE_LOG and ACTION_PHOTO_LOG): start listening for a meal, or open the camera
 * for one.
 */
enum class TodayLaunch {
    VOICE,
    CAMERA,

    /** Today's Activity side with the workout logger open. */
    WORKOUT,

    /** Today's Activity side (the widget's second line). */
    ACTIVITY
}
