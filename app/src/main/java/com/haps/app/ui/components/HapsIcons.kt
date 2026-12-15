package com.haps.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityCategory
import kotlin.math.cos
import kotlin.math.sin

/** Haps' own icon set: one 24×24 grid, rounded 2.2 strokes, flat — drawn in code so it follows the theme colours. */
enum class HapsIconKind { HOME, PLAN, STATS, STUDY, WORK, EXERCISE, SLEEP, REST, PERSONAL, OTHER, TIMER, COACH, SUN, MOON, CHALLENGE, RANK }

fun ActivityCategory.iconKind(): HapsIconKind = when (this) {
    ActivityCategory.STUDY -> HapsIconKind.STUDY
    ActivityCategory.WORK -> HapsIconKind.WORK
    ActivityCategory.EXERCISE -> HapsIconKind.EXERCISE
    ActivityCategory.SLEEP -> HapsIconKind.SLEEP
    ActivityCategory.REST -> HapsIconKind.REST
    ActivityCategory.PERSONAL -> HapsIconKind.PERSONAL
    ActivityCategory.OTHER -> HapsIconKind.OTHER
}

@Composable
fun HapsIcon(kind: HapsIconKind, tint: Color, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    Canvas(modifier.size(iconSize)) {
        scale(scale = this.size.minDimension / 24f, pivot = Offset.Zero) { drawKind(kind, tint) }
    }
}

private fun path(block: Path.() -> Unit) = Path().apply(block)

private fun DrawScope.drawKind(kind: HapsIconKind, c: Color) {
    val st = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 2.2f) =
        drawLine(c, Offset(x1, y1), Offset(x2, y2), strokeWidth = w, cap = StrokeCap.Round)
    fun stroke(p: Path) = drawPath(p, c, style = st)

    when (kind) {
        HapsIconKind.HOME -> {
            stroke(path { moveTo(3f, 11.5f); lineTo(12f, 4f); lineTo(21f, 11.5f) })
            stroke(path { moveTo(5.5f, 10f); lineTo(5.5f, 19.5f); lineTo(18.5f, 19.5f); lineTo(18.5f, 10f) })
            stroke(path { moveTo(10f, 19.5f); lineTo(10f, 14.5f); lineTo(14f, 14.5f); lineTo(14f, 19.5f) })
        }
        HapsIconKind.PLAN -> {
            drawRoundRect(c, Offset(3.5f, 5f), Size(17f, 15.5f), CornerRadius(3.5f), style = st)
            line(3.5f, 10.5f, 20.5f, 10.5f); line(8f, 3f, 8f, 7f); line(16f, 3f, 16f, 7f)
            drawCircle(c, 1.3f, Offset(8.5f, 15f)); drawCircle(c, 1.3f, Offset(12f, 15f)); drawCircle(c, 1.3f, Offset(15.5f, 15f))
        }
        HapsIconKind.STATS -> {
            line(6f, 19.5f, 6f, 13f, 3.6f); line(12f, 19.5f, 12f, 5.5f, 3.6f); line(18f, 19.5f, 18f, 9.5f, 3.6f)
        }
        HapsIconKind.STUDY -> {
            stroke(path {
                moveTo(12f, 6.5f); cubicTo(9.5f, 4.8f, 6f, 4.8f, 3.5f, 5.8f); lineTo(3.5f, 18.5f)
                cubicTo(6f, 17.5f, 9.5f, 17.5f, 12f, 19.2f); cubicTo(14.5f, 17.5f, 18f, 17.5f, 20.5f, 18.5f)
                lineTo(20.5f, 5.8f); cubicTo(18f, 4.8f, 14.5f, 4.8f, 12f, 6.5f); close()
            })
            line(12f, 6.5f, 12f, 19.2f)
        }
        HapsIconKind.WORK -> {
            drawRoundRect(c, Offset(3.5f, 8f), Size(17f, 11.5f), CornerRadius(3f), style = st)
            stroke(path { moveTo(9f, 8f); lineTo(9f, 6.5f); lineTo(15f, 6.5f); lineTo(15f, 8f) })
            line(3.5f, 13.2f, 20.5f, 13.2f)
        }
        HapsIconKind.EXERCISE -> {
            line(5.5f, 8f, 5.5f, 16f, 3.4f); line(18.5f, 8f, 18.5f, 16f, 3.4f)
            line(2.8f, 10.5f, 2.8f, 13.5f); line(21.2f, 10.5f, 21.2f, 13.5f); line(5.5f, 12f, 18.5f, 12f)
        }
        HapsIconKind.SLEEP, HapsIconKind.MOON -> stroke(path {
            moveTo(21f, 12.79f)
            arcTo(Rect(3f, 3f, 21f, 21f), 5f, 260f, false)
            arcTo(Rect(9.84f, 0.16f, 23.84f, 14.16f), 216.5f, -163f, false)
            close()
        })
        HapsIconKind.REST -> {
            stroke(path {
                moveTo(5f, 9.5f); lineTo(5f, 14f); cubicTo(5f, 17.5f, 7.5f, 19.5f, 10.5f, 19.5f); lineTo(11.5f, 19.5f)
                cubicTo(14.5f, 19.5f, 17f, 17.5f, 17f, 14f); lineTo(17f, 9.5f); close()
            })
            stroke(path { moveTo(17f, 10.5f); lineTo(18.5f, 10.5f); cubicTo(21.5f, 10.5f, 21.5f, 15.5f, 18.5f, 15.5f); lineTo(16.8f, 15.5f) })
            line(9f, 3.5f, 9f, 6.5f); line(13f, 3.5f, 13f, 6.5f)
        }
        HapsIconKind.PERSONAL -> stroke(path {
            for (i in 0 until 10) {
                val a = Math.toRadians(-90.0 + i * 36.0)
                val r = if (i % 2 == 0) 9f else 4.2f
                val x = 12f + r * cos(a).toFloat(); val y = 12.5f + r * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        })
        HapsIconKind.OTHER -> {
            drawCircle(c, 8f, Offset(12f, 12f), style = st); drawCircle(c, 2.4f, Offset(12f, 12f))
        }
        HapsIconKind.TIMER -> {
            drawCircle(c, 8f, Offset(12f, 13.5f), style = st)
            stroke(path { moveTo(12f, 9.5f); lineTo(12f, 13.5f); lineTo(15f, 15.2f) })
            line(10f, 2.8f, 14f, 2.8f)
        }
        HapsIconKind.COACH -> {
            drawCircle(c, 8.5f, Offset(12f, 12f), style = st)
            drawCircle(c, 1.3f, Offset(9f, 10.5f)); drawCircle(c, 1.3f, Offset(15f, 10.5f))
            stroke(path { moveTo(8.5f, 14.5f); cubicTo(10f, 17.5f, 14f, 17.5f, 15.5f, 14.5f) })
        }
        HapsIconKind.CHALLENGE -> {
            stroke(path { moveTo(7f, 4f); lineTo(17f, 4f); lineTo(17f, 10f); cubicTo(17f, 13f, 14.8f, 15f, 12f, 15f); cubicTo(9.2f, 15f, 7f, 13f, 7f, 10f); close() })
            stroke(path { moveTo(7f, 6f); lineTo(4.5f, 6f); cubicTo(4.5f, 9f, 5.5f, 10.5f, 7.5f, 11f) })
            stroke(path { moveTo(17f, 6f); lineTo(19.5f, 6f); cubicTo(19.5f, 9f, 18.5f, 10.5f, 16.5f, 11f) })
            line(12f, 15f, 12f, 19f); line(8.5f, 20f, 15.5f, 20f)
        }
        HapsIconKind.RANK -> {   // podium
            stroke(path { moveTo(3.5f, 20f); lineTo(3.5f, 14f); lineTo(9f, 14f); lineTo(9f, 20f) })
            stroke(path { moveTo(9f, 20f); lineTo(9f, 8f); lineTo(15f, 8f); lineTo(15f, 20f) })
            stroke(path { moveTo(15f, 20f); lineTo(15f, 15f); lineTo(20.5f, 15f); lineTo(20.5f, 20f) })
            line(2.5f, 20f, 21.5f, 20f)
        }
        HapsIconKind.SUN -> {
            drawCircle(c, 3.8f, Offset(12f, 12f), style = st)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0); val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                line(12f + dx * 7f, 12f + dy * 7f, 12f + dx * 9.5f, 12f + dy * 9.5f)
            }
        }
    }
}
