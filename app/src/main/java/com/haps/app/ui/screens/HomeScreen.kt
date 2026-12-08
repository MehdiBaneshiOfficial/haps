package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.haps.app.data.ActivityCategory
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.Upcoming
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.LocalSettings
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes

/** Home: green study-hours hero with one-tap start, next task, and a slim plan-progress row. */
@Composable
fun HomeScreen(vm: MainViewModel, onOpenPlanner: (level: Int) -> Unit, onOpenTimer: () -> Unit, onOpenStats: () -> Unit) {
    val c = Clay.c
    val state by vm.todayState.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val day = (state as? UiState.Success)?.data
    val nowMin = now.hour * 60 + now.minute
    val greet = when (now.hour) { in 4..11 -> "صبح بخیر"; in 12..16 -> "ظهر بخیر"; in 17..20 -> "عصر بخیر"; else -> "شب بخیر" }

    // Study minutes today = saved STUDY entries + the running STUDY timer (ticks every second while it runs).
    val entries by vm.todayEntries.collectAsStateWithLifecycle()
    val running = timer
    val tickMs by produceState(System.currentTimeMillis(), running) {
        while (running != null) { value = System.currentTimeMillis(); delay(1_000) }
    }
    val savedMin = entries.filter { it.category == ActivityCategory.STUDY }.sumOf { it.minutes }
    val liveMin = if (running != null && running.category == ActivityCategory.STUDY)
        ((tickMs - running.startMillis) / 60_000L).toInt().coerceAtLeast(0) else 0
    val studyMin = savedMin + liveMin
    val goal by LocalSettings.studyGoal.collectAsStateWithLifecycle()
    val nextStudy = day?.let { Upcoming.pick(it.activities.filter { a -> a.category == ActivityCategory.STUDY }, nowMin, 1).firstOrNull() }

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
        StudyHero(
            greet = greet, date = PersianDate.full(now.toLocalDate()), minutes = studyMin, goalMin = goal,
            runningTitle = running?.title, nextTitle = nextStudy?.title,
            onStart = {
                when {
                    running != null -> onOpenTimer()
                    nextStudy != null -> {
                        vm.startTimer(nextStudy.id, nextStudy.title, nextStudy.category, (nextStudy.endMinute - nextStudy.startMinute).coerceAtLeast(1))
                        onOpenTimer()
                    }
                    else -> { vm.startTimer(null, "مطالعه", ActivityCategory.STUDY, 60); onOpenTimer() }
                }
            },
            onStop = { vm.stopTimer(false) },
            onCycleGoal = { LocalSettings.setStudyGoal(if (goal >= 360) 120 else goal + 60) },
        )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Next planned activity (only when no timer is running — the hero already shows the running one).
        val next = day?.let { Upcoming.pick(it.activities, nowMin, 1).firstOrNull() }
        if (running == null && next != null) {
            WideCard(
                HapsIconKind.TIMER, "کار بعدی", "${next.title} · ${formatMinutes(next.startMinute)}", "شروع",
            ) {
                vm.startTimer(next.id, next.title, next.category, (next.endMinute - next.startMinute).coerceAtLeast(1))
                onOpenTimer()
            }
        }

        // Today's plan progress — one slim row.
        val p = day?.progress
        Row(
            Modifier.fillMaxWidth().clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp)).clickable { onOpenPlanner(0) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Ring(p?.fraction ?: 0f, Modifier.size(46.dp), stroke = 6.dp)
                Text("${(p?.percent ?: 0).fa()}٪", style = MaterialTheme.typography.labelSmall, color = c.tx)
            }
            Column(Modifier.weight(1f)) {
                Text("پیشرفت برنامه‌ی امروز", style = MaterialTheme.typography.titleSmall, color = c.tx)
                Text(
                    if (p == null || p.total == 0) "هنوز برنامه‌ای نچیدی · برنامه‌ریزی کن" else "${p.completed.fa()} از ${p.total.fa()} کار انجام شد",
                    style = MaterialTheme.typography.labelMedium, color = c.sub,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}

/** The green hero: today's study time (big), daily goal bar, and a one-tap start / continue / stop. */
@Composable
private fun StudyHero(
    greet: String, date: String, minutes: Int, goalMin: Int, runningTitle: String?, nextTitle: String?,
    onStart: () -> Unit, onStop: () -> Unit, onCycleGoal: () -> Unit,
) {
    val c = Clay.c
    val time = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}".toPersianDigits()
    val frac = (minutes.toFloat() / goalMin).coerceIn(0f, 1f)
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
            .background(c.ac)
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.10f), 120.dp.toPx(), Offset(size.width * 0.05f, 0f))
                drawCircle(Color.White.copy(alpha = 0.07f), 90.dp.toPx(), Offset(size.width * 0.95f, size.height))
            }
            .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(greet, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(date, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        }
        Spacer(Modifier.height(24.dp))
        Text(
            if (runningTitle != null) "در حال انجام · $runningTitle" else "مطالعه‌ی امروز",
            style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 1,
        )
        Text(time, fontSize = 88.sp, fontWeight = FontWeight.Bold, color = Color.White, lineHeight = 96.sp)
        Text("ساعت : دقیقه", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
        Spacer(Modifier.height(16.dp))

        // Daily goal bar — tap to change the goal (2 → 3 → 4 → 5 → 6 hours).
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onCycleGoal), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("هدف امروز: ${(goalMin / 60).fa()} ساعت", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Text("${(frac * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(frac).height(10.dp).clip(CircleShape).background(Color.White))
            }
        }
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).clickable(onClick = onStart),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (runningTitle != null) "ادامه‌ی مطالعه" else if (nextTitle != null) "شروع: $nextTitle" else "شروع مطالعه",
                    style = MaterialTheme.typography.titleMedium, color = c.ac, maxLines = 1,
                )
            }
            if (runningTitle != null) {
                Box(
                    Modifier.height(64.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.22f))
                        .clickable(onClick = onStop).padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("توقف", style = MaterialTheme.typography.titleMedium, color = Color.White) }
            }
        }
    }
}

@Composable
private fun WideCard(icon: HapsIconKind, label: String, title: String, action: String, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBubble(icon, true, c.ac)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.sub)
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx, maxLines = 1)
        }
        Text(
            action, style = MaterialTheme.typography.labelLarge, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier.clayAccent(14.dp, 3.dp).padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun IconBubble(icon: HapsIconKind, on: Boolean, accent: Color) {
    val c = Clay.c
    Box(Modifier.size(44.dp).background(accent.copy(alpha = if (on) 0.16f else 0.10f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        HapsIcon(icon, accent, iconSize = 24.dp)
    }
}
