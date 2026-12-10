package io.github.impostor343.cseroadmap.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.impostor343.cseroadmap.BytewiseApp
import io.github.impostor343.cseroadmap.MainActivity
import io.github.impostor343.cseroadmap.NextSessionWidget
import io.github.impostor343.cseroadmap.ProgressWidget
import io.github.impostor343.cseroadmap.R
import io.github.impostor343.cseroadmap.TodayPlanWidget
import io.github.impostor343.cseroadmap.data.DateUtils
import io.github.impostor343.cseroadmap.data.TitleShortener
import java.util.Locale

object WidgetRenderer {

    const val EXTRA_ROUTE = "bytewise_route"

    fun refreshAllWidgets(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val nextIds = mgr.getAppWidgetIds(ComponentName(context, NextSessionWidget::class.java))
        if (nextIds.isNotEmpty()) updateNextSessionWidgets(context, mgr, nextIds)

        val progIds = mgr.getAppWidgetIds(ComponentName(context, ProgressWidget::class.java))
        if (progIds.isNotEmpty()) updateProgressWidgets(context, mgr, progIds)

        val planIds = mgr.getAppWidgetIds(ComponentName(context, TodayPlanWidget::class.java))
        if (planIds.isNotEmpty()) updateTodayPlanWidgets(context, mgr, planIds)
    }

    private fun routePendingIntent(context: Context, route: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_ROUTE, route)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun updateNextSessionWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val state = (context.applicationContext as? BytewiseApp)?.repository?.state?.value
        val nextDay = state?.nextIncompleteDay(1) ?: 1
        val session = state?.curriculum?.session(nextDay)

        val title = if (session != null) {
            "Day ${session.day} · ${TitleShortener.shorten(session.title, 48)}"
        } else {
            "Day $nextDay · Bytewise Roadmap"
        }
        val meta = if (session != null) {
            "${session.moduleName} · ${session.estimatedTime}"
        } else {
            "Tap to open your study workspace"
        }

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_next)
            views.setTextViewText(R.id.widget_next_title, title)
            views.setTextViewText(R.id.widget_next_meta, meta)
            views.setOnClickPendingIntent(
                R.id.widget_next_root,
                routePendingIntent(context, "#today/$nextDay", 1000 + id)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next_done_btn,
                routePendingIntent(context, "#widget-done/$nextDay", 2000 + id)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next_info_btn,
                routePendingIntent(context, "#widget-info/$nextDay", 3000 + id)
            )
            mgr.updateAppWidget(id, views)
        }
    }

    fun updateProgressWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val state = (context.applicationContext as? BytewiseApp)?.repository?.state?.value
        val total = state?.curriculum?.sessions?.size?.coerceAtLeast(1) ?: 1179
        val done = state?.completedCount() ?: 0
        val pct = (done.toFloat() / total.toFloat()) * 100f
        val streak = state?.velocity?.streakDays ?: 0

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_progress)
            views.setTextViewText(R.id.widget_progress_pct, String.format(Locale.US, "%.1f%%", pct))
            views.setTextViewText(R.id.widget_progress_counts, "$done / $total sessions")
            views.setProgressBar(R.id.widget_progress_bar, 1000, ((done.toFloat() / total.toFloat()) * 1000).toInt(), false)
            views.setTextViewText(R.id.widget_progress_streak, "$streak day streak")
            views.setOnClickPendingIntent(
                R.id.widget_progress_root,
                routePendingIntent(context, "#progress", 4000 + id)
            )
            mgr.updateAppWidget(id, views)
        }
    }

    fun updateTodayPlanWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val state = (context.applicationContext as? BytewiseApp)?.repository?.state?.value
        val today = DateUtils.todayIso()
        val planned = state?.plannedForDate(today).orEmpty()

        val summary = if (planned.isEmpty()) {
            "No sessions scheduled today"
        } else {
            val doneCnt = planned.count { it.isCompleted }
            "$doneCnt / ${planned.size} planned done today"
        }
        val listText = if (planned.isEmpty()) {
            "Tap to open Bytewise Date-Wise Planner"
        } else {
            planned.take(3).joinToString("\n") { item ->
                val mark = if (item.isCompleted) "✓" else "•"
                val slot = item.lumaSlot?.let { "[$it] " } ?: ""
                "$mark ${slot}D${item.day} ${TitleShortener.shorten(item.session?.title ?: "", 30)}"
            }
        }

        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_today_plan)
            views.setTextViewText(R.id.widget_today_summary, summary)
            views.setTextViewText(R.id.widget_today_list, listText)
            views.setOnClickPendingIntent(
                R.id.widget_today_root,
                routePendingIntent(context, "#plans", 5000 + id)
            )
            mgr.updateAppWidget(id, views)
        }
    }
}
