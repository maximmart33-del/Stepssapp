package com.bluesteps.pedometer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class StepWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val db = StepDatabaseHelper(context)
            val prefs = PrefsManager(context)
            val steps = db.getStepsForDate(StepUtils.todayKey())
            val goal = prefs.dailyGoal
            val pct = ((steps.toFloat() / goal.toFloat()) * 100).toInt().coerceIn(0, 100)
            val streaks = db.calculateStreaks(goal)

            val views = RemoteViews(context.packageName, R.layout.widget_steps)
            views.setTextViewText(R.id.widgetSteps, StepUtils.formatNumber(steps))
            views.setTextViewText(R.id.widgetGoal, "/ ${StepUtils.formatNumber(goal)} шагов")
            views.setTextViewText(R.id.widgetStreak, "🔥 ${streaks.currentStreak}")
            views.setTextViewText(R.id.widgetDistance, "📍 ${StepUtils.formatDistance(steps)}")
            views.setTextViewText(R.id.widgetPercent, "$pct%")
            views.setProgressBar(R.id.widgetProgress, 100, pct, false)

            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, pendingIntent)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
