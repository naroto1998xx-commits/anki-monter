package com.anki.stepbystep.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anki.stepbystep.data.prefs.Settings

/**
 * Visual language: "anki monter — Aurora".
 * Near-black canvas, an electric violet -> cyan brand gradient for actions,
 * lime for progress and coral for things that need attention.
 * Large soft radii and flat, borderless surfaces give the modern look.
 */
val Violet = Color(0xFF8B5CF6)
val VioletSoft = Color(0xFFC4B5FD)
val Cyan = Color(0xFF22D3EE)
val Lime = Color(0xFFA3E635)
val Coral = Color(0xFFFF7A90)
val Sun = Color(0xFFFFC857)

// Names kept from v1 so every screen keeps compiling; they now map to the new palette.
val Indigo = Violet
val IndigoSoft = VioletSoft
val Amber = Sun
val Emerald = Lime
val Rose = Coral
val InkDark = Color(0xFF0A0A12)
val SurfaceDark = Color(0xFF15151F)
val SurfaceDarkHigh = Color(0xFF22222F)

/** Brand gradient used by hero cards, the primary button and the nav indicator. */
val BrandGradient: Brush
    get() = Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFF6366F1), Color(0xFF06B6D4)))

val BrandGradientSoft: Brush
    get() = Brush.linearGradient(listOf(Violet.copy(alpha = 0.22f), Cyan.copy(alpha = 0.16f)))

private val DarkColors = darkColorScheme(
    primary = VioletSoft,
    onPrimary = Color(0xFF1E0B4B),
    primaryContainer = Color(0xFF3B2A7A),
    onPrimaryContainer = Color(0xFFF1EDFF),
    secondary = Cyan,
    onSecondary = Color(0xFF00262E),
    tertiary = Lime,
    background = InkDark,
    onBackground = Color(0xFFF4F4FA),
    surface = SurfaceDark,
    onSurface = Color(0xFFF4F4FA),
    surfaceVariant = SurfaceDarkHigh,
    onSurfaceVariant = Color(0xFFA9A9BE),
    error = Coral,
    outline = Color(0xFF2E2E3E)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE7FF),
    onPrimaryContainer = Color(0xFF22104F),
    secondary = Color(0xFF0E7490),
    onSecondary = Color.White,
    tertiary = Color(0xFF4D7C0F),
    background = Color(0xFFF6F5FB),
    onBackground = Color(0xFF14131C),
    surface = Color.White,
    onSurface = Color(0xFF14131C),
    surfaceVariant = Color(0xFFEFEDF7),
    onSurfaceVariant = Color(0xFF5B5970),
    error = Color(0xFFD9365A),
    outline = Color(0xFFE2DFEE)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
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
        shapes = AppShapes,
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
        shapes = AppShapes,
        content = content
    )
}
