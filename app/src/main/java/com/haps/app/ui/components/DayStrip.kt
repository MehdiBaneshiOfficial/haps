package com.haps.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityEntity
import com.haps.app.domain.DayAnalysis
import com.haps.app.domain.MINUTES_PER_DAY
import com.haps.app.domain.Span
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa

private fun hours(min: Int): String {
    val h = min / 60; val m = min % 60
    return if (h == 0) "${m.fa()} دقیقه" else if (m == 0) "${h.fa()} ساعت" else "${h.fa()} ساعت و ${m.fa()} دقیقه"
}

/**
 * The whole day as one bar (00:00 on the right, 24:00 on the left): coloured by what is planned, a marker for "now",
 * and plain words under it — how much of the day is gone, how much is left, how much is still free.
 */
@Composable
fun DayStrip(activities: List<ActivityEntity>, nowMinute: Int?, modifier: Modifier = Modifier) {
    val c = Clay.c
    val planned = DayAnalysis.trackedMinutes(activities.map { Span(it.startMinute, it.endMinute) })
    val free = MINUTES_PER_DAY - planned
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val w = size.width; val h = size.height
            fun x(min: Int, w2: Float = w) = w2 - w2 * (min / MINUTES_PER_DAY.toFloat())   // RTL: 0:00 at the right
            drawRoundRect(c.tint, Offset.Zero, size, CornerRadius(h / 2))
            activities.forEach { a ->
                val x1 = x(a.endMinute); val x2 = x(a.startMinute)
                drawRoundRect(a.category.color(), Offset(x1, 0f), Size((x2 - x1).coerceAtLeast(3f), h), CornerRadius(h / 2))
            }
            if (nowMinute != null) {
                // The part of the day that has already passed gets a light veil.
                val nx = x(nowMinute)
                drawRect(c.bg.copy(alpha = 0.55f), Offset(nx, 0f), Size(w - nx, h))
                drawRect(c.danger, Offset(nx - 1.5f, -3f), Size(3f, h + 6f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
            listOf("۰", "۶", "۱۲", "۱۸", "۲۴").forEachIndexed { i, t ->
                Text(
                    t, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.sub,
                    textAlign = when (i) { 0 -> androidx.compose.ui.text.style.TextAlign.Start; 4 -> androidx.compose.ui.text.style.TextAlign.End; else -> androidx.compose.ui.text.style.TextAlign.Center },
                )
            }
        }
        val line = if (nowMinute != null) {
            "${((nowMinute * 100f) / MINUTES_PER_DAY).toInt().fa()}٪ از روز گذشته · ${hours(MINUTES_PER_DAY - nowMinute)} تا شب"
        } else "این روز ${hours(planned)} برنامه دارد"
        Text(line, style = MaterialTheme.typography.labelLarge, color = c.tx)
        Text(
            if (planned == 0) "همه‌ی ۲۴ ساعت آزاد است" else "برنامه‌ریزی‌شده ${hours(planned)} · آزاد ${hours(free)}",
            style = MaterialTheme.typography.labelMedium, color = c.sub,
        )
    }
}
