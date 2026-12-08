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
 * Haps design tokens — gold leads, red signs.
 * Charcoal canvas (not pure black), warm cream ink, antique GOLD as the dominant colour (actions, progress, selection),
 * and Phoenix RED used sparingly as the brand signature (now-line, stop / finish, progress fill on gold, the logo).
 * Surfaces are flat with a 1dp hairline. (Class and field names kept so screens need no changes.)
 */
@Immutable
class ClayPalette(
    val bg: Color,      // screen canvas
    val tint: Color,    // card surface / sunken fields / tracks
    val tint2: Color,   // stronger soft fill (selected container)
    val tx: Color,      // ink
    val sub: Color,     // secondary text
    val ac: Color,      // dominant colour: antique gold
    val acEdge: Color,  // deeper gold for edges and gradients
    val line: Color,    // hairlines
    val danger: Color, // errors, delete
    val brand: Color,   // Phoenix red — the signature, used sparingly
    val onAc: Color,    // dark ink that sits on gold
    val dark: Boolean,
)

val LightClay = ClayPalette(
    bg = Color(0xFFFBF7EE), tint = Color(0xFFF3ECDA), tint2 = Color(0xFFF1E2B8),
    tx = Color(0xFF231F1A), sub = Color(0xFF7B7060), ac = Color(0xFFC9992E), acEdge = Color(0xFF9E741A),
    line = Color(0xFFE5DAC2), danger = Color(0xFFC9382A), brand = Color(0xFFC9382A), onAc = Color(0xFF1F1709), dark = false,
)

val DarkClay = ClayPalette(
    bg = Color(0xFF1B1A18), tint = Color(0xFF252320), tint2 = Color(0xFF322D25),
    tx = Color(0xFFF3EDE1), sub = Color(0xFFA79F92), ac = Color(0xFFE3B54E), acEdge = Color(0xFFB98A2B),
    line = Color(0xFF38342E), danger = Color(0xFFE0503C), brand = Color(0xFFD8402F), onAc = Color(0xFF1F1709), dark = true,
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
        primary = p.ac, onPrimary = p.onAc, primaryContainer = p.tint2, onPrimaryContainer = p.tx,
        background = p.bg, onBackground = p.tx, surface = p.bg, onSurface = p.tx,
        surfaceVariant = p.tint, onSurfaceVariant = p.sub, outline = p.sub, outlineVariant = p.tint,
        error = p.danger, onError = Color.White,
    ) else lightColorScheme(
        primary = p.ac, onPrimary = p.onAc, primaryContainer = p.tint2, onPrimaryContainer = p.tx,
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
