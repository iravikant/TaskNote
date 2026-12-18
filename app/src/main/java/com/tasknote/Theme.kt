package com.tasknote

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Default accent: a warm copper. */
const val DefaultAccent = 0xFFA8623AL

private val Light = lightColorScheme(
    primary = Color(DefaultAccent), onPrimary = Color.White,
    secondary = Color(0xFF8A6A4F), secondaryContainer = Color(0xFFF1DFCF), onSecondaryContainer = Color(0xFF3A2414),
    tertiary = Color(0xFFD98A2B), error = Color(0xFFC0392B),
    background = Color(0xFFEFEAE4), onBackground = Color(0xFF2B1F18),
    surface = Color(0xFFFFFCF9), onSurface = Color(0xFF2B1F18), onSurfaceVariant = Color(0xFF5E4F45),
    surfaceContainerHighest = Color(0xFFFFFCF9), surfaceContainerHigh = Color(0xFFFFFCF9), surfaceContainer = Color(0xFFFFFCF9), surfaceContainerLow = Color(0xFFFFFCF9),
    surfaceVariant = Color(0xFFEADFD5), outline = Color(0xFF8A7A6E), outlineVariant = Color(0xFFE2D6CB), surfaceTint = Color.Transparent
)
private val Dark = darkColorScheme(
    primary = Color(0xFFE0A074), onPrimary = Color(0xFF2A160B),
    secondary = Color(0xFFD4B193), secondaryContainer = Color(0xFF4A3626), onSecondaryContainer = Color(0xFFF1DFCF),
    tertiary = Color(0xFFFFB36B), error = Color(0xFFFF8A80),
    background = Color(0xFF130E0B), onBackground = Color(0xFFF2E8DF),
    surface = Color(0xFF1F1813), onSurface = Color(0xFFF2E8DF), onSurfaceVariant = Color(0xFFCDBBAD),
    surfaceContainerHighest = Color(0xFF2A211B), surfaceContainerHigh = Color(0xFF261D17), surfaceContainer = Color(0xFF211914), surfaceContainerLow = Color(0xFF1B1511),
    surfaceVariant = Color(0xFF2D241D), outline = Color(0xFFA8978A), outlineVariant = Color(0xFF3B2F26), surfaceTint = Color.Transparent
)
private val Type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp)
)
private val Round = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun isDarkTheme(mode: String): Boolean = mode == "Dark" || (mode == "System" && isSystemInDarkTheme())

@Composable
fun TaskNoteTheme(mode: String = "System", accent: Long = DefaultAccent, content: @Composable () -> Unit) {
    val dark = isDarkTheme(mode)
    val color = Color(accent)
    val scheme = if (dark) Dark.copy(
        primary = lerp(color, Color.White, 0.45f),
        primaryContainer = lerp(color, Color.Black, 0.45f), onPrimaryContainer = Color.White
    ) else Light.copy(
        primary = color,
        primaryContainer = lerp(color, Color.White, 0.85f), onPrimaryContainer = lerp(color, Color.Black, 0.3f)
    )
    CompositionLocalProvider(LocalBrand provides brandFor(color)) {
        MaterialTheme(scheme, shapes = Round, typography = Type, content = content)
    }
}
