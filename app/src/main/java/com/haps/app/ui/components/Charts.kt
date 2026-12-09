package com.haps.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.haps.app.ui.theme.Clay
import kotlin.math.cos
import kotlin.math.sin

/** 0 → 1 once when [key] changes, so charts grow in. */
@Composable
fun rememberReveal(key: Any?, durationMs: Int = 700): Float {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { a.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) }
    return a.value
}

@Composable
private fun isRtl() = LocalLayoutDirection.current == LayoutDirection.Rtl

/** A colored piece of the day: [start]..[end] in minutes from 00:00. */
data class DaySeg(val start: Int, val end: Int, val color: Color)

/**
 * 24-hour clock face: midnight at the top, time runs clockwise. Every segment is drawn as an arc on the ring;
 * [now] (minute) puts a small marker on today's dial. [content] sits in the middle.
 */
@Composable
fun DayDial(segs: List<DaySeg>, now: Int?, modifier: Modifier = Modifier, stroke: Dp = 22.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val c = Clay.c
    val reveal = rememberReveal(segs.size + segs.sumOf { it.end })
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val r = size.minDimension / 2f - w / 2f - 6.dp.toPx()
            val ctr = Offset(size.width / 2f, size.height / 2f)
            val tl = Offset(ctr.x - r, ctr.y - r)
            val arc = Size(r * 2, r * 2)
            drawArc(c.tint, 0f, 360f, false, tl, arc, style = Stroke(w))
            // hour ticks outside the ring
            for (h in 0 until 24) {
                val a = Math.toRadians(h * 15.0 - 90.0)
                val major = h % 6 == 0
                val r1 = r + w / 2f + 2.dp.toPx()
                val r2 = r1 + (if (major) 5.dp else 2.5.dp).toPx()
                drawLine(
                    if (major) c.sub else c.line,
                    Offset(ctr.x + (cos(a) * r1).toFloat(), ctr.y + (sin(a) * r1).toFloat()),
                    Offset(ctr.x + (cos(a) * r2).toFloat(), ctr.y + (sin(a) * r2).toFloat()),
                    strokeWidth = (if (major) 2.dp else 1.dp).toPx(), cap = StrokeCap.Round,
                )
            }
            segs.forEach { s ->
                val sweep = (s.end - s.start) / 1440f * 360f * reveal
                if (sweep > 0.3f) drawArc(s.color, s.start / 1440f * 360f - 90f, sweep, false, tl, arc, style = Stroke(w))
            }
            if (now != null) {
                val a = Math.toRadians(now / 1440.0 * 360.0 - 90.0)
                val p = Offset(ctr.x + (cos(a) * r).toFloat(), ctr.y + (sin(a) * r).toFloat())
                drawCircle(c.bg, w / 2f, p)
                drawCircle(c.tx, w / 2f - 3.dp.toPx(), p)
            }
        }
        content()
    }
}

/** Ring chart of shares. [slices] = color to value; a small gap separates slices. */
@Composable
fun Donut(slices: List<Pair<Color, Float>>, modifier: Modifier = Modifier, stroke: Dp = 20.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val c = Clay.c
    val total = slices.sumOf { it.second.toDouble() }.toFloat()
    val reveal = rememberReveal(total)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val tl = Offset(w / 2, w / 2)
            val arc = Size(size.minDimension - w, size.minDimension - w)
            drawArc(c.tint, 0f, 360f, false, tl, arc, style = Stroke(w))
            if (total <= 0f) return@Canvas
            val gap = if (slices.count { it.second > 0f } > 1) 2.5f else 0f
            var startA = -90f
            slices.forEach { (col, v) ->
                if (v <= 0f) return@forEach
                val sweep = v / total * 360f * reveal
                if (sweep - gap > 0.5f) drawArc(col, startA + gap / 2, sweep - gap, false, tl, arc, style = Stroke(w, cap = StrokeCap.Butt))
                startA += sweep
            }
        }
        content()
    }
}

/** Two 24-hour lanes: the plan (soft) above and what really happened (strong) below. Time runs with the reading direction. */
@Composable
fun PlanActualStrip(planned: List<DaySeg>, actual: List<DaySeg>, now: Int?, modifier: Modifier = Modifier) {
    val c = Clay.c
    val rtl = isRtl()
    val reveal = rememberReveal(planned.size * 31 + actual.size)
    Canvas(modifier.fillMaxWidth().height(70.dp)) {
        fun x(m: Int) = (m / 1440f * size.width).let { if (rtl) size.width - it else it }
        val laneH = size.height * 0.36f
        val gap = size.height * 0.12f
        val y1 = 0f; val y2 = laneH + gap
        val rad = CornerRadius(6.dp.toPx())
        drawRoundRect(c.tint, Offset(0f, y1), Size(size.width, laneH), rad)
        drawRoundRect(c.tint, Offset(0f, y2), Size(size.width, laneH), rad)
        for (h in 1 until 24) {
            val xx = x(h * 60)
            drawLine(c.line.copy(alpha = if (h % 6 == 0) 1f else 0.45f), Offset(xx, 0f), Offset(xx, y2 + laneH), strokeWidth = 1.dp.toPx())
        }
        fun lane(list: List<DaySeg>, y: Float, alpha: Float) = list.forEach { s ->
            val a = x(s.start); val b = x(s.start + ((s.end - s.start) * reveal).toInt())
            val l = minOf(a, b); val wdt = kotlin.math.abs(b - a)
            if (wdt > 0.5f) drawRoundRect(s.color.copy(alpha = alpha), Offset(l, y), Size(wdt, laneH), CornerRadius(4.dp.toPx()))
        }
        lane(planned, y1, 0.45f)
        lane(actual, y2, 1f)
        if (now != null) {
            val xx = x(now)
            drawLine(c.danger, Offset(xx, 0f), Offset(xx, y2 + laneH), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(c.danger, 3.5.dp.toPx(), Offset(xx, 0f))
        }
    }
}

/**
 * Stacked columns. Each column is a list of colored parts (bottom first). Tap a column to select it.
 * Columns follow the reading direction (first column on the right in RTL).
 */
@Composable
fun StackedBars(
    columns: List<List<Pair<Color, Int>>>, selected: Int?, modifier: Modifier = Modifier,
    goal: Int? = null, onTap: (Int) -> Unit = {},
) {
    val c = Clay.c
    val rtl = isRtl()
    val max = (columns.maxOfOrNull { col -> col.sumOf { it.second } } ?: 0).coerceAtLeast(goal ?: 0).coerceAtLeast(1)
    val reveal = rememberReveal(columns.size * 1000 + max)
    val n = columns.size.coerceAtLeast(1)
    Canvas(
        modifier.pointerInput(columns.size) {
            detectTapGestures { p ->
                var i = (p.x / size.width * n).toInt().coerceIn(0, n - 1)
                if (rtl) i = n - 1 - i
                onTap(i)
            }
        },
    ) {
        val slot = size.width / n
        val bw = (slot * 0.64f).coerceAtMost(28.dp.toPx())
        val rad = CornerRadius((bw / 2.6f).coerceAtMost(6.dp.toPx()))
        // guide lines
        for (k in 1..3) {
            val y = size.height * (1 - k / 4f)
            drawLine(c.line.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        columns.forEachIndexed { i, parts ->
            val idx = if (rtl) n - 1 - i else i
            val cx = slot * idx + slot / 2
            val l = cx - bw / 2
            val sum = parts.sumOf { it.second }
            val dim = selected != null && selected != i
            if (sum == 0) {
                drawRoundRect(c.tint, Offset(l, size.height - 4.dp.toPx()), Size(bw, 4.dp.toPx()), rad)
                return@forEachIndexed
            }
            var top = size.height
            val fullH = sum / max.toFloat() * size.height * reveal
            parts.forEachIndexed { k, (col, v) ->
                val h = v / sum.toFloat() * fullH
                if (h <= 0f) return@forEachIndexed
                val isTop = k == parts.lastIndex
                val y = top - h
                drawRoundRect(col.copy(alpha = if (dim) 0.35f else 1f), Offset(l, y), Size(bw, h + if (isTop) 0f else rad.x), if (isTop) rad else CornerRadius.Zero)
                top = y
            }
        }
        if (goal != null && goal > 0) {
            val y = size.height * (1 - goal / max.toFloat())
            drawLine(c.ac, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
    }
}

/** Smooth line of [current] (with a soft area under it) over a dashed line of [previous]. Points follow the reading direction. */
@Composable
fun LineCompare(current: List<Int>, previous: List<Int>, color: Color, modifier: Modifier = Modifier) {
    val c = Clay.c
    val rtl = isRtl()
    val max = (current + previous).maxOrNull()?.coerceAtLeast(1) ?: 1
    val reveal = rememberReveal(current.sum() * 7 + previous.sum() + current.size)
    Canvas(modifier) {
        val n = maxOf(current.size, previous.size)
        if (n < 2) return@Canvas
        fun pt(i: Int, v: Int): Offset {
            val x0 = i / (n - 1f) * size.width
            return Offset(if (rtl) size.width - x0 else x0, size.height - v / max.toFloat() * size.height * 0.92f)
        }
        fun path(values: List<Int>): Path = Path().apply {
            values.forEachIndexed { i, v ->
                val p = pt(i, v)
                if (i == 0) moveTo(p.x, p.y) else {
                    val q = pt(i - 1, values[i - 1])
                    val mx = (q.x + p.x) / 2
                    cubicTo(mx, q.y, mx, p.y, p.x, p.y)
                }
            }
        }
        for (k in 1..3) {
            val y = size.height * (1 - k / 4f)
            drawLine(c.line.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        if (previous.size >= 2) drawPath(path(previous), c.sub.copy(alpha = 0.7f),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f))))
        if (current.size >= 2) {
            val shown = current.size
            val clipW = size.width * reveal
            val line = path(current)
            val area = Path().apply {
                addPath(line)
                val last = pt(shown - 1, 0); val first = pt(0, 0)
                lineTo(last.x, size.height); lineTo(first.x, size.height); close()
            }
            val l = if (rtl) size.width - clipW else 0f
            clipRect(left = l, right = l + clipW) {
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0.02f))))
                drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
            val lp = pt(shown - 1, current.last())
            if (reveal > 0.98f) { drawCircle(c.bg, 6.dp.toPx(), lp); drawCircle(color, 4.dp.toPx(), lp) }
        }
    }
}

/** Grid heat map: rows × columns of intensities; [values] max sets full color. Columns follow the reading direction. */
@Composable
fun HeatGrid(values: Array<IntArray>, color: Color, modifier: Modifier = Modifier, gapDp: Dp = 2.dp) {
    val c = Clay.c
    val rtl = isRtl()
    val max = values.maxOfOrNull { r -> r.maxOrNull() ?: 0 }?.coerceAtLeast(1) ?: 1
    val reveal = rememberReveal(max)
    Canvas(modifier) {
        val rows = values.size; if (rows == 0) return@Canvas
        val cols = values[0].size
        val g = gapDp.toPx()
        val cw = (size.width - g * (cols - 1)) / cols
        val ch = (size.height - g * (rows - 1)) / rows
        val rad = CornerRadius(minOf(cw, ch) * 0.28f)
        for (r in 0 until rows) for (k in 0 until cols) {
            val v = values[r][k]
            val col = if (rtl) cols - 1 - k else k
            val o = Offset(col * (cw + g), r * (ch + g))
            val f = v / max.toFloat()
            drawRoundRect(if (v == 0) c.tint else color.copy(alpha = (0.18f + 0.82f * f) * reveal), o, Size(cw, ch), rad)
        }
    }
}

/** Horizontal progress bar with an animated fill; an optional marker shows a second value (e.g. the plan). */
@Composable
fun HBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 10.dp, marker: Float? = null) {
    val c = Clay.c
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700), label = "hbar")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(c.tint)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).height(height).clip(RoundedCornerShape(height / 2)).background(color))
        if (marker != null && marker in 0f..1f) {
            val rtl = isRtl()
            Canvas(Modifier.fillMaxSize()) {
                val x = (if (rtl) 1f - marker else marker) * size.width
                drawLine(c.tx, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
        }
    }
}

/** Simple columns (e.g. 24 hours or 7 weekdays). [highlight] gets the full color, the rest a lighter tone. */
@Composable
fun Columns(values: IntArray, color: Color, modifier: Modifier = Modifier, highlight: Int? = null) {
    val c = Clay.c
    val rtl = isRtl()
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val reveal = rememberReveal(values.sum() + values.size)
    Canvas(modifier) {
        val n = values.size; if (n == 0) return@Canvas
        val slot = size.width / n
        val bw = slot * 0.7f
        values.forEachIndexed { i, v ->
            val idx = if (rtl) n - 1 - i else i
            val l = slot * idx + (slot - bw) / 2
            if (v == 0) {
                drawRoundRect(c.tint, Offset(l, size.height - 3.dp.toPx()), Size(bw, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            } else {
                val h = (v / max.toFloat() * size.height * reveal).coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    if (highlight == null || highlight == i) color else color.copy(alpha = 0.45f),
                    Offset(l, size.height - h), Size(bw, h), CornerRadius((bw / 3f).coerceAtMost(5.dp.toPx())),
                )
            }
        }
    }
}
