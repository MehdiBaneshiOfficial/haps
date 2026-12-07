package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.CategoryStats
import com.haps.app.domain.DayAnalysis
import com.haps.app.domain.SessionSplitter
import com.haps.app.domain.Span
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.DateStrip
import com.haps.app.ui.components.DayRing
import com.haps.app.ui.components.EmptyState
import com.haps.app.ui.components.HapsCard
import com.haps.app.ui.components.RingSeg
import com.haps.app.ui.components.SectionTitle
import com.haps.app.ui.components.StateContainer
import com.haps.app.ui.components.color
import com.haps.app.ui.components.label
import com.haps.app.util.fa
import com.haps.app.util.formatDuration
import com.haps.app.util.formatMinutes
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** "My 24 hours": plan (outer ring) against real time (inner ring), per-category totals and the untracked gaps. */
@Composable
fun Day24Screen(vm: MainViewModel, onClose: () -> Unit) {
    val date by vm.day24Date.collectAsStateWithLifecycle()
    val state by vm.day24State.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val today = now.toLocalDate()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
            Text("۲۴ ساعت من", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        DateStrip(date, today, onSelect = { vm.day24Date.value = it })
        StateContainer(state) { pa ->
            // A timer that is running right now counts as real time too (it is only written when it stops).
            val live = timer?.let { liveEntries(it.startMillis, now, date, it.activityId, it.title, it.category) }.orEmpty()
            val entries = pa.entries + live
            val spans = entries.map { Span(it.startMinute, it.endMinute) }
            val nowMinute = now.hour * 60 + now.minute
            val until = when {
                date.isBefore(today) -> 1440
                date == today -> nowMinute
                else -> 0
            }
            val tracked = DayAnalysis.trackedMinutes(spans)
            val gaps = DayAnalysis.gaps(spans, until)
            val stats = CategoryStats.compute(pa.activities, entries)

            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DayRing(
                                planned = pa.activities.map {
                                    RingSeg(it.startMinute, it.endMinute, it.category.color().copy(alpha = if (it.status == ActivityStatus.SKIPPED) 0.3f else 1f))
                                },
                                actual = entries.map { RingSeg(it.startMinute, it.endMinute, it.category.color()) },
                                nowMinute = if (date == today) nowMinute else null,
                                modifier = Modifier.fillMaxWidth(0.8f),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(formatDuration(tracked), style = MaterialTheme.typography.titleLarge)
                                    Text("ثبت‌شده از ۲۴ ساعت", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                "حلقهٔ بیرونی: برنامه · حلقهٔ داخلی: زمان واقعی (تایمر)",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionTitle("هر دسته چقدر وقت گرفت")
                            if (stats.isEmpty()) {
                                EmptyState("داده‌ای نیست", "برای این روز نه فعالیتی برنامه‌ریزی شده و نه زمانی ثبت شده است.")
                            } else stats.forEach { st ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(st.category.color()))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(st.category.label(), style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "برنامه ${formatDuration(st.plannedMinutes)} · واقعی ${formatDuration(st.actualMinutes)}",
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        LinearProgressIndicator(
                                            progress = { st.actualFraction }, modifier = Modifier.fillMaxWidth(),
                                            color = st.category.color(), strokeCap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (until > 0) item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle("بدون ثبت · ${formatDuration(gaps.sumOf { it.length })}")
                            val shown = gaps.filter { it.length >= 15 }
                            if (shown.isEmpty()) {
                                Text("بازهٔ قابل‌توجهی بدون ثبت نمانده است.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                shown.take(8).forEach {
                                    Text(
                                        "${formatMinutes(it.start)} – ${formatMinutes(it.end)}  (${formatDuration(it.length)})",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (shown.size > 8) Text("و ${(shown.size - 8).fa()} بازهٔ دیگر", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (entries.isNotEmpty()) item {
                    HapsCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionTitle("زمان‌های ثبت‌شده")
                            entries.sortedBy { it.startMinute }.forEach { e ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(width = 4.dp, height = 36.dp).clip(CircleShape).background(e.category.color()))
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text(
                                            "${formatMinutes(e.startMinute)} – ${formatMinutes(e.endMinute)} · ${formatDuration(e.minutes)}" +
                                                if (e.id <= 0L) " · در حال اجرا" else "",
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (e.id > 0L) TextButton(onClick = { vm.deleteEntry(e.id) }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The part of a running timer that falls on [date], as unsaved entries (id -1). */
private fun liveEntries(
    startMillis: Long, now: LocalDateTime, date: LocalDate, activityId: Long?, title: String,
    category: com.haps.app.data.ActivityCategory,
): List<TimeEntryEntity> {
    val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMillis), ZoneId.systemDefault())
    return SessionSplitter.split(start, now)
        .filter { it.epochDay == date.toEpochDay() }
        .map { TimeEntryEntity(id = -1, activityId = activityId, title = title, category = category, dateEpochDay = it.epochDay, startMinute = it.startMinute, endMinute = it.endMinute) }
}
