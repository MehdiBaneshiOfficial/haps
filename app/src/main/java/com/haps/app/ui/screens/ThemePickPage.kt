package com.haps.app.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.ThemeMode
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.HapsPalette

/**
 * Onboarding step: pick a theme. The whole intro recolours live (HapsTheme cross-fades the tokens),
 * and the mock "today" card on top shows exactly how the app will look.
 */
@Composable
internal fun ThemePickPage(vm: MainViewModel, reveal: Float, fade: Modifier) {
    val c = Clay.c
    val current by vm.palette.collectAsStateWithLifecycle()
    val themes = remember { HapsPalette.entries.sortedBy { it != HapsPalette.ROYAL } }

    Column(Modifier.fillMaxSize().then(fade), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
            PreviewCard(reveal)
        }
        Text(
            "حال‌وهوای هاپس را انتخاب کن", style = MaterialTheme.typography.headlineSmall, color = c.tx,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 26.dp),
        )
        Text(
            "بعداً هم از صفحه‌ی برنامه عوضش می‌کنی.", style = MaterialTheme.typography.bodyMedium, color = c.sub,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(themes) { p -> Medallion(p, selected = p == current) { vm.setPalette(p) } }
        }
        Spacer(Modifier.height(14.dp))
        DayNight(c.dark) { vm.setTheme(if (it) ThemeMode.DARK else ThemeMode.LIGHT) }
        Spacer(Modifier.height(6.dp))
    }
}

/** A tiny "today" screen in the current theme: streak, ring, two blocks and a button. */
@Composable
private fun PreviewCard(reveal: Float) {
    val c = Clay.c
    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer { alpha = reveal; translationY = (1f - reveal) * 40f; scaleX = 0.92f + 0.08f * reveal; scaleY = scaleX }
            .clay(28.dp, 4.dp).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("امروز", style = MaterialTheme.typography.titleMedium, color = c.tx, modifier = Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(c.gold.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Star(c.gold, Modifier.size(14.dp))
                Text("۷ روز", style = MaterialTheme.typography.labelMedium, color = c.gold)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val sw = 7.dp.toPx()
                    val tl = Offset(sw / 2, sw / 2)
                    val sz = Size(size.width - sw, size.height - sw)
                    drawArc(c.tint2, 0f, 360f, false, tl, sz, style = Stroke(sw))
                    drawArc(c.ac, -90f, 360f * 0.68f * reveal, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Text("۶۸٪", style = MaterialTheme.typography.labelLarge, color = c.tx)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Block("مطالعه", c.ac, Color.White, 1f)
                Block("ورزش", c.tint2, c.tx, 0.7f)
            }
        }
        Box(
            Modifier.fillMaxWidth().clay(14.dp, 4.dp, fill = c.ac, lip = c.acEdge).padding(vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) { Text("شروع تمرکز", style = MaterialTheme.typography.labelLarge, color = Color.White) }
    }
}

@Composable
private fun Block(label: String, fill: Color, ink: Color, frac: Float) {
    Box(
        Modifier.fillMaxWidth(frac).height(26.dp).clip(RoundedCornerShape(9.dp)).background(fill).padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = ink) }
}

/** Round swatch: canvas below, accent on top, a gold dot as the signature; the selected one lifts and gets a ring. */
@Composable
private fun Medallion(p: HapsPalette, selected: Boolean, onClick: () -> Unit) {
    val c = Clay.c
    val pal = p.of(c.dark)
    val scale by animateFloatAsState(if (selected) 1.1f else 1f, label = "med")
    val ring by animateDpAsState(if (selected) 3.dp else 0.dp, label = "ring")
    Column(
        Modifier.width(72.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(60.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
            val r = size.minDimension / 2
            val ctr = Offset(r, r)
            if (ring > 0.dp) drawCircle(pal.gold, r, ctr, style = Stroke(ring.toPx()))
            val inner = r - 6.dp.toPx()
            drawCircle(pal.line, inner + 1.5.dp.toPx(), ctr)
            drawCircle(pal.bg, inner, ctr)
            // accent fills the top half like a sunrise
            drawArc(pal.ac, 180f, 180f, true, Offset(ctr.x - inner, ctr.y - inner), Size(inner * 2, inner * 2))
            drawCircle(pal.gold, inner * 0.22f, Offset(ctr.x, ctr.y + inner * 0.42f))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            p.title, style = MaterialTheme.typography.labelMedium, maxLines = 1,
            color = if (selected) c.tx else c.sub, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DayNight(dark: Boolean, onChange: (Boolean) -> Unit) {
    val c = Clay.c
    Row(Modifier.width(200.dp).clay(16.dp, 4.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(false to "روشن", true to "تیره").forEach { (d, label) ->
            val on = dark == d
            Text(
                label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                color = if (on) Color.White else c.sub,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) c.ac else Color.Transparent)
                    .clickable { onChange(d) }.padding(vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun Star(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val cx = size.width / 2; val cy = size.height / 2
        val ro = size.minDimension / 2; val ri = ro * 0.45f
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) ro else ri
            val a = Math.toRadians(-90.0 + i * 36.0)
            val x = cx + (r * Math.cos(a)).toFloat(); val y = cy + (r * Math.sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color)
    }
}
