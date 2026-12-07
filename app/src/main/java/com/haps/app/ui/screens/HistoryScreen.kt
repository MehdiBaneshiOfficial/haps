package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityEntity
import com.haps.app.domain.CategoryStats
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.ActivityRow
import com.haps.app.ui.components.DateStrip
import com.haps.app.ui.components.EmptyState
import com.haps.app.ui.components.HapsCard
import com.haps.app.ui.components.ProgressRing
import com.haps.app.ui.components.SectionTitle
import com.haps.app.ui.components.StatPill
import com.haps.app.ui.components.StateContainer
import com.haps.app.ui.components.StatusBadge
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.persianDayName
import java.time.LocalDate

@Composable
fun HistoryScreen(vm: MainViewModel, onOpenActivity: (ActivityEntity) -> Unit, onOpenDay24: () -> Unit) {
    val date by vm.historyDate.collectAsStateWithLifecycle()
    val state by vm.historyState.collectAsStateWithLifecycle()
    val summaries by vm.summaries.collectAsStateWithLifecycle()
    val entries by vm.historyEntries.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val today = now.toLocalDate()

    Column(Modifier.padding(top = 4.dp)) {
        DateStrip(date, today, onSelect = { vm.historyDate.value = it })
        StateContainer(state) { day ->
            val actual = CategoryStats.actualByActivity(entries)
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            ProgressRing(day.progress.fraction, "${day.progress.percent.fa()}٪", size = 84.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("${persianDayName(day.date.dayOfWeek)}، ${PersianDate.dayMonth(day.date)}", style = MaterialTheme.typography.titleMedium)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    StatPill("کل", day.progress.total, MaterialTheme.colorScheme.onSurface)
                                    StatPill("انجام‌شده", day.progress.completed, Color(0xFF22A55B))
                                    StatPill("ردشده", day.progress.skipped, Color(0xFFF08A24))
                                    StatPill("در انتظار", day.progress.pending, MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                item { StatsCard(vm, onOpenDay24) }
                item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            SectionTitle("فعالیت‌ها")
                            if (day.activities.isEmpty()) {
                                EmptyState("فعالیتی نبود", "برای این روز فعالیتی ثبت نشده است.")
                            } else day.activities.forEach { a ->
                                ActivityRow(a, onClick = { onOpenActivity(a) }, actualMinutes = actual[a.id]) { StatusBadge(a.status) }
                            }
                        }
                    }
                }
                item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionTitle("اهداف · ${day.goalProgress.completed.fa()} از ${day.goalProgress.total.fa()}")
                            if (day.goals.isEmpty()) {
                                Text("هدفی برای این روز ثبت نشده است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else day.goals.forEach { g ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(
                                        Icons.Filled.Check, contentDescription = null,
                                        tint = if (g.isCompleted) Color(0xFF22A55B) else MaterialTheme.colorScheme.outlineVariant,
                                    )
                                    Text(g.title, style = MaterialTheme.typography.bodyMedium, textDecoration = if (g.isCompleted) TextDecoration.LineThrough else null)
                                }
                            }
                        }
                    }
                }
                val list = when (val s = summaries) {
                    is UiState.Success -> s.data
                    else -> emptyList()
                }
                if (list.isNotEmpty()) {
                    item { SectionTitle("روزهای اخیر", Modifier.padding(top = 6.dp)) }
                    items(list, key = { it.epochDay }) { s ->
                        val d = LocalDate.ofEpochDay(s.epochDay)
                        HapsCard(Modifier.fillMaxWidth(), onClick = { vm.historyDate.value = d }) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${persianDayName(d.dayOfWeek)}، ${PersianDate.dayMonth(d)}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${s.progress.completed.fa()} از ${s.progress.total.fa()} فعالیت · ${s.goals.completed.fa()} از ${s.goals.total.fa()} هدف",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("${s.progress.percent.fa()}٪", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
