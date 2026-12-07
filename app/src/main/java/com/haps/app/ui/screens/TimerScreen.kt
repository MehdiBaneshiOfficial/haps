package com.haps.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityStatus
import com.haps.app.data.DayData
import com.haps.app.domain.TimerMath
import com.haps.app.timer.TimerSession
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.ActivityRow
import com.haps.app.ui.components.HapsCard
import com.haps.app.ui.components.SectionTitle
import com.haps.app.ui.components.color
import com.haps.app.ui.components.label
import com.haps.app.util.fa
import com.haps.app.util.formatDuration
import kotlinx.coroutines.delay

@Composable
fun TimerScreen(vm: MainViewModel, onClose: () -> Unit) {
    val session by vm.timer.collectAsStateWithLifecycle()
    val today by vm.todayState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
            Text("تایمر", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        val s = session
        if (s != null) RunningTimer(s, vm) else IdleTimer(vm, today)
    }
}

@Composable
private fun RunningTimer(s: TimerSession, vm: MainViewModel) {
    val nowMs by produceState(System.currentTimeMillis(), s.startMillis) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsed = ((nowMs - s.startMillis) / 1000).coerceAtLeast(0)
    val remaining = TimerMath.remainingSeconds(s.plannedMinutes, elapsed)
    val over = remaining < 0
    val progress = TimerMath.progress(s.plannedMinutes, elapsed)
    val cat = s.category.color()

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(s.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(s.category.label(), style = MaterialTheme.typography.labelLarge, color = cat)

        Box(Modifier.size(270.dp), Alignment.Center) {
            CircularProgressIndicator(
                progress = { 1f }, modifier = Modifier.size(270.dp), strokeWidth = 14.dp,
                color = MaterialTheme.colorScheme.surfaceVariant, trackColor = androidx.compose.ui.graphics.Color.Transparent, strokeCap = StrokeCap.Round,
            )
            CircularProgressIndicator(
                progress = { progress }, modifier = Modifier.size(270.dp), strokeWidth = 14.dp,
                color = if (over) MaterialTheme.colorScheme.error else cat,
                trackColor = androidx.compose.ui.graphics.Color.Transparent, strokeCap = StrokeCap.Round,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (over) "از برنامه گذشته" else "باقی‌مانده", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(TimerMath.formatClock(remaining), style = MaterialTheme.typography.displaySmall)
            }
        }

        Text(
            "گذشته: ${TimerMath.formatClock(elapsed)} · برنامه: ${formatDuration(s.plannedMinutes)}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Button(onClick = { vm.stopTimer() }, modifier = Modifier.fillMaxWidth()) { Text("توقف و ثبت زمان واقعی") }
        if (s.activityId != null) {
            OutlinedButton(onClick = { vm.stopTimer(markDone = true) }, modifier = Modifier.fillMaxWidth()) { Text("توقف، ثبت و علامت «انجام شد»") }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun IdleTimer(vm: MainViewModel, today: UiState<DayData>) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ActivityCategory.STUDY) }
    var minutes by remember { mutableIntStateOf(25) }
    val pending = (today as? UiState.Success)?.data?.activities.orEmpty().filter { it.status == ActivityStatus.PENDING }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            HapsCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle("تایمر آزاد")
                    OutlinedTextField(title, { title = it }, label = { Text("عنوان (اختیاری)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActivityCategory.entries.forEach { c ->
                            FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label()) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 25, 45, 60, 90).forEach { m ->
                            FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("${m.fa()} دقیقه") })
                        }
                    }
                    Button(onClick = { vm.startTimer(null, title.trim(), category, minutes) }, modifier = Modifier.fillMaxWidth()) { Text("شروع") }
                }
            }
        }
        item { SectionTitle("شروع از برنامهٔ امروز") }
        if (pending.isEmpty()) {
            item {
                Text(
                    "فعالیت در انتظاری برای امروز نیست.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(pending, key = { it.id }) { a ->
                HapsCard(Modifier.fillMaxWidth()) {
                    ActivityRow(a, onClick = { vm.startTimer(a.id, a.title, a.category, a.endMinute - a.startMinute) }) {
                        TextButton(onClick = { vm.startTimer(a.id, a.title, a.category, a.endMinute - a.startMinute) }) { Text("شروع") }
                    }
                }
            }
        }
    }
}
