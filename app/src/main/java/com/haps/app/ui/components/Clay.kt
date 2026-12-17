package com.haps.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.LocalClay

/**
 * Chunky card: flat fill, 2dp outline and a solid lip underneath (the Duolingo "3D flat" look).
 * Name and signature are unchanged so every screen picks it up. [depth] sets the lip (clamped 2..4dp).
 * Draw order matters: put it before clip/clickable so the lip is not clipped away.
 */
fun Modifier.clay(radius: Dp = 20.dp, depth: Dp = 5.dp, fill: Color? = null, lip: Color? = null): Modifier = composed {
    val p = LocalClay.current
    val face = fill ?: p.bg
    val edge = lip ?: p.line
    drawBehind {
        val r = androidx.compose.ui.geometry.CornerRadius(radius.toPx())
        val lipPx = if (p.softSurfaces) 0f else depth.toPx().coerceIn(2.dp.toPx(), 4.dp.toPx())
        val sw = (if (p.softSurfaces) 1.dp else 2.dp).toPx()
        if (lipPx > 0) drawRoundRect(edge, Offset(0f, lipPx), size, r)
        // face
        drawRoundRect(face, Offset.Zero, size, r)
        // outline
        drawRoundRect(edge, Offset(sw / 2, sw / 2), androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw), r, style = Stroke(sw))
    }
}

/** Primary action surface: brand blue face with a darker blue lip (buttons, selected chips). */
fun Modifier.clayAccent(radius: Dp = 16.dp, depth: Dp = 4.dp): Modifier = composed {
    val p = LocalClay.current
    drawBehind {
        val r = androidx.compose.ui.geometry.CornerRadius(radius.toPx())
        val lipPx = if (p.softSurfaces) 1.dp.toPx() else depth.toPx().coerceIn(2.dp.toPx(), 4.dp.toPx())
        drawRoundRect(p.acEdge, Offset(0f, lipPx), size, r)
        drawRoundRect(p.ac, Offset.Zero, size, r)
    }
}

/** Soft sunken surface (text fields, chips that show a value). */
fun Modifier.inset(radius: Dp = 16.dp): Modifier = composed {
    background(Clay.c.tint, RoundedCornerShape(radius))
}

@Composable
fun ClayIconButton(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.size(42.dp).alpha(if (enabled) 1f else 0.4f).clay(16.dp, 4.dp)
            .clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = Clay.c.tx, modifier = Modifier.size(22.dp)) }
}

/** Opens the theme picker: three dots in the current theme's accent, gold and ink. */
@Composable
fun ThemeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Clay.c
    Box(
        modifier.size(42.dp).clay(16.dp, 4.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val r = size.minDimension * 0.17f
            drawCircle(c.ac, r, Offset(size.width * 0.5f, size.height * 0.26f))
            drawCircle(c.gold, r, Offset(size.width * 0.24f, size.height * 0.7f))
            drawCircle(c.tx, r, Offset(size.width * 0.76f, size.height * 0.7f))
        }
    }
}

/** Day / night switch: a sunken pill with a round knob that slides and shows a sun or a moon. */
@Composable
fun ThemeToggle(dark: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Clay.c
    val x = animateDpAsState(if (dark) 30.dp else 4.dp, label = "knob").value
    Box(
        modifier.size(width = 60.dp, height = 34.dp).clip(RoundedCornerShape(17.dp))
            .background(c.tint.copy(alpha = 0.8f)).clickable(onClick = onClick),
    ) {
        Box(
            Modifier.offset(x = x, y = 4.dp).size(26.dp).clip(CircleShape)
                .background(if (dark) c.ac else c.gold),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(16.dp)) {
                val r = size.minDimension / 2
                val ctr = Offset(r, r)
                if (dark) {
                    // crescent: white disc with a bite taken out
                    drawCircle(Color.White, r * 0.8f, ctr)
                    drawCircle(c.ac, r * 0.7f, Offset(r * 1.3f, r * 0.75f))
                } else {
                    drawCircle(Color.White, r * 0.45f, ctr)
                    for (i in 0 until 8) {
                        val a = Math.toRadians(i * 45.0)
                        val dx = Math.cos(a).toFloat()
                        val dy = Math.sin(a).toFloat()
                        drawLine(
                            Color.White, ctr + Offset(dx * r * 0.7f, dy * r * 0.7f), ctr + Offset(dx * r * 0.98f, dy * r * 0.98f),
                            strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

/** Round progress ring, [fraction] 0..1, with the accent drawn over a tint track. */
@Composable
fun Ring(fraction: Float, modifier: Modifier = Modifier, stroke: Dp = 8.dp, color: Color = Clay.c.ac, track: Color = Clay.c.tint) {
    Canvas(modifier) {
        val w = stroke.toPx()
        val inset = w / 2
        val arcSize = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
        if (fraction > 0f) {
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
        }
    }
}

/** A swatch circle of the colour picker. */
@Composable
fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ring = Clay.c.ac
    Box(
        modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.fillMaxSize().background(ring, CircleShape))
        Box(Modifier.padding(if (selected) 3.dp else 2.dp).fillMaxSize().background(color, CircleShape))
    }
}
