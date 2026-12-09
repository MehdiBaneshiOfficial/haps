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
import com.haps.app.data.ActivityStatus
import com.haps.app.ui.components.MiniTimeline
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.Upcoming
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.PhoenixNote
import com.haps.app.ui.components.SpeechBubble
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
fun HomeScreen(vm: MainViewModel, onOpenPlanner: (level: Int) -> Unit, onOpenTimer: () -> Unit, onOpenStats: () -> Unit, onEdit: (EditorRequest) -> Unit = {}) {
    val c = Clay.c
    val state by vm.todayState.collectAsStateWithLifecycle()
    val tomorrowState by vm.tomorrowState.collectAsStateWithLifecycle()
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
    // The phoenix reacts to what is going on: studying, goal reached, halfway, night, or nothing yet.
    val goalFrac = (studyMin.toFloat() / goal).coerceIn(0f, 1f)
    val night = now.hour >= 23 || now.hour < 4
    val (mood, line) = when {
        running != null -> PhoenixMood.READING to "تمرکز کن؛ من کنارتم!"
        goalFrac >= 1f -> PhoenixMood.HAPPY to "آفرین! هدف امروز کامل شد"
        night -> PhoenixMood.SLEEPING to "دیروقته؛ یه استراحت بد نیست"
        studyMin == 0 -> PhoenixMood.THINKING to "امروز از کجا شروع کنیم؟"
        goalFrac >= 0.5f -> PhoenixMood.SURPRISED to "نصف راه رو رفتی! ادامه بده"
        else -> PhoenixMood.FOCUSED to "یه جلسه‌ی دیگه؟ من آماده‌ام"
    }
    val nextStudy = day?.let { Upcoming.pick(it.activities.filter { a -> a.category == ActivityCategory.STUDY }, nowMin, 1).firstOrNull() }

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
        StudyHero(
            greet = greet, date = PersianDate.full(now.toLocalDate()), minutes = studyMin, goalMin = goal, mood = mood, line = line,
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // The next 6 hours, right here: tap empty space to plan, tap a block to edit, circle = done.
        val p = day?.progress
        val tomorrow = (tomorrowState as? UiState.Success)?.data
        val snap by LocalSettings.snap.collectAsStateWithLifecycle()
        val winStart = nowMin / 15 * 15
        val today0 = now.toLocalDate()
        val shifted = (day?.activities.orEmpty()) +
            (tomorrow?.activities.orEmpty()).map { it.copy(startMinute = it.startMinute + 1440, endMinute = it.endMinute + 1440) }
        fun create(s: Int, e: Int) =
            if (s >= 1440) onEdit(EditorRequest(0, today0.plusDays(1), s - 1440, (e - 1440).coerceAtMost(1440)))
            else onEdit(EditorRequest(0, today0, s, e.coerceAtMost(1440)))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("۶ ساعت آینده", style = MaterialTheme.typography.titleLarge, color = c.tx)
                Text(
                    if (p == null || p.total == 0) "هنوز برنامه‌ای برای امروز نچیدی" else "${p.completed.fa()} از ${p.total.fa()} کار امروز انجام شد",
                    style = MaterialTheme.typography.labelMedium, color = c.sub,
                )
            }
            Text(
                "+ کار جدید", style = MaterialTheme.typography.labelLarge, color = Color.White,
                modifier = Modifier.clayAccent(14.dp, 3.dp).clickable { create(winStart, winStart + 60) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        if (p != null && p.total == 0) {
            PhoenixNote(PhoenixMood.THINKING, "امروز هنوز خالیه", "یه بلوک روی خط زمان بساز تا شروع کنیم")
        } else if (p != null && p.completed == p.total) {
            PhoenixNote(PhoenixMood.HAPPY, "همه‌ی کارهای امروز انجام شد!", "عالی بود؛ حالا یه استراحت حسابی حقته")
        }
        MiniTimeline(
            activities = shifted, windowStart = winStart, windowLen = 360, nowMinute = nowMin, snap = snap,
            onActivityClick = { a -> onEdit(EditorRequest(a.id, a.date)) },
            onToggleDone = { a -> vm.setStatus(a.id, if (a.status == ActivityStatus.COMPLETED) ActivityStatus.PENDING else ActivityStatus.COMPLETED) },
            onCreateRange = { s, e -> create(s, e) },
        )
        Text(
            "برنامه‌ی کامل روز ←", style = MaterialTheme.typography.labelLarge, color = c.ac,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)).clickable { onOpenPlanner(0) }.padding(12.dp),
        )
    }
    }
}

/** The green hero: today's study time (big), daily goal bar, and a one-tap start / continue / stop. */
@Composable
private fun StudyHero(
    greet: String, date: String, minutes: Int, goalMin: Int, mood: PhoenixMood, line: String, runningTitle: String?, nextTitle: String?,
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
            .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(greet, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(date, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Phoenix(mood, Modifier.size(76.dp))
            SpeechBubble(line, Modifier.weight(1f, fill = false))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (runningTitle != null) "در حال انجام · $runningTitle" else "مطالعه‌ی امروز",
                style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 1, modifier = Modifier.weight(1f),
            )
            Text("ساعت : دقیقه", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
        }
        Text(time, fontSize = 88.sp, fontWeight = FontWeight.Bold, color = Color.White, lineHeight = 80.sp)
        Spacer(Modifier.height(6.dp))

        // Daily goal bar — tap to change the goal (2 → 3 → 4 → 5 → 6 hours).
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onCycleGoal), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("هدف امروز: ${(goalMin / 60).fa()} ساعت", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Text("${(frac * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(frac).height(10.dp).clip(CircleShape).background(Color.White))
            }
        }
        Spacer(Modifier.height(12.dp))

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
