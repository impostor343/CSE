package io.github.impostor343.cseroadmap

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import io.github.impostor343.cseroadmap.widget.WidgetRenderer

class NextSessionWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.updateNextSessionWidgets(context, appWidgetManager, appWidgetIds)
    }
}
