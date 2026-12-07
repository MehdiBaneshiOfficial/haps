package com.haps.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.haps.app.util.fa
import kotlin.math.cos
import kotlin.math.sin

/** A coloured stretch of the day (minutes from 00:00) on a ring. */
data class RingSeg(val start: Int, val end: Int, val color: Color)

/**
 * A 24-hour ring, midnight at the top, clockwise. Outer ring = plan, inner ring = what really happened.
 * Drawn left-to-right regardless of the app's RTL direction so 6 is always on the right.
 */
@Composable
fun DayRing(
    planned: List<RingSeg>,
    actual: List<RingSeg>,
    nowMinute: Int?,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val nowColor = MaterialTheme.colorScheme.error
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(16.dp)) {
                val stroke = size.minDimension * 0.075f
                val gap = stroke * 0.3f

                fun ring(inset: Float, segs: List<RingSeg>) {
                    val d = size.minDimension - inset * 2
                    val topLeft = Offset(inset, inset)
                    drawArc(
                        color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                        topLeft = topLeft, size = Size(d, d), style = Stroke(width = stroke),
                    )
                    segs.forEach { s ->
                        val sweep = (s.end - s.start) / 1440f * 360f
                        if (sweep > 0f) drawArc(
                            color = s.color, startAngle = -90f + s.start / 1440f * 360f, sweepAngle = sweep, useCenter = false,
                            topLeft = topLeft, size = Size(d, d), style = Stroke(width = stroke),
                        )
                    }
                }

                ring(stroke / 2, planned)
                ring(stroke * 1.5f + gap, actual)

                if (nowMinute != null) {
                    val angle = Math.toRadians((-90f + nowMinute / 1440f * 360f).toDouble())
                    val c = Offset(size.width / 2, size.height / 2)
                    val outer = size.minDimension / 2
                    val inner = outer - stroke * 2.6f
                    drawLine(
                        color = nowColor,
                        start = Offset(c.x + (inner * cos(angle)).toFloat(), c.y + (inner * sin(angle)).toFloat()),
                        end = Offset(c.x + (outer * cos(angle)).toFloat(), c.y + (outer * sin(angle)).toFloat()),
                        strokeWidth = 3f, cap = StrokeCap.Round,
                    )
                }
            }
            Text("۰", Modifier.align(Alignment.TopCenter), style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(6.fa(), Modifier.align(Alignment.CenterEnd), style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(12.fa(), Modifier.align(Alignment.BottomCenter), style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(18.fa(), Modifier.align(Alignment.CenterStart), style = MaterialTheme.typography.labelSmall, color = labelColor)
            center()
        }
    }
}
