package com.superfit.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** Asks Android to place the Superfit widget. When Home offers it is WidgetTip's (shared) job. */
object WidgetPin {
    private fun provider(context: Context) = ComponentName(context, SuperfitWidgetReceiver::class.java)

    /** False on launchers that can't add a widget from inside an app. */
    fun canPin(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    fun isPlaced(context: Context): Boolean =
        AppWidgetManager.getInstance(context).getAppWidgetIds(provider(context)).isNotEmpty()

    /** Shows Android's own "Add to home screen" prompt. */
    fun requestPin(context: Context): Boolean =
        runCatching {
            AppWidgetManager.getInstance(context).requestPinAppWidget(provider(context), null, null)
        }.getOrDefault(false)
}
