package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.CategoryStats
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.EmptyState
import com.haps.app.ui.components.HapsCard
import com.haps.app.ui.components.SectionTitle
import com.haps.app.ui.components.color
import com.haps.app.ui.components.label
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatDuration
import kotlin.math.roundToInt

/**
 * Hours per category for the history day or its week. Same rule as the progress ring:
 * completed ÷ total, where skipped activities stay in the total. Real time comes from the timer.
 */
@Composable
fun StatsCard(vm: MainViewModel, onOpenDay24: () -> Unit) {
    val week by vm.statsWeek.collectAsStateWithLifecycle()
    val state by vm.stats.collectAsStateWithLifecycle()

    HapsCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("ساعت‌ها", action = { TextButton(onClick = onOpenDay24) { Text("۲۴ ساعت من") } })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !week, onClick = { vm.statsWeek.value = false }, label = { Text("روز") })
                FilterChip(selected = week, onClick = { vm.statsWeek.value = true }, label = { Text("هفته") })
            }
            when (val s = state) {
                UiState.Loading -> Text("در حال بارگذاری…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                is UiState.Error -> Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val data = s.data
                    if (week) Text(
                        "${PersianDate.dayMonth(data.from)} تا ${PersianDate.dayMonth(data.to)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val stats = CategoryStats.compute(data.activities, data.entries)
                    if (stats.isEmpty()) {
                        EmptyState("داده‌ای نیست", "برای این بازه فعالیتی برنامه‌ریزی نشده و زمانی هم ثبت نشده است.")
                    } else {
                        Text(
                            "برنامه ${formatDuration(stats.sumOf { it.plannedMinutes })} · " +
                                "انجام‌شده ${formatDuration(stats.sumOf { it.completedMinutes })} · " +
                                "واقعی ${formatDuration(stats.sumOf { it.actualMinutes })}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        stats.forEach { st ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(st.category.color()))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(st.category.label(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                        if (st.plannedMinutes > 0) Text(
                                            "${(st.completedFraction * 100).roundToInt().fa()}٪",
                                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { st.completedFraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                                        color = st.category.color(), strokeCap = StrokeCap.Round,
                                    )
                                    Text(
                                        if (st.plannedMinutes > 0) "${formatDuration(st.completedMinutes)} از ${formatDuration(st.plannedMinutes)}" +
                                            (if (st.actualMinutes > 0) " · واقعی ${formatDuration(st.actualMinutes)}" else "")
                                        else "فقط واقعی: ${formatDuration(st.actualMinutes)}",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
