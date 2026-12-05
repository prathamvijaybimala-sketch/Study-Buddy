package com.studybuddy.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.studybuddy.app.domain.SubjectColors
import com.studybuddy.app.domain.ThemeMode

@Immutable
data class StudyBuddyPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textFaint: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentText: Color,
    val ok: Color,
    val okSoft: Color,
    val okText: Color,
    val warn: Color,
    val warnSoft: Color,
    val warnText: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerText: Color
)

private val DarkPalette = StudyBuddyPalette(
    isDark = true,
    bg = Color(0xFF0D1014),
    surface = Color(0xFF14181E),
    surfaceElevated = Color(0xFF1B212A),
    border = Color(0xFF262D38),
    borderStrong = Color(0xFF354052),
    textPrimary = Color(0xFFE8ECF2),
    textSecondary = Color(0xFF9AA6B8),
    textFaint = Color(0xFF6B7686),
    accent = Color(0xFF6D8CFF),
    accentSoft = Color(0x246D8CFF),
    accentText = Color(0xFFA8BAFF),
    ok = Color(0xFF3ECF8E),
    okSoft = Color(0x243ECF8E),
    okText = Color(0xFF9DF0C8),
    warn = Color(0xFFF5B544),
    warnSoft = Color(0x24F5B544),
    warnText = Color(0xFFFFD791),
    danger = Color(0xFFFF6B6B),
    dangerSoft = Color(0x24FF6B6B),
    dangerText = Color(0xFFFFB3B3)
)

private val LightPalette = StudyBuddyPalette(
    isDark = false,
    bg = Color(0xFFF3F5F9),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEDF0F6),
    border = Color(0xFFD8DFE9),
    borderStrong = Color(0xFFB9C4D6),
    textPrimary = Color(0xFF1D2532),
    textSecondary = Color(0xFF4D5C74),
    textFaint = Color(0xFF7D8BA0),
    accent = Color(0xFF3B62E8),
    accentSoft = Color(0x1A3B62E8),
    accentText = Color(0xFF2F4FC0),
    ok = Color(0xFF178A56),
    okSoft = Color(0x1A178A56),
    okText = Color(0xFF146C44),
    warn = Color(0xFFA86E06),
    warnSoft = Color(0x33F5B544),
    warnText = Color(0xFF8A5C04),
    danger = Color(0xFFD64545),
    dangerSoft = Color(0x1FFF6B6B),
    dangerText = Color(0xFFB23636)
)

val LocalStudyPalette = staticCompositionLocalOf { DarkPalette }

data class SubjectComposeColors(
    val base: Color,
    val soft: Color,
    val text: Color
)

fun subjectComposeColors(subjectId: String, isDark: Boolean): SubjectComposeColors {
    val hue = SubjectColors.hueFor(subjectId)
    return SubjectComposeColors(
        base = Color.hsl(hue.hue, hue.sat, if (isDark) 0.66f else 0.40f),
        soft = Color.hsl(hue.hue, hue.sat, if (isDark) 0.22f else 0.89f),
        text = Color.hsl(hue.hue, hue.sat, if (isDark) 0.80f else 0.26f)
    )
}

val WarmSerifStyle = TextStyle(
    fontFamily = FontFamily.Serif,
    fontStyle = FontStyle.Italic,
    fontSize = 15.sp,
    lineHeight = 22.sp
)

val TabularNumberStyle = TextStyle(
    fontFeatureSettings = "tnum"
)

private val StudyBuddyTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

private fun StudyBuddyPalette.toMaterialColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF0B0E13),
        primaryContainer = accentSoft,
        onPrimaryContainer = accentText,
        secondary = ok,
        onSecondary = Color(0xFF08120D),
        secondaryContainer = okSoft,
        onSecondaryContainer = okText,
        background = bg,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        outline = border,
        outlineVariant = borderStrong,
        error = danger,
        onError = Color.White,
        errorContainer = dangerSoft,
        onErrorContainer = dangerText
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = accentSoft,
        onPrimaryContainer = accentText,
        secondary = ok,
        onSecondary = Color.White,
        secondaryContainer = okSoft,
        onSecondaryContainer = okText,
        background = bg,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        outline = border,
        outlineVariant = borderStrong,
        error = danger,
        onError = Color.White,
        errorContainer = dangerSoft,
        onErrorContainer = dangerText
    )
}

@Composable
fun StudyBuddyTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val palette = if (themeMode == ThemeMode.DARK) DarkPalette else LightPalette
    CompositionLocalProvider(LocalStudyPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toMaterialColorScheme(),
            typography = StudyBuddyTypography,
            content = content
        )
    }
}
