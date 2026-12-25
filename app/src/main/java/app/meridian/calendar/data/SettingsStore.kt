package app.meridian.calendar.data

import android.content.Context
import androidx.core.content.edit
import app.meridian.calendar.data.EventStore
import app.meridian.calendar.model.MeridianEvent
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, DARK, LIGHT }

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("meridian-settings", Context.MODE_PRIVATE)

    var addressName: String
        get() = prefs.getString("address_name", "Boss") ?: "Boss"
        set(value) = prefs.edit { putString("address_name", value.trim().ifEmpty { "Boss" }) }

    var voiceMuted: Boolean
        get() = prefs.getBoolean("voice_muted", false)
        set(value) = prefs.edit { putBoolean("voice_muted", value) }

    var blobEnabled: Boolean
        get() = prefs.getBoolean("blob_enabled", true)
        set(value) = prefs.edit { putBoolean("blob_enabled", value) }

    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM") }
            .getOrDefault(ThemeMode.SYSTEM)
        set(value) = prefs.edit { putString("theme_mode", value.name) }

    var compactMotion: Boolean
        get() = prefs.getBoolean("compact_motion", false)
        set(value) = prefs.edit { putBoolean("compact_motion", value) }

    var pinnedEventId: String?
        get() = prefs.getString("pinned_event_id", null)
        set(value) = if (value == null) prefs.edit { remove("pinned_event_id") }
                     else prefs.edit { putString("pinned_event_id", value) }

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(value) = prefs.edit { putBoolean("onboarding_done", value) }

    var templates: List<MeridianEvent>
        get() = runCatching {
            val arr = JSONArray(prefs.getString("templates", "[]") ?: "[]")
            (0 until arr.length()).mapNotNull { i ->
                runCatching { EventStore.deserialize(arr.getJSONObject(i)) }.getOrNull()
            }
        }.getOrDefault(emptyList())
        set(value) {
            val arr = JSONArray()
            value.take(12).forEach { arr.put(EventStore.serialize(it)) }
            prefs.edit { putString("templates", arr.toString()) }
        }

    /** True only on the first cold creation of MainActivity in this process. */
    var blobShownThisProcess: Boolean
        get() = shownInProcess
        set(value) { shownInProcess = value }

    companion object {
        private var shownInProcess = false
    }
}
