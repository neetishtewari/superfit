package com.superfit.app.domain

/**
 * Whether AppLog.d writes anything. Off in Play and App Store builds, so food names, workout names and
 * other personal text never reach the phone's shared logs; the Android app turns it on for debug builds.
 */
object DebugLogs {
    var on: Boolean = false
}
