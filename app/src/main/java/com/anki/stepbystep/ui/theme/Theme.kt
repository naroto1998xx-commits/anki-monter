package com.anki.stepbystep.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.anki.stepbystep.data.prefs.Settings

/**
 * Visual language: "Midnight Study Desk".
 * Deep navy keeps the app calm during focused sessions; indigo marks action,
 * amber marks momentum, and emerald confirms progress.
 */
val Indigo = Color(0xFF8B80FF)
val IndigoSoft = Color(0xFFB8B0FF)
val Amber = Color(0xFFFFC46B)
val Emerald = Color(0xFF67E8C1)
val Rose = Color(0xFFFF8FA3)
val InkDark = Color(0xFF080F1F)
val SurfaceDark = Color(0xFF121C33)
val SurfaceDarkHigh = Color(0xFF1E2D4D)

private val DarkColors = darkColorScheme(
    primary = IndigoSoft,
    onPrimary = Color(0xFF17133D),
    primaryContainer = Color(0xFF4A3F9E),
    onPrimaryContainer = Color(0xFFE9EBFF),
    secondary = Color(0xFF73E6D0),
    onSecondary = Color(0xFF062B28),
    tertiary = Amber,
    background = InkDark,
    onBackground = Color(0xFFF2F4FF),
    surface = SurfaceDark,
    onSurface = Color(0xFFF2F4FF),
    surfaceVariant = SurfaceDarkHigh,
    onSurfaceVariant = Color(0xFFB4BDD8),
    error = Rose,
    outline = Color(0xFF3B496C)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4D5BE6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E7FF),
    onPrimaryContainer = Color(0xFF12194D),
    secondary = Color(0xFF9A6A00),
    onSecondary = Color.White,
    tertiary = Color(0xFF087A55),
    background = Color(0xFFF5F7FC),
    onBackground = Color(0xFF121625),
    surface = Color.White,
    onSurface = Color(0xFF121625),
    surfaceVariant = Color(0xFFE9ECF7),
    onSurfaceVariant = Color(0xFF505974),
    error = Color(0xFFC63D57),
    outline = Color(0xFFD1D7E8)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, lineHeight = 29.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun AnkiStepTheme(
    themeMode: Int = Settings.THEME_SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        Settings.THEME_DARK -> true
        Settings.THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}

/** The overlay follows the same appearance preference as the main app. */
@Composable
fun OverlayTheme(themeMode: Int = Settings.THEME_DARK, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        Settings.THEME_LIGHT -> false
        Settings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
