package com.superfit.app.widget

import android.content.Context
import com.superfit.app.ui.widget.WidgetSetup

/** Android's way to add the widget: the launcher's own "Add to home screen" box where it has one. */
class AndroidWidgetSetup(private val context: Context) : WidgetSetup {
    override val canAdd: Boolean get() = WidgetPin.canPin(context)

    override fun isPlaced(): Boolean = WidgetPin.isPlaced(context)

    override fun add(): Boolean = WidgetPin.requestPin(context)

    override val guideSteps = listOf(
        "Touch and hold an empty spot on your home screen",
        "Tap Widgets",
        "Find Superfit, then drag the widget onto your home screen"
    )
}
