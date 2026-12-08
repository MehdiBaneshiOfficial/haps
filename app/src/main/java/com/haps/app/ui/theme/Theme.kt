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

/**
 * Haps design tokens — "chunky" Duolingo-style surfaces: flat fills, a 2dp outline and a solid bottom lip.
 * Colour ratio is white > blue > black: white canvas and cards, blue only for action / progress / selection,
 * near-black ink for text. (Class and field names kept from the old clay theme so screens need no changes.)
 */
@Immutable
class ClayPalette(
    val bg: Color,      // screen canvas (white in light)
    val tint: Color,    // sunken fields, tracks, soft fills (pale blue)
    val tint2: Color,   // stronger soft fill (selected container)
    val tx: Color,      // ink (near-black navy)
    val sub: Color,     // secondary text
    val ac: Color,      // the one brand blue
    val acEdge: Color,  // darker blue for the bottom lip of accent buttons
    val line: Color,    // card outline + bottom lip of neutral surfaces
    val danger: Color,
    val dark: Boolean,
)

val LightClay = ClayPalette(
    bg = Color(0xFFFFFFFF), tint = Color(0xFFF1F6FF), tint2 = Color(0xFFDDEBFF),
    tx = Color(0xFF0B1426), sub = Color(0xFF6B7890), ac = Color(0xFF1F8BFF), acEdge = Color(0xFF1668D1),
    line = Color(0xFFE1E8F3), danger = Color(0xFFFF4B4B), dark = false,
)

val DarkClay = ClayPalette(
    bg = Color(0xFF0A1020), tint = Color(0xFF131C33), tint2 = Color(0xFF1B2A4D),
    tx = Color(0xFFF2F6FF), sub = Color(0xFF8FA0BF), ac = Color(0xFF3D9BFF), acEdge = Color(0xFF1B6FD6),
    line = Color(0xFF223052), danger = Color(0xFFFF6B6B), dark = true,
)

val LocalClay = staticCompositionLocalOf { LightClay }

/** Shortcut: `Clay.c.bg`, `Clay.c.ac` … */
object Clay {
    val c: ClayPalette @Composable get() = LocalClay.current
}

private val HapsShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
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
