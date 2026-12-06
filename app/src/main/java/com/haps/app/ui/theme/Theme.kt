package com.haps.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.haps.app.R
import com.haps.app.ui.ThemeMode

private val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_bold, FontWeight.SemiBold),
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = size + 8) =
    TextStyle(fontFamily = Vazir, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val HapsTypography = Typography(
    displaySmall = style(34, FontWeight.Bold, 44),
    headlineMedium = style(26, FontWeight.Bold, 36),
    headlineSmall = style(22, FontWeight.Bold, 32),
    titleLarge = style(20, FontWeight.Bold, 30),
    titleMedium = style(16, FontWeight.Medium, 26),
    titleSmall = style(14, FontWeight.Medium, 22),
    bodyLarge = style(16, line = 26),
    bodyMedium = style(14, line = 23),
    bodySmall = style(12, line = 19),
    labelLarge = style(14, FontWeight.Medium, 20),
    labelMedium = style(12, FontWeight.Medium, 18),
    labelSmall = style(11, FontWeight.Medium, 16),
)

private val HapsShapes = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E6FF), onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0E9AA7), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E6FF), onSecondaryContainer = Color(0xFF1E1B4B),
    background = Color(0xFFF6F7FB), onBackground = Color(0xFF111827),
    surface = Color.White, onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEEF0F6), onSurfaceVariant = Color(0xFF626A7C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F7FB),
    surfaceContainer = Color(0xFFF1F2F8), surfaceContainerHigh = Color(0xFFECEEF5),
    surfaceContainerHighest = Color(0xFFE6E9F2),
    outline = Color(0xFFB8BECC), outlineVariant = Color(0xFFE4E7EF),
    error = Color(0xFFDC3545), onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9199FF), onPrimary = Color(0xFF14164A),
    primaryContainer = Color(0xFF2B3085), onPrimaryContainer = Color(0xFFE3E6FF),
    secondary = Color(0xFF4FD1DC), onSecondary = Color(0xFF00363B),
    secondaryContainer = Color(0xFF2B3085), onSecondaryContainer = Color(0xFFE3E6FF),
    background = Color(0xFF0D0F14), onBackground = Color(0xFFE8EAF1),
    surface = Color(0xFF161922), onSurface = Color(0xFFE8EAF1),
    surfaceVariant = Color(0xFF212633), onSurfaceVariant = Color(0xFF9AA2B5),
    surfaceContainerLowest = Color(0xFF0D0F14), surfaceContainerLow = Color(0xFF12141B),
    surfaceContainer = Color(0xFF1A1D27), surfaceContainerHigh = Color(0xFF212633),
    surfaceContainerHighest = Color(0xFF2A3040),
    outline = Color(0xFF454C5E), outlineVariant = Color(0xFF2A2F3C),
    error = Color(0xFFF87171), onError = Color(0xFF3B0A0A),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun HapsTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = HapsTypography,
            shapes = HapsShapes,
            content = content,
        )
    }
}
