package app.meridian.calendar.data

import android.content.Context
import androidx.core.content.edit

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

    /** True only on the first cold creation of MainActivity in this process. */
    var blobShownThisProcess: Boolean
        get() = shownInProcess
        set(value) { shownInProcess = value }

    companion object {
        private var shownInProcess = false
    }
}
