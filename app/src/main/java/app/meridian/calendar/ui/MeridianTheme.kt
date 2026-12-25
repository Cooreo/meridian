package app.meridian.calendar.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.R
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.data.ThemeMode
import app.meridian.calendar.model.Category

/**
 * Event-horizon design system: near-black void, warm off-white ivory, one amber
 * accent and cool blue reserved for "Now" and rare secondary signals.
 */
object MeridianColors {
    val Void = Color(0xFF08090C)
    val Surface = Color(0xFF111318)
    val SurfaceElevated = Color(0xFF1A1D24)
    val Ivory = Color(0xFFF3EFE6)
    val Muted = Color(0xFF9D988E)
    val Amber = Color(0xFFE9A24B)
    val AmberBright = Color(0xFFFFC97A)
    val AmberDeep = Color(0xFF8F531B)
    val Blue = Color(0xFF6D9EC7)
    val BlueDeep = Color(0xFF24425C)
    val Hairline = Color(0xFF292D36)

    val Paper = Color(0xFFF6F2EA)
    val PaperSurface = Color(0xFFFFFCF6)
    val Ink = Color(0xFF171512)
    val MutedLight = Color(0xFF6B655C)
    val AmberInk = Color(0xFFB06418)
    val BlueInk = Color(0xFF3B6E99)
    val HairlineLight = Color(0xFFDCD5C8)

    // Category tints within the same restrained horizon palette.
    val CatWork = Color(0xFFE9A24B)
    val CatPersonal = Color(0xFFD9C4A3)
    val CatMilestone = Color(0xFFFFC97A)
    val CatTravel = Color(0xFF6D9EC7)
    val CatFinance = Color(0xFF9E9AB8)
    val CatHealth = Color(0xFFC98A7A)
    val CatOther = Color(0xFF8E949E)

    fun category(category: Category): Color = when (category) {
        Category.WORK -> CatWork
        Category.PERSONAL -> CatPersonal
        Category.MILESTONE -> CatMilestone
        Category.TRAVEL -> CatTravel
        Category.FINANCE -> CatFinance
        Category.HEALTH -> CatHealth
        Category.OTHER -> CatOther
    }

    // Legacy aliases retained for callers transitioning to the new token set.
    val Navy get() = Void
    val Graphite get() = Surface
    val GraphiteLight get() = SurfaceElevated
    val Accent get() = Amber
    val AccentStrong get() = AmberInk
    val TextDark get() = Ivory
    val MutedDark get() = Muted
    val OutlineDark get() = Hairline
    val TextLight get() = Ink
    val OutlineLight get() = HairlineLight
}

val MeridianDisplayFont = FontFamily(
    Font(R.font.display_medium, FontWeight.Medium),
    Font(R.font.display_bold, FontWeight.Bold)
)
val MeridianBodyFont = FontFamily(
    Font(R.font.body_regular, FontWeight.Normal),
    Font(R.font.body_medium, FontWeight.Medium),
    Font(R.font.body_semibold, FontWeight.SemiBold)
)
/** Monospace guarantees tabular, non-jittering countdown digits. */
val MeridianTabularFont = FontFamily(
    Font(R.font.mono_regular, FontWeight.Normal),
    Font(R.font.mono_medium, FontWeight.Medium)
)

object MeridianType {
    val Display = TextStyle(fontFamily = MeridianDisplayFont, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 46.sp)
    val Headline = TextStyle(fontFamily = MeridianDisplayFont, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 33.sp)
    val Title = TextStyle(fontFamily = MeridianDisplayFont, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 24.sp)
    val Body = TextStyle(fontFamily = MeridianBodyFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
    val BodyMedium = TextStyle(fontFamily = MeridianBodyFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
    val Caption = TextStyle(fontFamily = MeridianBodyFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp)
    val Eyebrow = TextStyle(fontFamily = MeridianBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 14.sp)
    val Countdown = TextStyle(fontFamily = MeridianTabularFont, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp)
    val CountdownCompact = TextStyle(fontFamily = MeridianTabularFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp)
}

object MeridianSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object MeridianShapes {
    val panel = RoundedCornerShape(18.dp)
    val card = RoundedCornerShape(14.dp)
    val chip = RoundedCornerShape(999.dp)
    val sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
}

private val DarkScheme = darkColorScheme(
    primary = MeridianColors.Amber,
    onPrimary = MeridianColors.Void,
    primaryContainer = Color(0xFF362614),
    onPrimaryContainer = MeridianColors.AmberBright,
    secondary = MeridianColors.Blue,
    onSecondary = MeridianColors.Void,
    secondaryContainer = MeridianColors.BlueDeep,
    onSecondaryContainer = Color(0xFFDCE9F5),
    tertiary = MeridianColors.CatPersonal,
    onTertiary = MeridianColors.Void,
    background = MeridianColors.Void,
    onBackground = MeridianColors.Ivory,
    surface = MeridianColors.Surface,
    onSurface = MeridianColors.Ivory,
    surfaceVariant = MeridianColors.SurfaceElevated,
    onSurfaceVariant = MeridianColors.Muted,
    outline = MeridianColors.Hairline,
    outlineVariant = MeridianColors.Hairline,
    error = Color(0xFFE08072),
    onError = MeridianColors.Void,
    scrim = Color(0xCC050608)
)

private val LightScheme = lightColorScheme(
    primary = MeridianColors.AmberInk,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF5DFC0),
    onPrimaryContainer = Color(0xFF4A2A09),
    secondary = MeridianColors.BlueInk,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE9F3),
    onSecondaryContainer = Color(0xFF173449),
    tertiary = Color(0xFF9B7545),
    onTertiary = Color.White,
    background = MeridianColors.Paper,
    onBackground = MeridianColors.Ink,
    surface = MeridianColors.PaperSurface,
    onSurface = MeridianColors.Ink,
    surfaceVariant = Color(0xFFECE6DA),
    onSurfaceVariant = MeridianColors.MutedLight,
    outline = MeridianColors.HairlineLight,
    outlineVariant = Color(0xFFE7E0D4),
    error = Color(0xFFB44C3D),
    onError = Color.White,
    scrim = Color(0x99171512)
)

private val AppTypography = Typography(
    displayLarge = MeridianType.Display,
    displayMedium = MeridianType.Headline,
    displaySmall = MeridianType.Title,
    headlineLarge = MeridianType.Headline,
    headlineMedium = MeridianType.Title,
    headlineSmall = MeridianType.Title,
    titleLarge = MeridianType.Title,
    titleMedium = MeridianType.BodyMedium,
    titleSmall = MeridianType.Caption,
    bodyLarge = MeridianType.Body,
    bodyMedium = MeridianType.Body,
    bodySmall = MeridianType.Caption,
    labelLarge = MeridianType.BodyMedium,
    labelMedium = MeridianType.Caption,
    labelSmall = MeridianType.Eyebrow
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = MeridianShapes.card,
    large = MeridianShapes.panel,
    extraLarge = MeridianShapes.sheet
)

@Composable
fun isMeridianDark(override: ThemeMode? = null): Boolean {
    val context = LocalContext.current
    val settings = remember(context) { SettingsStore(context) }
    return when (override ?: settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

@Composable
fun MeridianTheme(themeMode: ThemeMode? = null, content: @Composable () -> Unit) {
    val dark = isMeridianDark(themeMode)
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

/** Returns animation duration in ms; 0 when the user prefers reduced motion. */
@Composable
fun rememberMotionMs(compactOverride: Boolean = false): Int {
    val context: Context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val compact = compactOverride || SettingsStore(context).compactMotion
        if (compact || scale <= 0.01f) 0 else 320
    }
}
