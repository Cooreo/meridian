package app.meridian.calendar.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.data.ThemeMode
import app.meridian.calendar.model.Category

object MeridianColors {
    val Navy = Color(0xFF0B1628)
    val Graphite = Color(0xFF1C2532)
    val GraphiteLight = Color(0xFF253244)
    val Accent = Color(0xFF6FA8C7)
    val AccentStrong = Color(0xFF2F6B8F)
    val TextDark = Color(0xFFEAF0F6)
    val MutedDark = Color(0xFF9FB2C7)
    val OutlineDark = Color(0xFF31435B)
    val TextLight = Color(0xFF0B1628)
    val MutedLight = Color(0xFF52667A)
    val OutlineLight = Color(0xFFC3CFD9)

    fun category(category: Category): Color = Color(category.hex)
}

private val DarkScheme = darkColorScheme(
    primary = MeridianColors.Accent,
    onPrimary = MeridianColors.Navy,
    primaryContainer = Color(0xFF1E3A50),
    onPrimaryContainer = MeridianColors.TextDark,
    secondary = MeridianColors.MutedDark,
    onSecondary = MeridianColors.Navy,
    background = MeridianColors.Navy,
    onBackground = MeridianColors.TextDark,
    surface = Color(0xFF121F33),
    onSurface = MeridianColors.TextDark,
    surfaceVariant = MeridianColors.Graphite,
    onSurfaceVariant = MeridianColors.MutedDark,
    outline = MeridianColors.OutlineDark,
    error = Color(0xFFD98A8A)
)

private val LightScheme = lightColorScheme(
    primary = MeridianColors.AccentStrong,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E6F0),
    onPrimaryContainer = Color(0xFF0A2538),
    secondary = MeridianColors.MutedLight,
    onSecondary = Color.White,
    background = Color(0xFFF4F6F8),
    onBackground = MeridianColors.TextLight,
    surface = Color.White,
    onSurface = MeridianColors.TextLight,
    surfaceVariant = Color(0xFFE8EDF2),
    onSurfaceVariant = MeridianColors.MutedLight,
    outline = MeridianColors.OutlineLight,
    error = Color(0xFFB04848)
)

@Composable
fun MeridianTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val dark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = Typography(),
        content = content
    )
}

/** Returns animation duration in ms; 0 when the user prefers reduced motion. */
@Composable
fun rememberMotionMs(): Int {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val compact = SettingsStore(context).compactMotion
        if (compact || scale <= 0.01f) 0 else 320
    }
}
