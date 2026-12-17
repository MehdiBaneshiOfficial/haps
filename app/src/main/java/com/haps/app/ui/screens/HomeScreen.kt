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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.haps.app.data.SubjectEntity
import com.haps.app.domain.ExamCountdown
import com.haps.app.ui.components.HapsInput
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityStatus
import com.haps.app.ui.components.MiniTimeline
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.Upcoming
import com.haps.app.domain.StudyProgress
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, onOpenPlanner: (level: Int) -> Unit, onOpenTimer: () -> Unit, onOpenStats: () -> Unit, onOpenLeagues: () -> Unit = {}, onEdit: (EditorRequest) -> Unit = {}) {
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
        // The hero only shows whole minutes, so wake up exactly when the running timer reaches the next one
        // (a 1-second tick recomposed the entire Home screen 60x more often than needed).
        while (running != null) {
            value = System.currentTimeMillis()
            delay((60_000L - (value - running.startMillis).mod(60_000L)).coerceAtLeast(500L))
        }
    }
    val savedMin = (entries.filter { it.category == ActivityCategory.STUDY }.sumOf { it.durationMillis } / 60_000L).toInt()
    // Only the part of a running session that falls on today counts here (earlier days are logged when it stops).
    val dayStartMs = now.toLocalDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val liveMin = if (running != null && running.category == ActivityCategory.STUDY)
        ((tickMs - maxOf(running.startMillis, dayStartMs)) / 60_000L).toInt().coerceAtLeast(0) else 0
    val studyMin = savedMin + liveMin
    val baseGoal by LocalSettings.studyGoal.collectAsStateWithLifecycle()
    val goalVersion by com.haps.app.guard.DailyGoal.changed.collectAsStateWithLifecycle()
    val goalContext = androidx.compose.ui.platform.LocalContext.current
    val goal = remember(baseGoal, goalVersion) { com.haps.app.guard.DailyGoal.current(goalContext) }
    var editGoal by remember { mutableStateOf(false) }
    if (editGoal) com.haps.app.guard.GoalEditorDialog { editGoal = false }
    val examDay by LocalSettings.examDay.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var examDialog by remember { mutableStateOf(false) }
    var pickSubject by remember { mutableStateOf(false) }
    var freeSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    val blockMinutes by vm.todayBlockMinutes.collectAsStateWithLifecycle()
    val daysLeft = ExamCountdown.daysLeft(examDay, now.toLocalDate().toEpochDay())
    val studyBlocks = day?.activities.orEmpty().filter {
        it.category == ActivityCategory.STUDY && it.status == ActivityStatus.PENDING
    }
    val upcoming = Upcoming.pick(studyBlocks, nowMin, 1).firstOrNull()
    val paused = studyBlocks.filter { it.startMinute <= nowMin && (blockMinutes[it.id] ?: 0) > 0 }
        .maxByOrNull { it.startMinute }
    val nextStudy = upcoming?.takeIf { it.startMinute <= nowMin } ?: paused ?: upcoming
    val isResume = (nextStudy?.let { blockMinutes[it.id] } ?: 0) > 0

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
        StudyHero(
            greet = greet, date = PersianDate.full(now.toLocalDate()), minutes = studyMin, goalMin = goal,
            runningTitle = running?.title, nextTitle = nextStudy?.title, resumeNext = isResume,
            examText = if (daysLeft != null) "${daysLeft.fa()} روز تا کنکور" else "+ تاریخ کنکور", onExam = { examDialog = true },
            onStart = {
                when {
                    running != null -> onOpenTimer()
                    nextStudy != null -> {
                        vm.startBlock(nextStudy.id, onOpenTimer)
                    }
                    subjects.isNotEmpty() -> { pickSubject = true }
                    else -> vm.startFreeStudy(null, onOpenTimer)
                }
            },
            onStop = { vm.stopTimer(false) },
            onCycleGoal = { editGoal = true },
            onOpenLeagues = onOpenLeagues,
        )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (running == null && (nextStudy != null || subjects.isNotEmpty())) {
            TextButton(onClick = {
                if (subjects.isEmpty()) vm.startFreeStudy(null, onOpenTimer) else pickSubject = true
            }) { Text("مطالعهٔ آزاد") }
        }
        nextStudy?.let { part ->
            val saved = blockMinutes[part.id] ?: 0
            if (saved > 0 && running == null) {
                Text("${part.title} · ${saved.fa()} دقیقه ثبت شده · نیمه‌کاره", color = c.sub,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        val cloud by com.haps.app.online.CloudSync.state.collectAsStateWithLifecycle()
        val cloudError by com.haps.app.online.CloudSync.lastError.collectAsStateWithLifecycle()
        val cloudScope = androidx.compose.runtime.rememberCoroutineScope()
        when (cloud) {
            com.haps.app.online.CloudState.SYNCING -> Text("در حال همگام‌سازی…", color = c.sub)
            com.haps.app.online.CloudState.OFFLINE, com.haps.app.online.CloudState.ERROR -> {
                val blocked = cloudError == "local_account_mismatch"
                TextButton(enabled = !blocked, onClick = {
                    cloudScope.launch { com.haps.app.online.CloudSync.syncNow() }
                }) {
                    Text(if (blocked) "این گوشی اطلاعات حساب دیگری رو داره."
                        else "همگام‌سازی انجام نشد · تلاش دوباره")
                }
            }
            else -> Unit
        }
        FocusDock()
        // First days stay calm: coach and sleep cards appear only once there is something to talk about.
        val hasHistory = studyMin > 0 || day?.activities?.isNotEmpty() == true
        val loggedIn by com.haps.app.online.OnlineManager.loggedIn.collectAsStateWithLifecycle()
        if (hasHistory) {
            if (!loggedIn) BackupNudge()
            CoachCard(vm, onOpenTimer = onOpenTimer, onOpenStats = onOpenStats)
            SleepCard(vm)
        }
        CoachTools(vm, onOpenTimer)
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

    if (examDialog) {
        var text by remember { mutableStateOf(daysLeft?.toString() ?: "") }
        val n = ExamCountdown.parseDays(text)
        val today0 = now.toLocalDate()
        AlertDialog(
            onDismissRequest = { examDialog = false },
            containerColor = c.bg,
            title = { Text("چند روز تا کنکور مونده؟", color = c.tx) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HapsInput(text, { text = it }, "مثلاً ۱۵۰", keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
                    if (n != null) Text(PersianDate.full(today0.plusDays(n.toLong())), style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = n != null,
                    onClick = { if (n != null) { LocalSettings.setExamDay(today0.toEpochDay() + n); examDialog = false } },
                ) { Text("ذخیره", color = if (n != null) c.ac else c.sub) }
            },
            dismissButton = {
                Row {
                    if (examDay != null) TextButton(onClick = { LocalSettings.setExamDay(null); examDialog = false }) { Text("حذف", color = c.danger) }
                    TextButton(onClick = { examDialog = false }) { Text("انصراف", color = c.sub) }
                }
            },
        )
    }

    if (pickSubject) {
        AlertDialog(
            onDismissRequest = { pickSubject = false },
            containerColor = c.bg,
            title = { Text("چی می‌خونی؟", color = c.tx) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    subjects.forEach { subject ->
                        SubjectPickChip(subject) {
                            pickSubject = false
                            if (StudyProgress.candidates(studyBlocks, subject.id, nowMin, blockMinutes).isEmpty()) {
                                vm.startFreeStudy(subject, onOpenTimer)
                            } else freeSubject = subject
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickSubject = false }) { Text("انصراف", color = c.sub) } },
        )
    }
    freeSubject?.let { subject ->
        val matches = StudyProgress.candidates(studyBlocks, subject.id, nowMin, blockMinutes)
        AlertDialog(
            onDismissRequest = { freeSubject = null },
            title = { Text("وصل کردن مطالعه به پارت") },
            text = {
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    matches.forEach { part ->
                        TextButton(onClick = {
                            freeSubject = null
                            vm.startBlock(part.id, onOpenTimer)
                        }) {
                            val saved = blockMinutes[part.id] ?: 0
                            Text("${part.title} · ${formatMinutes(part.startMinute)}" +
                                if (saved > 0) " · ${saved.fa()} دقیقه قبلی" else "")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    freeSubject = null
                    vm.startFreeStudy(subject, onOpenTimer)
                }) { Text("شروع بدون اتصال") }
            },
            dismissButton = { TextButton(onClick = { freeSubject = null }) { Text("انصراف") } },
        )
    }

}

/** A subject chip with its colour dot, for the "what are you studying?" dialog. */
@Composable
private fun SubjectPickChip(s: SubjectEntity, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.clay(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(s.color)))
        Text(s.name, style = MaterialTheme.typography.labelLarge, color = c.tx)
    }
}

/** The green hero: today's study time (big), daily goal bar, and a one-tap start / continue / stop. */
@Composable
private fun StudyHero(
    greet: String, date: String, minutes: Int, goalMin: Int, runningTitle: String?, nextTitle: String?, resumeNext: Boolean,
    examText: String, onExam: () -> Unit,
    onStart: () -> Unit, onStop: () -> Unit, onCycleGoal: () -> Unit, onOpenLeagues: () -> Unit,
) {
    val c = Clay.c
    val host = LocalContext.current as? android.app.Activity
    val view = LocalView.current
    if (c.softSurfaces && host != null) {
        DisposableEffect(host, view, c.dark) {
            val bars = WindowCompat.getInsetsController(host.window, view)
            bars.isAppearanceLightStatusBars = false
            onDispose { bars.isAppearanceLightStatusBars = !c.dark }
        }
    }
    val time = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}".toPersianDigits()
    val frac = (minutes.toFloat() / goalMin).coerceIn(0f, 1f)
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
            .then(if (c.softSurfaces) {
                Modifier.background(Brush.horizontalGradient(listOf(c.acEdge, Color(0xFF141E3C)))).drawBehind {
                    val center = Offset(size.width * 0.19f, size.height * 0.53f)
                    for (radius in listOf(70.dp, 90.dp, 112.dp)) {
                        drawCircle(c.gold.copy(alpha = 0.24f), radius.toPx(), center, style = Stroke(1.dp.toPx()))
                    }
                }
            } else {
                Modifier.background(c.ac).drawBehind {
                    drawCircle(Color.White.copy(alpha = 0.10f), 120.dp.toPx(), Offset(size.width * 0.05f, 0f))
                    drawCircle(Color.White.copy(alpha = 0.07f), 90.dp.toPx(), Offset(size.width * 0.95f, size.height))
                }
            })
            .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HomeMenu()
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(greet, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
                Text(date, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
            }
            LeagueBadge(onClick = onOpenLeagues, onHero = true)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (runningTitle != null) "در حال انجام · $runningTitle" else "مطالعه‌ی امروز",
                style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 1, modifier = Modifier.weight(1f),
            )
            Text(
                examText, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.22f))
                    .clickable(onClick = onExam).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        if (c.softSurfaces) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(time, modifier = Modifier.weight(1f), fontSize = 64.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, lineHeight = 74.sp, maxLines = 1)
                val pose = when {
                    runningTitle != null -> PhoenixMood.FOCUSED
                    frac >= 1f -> PhoenixMood.ACHIEVEMENT
                    nextTitle != null -> PhoenixMood.REMINDER
                    else -> PhoenixMood.HAPPY
                }
                Phoenix(pose, Modifier.size(92.dp), animate = false)
            }
        } else {
            Text(time, fontSize = 88.sp, fontWeight = FontWeight.Bold, color = Color.White, lineHeight = 80.sp)
        }
        Spacer(Modifier.height(6.dp))

        // Daily goal bar — tap to open the goal editor.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onCycleGoal), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("هدف امروز: ${(goalMin / 60).fa()} ساعت", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Text("${(frac * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(frac).height(10.dp).clip(CircleShape).background(if (c.softSurfaces) c.gold else Color.White))
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).clickable(onClick = onStart),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (runningTitle != null) "ادامه‌ی مطالعه" else if (nextTitle != null) (if (resumeNext) "ادامه: $nextTitle" else "شروع: $nextTitle") else "شروع مطالعه",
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

/** One quiet line (not a card): without an account the data lives only on this phone. Hidden for 3 days when dismissed. */
@Composable
private fun BackupNudge() {
    val c = Clay.c
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sp = remember { ctx.getSharedPreferences("haps_ui", android.content.Context.MODE_PRIVATE) }
    var hidden by remember { mutableStateOf(System.currentTimeMillis() < sp.getLong("backup_nudge_until", 0L)) }
    if (hidden) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tint).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "☁ برای اینکه با حذف یا نصب دوباره‌ی برنامه پارت‌هایت نپرد، وارد حساب شو (تب لیگ‌ها).",
            Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = c.sub,
        )
        Text(
            "بعداً", style = MaterialTheme.typography.labelLarge, color = c.ac,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                sp.edit().putLong("backup_nudge_until", System.currentTimeMillis() + 3L * 86_400_000L).apply(); hidden = true
            }.padding(10.dp),
        )
    }
}
