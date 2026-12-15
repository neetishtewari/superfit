package com.superfit.app.domain

import kotlin.experimental.ExperimentalNativeApi

// The Xcode console. Debug text only: never meals, weights or other personal data.
@OptIn(ExperimentalNativeApi::class)
actual object AppLog {
    actual fun d(tag: String, message: String) {
        if (DebugLogs.on || Platform.isDebugBinary) println("D/$tag: $message")
    }

    actual fun w(tag: String, message: String, error: Throwable?) {
        println("W/$tag: $message" + (error?.let { " ($it)" } ?: ""))
    }
}
