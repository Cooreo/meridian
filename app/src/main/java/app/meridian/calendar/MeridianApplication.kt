package app.meridian.calendar

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import app.meridian.calendar.data.EventStore
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.reminders.ReminderScheduler
import app.meridian.calendar.voice.AndroidTtsEngine

class MeridianApplication : Application() {
    lateinit var events: EventStore private set
    lateinit var settings: SettingsStore private set
    lateinit var tts: AndroidTtsEngine private set

    override fun onCreate() {
        super.onCreate()
        events = EventStore(this)
        settings = SettingsStore(this)
        tts = AndroidTtsEngine(this)
        createChannel()
        ReminderScheduler.rescheduleAll(this)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(
            ReminderScheduler.CHANNEL_ID,
            getString(R.string.channel_reminders),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_reminders_desc)
            enableVibration(true)
            setBypassDnd(true)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        fun from(application: Application): MeridianApplication = application as MeridianApplication
    }
}
