package app.meridian.calendar.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.meridian.calendar.MeridianApplication
import app.meridian.calendar.R
import app.meridian.calendar.data.EventStore
import app.meridian.calendar.model.Category
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.formatSpokenRemaining
import app.meridian.calendar.model.nextOccurrence
import app.meridian.calendar.widget.NextEventWidget
import java.time.ZonedDateTime
import java.util.UUID

object ReminderScheduler {
    const val CHANNEL_ID = "meridian-reminders"
    const val ACTION_REMINDER = "app.meridian.calendar.REMINDER"
    const val ACTION_COMPLETION = "app.meridian.calendar.COMPLETION"
    const val ACTION_SNOOZE = "app.meridian.calendar.SNOOZE"
    const val EXTRA_SNOOZE_MINUTES = "snooze_minutes"
    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_OCCURRENCE = "occurrence_ms"

    fun rescheduleAll(context: Context) {
        val app = MeridianApplication.from(context.applicationContext as android.app.Application)
        val store = app.events
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelAll(context, alarmManager)
        val now = System.currentTimeMillis()
        store.events.value.forEach { event ->
            val occurrence = event.nextOccurrence(now)
            event.reminderSeconds.forEach { offset ->
                val trigger = occurrence - offset * 1000L
                if (trigger >= now - 500L) {
                    scheduleExact(context, alarmManager, ACTION_REMINDER, event.id, trigger, occurrence, offset)
                }
            }
            // Completion alarm updates the progress bar and hands over to the next event.
            scheduleExact(context, alarmManager, ACTION_COMPLETION, event.id, occurrence, occurrence, 0)
        }
        NextEventWidget.refresh(context)
    }

    private fun cancelAll(context: Context, am: AlarmManager) {
        val prefs = context.getSharedPreferences("meridian-alarms", Context.MODE_PRIVATE)
        prefs.getStringSet("active", emptySet())?.forEach { entry ->
            val parts = entry.split("|")
            if (parts.size != 2) return@forEach
            val code = parts[0].toIntOrNull() ?: return@forEach
            val pi = PendingIntent.getBroadcast(
                context, code, Intent(context, ReminderReceiver::class.java).apply { action = parts[1] },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) am.cancel(pi)
        }
        prefs.edit().clear().apply()
    }

    private fun rememberAlarm(context: Context, requestCode: Int, action: String) {
        val prefs = context.getSharedPreferences("meridian-alarms", Context.MODE_PRIVATE)
        val set = prefs.getStringSet("active", emptySet())?.toMutableSet() ?: mutableSetOf()
        set.add("$requestCode|$action")
        prefs.edit().putStringSet("active", set).apply()
    }

    private fun scheduleExact(
        context: Context, am: AlarmManager, action: String, eventId: String,
        triggerAtMs: Long, occurrenceMs: Long, offsetSeconds: Int
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_OCCURRENCE, occurrenceMs)
            putExtra("offset_seconds", offsetSeconds)
        }
        val requestCode = (action.hashCode() * 31 + eventId.hashCode() * 7 + offsetSeconds).let { kotlin.math.abs(it) }
        val pi = PendingIntent.getBroadcast(
            context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            rememberAlarm(context, requestCode, action)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            rememberAlarm(context, requestCode, action)
        }
    }

    fun showNotification(context: Context, event: MeridianEvent, occurrenceMs: Long, offsetSeconds: Int) {
        val remaining = formatSpokenRemaining(occurrenceMs - System.currentTimeMillis())
        val title = if (offsetSeconds == 0) event.title else "${event.title} — $remaining"
        val text = "Category: ${event.category.label} · ${event.formattedDate(occurrenceMs)}"
        val intent = Intent(context, Class.forName("app.meridian.calendar.MainActivity")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("event_id", event.id)
        }
        val pi = PendingIntent.getActivity(
            context, event.id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        fun snoozeIntent(minutes: Int): PendingIntent = PendingIntent.getBroadcast(
            context, kotlin.math.abs(event.id.hashCode() + offsetSeconds * 31 + minutes),
            Intent(context, SnoozeReceiver::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_EVENT_ID, event.id)
                putExtra(EXTRA_OCCURRENCE, occurrenceMs)
                putExtra(EXTRA_SNOOZE_MINUTES, minutes)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_meridian)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + if (event.notes.isBlank()) "" else "\n${event.notes}"))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setVibrate(longArrayOf(0, 120, 80, 120))
            .addAction(R.drawable.ic_stat_meridian, "Snooze 10m", snoozeIntent(10))
            .addAction(R.drawable.ic_stat_meridian, "Snooze 1h", snoozeIntent(60))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(kotlin.math.abs(event.id.hashCode() + offsetSeconds), notification) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val eventId = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_ID) ?: return
        val app = MeridianApplication.from(context.applicationContext as android.app.Application)
        val event = app.events.get(eventId) ?: return
        val occurrence = intent.getLongExtra(ReminderScheduler.EXTRA_OCCURRENCE, event.nextOccurrence())
        if (action == ReminderScheduler.ACTION_REMINDER) {
            val offset = intent.getIntExtra("offset_seconds", 0)
            ReminderScheduler.showNotification(context, event, occurrence, offset)
        }
        // Re-arm all alarms so repeating events advance and fired one-shots are cleared.
        ReminderScheduler.rescheduleAll(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.rescheduleAll(context)
    }
}

/** Schedules a snoozed reminder using an exact alarm where permitted. */
class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_SNOOZE) return
        val eventId = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_ID) ?: return
        val occurrence = intent.getLongExtra(ReminderScheduler.EXTRA_OCCURRENCE, System.currentTimeMillis())
        val minutes = intent.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, 10).coerceIn(1, 1440)
        val trigger = System.currentTimeMillis() + minutes * 60_000L
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context, kotlin.math.abs(eventId.hashCode() + 7919 + minutes),
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderScheduler.ACTION_REMINDER
                putExtra(ReminderScheduler.EXTRA_EVENT_ID, eventId)
                putExtra(ReminderScheduler.EXTRA_OCCURRENCE, occurrence)
                putExtra("offset_seconds", 0)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
        runCatching {
            androidx.core.app.NotificationManagerCompat.from(context).cancel(
                kotlin.math.abs(eventId.hashCode() + minutes)
            )
        }
    }
}
