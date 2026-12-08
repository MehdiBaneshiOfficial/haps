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
 * Haps design tokens — the Phoenix palette: matte warm black canvas, cream ink, fiery red-orange for action / progress,
 * and luxe gold for highlights (primary hero button, goal bar, active tab). Flat fills, a 2dp outline and a solid bottom lip.
 * (Class and field names kept from the old clay theme so screens need no changes.)
 */
@Immutable
class ClayPalette(
    val bg: Color,      // screen canvas (matte black in dark)
    val tint: Color,    // sunken fields, tracks, soft fills
    val tint2: Color,   // stronger soft fill (selected container)
    val tx: Color,      // ink (warm cream in dark)
    val sub: Color,     // secondary text
    val ac: Color,      // brand colour: fiery red-orange
    val acEdge: Color,  // deep ember red for the bottom lip of accent buttons
    val line: Color,    // card outline + bottom lip of neutral surfaces
    val danger: Color,
    val gold: Color,    // luxe golden yellow highlight
    val dark: Boolean,
)

val LightClay = ClayPalette(
    bg = Color(0xFFFFFAF0), tint = Color(0xFFFBF1E1), tint2 = Color(0xFFFFE4C2),
    tx = Color(0xFF2A1810), sub = Color(0xFF8A7261), ac = Color(0xFFE5401A), acEdge = Color(0xFFA8260C),
    line = Color(0xFFF0E2CC), danger = Color(0xFFD92D20), gold = Color(0xFFF2A900), dark = false,
)

val DarkClay = ClayPalette(
    bg = Color(0xFF0E0D0C), tint = Color(0xFF181513), tint2 = Color(0xFF2B1F18),
    tx = Color(0xFFFBF0DA), sub = Color(0xFFA89888), ac = Color(0xFFF04A1F), acEdge = Color(0xFFA8260C),
    line = Color(0xFF2A2420), danger = Color(0xFFFF5A4D), gold = Color(0xFFFFC83D), dark = true,
)

/** Dark ink used on top of gold surfaces. */
val OnGold = Color(0xFF2A1810)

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
