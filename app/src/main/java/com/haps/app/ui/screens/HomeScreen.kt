package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.Upcoming
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.ActivityRow
import com.haps.app.ui.components.DayBar
import com.haps.app.ui.components.EmptyState
import com.haps.app.ui.components.HapsCard
import com.haps.app.ui.components.ProgressRing
import com.haps.app.ui.components.SectionTitle
import com.haps.app.ui.components.StatPill
import com.haps.app.ui.components.StateContainer
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.persianDayName

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenActivity: (Long) -> Unit,
    onAddActivity: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenTimer: () -> Unit,
    onOpenDay24: () -> Unit,
) {
    val state by vm.todayState.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val nowMinute = now.hour * 60 + now.minute

    StateContainer(state) { day ->
        val p = day.progress
        val gp = day.goalProgress
        val upcoming = Upcoming.pick(day.activities, nowMinute)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                    Text("امروز", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(persianDayName(day.date.dayOfWeek), style = MaterialTheme.typography.headlineMedium)
                    Text(PersianDate.full(day.date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                HapsCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        ProgressRing(p.fraction, "${p.percent.fa()}٪")
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("پیشرفت امروز", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (p.total == 0) "هنوز فعالیتی برای امروز ثبت نشده است"
                                else "${p.completed.fa()} از ${p.total.fa()} فعالیت انجام شده",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                StatPill("انجام‌شده", p.completed, Color(0xFF22A55B))
                                StatPill("باقی‌مانده", p.pending, MaterialTheme.colorScheme.primary)
                                StatPill("ردشده", p.skipped, Color(0xFFF08A24))
                            }
                        }
                    }
                }
            }
            item {
                HapsCard(Modifier.fillMaxWidth(), onClick = onOpenTimer) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (timer != null) "تایمر در حال اجراست" else "تایمر", style = MaterialTheme.typography.titleMedium)
                            Text(
                                timer?.title ?: "برای یک فعالیت یا به‌صورت آزاد شروع کن؛ زمان واقعی ثبت می‌شود.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                        TextButton(onClick = onOpenDay24) { Text("۲۴ ساعت من") }
                    }
                }
            }
            item {
                HapsCard(Modifier.fillMaxWidth(), onClick = onOpenSchedule) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionTitle("برنامهٔ امروز")
                        DayBar(day.activities, nowMinute)
                    }
                }
            }
            item {
                HapsCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        SectionTitle("اهداف امروز", action = { TextButton(onClick = onOpenGoals) { Text(if (gp.total == 0) "افزودن" else "همه") } })
                        if (gp.total == 0) {
                            Text("هدفی برای امروز تعریف نشده است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("${gp.completed.fa()} از ${gp.total.fa()} هدف انجام شده", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { gp.fraction }, modifier = Modifier.fillMaxWidth().height(8.dp), strokeCap = androidx.compose.ui.graphics.StrokeCap.Round)
                            day.goals.take(3).forEach { g ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = g.isCompleted, onCheckedChange = { vm.setGoalCompleted(g.id, it) })
                                    Text(g.title, style = MaterialTheme.typography.bodyMedium, textDecoration = if (g.isCompleted) TextDecoration.LineThrough else null)
                                }
                            }
                        }
                    }
                }
            }
            item {
                HapsCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        SectionTitle("فعالیت‌های پیش‌رو", action = { TextButton(onClick = onAddActivity) { Text("+ افزودن") } })
                        if (upcoming.isEmpty()) {
                            EmptyState(
                                if (p.total == 0) "روز خالی" else "همه‌چیز تمام شد",
                                if (p.total == 0) "با افزودن اولین فعالیت، برنامهٔ امروزت را بساز." else "فعالیت در انتظاری برای ادامهٔ امروز نمانده است.",
                            )
                        } else upcoming.forEach { a ->
                            ActivityRow(a, onClick = { onOpenActivity(a.id) }) {
                                IconButton(onClick = { vm.setStatus(a.id, ActivityStatus.COMPLETED) }) {
                                    Icon(Icons.Filled.Check, contentDescription = "انجام شد", tint = Color(0xFF22A55B))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
