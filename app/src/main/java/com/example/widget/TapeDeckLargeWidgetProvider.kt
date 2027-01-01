package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * Larger 4x2 cassette deck home screen widget featuring dual proportional tape reels,
 * live progress bar, timestamps, and direct playback transport controls.
 */
class TapeDeckLargeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        TapeDeckWidgetUpdater.updateLargeWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TapeDeckWidgetUpdater.updateAll(context)
    }
}
