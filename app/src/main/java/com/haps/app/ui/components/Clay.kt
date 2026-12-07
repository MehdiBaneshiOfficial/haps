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
 * Soft raised surface: the background colour plus a dark shadow bottom-right and a light one top-left.
 * Draw order matters: put it before clip/clickable so the shadow is not clipped away.
 */
fun Modifier.clay(radius: Dp = 20.dp, depth: Dp = 5.dp, fill: Color? = null): Modifier = composed {
    val p = LocalClay.current
    val color = fill ?: p.bg
    drawBehind {
        val r = radius.toPx()
        val d = depth.toPx()
        drawIntoCanvas { canvas ->
            val paint = Paint()
            val fp = paint.asFrameworkPaint()
            fp.isAntiAlias = true
            fp.color = color.toArgb()
            fp.setShadowLayer(d * 1.9f, d, d, p.sh.toArgb())
            canvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint)
            fp.setShadowLayer(d * 1.7f, -d * 0.8f, -d * 0.8f, p.hi.toArgb())
            canvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint)
        }
    }
}

/** Soft sunken surface (text fields, chips that show a value). */
fun Modifier.inset(radius: Dp = 16.dp): Modifier = composed {
    background(Clay.c.tint.copy(alpha = if (Clay.c.dark) 0.55f else 0.75f), RoundedCornerShape(radius))
}

@Composable
fun ClayIconButton(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.size(42.dp).alpha(if (enabled) 1f else 0.4f).clay(16.dp, 4.dp)
            .clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = Clay.c.tx, modifier = Modifier.size(22.dp)) }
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
                .background(if (dark) c.ac else Color(0xFFF6C453)),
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
