package org.mindenit.glidephone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Meridian roles that the Material [androidx.compose.material3.ColorScheme] does not model. */
@Immutable
data class GlideColors(
    /** sunken-bg: touch surfaces and wells. */
    val tonal: Color,
    /** line: card and row hairlines. */
    val cardBorder: Color,
    val card: Color,
    val fill: Color,
    val fgMuted: Color,
    /** segment-thumb: the selected part of a segmented control. */
    val segmentThumb: Color,
    val connectedContainer: Color,
    val onConnected: Color,
    val connectedDot: Color,
    val warn: Color,
    val warnContainer: Color,
    val alertContainer: Color,
    val onAlert: Color,
    val deepAccent: Color,
    val termBg: Color,
    val termFg: Color,
    val termAccent: Color,
)

private val LightGlideColors = GlideColors(
    tonal = SunkenBgLight, cardBorder = LineLight, card = CardBgLight, fill = Fill1Light, fgMuted = Fg3Light, segmentThumb = CardBgLight,
    connectedContainer = OkSoftLight, onConnected = OkLight, connectedDot = OkLight,
    warn = WarnLight, warnContainer = WarnSoftLight,
    alertContainer = DangerSoftLight, onAlert = DangerLight, deepAccent = Blue5,
    termBg = TermBgLight, termFg = TermFgLight, termAccent = TermAccentLight,
)

private val DarkGlideColors = GlideColors(
    tonal = SunkenBgDark, cardBorder = LineDark, card = CardBgDark, fill = Fill1Dark, fgMuted = Fg3Dark, segmentThumb = Fill3Dark,
    connectedContainer = OkSoftDark, onConnected = OkDark, connectedDot = OkDark,
    warn = WarnDark, warnContainer = WarnSoftDark,
    alertContainer = DangerSoftDark, onAlert = DangerDark, deepAccent = Blue1,
    termBg = TermBgDark, termFg = TermFgDark, termAccent = TermAccentDark,
)

val LocalGlideColors = staticCompositionLocalOf { LightGlideColors }

private val LightColorScheme = lightColorScheme(
    primary = Blue3,
    onPrimary = Color.White,
    primaryContainer = Blue0,
    onPrimaryContainer = Blue5,
    inversePrimary = Blue2,
    secondary = Blue4,
    onSecondary = Color.White,
    secondaryContainer = Blue0,
    onSecondaryContainer = Blue5,
    tertiary = OkLight,
    onTertiary = Color.White,
    tertiaryContainer = OkSoftLight,
    onTertiaryContainer = OkLight,
    background = WinBgLight,
    onBackground = Fg1Light,
    surface = WinBgLight,
    onSurface = Fg1Light,
    surfaceVariant = SunkenBgLight,
    onSurfaceVariant = Fg2Light,
    surfaceTint = Color.Transparent,
    surfaceBright = CardBgLight,
    surfaceDim = SunkenBgLight,
    surfaceContainerLowest = CardBgLight,
    surfaceContainerLow = BarBgLight,
    surfaceContainer = BarBgLight,
    surfaceContainerHigh = CardBgLight,
    surfaceContainerHighest = SunkenBgLight,
    inverseSurface = InverseBgLight,
    inverseOnSurface = InverseFgLight,
    error = DangerLight,
    onError = Color.White,
    errorContainer = DangerSoftLight,
    onErrorContainer = DangerLight,
    outline = Line2Light,
    outlineVariant = LineLight,
    scrim = Color(0x521B1A17),
)

// Dark keeps blue-2 as the accent so accent text and links stay readable on the dark surfaces.
private val DarkColorScheme = darkColorScheme(
    primary = Blue2,
    onPrimary = Color(0xFF0B1B33),
    primaryContainer = AccSoftDark,
    onPrimaryContainer = Blue1,
    inversePrimary = Blue3,
    secondary = Blue1,
    onSecondary = Color(0xFF0B1B33),
    secondaryContainer = AccSoftDark,
    onSecondaryContainer = Blue1,
    tertiary = OkDark,
    onTertiary = Color(0xFF0B2A1A),
    tertiaryContainer = OkSoftDark,
    onTertiaryContainer = OkDark,
    background = WinBgDark,
    onBackground = Fg1Dark,
    surface = WinBgDark,
    onSurface = Fg1Dark,
    surfaceVariant = SunkenBgDark,
    onSurfaceVariant = Fg2Dark,
    surfaceTint = Color.Transparent,
    surfaceBright = CardBgDark,
    surfaceDim = SunkenBgDark,
    surfaceContainerLowest = SunkenBgDark,
    surfaceContainerLow = Color(0xFF232227),
    surfaceContainer = BarBgDark,
    surfaceContainerHigh = PopoverBgDark,
    surfaceContainerHighest = Color(0xFF38373D),
    inverseSurface = InverseBgDark,
    inverseOnSurface = InverseFgDark,
    error = DangerDark,
    onError = Color(0xFF1B1A17),
    errorContainer = DangerSoftDark,
    onErrorContainer = DangerDark,
    outline = Line2Dark,
    outlineVariant = LineDark,
    scrim = Color(0x99000000),
)

// Meridian radii: R2 8 for buttons and fields, R3 12 for cards and tiles, R4 18 for sheets.
private val GlideShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

/** Meridian R2 for buttons: Material's default pill shape is not part of the system. */
val ButtonShape = RoundedCornerShape(8.dp)

@Composable
fun GlidePhoneTheme(
    darkTheme: Boolean = when (AppTheme.current(androidx.compose.ui.platform.LocalContext.current)) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        else -> isSystemInDarkTheme()
    },
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val glideColors = if (darkTheme) DarkGlideColors else LightGlideColors
    androidx.compose.runtime.CompositionLocalProvider(LocalGlideColors provides glideColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = GlideShapes,
            content = content,
        )
    }
}


/** KDE Connect's app theme setting (KEY_APP_THEME): light, dark or follow the system. */
object AppTheme {
    const val SYSTEM = "follow_system"
    const val LIGHT = "light"
    const val DARK = "dark"
    private val state = androidx.compose.runtime.mutableStateOf<String?>(null)

    private fun prefs(context: android.content.Context) =
        context.applicationContext.getSharedPreferences("glide_setup", android.content.Context.MODE_PRIVATE)

    fun current(context: android.content.Context): String =
        state.value ?: (prefs(context).getString("theme_pref", SYSTEM) ?: SYSTEM).also { state.value = it }

    fun set(context: android.content.Context, value: String) {
        prefs(context).edit().putString("theme_pref", value).apply()
        state.value = value
    }
}
