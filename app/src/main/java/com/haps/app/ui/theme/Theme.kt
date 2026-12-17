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

/** Shared colors and surface style for each palette. */
@Immutable
class ClayPalette(
    val bg: Color,
    val tint: Color,
    val tint2: Color,
    val tx: Color,
    val sub: Color,
    val ac: Color,
    val acEdge: Color,
    val line: Color,
    val danger: Color,
    val dark: Boolean,
    val gold: Color = Color(0xFFF6C453),
    val softSurfaces: Boolean = false,
)

val LightClay = ClayPalette(
    bg = Color(0xFFFFFFFF), tint = Color(0xFFF3F8F4), tint2 = Color(0xFFDDF3E4),
    tx = Color(0xFF10231A), sub = Color(0xFF5E7268), ac = Color(0xFF1E8E47), acEdge = Color(0xFF156B34),
    line = Color(0xFFDDE8E0), danger = Color(0xFFFF4B4B), dark = false, gold = Color(0xFFF6C453),
)

val DarkClay = ClayPalette(
    bg = Color(0xFF1B2620), tint = Color(0xFF24322B), tint2 = Color(0xFF2C4A39),
    tx = Color(0xFFEEF7F1), sub = Color(0xFFA3B8AC), ac = Color(0xFF3BB86A), acEdge = Color(0xFF237A45),
    line = Color(0xFF34463C), danger = Color(0xFFFF6B6B), dark = true, gold = Color(0xFFF6C453),
)

/**
 * Curated themes. The user can only pick from this list (plus light / dark / system), so every
 * combination is hand-tuned for contrast with white text on the accent and readable ink on the canvas.
 */
enum class HapsPalette(val title: String, val subtitle: String, val light: ClayPalette, val darkP: ClayPalette) {
    PHOENIX(
        "لاجورد", "لاجوردی، کاغذ روشن و زعفران",
        ClayPalette(
            bg = Color(0xFFF8F7F2), tint = Color(0xFFEEEDF4), tint2 = Color(0xFFE0E5F8),
            tx = Color(0xFF182039), sub = Color(0xFF535D73), ac = Color(0xFF354D9B), acEdge = Color(0xFF243373),
            line = Color(0xFFD8DDE9), danger = Color(0xFFB42336), dark = false, gold = Color(0xFFD69D39),
            softSurfaces = true,
        ),
        ClayPalette(
            bg = Color(0xFF101726), tint = Color(0xFF1B2437), tint2 = Color(0xFF283550),
            tx = Color(0xFFF2F3FA), sub = Color(0xFFB9C1D5), ac = Color(0xFF4962B2), acEdge = Color(0xFF303F81),
            line = Color(0xFF35415C), danger = Color(0xFFFF8A94), dark = true, gold = Color(0xFFF6C36B),
            softSurfaces = true,
        ),
    ),
    EMBER(
        "ققنوس", "کاغذ گرم و اخگر آرام",
        ClayPalette(
            bg = Color(0xFFFAF7F2), tint = Color(0xFFF2ECE3), tint2 = Color(0xFFF3DFD3),
            tx = Color(0xFF2B2624), sub = Color(0xFF6F655F), ac = Color(0xFFA94F32), acEdge = Color(0xFF7F3822),
            line = Color(0xFFE8DFD3), danger = Color(0xFFC62828), dark = false, gold = Color(0xFFA87B2D),
        ),
        ClayPalette(
            bg = Color(0xFF1F1C1B), tint = Color(0xFF2A2524), tint2 = Color(0xFF453029),
            tx = Color(0xFFEFE8E1), sub = Color(0xFFB5A89F), ac = Color(0xFFB85C3E), acEdge = Color(0xFF83402A),
            line = Color(0xFF3D3634), danger = Color(0xFFFF8A80), dark = true, gold = Color(0xFFDDB267),
        ),
    ),
    HAPS(
        "دولینگو", "سبز، سفید، مشکی", LightClay, DarkClay,
    ),
    ROYAL(
        "سلطنتی ایرانی", "زرشکی، کرم گرم، امضای طلایی",
        ClayPalette(
            bg = Color(0xFFFBF3E4), tint = Color(0xFFF4E8D2), tint2 = Color(0xFFF1D9D3),
            tx = Color(0xFF2B1014), sub = Color(0xFF7A5A55), ac = Color(0xFF7B1E2B), acEdge = Color(0xFF55121C),
            line = Color(0xFFE6D4B4), danger = Color(0xFFC62828), dark = false, gold = Color(0xFFB8860B),
        ),
        ClayPalette(
            bg = Color(0xFF2A1A1D), tint = Color(0xFF362328), tint2 = Color(0xFF4D2A33),
            tx = Color(0xFFF6EAD6), sub = Color(0xFFC9B19C), ac = Color(0xFFB8404F), acEdge = Color(0xFF7E2532),
            line = Color(0xFF4A3237), danger = Color(0xFFFF7A7A), dark = true, gold = Color(0xFFE0B44C),
        ),
    ),
    TURQUOISE(
        "فیروزه اصفهان", "فیروزه‌ای، لاجوردی، کاشی کرم",
        ClayPalette(
            bg = Color(0xFFF8F6EF), tint = Color(0xFFE9F4F3), tint2 = Color(0xFFCDEBE8),
            tx = Color(0xFF0E2340), sub = Color(0xFF55697E), ac = Color(0xFF0E8A8A), acEdge = Color(0xFF0A6363),
            line = Color(0xFFDDE5E2), danger = Color(0xFFE04848), dark = false, gold = Color(0xFFD9A441),
        ),
        ClayPalette(
            bg = Color(0xFF172536), tint = Color(0xFF1F3044), tint2 = Color(0xFF214654),
            tx = Color(0xFFE8F4F4), sub = Color(0xFFA0B4C4), ac = Color(0xFF1E9E9A), acEdge = Color(0xFF13706D),
            line = Color(0xFF2D4158), danger = Color(0xFFFF6B6B), dark = true, gold = Color(0xFFE0B04F),
        ),
    ),
    NIGHT(
        "شب کویر", "نیلی، بنفش شب، ستاره‌ی طلایی",
        ClayPalette(
            bg = Color(0xFFF7F7FC), tint = Color(0xFFEEEEF9), tint2 = Color(0xFFDCDDF6),
            tx = Color(0xFF15173A), sub = Color(0xFF5F6285), ac = Color(0xFF3F3DB8), acEdge = Color(0xFF2B2A85),
            line = Color(0xFFE0E1F0), danger = Color(0xFFE5484D), dark = false, gold = Color(0xFFE8B13A),
        ),
        ClayPalette(
            bg = Color(0xFF1C1D36), tint = Color(0xFF262845), tint2 = Color(0xFF34376E),
            tx = Color(0xFFECECFA), sub = Color(0xFFA8AAD0), ac = Color(0xFF6563D6), acEdge = Color(0xFF3F3DA0),
            line = Color(0xFF34365A), danger = Color(0xFFFF6B6B), dark = true, gold = Color(0xFFF2C14E),
        ),
    ),
    SAFFRON(
        "زعفران", "نارنجی زعفرانی، شیری، قهوه‌ای سوخته",
        ClayPalette(
            bg = Color(0xFFFFFAF2), tint = Color(0xFFFBF0E1), tint2 = Color(0xFFF9DFC4),
            tx = Color(0xFF2A1A0E), sub = Color(0xFF7D6450), ac = Color(0xFFC2560F), acEdge = Color(0xFF8E3E0A),
            line = Color(0xFFEFE1CC), danger = Color(0xFFD32F2F), dark = false, gold = Color(0xFFC99A2E),
        ),
        ClayPalette(
            bg = Color(0xFF28201A), tint = Color(0xFF342A21), tint2 = Color(0xFF4A3322),
            tx = Color(0xFFF7EDE0), sub = Color(0xFFC6AF98), ac = Color(0xFFCF6524), acEdge = Color(0xFF8E4316),
            line = Color(0xFF45382C), danger = Color(0xFFFF6B6B), dark = true, gold = Color(0xFFE2B347),
        ),
    ),
    ROSE(
        "گل محمدی", "صورتی گلبهی، سفید شیری، سبز برگ",
        ClayPalette(
            bg = Color(0xFFFFF8F9), tint = Color(0xFFFCEDF0), tint2 = Color(0xFFF8D7DF),
            tx = Color(0xFF2E1219), sub = Color(0xFF7E5E66), ac = Color(0xFFC2185B), acEdge = Color(0xFF8C1042),
            line = Color(0xFFF0DFE3), danger = Color(0xFFD32F2F), dark = false, gold = Color(0xFF6A9B5B),
        ),
        ClayPalette(
            bg = Color(0xFF291C21), tint = Color(0xFF35262C), tint2 = Color(0xFF4C2C3A),
            tx = Color(0xFFF9ECEF), sub = Color(0xFFC9AEB4), ac = Color(0xFFCF4277), acEdge = Color(0xFF902A52),
            line = Color(0xFF47333A), danger = Color(0xFFFF6B6B), dark = true, gold = Color(0xFF8FC27E),
        ),
    ),
    FOREST(
        "جنگل", "سبز مریم‌گلی، مه صبح، چوب",
        ClayPalette(
            bg = Color(0xFFF6F8F4), tint = Color(0xFFEAF0E7), tint2 = Color(0xFFD9E6D3),
            tx = Color(0xFF1F2A20), sub = Color(0xFF5C6B5D), ac = Color(0xFF47704C), acEdge = Color(0xFF325236),
            line = Color(0xFFDDE5D8), danger = Color(0xFFC62828), dark = false, gold = Color(0xFF9A7B3F),
        ),
        ClayPalette(
            bg = Color(0xFF1A211C), tint = Color(0xFF242D26), tint2 = Color(0xFF2F4433),
            tx = Color(0xFFE7EFE6), sub = Color(0xFFA3B3A4), ac = Color(0xFF4F7D55), acEdge = Color(0xFF36583B),
            line = Color(0xFF354238), danger = Color(0xFFFF8A80), dark = true, gold = Color(0xFFD3B374),
        ),
    ),
    OCEAN(
        "دریا", "آبی آرام و خاکستری مه‌آلود",
        ClayPalette(
            bg = Color(0xFFF5F8FA), tint = Color(0xFFE8EFF4), tint2 = Color(0xFFD5E4EF),
            tx = Color(0xFF16242F), sub = Color(0xFF556777), ac = Color(0xFF2F6690), acEdge = Color(0xFF214A6A),
            line = Color(0xFFDAE4EB), danger = Color(0xFFC62828), dark = false, gold = Color(0xFF9C7A35),
        ),
        ClayPalette(
            bg = Color(0xFF17202A), tint = Color(0xFF202C38), tint2 = Color(0xFF27455C),
            tx = Color(0xFFE6EFF5), sub = Color(0xFF9FB1C0), ac = Color(0xFF3C749E), acEdge = Color(0xFF285272),
            line = Color(0xFF303F4E), danger = Color(0xFFFF8A80), dark = true, gold = Color(0xFFD8B56A),
        ),
    ),
    COFFEE(
        "قهوه", "اسپرسو، شیر و دارچین",
        ClayPalette(
            bg = Color(0xFFFBF8F4), tint = Color(0xFFF3ECE4), tint2 = Color(0xFFEBDDCD),
            tx = Color(0xFF2C211A), sub = Color(0xFF716156), ac = Color(0xFF7C553B), acEdge = Color(0xFF593B27),
            line = Color(0xFFE9DFD3), danger = Color(0xFFC62828), dark = false, gold = Color(0xFFA0732C),
        ),
        ClayPalette(
            bg = Color(0xFF201B18), tint = Color(0xFF2B2420), tint2 = Color(0xFF463529),
            tx = Color(0xFFF2E9E0), sub = Color(0xFFBBAA9C), ac = Color(0xFF96694A), acEdge = Color(0xFF6A4830),
            line = Color(0xFF3F3530), danger = Color(0xFFFF8A80), dark = true, gold = Color(0xFFDCAE66),
        ),
    ),
    GRAPHITE(
        "ذغال", "ساده و بی‌رنگ؛ تیره‌اش مشکی عمیق",
        ClayPalette(
            bg = Color(0xFFFAFAFA), tint = Color(0xFFF0F0F1), tint2 = Color(0xFFE2E3E6),
            tx = Color(0xFF1B1C1E), sub = Color(0xFF62656B), ac = Color(0xFF44474F), acEdge = Color(0xFF2C2E34),
            line = Color(0xFFE3E4E7), danger = Color(0xFFC62828), dark = false, gold = Color(0xFF96782F),
        ),
        ClayPalette(
            bg = Color(0xFF0E0F11), tint = Color(0xFF1A1C1F), tint2 = Color(0xFF2C2F35),
            tx = Color(0xFFECEDEF), sub = Color(0xFFA2A5AC), ac = Color(0xFF62666F), acEdge = Color(0xFF43464D),
            line = Color(0xFF2E3035), danger = Color(0xFFFF8A80), dark = true, gold = Color(0xFFD6B466),
        ),
    ),;

    fun of(dark: Boolean) = if (dark) darkP else light
}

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
fun HapsTheme(darkTheme: Boolean, theme: HapsPalette = HapsPalette.PHOENIX, content: @Composable () -> Unit) {
    val palette = animated(theme.of(darkTheme))
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalClay provides palette,
    ) {
        MaterialTheme(colorScheme = scheme(palette), typography = HapsTypography, shapes = HapsShapes, content = content)
    }
}

/** Cross-fades every token so switching theme (e.g. in onboarding) feels smooth instead of a hard cut. */
@Composable
private fun animated(t: ClayPalette): ClayPalette {
    @Composable fun a(c: Color) = androidx.compose.animation.animateColorAsState(c, androidx.compose.animation.core.tween(450), label = "theme").value
    return ClayPalette(
        bg = a(t.bg), tint = a(t.tint), tint2 = a(t.tint2), tx = a(t.tx), sub = a(t.sub), ac = a(t.ac),
        acEdge = a(t.acEdge), line = a(t.line), danger = a(t.danger), dark = t.dark, gold = a(t.gold), softSurfaces = t.softSurfaces,
    )
}
