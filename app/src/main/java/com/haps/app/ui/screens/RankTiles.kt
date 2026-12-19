package com.haps.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes

internal data class RankTile(
    val rank: Int, val name: String, val value: Int, val activity: String = "off",
    val todayMinutes: Int = 0, val mine: Boolean = false, val owner: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

@Composable
internal fun RankTiles(entries: List<RankTile>, metric: Metric, title: String, subtitle: String? = null) {
    val c = Clay.c
    val shape = RoundedCornerShape(22.dp)
    var visibleCount by rememberSaveable { mutableIntStateOf(60) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(shape).background(c.tint).border(1.dp, c.line, shape).padding(8.dp),
    ) {
        val columns = if (maxWidth >= 264.dp) 4 else 3
        Column {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = c.tx)
                subtitle?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.ac) }
            }
            entries.take(visibleCount).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { entry -> RankTileCard(entry, metric, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (visibleCount < entries.size) NavText("نمایش رتبه‌های بیشتر") { visibleCount += 60 }
        }
    }
}

@Composable
private fun RankTileCard(entry: RankTile, metric: Metric, modifier: Modifier) {
    val c = Clay.c
    val shape = RoundedCornerShape(12.dp)
    val symbol = when {
        entry.activity == "group" -> RankSymbol.GROUP
        entry.activity == "rest" -> RankSymbol.REST
        entry.activity != "study" -> RankSymbol.OFF
        entry.todayMinutes >= 720 -> RankSymbol.ORBIT
        entry.todayMinutes >= 600 -> RankSymbol.SUN
        entry.todayMinutes >= 420 -> RankSymbol.BOLT
        entry.todayMinutes >= 240 -> RankSymbol.LAMP
        else -> RankSymbol.BOOK
    }
    val ink = when (symbol) {
        RankSymbol.OFF -> c.sub
        RankSymbol.REST -> Color(0xFF5EBCE0)
        RankSymbol.BOLT, RankSymbol.SUN -> c.gold
        RankSymbol.ORBIT -> Color(0xFFAE8FF5)
        else -> c.ac
    }
    val nameColor = if (symbol == RankSymbol.OFF) c.sub else c.tx
    val name = entry.name.ifBlank { "عضو هاپس" }
    val fullValue = valueText(entry.value, metric)
    val compact = when (metric) {
        Metric.MINUTES -> formatMinutes(entry.value)
        Metric.TESTS -> entry.value.fa() + " تست"
    }
    BoxWithConstraints(
        modifier.aspectRatio(1f).clip(shape)
            .then(if (entry.mine) Modifier.background(c.tint2) else Modifier)
            .then(entry.onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            .clearAndSetSemantics {
                contentDescription = listOfNotNull("رتبهٔ " + entry.rank.fa(), name, if (entry.mine) "تو" else null,
                    if (entry.owner) "مدیر گروه" else null, symbol.label, fullValue).joinToString("، ")
                entry.onClick?.let { click ->
                    onClick(label = if (symbol == RankSymbol.GROUP) "باز کردن گروه" else "حذف عضو") {
                        click()
                        true
                    }
                }
            }
            .padding(horizontal = 3.dp, vertical = 4.dp),
    ) {
        val iconSize = minOf(54.dp, maxHeight * 0.58f)
        if (entry.rank > 0) Text(
            entry.rank.fa(), Modifier.align(Alignment.TopStart), style = MaterialTheme.typography.labelSmall,
            color = if (entry.rank == 1) c.gold else c.sub, maxLines = 1,
        )
        Column(Modifier.fillMaxWidth().align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            RankGlyph(symbol, ink, Modifier.size(iconSize))
            Text(name, style = MaterialTheme.typography.labelLarge,
                color = nameColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(compact, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                color = if (entry.mine) c.ac else nameColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private enum class RankSymbol(val label: String) {
    BOOK("در حال مطالعه، کمتر از ۴ ساعت"), LAMP("در حال مطالعه، ۴ تا ۷ ساعت"),
    BOLT("در حال مطالعه، ۷ تا ۱۰ ساعت"), SUN("در حال مطالعه، ۱۰ تا ۱۲ ساعت"),
    ORBIT("در حال مطالعه، ۱۲ ساعت یا بیشتر"), REST("در حال استراحت"), OFF("بدون وضعیت فعال"),
    GROUP("گروه"),
}

@Composable
private fun RankGlyph(symbol: RankSymbol, ink: Color, modifier: Modifier) {
    Canvas(modifier) {
        scale(size.minDimension / 32f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.65f, cap = StrokeCap.Round)
            fun line(x: Float, y: Float, endX: Float, endY: Float) =
                drawLine(ink, Offset(x, y), Offset(endX, endY), stroke.width, StrokeCap.Round)
            fun circle(x: Float, y: Float, r: Float) = drawCircle(ink, r, Offset(x, y), style = stroke)
            fun path(vararg points: Pair<Float, Float>) {
                for (index in 1 until points.size) {
                    val from = points[index - 1]
                    val to = points[index]
                    line(from.first, from.second, to.first, to.second)
                }
            }
            when (symbol) {
                RankSymbol.BOOK -> {
                    path(16f to 24f, 11f to 21f, 4f to 21f, 4f to 9f, 11f to 9f, 16f to 12f,
                        21f to 9f, 28f to 9f, 28f to 21f, 21f to 21f, 16f to 24f, 16f to 12f)
                }
                RankSymbol.LAMP -> {
                    path(9f to 17f, 12f to 7f, 20f to 7f, 23f to 17f, 9f to 17f)
                    line(16f, 17f, 16f, 25f)
                    line(10f, 25f, 22f, 25f)
                    line(21f, 17f, 21f, 21f)
                }
                RankSymbol.BOLT -> path(17f to 4f, 8f to 18f, 15f to 18f, 14f to 28f,
                    24f to 13f, 17f to 13f, 17f to 4f)
                RankSymbol.SUN -> {
                    circle(16f, 16f, 6f)
                    line(16f, 4f, 16f, 7f)
                    line(16f, 25f, 16f, 28f)
                    line(4f, 16f, 7f, 16f)
                    line(25f, 16f, 28f, 16f)
                    line(7f, 7f, 9f, 9f)
                    line(23f, 23f, 25f, 25f)
                    line(7f, 25f, 9f, 23f)
                    line(23f, 9f, 25f, 7f)
                }
                RankSymbol.ORBIT -> {
                    circle(16f, 16f, 10f)
                    path(16f to 8f, 18f to 14f, 24f to 16f, 18f to 18f, 16f to 24f,
                        14f to 18f, 8f to 16f, 14f to 14f, 16f to 8f)
                    drawCircle(ink, 2f, Offset(24f, 8f))
                }
                RankSymbol.REST -> {
                    drawRoundRect(ink, Offset(10f, 4f), Size(12f, 24f), CornerRadius(3f), style = stroke)
                    line(14f, 8f, 18f, 8f)
                    line(14f, 16f, 14f, 20f)
                    line(18f, 16f, 18f, 20f)
                }
                RankSymbol.OFF -> {
                    drawArc(ink, -46f, 272f, false, Offset(6f, 7f), Size(20f, 20f), style = stroke)
                    line(16f, 5f, 16f, 15f)
                }
                RankSymbol.GROUP -> {
                    circle(13f, 11f, 4f)
                    drawArc(ink, 180f, 180f, false, Offset(5f, 18f), Size(16f, 12f), style = stroke)
                    drawArc(ink, -80f, 160f, false, Offset(18f, 8f), Size(8f, 8f), style = stroke)
                    drawArc(ink, -86f, 84f, false, Offset(17f, 18f), Size(12f, 12f), style = stroke)
                }
            }
        }
    }
}
