package app.meridian.calendar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.meridian.calendar.MeridianApplication
import app.meridian.calendar.R
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.formatRemaining
import app.meridian.calendar.model.nextOccurrence
import app.meridian.calendar.model.progress
import app.meridian.calendar.reminders.ReminderScheduler

class NextEventWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildViews(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        scheduleRefresh(context)
    }

    override fun onEnabled(context: Context) { scheduleRefresh(context) }

    override fun onDisabled(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(PendingIntent.getBroadcast(context, 9701, refreshIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val ids = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(android.content.ComponentName(context, NextEventWidget::class.java))
            if (ids.isNotEmpty()) onUpdate(context, AppWidgetManager.getInstance(context), ids)
        }
    }

    companion object {
        const val ACTION_REFRESH = "app.meridian.calendar.WIDGET_REFRESH"

        fun refresh(context: Context) {
            runCatching { context.sendBroadcast(refreshIntent(context)) }
            scheduleRefresh(context)
        }

        private fun refreshIntent(context: Context) = Intent(context, NextEventWidget::class.java).apply { action = ACTION_REFRESH }

        private fun scheduleRefresh(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(context, 9701, refreshIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            try {
                am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + 60_000L, 60_000L, pi)
            } catch (_: Exception) {}
        }

        fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next_event)
            val open = Intent(context, Class.forName("app.meridian.calendar.MainActivity")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val app = runCatching { MeridianApplication.from(context.applicationContext as android.app.Application) }.getOrNull()
            val events = app?.events?.events?.value.orEmpty()
            val now = System.currentTimeMillis()
            val next: MeridianEvent? = events.map { it to it.nextOccurrence(now) }
                .filter { (_, occ) -> occ >= now - 1_000L }
                .minByOrNull { it.second }?.first
            if (next == null) {
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_empty))
                views.setTextViewText(R.id.widget_remaining, "Open Meridian to add an event")
                views.setProgressBar(R.id.widget_progress, 1000, 0, false)
            } else {
                val occ = next.nextOccurrence(now)
                views.setTextViewText(R.id.widget_title, next.title)
                views.setTextViewText(R.id.widget_remaining, "${next.formattedDate(occ)} · ${formatRemaining(occ - now)}")
                views.setProgressBar(R.id.widget_progress, 1000, (next.progress(now, occ) * 1000).toInt(), false)
            }
            return views
        }
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = NextEventWidget.refresh(context)
}
