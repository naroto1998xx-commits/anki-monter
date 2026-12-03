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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anki.stepbystep.data.prefs.Settings

/**
 * Visual language: "anki monter — NEXUS".
 * The same look as the NEXUS flashcards: warm cream paper, deep navy ink, white boxes with a
 * coloured edge, and small coloured pills for labels. Titles use a serif face like the cards.
 */
val Navy = Color(0xFF1C2541)
val Cream = Color(0xFFFBF8F1)
val Paper = Color(0xFFFFFFFF)
val Sand = Color(0xFFE5E0D4)
val NexusBlue = Color(0xFF1971C2)
val NexusGreen = Color(0xFF2F9E44)
val NexusRed = Color(0xFFC92A2A)
val NexusOrange = Color(0xFFE8590C)
val NexusPurple = Color(0xFF5F3DC4)
val NexusTeal = Color(0xFF0C8599)

// Names kept from earlier versions so every screen keeps compiling; they map to NEXUS colours.
val Violet = NexusBlue
val VioletSoft = Color(0xFF74C0FC)
val Cyan = NexusTeal
val Lime = NexusGreen
val Coral = NexusRed
val Sun = Color(0xFFF08C00)
val Indigo = NexusBlue
val IndigoSoft = VioletSoft
val Amber = Sun
val Emerald = Lime
val Rose = Coral
val InkDark = Color(0xFF16171B)
val SurfaceDark = Color(0xFF1E1F24)
val SurfaceDarkHigh = Color(0xFF2A2C33)

/** Hero cards, the primary button and the nav indicator: navy ink fading into NEXUS blue. */
val BrandGradient: Brush
    get() = Brush.linearGradient(listOf(Navy, Color(0xFF1864AB)))

val BrandGradientSoft: Brush
    get() = Brush.linearGradient(listOf(NexusBlue.copy(alpha = 0.12f), NexusTeal.copy(alpha = 0.08f)))

private val DarkColors = darkColorScheme(
    primary = VioletSoft,
    onPrimary = Navy,
    primaryContainer = Color(0xFF233056),
    onPrimaryContainer = Color(0xFFE7ECF8),
    secondary = Color(0xFF66D9E8),
    onSecondary = Color(0xFF052E33),
    tertiary = Color(0xFF8CE99A),
    background = InkDark,
    onBackground = Color(0xFFEEEEEE),
    surface = SurfaceDark,
    onSurface = Color(0xFFEEEEEE),
    surfaceVariant = SurfaceDarkHigh,
    onSurfaceVariant = Color(0xFFB4B7C0),
    error = Color(0xFFFF8787),
    outline = Color(0xFF3A3C44)
)

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3ECF7),
    onPrimaryContainer = Navy,
    secondary = NexusBlue,
    onSecondary = Color.White,
    tertiary = NexusGreen,
    background = Cream,
    onBackground = Navy,
    surface = Paper,
    onSurface = Navy,
    surfaceVariant = Color(0xFFF3EEE3),
    onSurfaceVariant = Color(0xFF6B7280),
    error = NexusRed,
    outline = Sand
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 21.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp),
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
