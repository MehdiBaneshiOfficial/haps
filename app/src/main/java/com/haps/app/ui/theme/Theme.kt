package com.haps.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    displaySmall = style(44, FontWeight.Bold, 56),
    headlineMedium = style(26, FontWeight.Bold, 36),
    headlineSmall = style(22, FontWeight.Bold, 32),
    titleLarge = style(20, FontWeight.Bold, 30),
    titleMedium = style(17, FontWeight.Bold, 26),
    titleSmall = style(14, FontWeight.Bold, 22),
    bodyLarge = style(16, line = 26),
    bodyMedium = style(14, line = 23),
    bodySmall = style(12, line = 19),
    labelLarge = style(13, FontWeight.Bold, 20),
    labelMedium = style(12, FontWeight.Medium, 18),
    labelSmall = style(11, FontWeight.Medium, 16),
)

/** One flat, soft "clay" palette (same family as Diban): a single background, soft light/dark shadows, one accent. */
@Immutable
class ClayPalette(
    val bg: Color,
    val tint: Color,
    val tint2: Color,
    val tx: Color,
    val sub: Color,
    val ac: Color,
    val hi: Color,
    val sh: Color,
    val danger: Color,
    val dark: Boolean,
)

val LightClay = ClayPalette(
    bg = Color(0xFFE8E3F1), tint = Color(0xFFDCD4EE), tint2 = Color(0xFFCDC2EE),
    tx = Color(0xFF4B4566), sub = Color(0xFF8D86A8), ac = Color(0xFF8B7BE8),
    hi = Color(0xF2FFFFFF), sh = Color(0x619686BE), danger = Color(0xFFEF7F8E), dark = false,
)

val DarkClay = ClayPalette(
    bg = Color(0xFF26243A), tint = Color(0xFF38365A), tint2 = Color(0xFF4B4875),
    tx = Color(0xFFE7E3F7), sub = Color(0xFF9B96BB), ac = Color(0xFF9A8CF2),
    hi = Color(0x0EFFFFFF), sh = Color(0x99080616), danger = Color(0xFFEF7F8E), dark = true,
)

val LocalClay = staticCompositionLocalOf { LightClay }

/** Shortcut: `Clay.c.bg`, `Clay.c.ac` … */
object Clay {
    val c: ClayPalette @Composable get() = LocalClay.current
}

private val HapsShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private fun scheme(p: ClayPalette) =
    if (p.dark) darkColorScheme(
        primary = p.ac, onPrimary = Color.White, primaryContainer = p.tint2, onPrimaryContainer = p.tx,
        background = p.bg, onBackground = p.tx, surface = p.bg, onSurface = p.tx,
        surfaceVariant = p.tint, onSurfaceVariant = p.sub, outline = p.sub, outlineVariant = p.tint,
        error = p.danger, onError = Color.White,
    ) else lightColorScheme(
        primary = p.ac, onPrimary = Color.White, primaryContainer = p.tint2, onPrimaryContainer = p.tx,
        background = p.bg, onBackground = p.tx, surface = p.bg, onSurface = p.tx,
        surfaceVariant = p.tint, onSurfaceVariant = p.sub, outline = p.sub, outlineVariant = p.tint,
        error = p.danger, onError = Color.White,
    )

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun HapsTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val palette = if (darkTheme) DarkClay else LightClay
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalClay provides palette,
    ) {
        MaterialTheme(colorScheme = scheme(palette), typography = HapsTypography, shapes = HapsShapes, content = content)
    }
}
