package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.domain.CalendarGrid
import com.haps.app.domain.CategoryStats
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.ClayIconButton
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.color
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa

private fun ActivityCategory.fa() = when (this) {
    ActivityCategory.STUDY -> "مطالعه"; ActivityCategory.WORK -> "کار"; ActivityCategory.EXERCISE -> "ورزش"
    ActivityCategory.SLEEP -> "خواب"; ActivityCategory.REST -> "استراحت"; ActivityCategory.PERSONAL -> "شخصی"
    ActivityCategory.OTHER -> "سایر"
}

private fun hm(min: Int): String = when {
    min < 60 -> "${min.fa()} دقیقه"
    min % 60 == 0 -> "${(min / 60).fa()} ساعت"
    else -> "${(min / 60).fa()} ساعت و ${(min % 60).fa()} دقیقه"
}

/** Stats: where the time went — planned vs done vs real (timer) time, per day or per week. */
@Composable
fun StatsScreen(vm: MainViewModel) {
    val c = Clay.c
    val date by vm.historyDate.collectAsStateWithLifecycle()
    val week by vm.statsWeek.collectAsStateWithLifecycle()
    val state by vm.stats.collectAsStateWithLifecycle()
    val step = if (week) 7L else 1L
    val title = if (week) CalendarGrid.weekStart(date).let { "${PersianDate.dayMonth(it)} تا ${PersianDate.dayMonth(it.plusDays(6))}" } else PersianDate.full(date)

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("آمار و بینش", style = MaterialTheme.typography.headlineMedium, color = c.tx)
        Row(Modifier.fillMaxWidth().clay(16.dp, 4.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("روز" to false, "هفته" to true).forEach { (label, w) ->
                val on = week == w
                Text(
                    label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.ac else Color.Transparent)
                        .clickable { vm.statsWeek.value = w }.padding(vertical = 8.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClayIconButton(Icons.Filled.ArrowForward, "قبلی", { vm.historyDate.value = date.minusDays(step) })
            Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = c.tx)
            ClayIconButton(Icons.Filled.ArrowBack, "بعدی", { vm.historyDate.value = date.plusDays(step) })
        }

        val data = (state as? UiState.Success)?.data
        if (data == null) return@Column
        val rows = CategoryStats.compute(data.activities, data.entries)
        val planned = rows.sumOf { it.plannedMinutes }
        val done = rows.sumOf { it.completedMinutes }
        val actual = rows.sumOf { it.actualMinutes }

        if (rows.isEmpty()) {
            Text("برای این بازه هنوز داده‌ای نیست", style = MaterialTheme.typography.bodyMedium, color = c.sub, modifier = Modifier.padding(top = 24.dp).fillMaxWidth(), textAlign = TextAlign.Center)
            return@Column
        }

        Row(
            Modifier.fillMaxWidth().clay(24.dp, 5.dp).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                val f = if (planned == 0) 0f else done.toFloat() / planned
                Ring(f, Modifier.size(84.dp), stroke = 10.dp)
                Text("${(f * 100).toInt().fa()}٪", style = MaterialTheme.typography.titleSmall, color = c.tx)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("برنامه‌ریزی‌شده: ${hm(planned)}", style = MaterialTheme.typography.bodyMedium, color = c.tx)
                Text("انجام‌شده: ${hm(done)}", style = MaterialTheme.typography.bodyMedium, color = c.tx)
                Text("زمان واقعی (تایمر): ${hm(actual)}", style = MaterialTheme.typography.bodyMedium, color = c.sub)
            }
        }

        Text("زمانت کجا رفت", style = MaterialTheme.typography.titleLarge, color = c.tx)
        val max = rows.maxOf { maxOf(it.plannedMinutes, it.actualMinutes) }.coerceAtLeast(1)
        rows.forEach { r ->
            Column(Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row {
                    Text(r.category.fa(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.tx)
                    Text(hm(r.plannedMinutes), style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
                Bar(r.plannedMinutes.toFloat() / max, r.category.color().copy(alpha = 0.35f))
                if (r.actualMinutes > 0) {
                    Bar(r.actualMinutes.toFloat() / max, r.category.color())
                    Text("واقعی: ${hm(r.actualMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.sub)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(10.dp).background(Clay.c.tint, RoundedCornerShape(5.dp))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0.02f, 1f)).background(color, RoundedCornerShape(5.dp)))
    }
}
