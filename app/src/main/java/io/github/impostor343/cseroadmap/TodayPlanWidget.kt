package io.github.impostor343.cseroadmap

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import io.github.impostor343.cseroadmap.widget.WidgetRenderer

class TodayPlanWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.updateTodayPlanWidgets(context, appWidgetManager, appWidgetIds)
    }
}
