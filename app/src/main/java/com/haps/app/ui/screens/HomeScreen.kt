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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.Upcoming
import com.haps.app.domain.StudyProgress
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.LocalSettings
import com.haps.app.domain.CurriculumBank
import com.haps.app.ui.components.curriculumSubjects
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
    val entries by vm.todayEntries.collectAsStateWithLifecycle()
    val running = timer
    val savedMillis = entries.filter { it.category == ActivityCategory.STUDY }.sumOf { it.durationMillis }
    val dayStartMs = now.toLocalDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val liveStart = running?.takeIf { it.category == ActivityCategory.STUDY }
        ?.let { maxOf(it.startMillis, dayStartMs) }
    val hasStudyMinutes = savedMillis >= 60_000L ||
        (liveStart != null && System.currentTimeMillis() - liveStart >= 60_000L)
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
            date = PersianDate.full(now.toLocalDate()),
            savedMillis = savedMillis, liveStart = liveStart, goalMin = goal,
            runningTitle = running?.title, nextTitle = nextStudy?.title, resumeNext = isResume,
            examText = if (daysLeft != null) "${daysLeft.fa()} روز تا کنکور" else "D-Day", onExam = { examDialog = true },
            onStart = {
                when {
                    running != null -> onOpenTimer()
                    nextStudy != null -> {
                        vm.startBlock(nextStudy.id, onOpenTimer)
                    }
                    subjects.size == 1 -> vm.startFreeStudy(subjects.single(), onOpenTimer)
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
        nextStudy?.let { part ->
            val saved = blockMinutes[part.id] ?: 0
            if (saved > 0 && running == null) {
                Text("${part.title} · ${saved.fa()} دقیقه ثبت شده · نیمه‌کاره", color = c.sub,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            var goalHandled by remember { mutableStateOf(0) }
            com.haps.app.ui.components.CardStack(
                Modifier.fillMaxWidth(),
                header = {
                    Column {
                        Text("استاد هاپس", style = MaterialTheme.typography.titleLarge, color = c.tx)
                        Text("پیشنهادهای امروز برای مطالعه‌ات", style = MaterialTheme.typography.labelMedium, color = c.sub)
                    }
                },
                slots = listOf(
                    { CoachCard(vm, onOpenTimer = onOpenTimer, onOpenStats = onOpenStats) },
                    { com.haps.app.guard.MorningGoalCard { goalHandled++ } },
                    { com.haps.app.guard.DayPlanCard(goalHandled) },
                    { SleepCard(vm) },
                    { com.haps.app.ui.ReviewSuggestion(vm) },
                ),
            )
            CoachTools(vm, onOpenTimer, overdue = studyBlocks.count { it.endMinute <= nowMin })
            val loggedIn by com.haps.app.online.OnlineManager.loggedIn.collectAsStateWithLifecycle()
            if (!loggedIn && (hasStudyMinutes || day?.activities?.isNotEmpty() == true)) BackupNudge()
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
                        Text(if (blocked) "روی این گوشی اطلاعات یه حساب دیگه ذخیره شده."
                            else "اطلاعات همگام نشد. دوباره امتحان کن")
                    }
                }
                else -> Unit
            }
        }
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
            activities = shifted, entries = entries.filter { it.dateEpochDay == today0.toEpochDay() },
            windowStart = winStart, windowLen = 360, nowMinute = nowMin, snap = snap,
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
        val context = LocalContext.current
        val bank = remember(context) { CurriculumBank.load(context) }
        val scope by LocalSettings.curriculum.collectAsStateWithLifecycle()
        val available = remember(bank, scope, subjects) { curriculumSubjects(bank, scope, subjects) }
        AlertDialog(
            onDismissRequest = { pickSubject = false },
            containerColor = c.bg,
            title = { Text("چی می‌خونی؟", color = c.tx) },
            text = {
                FlowRow(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    available.forEach { subject ->
                        SubjectPickChip(subject) {
                            pickSubject = false
                            val matches = StudyProgress.candidates(studyBlocks, subject.id, nowMin, blockMinutes)
                            if (matches.isEmpty()) vm.startFreeStudy(subject, onOpenTimer)
                            else freeSubject = subject
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pickSubject = false
                    vm.startFreeStudy(null, onOpenTimer)
                }) { Text("شروع بدون انتخاب درس") }
            },
            dismissButton = { TextButton(onClick = { pickSubject = false }) { Text("انصراف", color = c.sub) } },
        )
    }
    freeSubject?.let { subject ->
        val matches = StudyProgress.candidates(studyBlocks, subject.id, nowMin, blockMinutes)
        AlertDialog(
            onDismissRequest = { freeSubject = null },
            title = { Text("مطالعه رو به کدوم پارت وصل کنیم؟") },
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
                }) { Text("شروع مطالعهٔ آزاد") }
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
    date: String, savedMillis: Long, liveStart: Long?, goalMin: Int, runningTitle: String?, nextTitle: String?, resumeNext: Boolean,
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
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
            .background(if (c.softSurfaces) c.acEdge else c.ac)
            .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HomeMenu()
            Text(
                date, Modifier.weight(1f).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                examText, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onExam)
                    .padding(horizontal = 8.dp, vertical = 14.dp),
            )
            LeagueBadge(onClick = onOpenLeagues)
        }
        StudyTotals(savedMillis, liveStart, goalMin, onCycleGoal)
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(66.dp)) {
                Box(Modifier.matchParentSize().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.22f)))
                Box(
                    Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).clickable(onClick = onStart),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (runningTitle != null) "ادامه‌ی مطالعه" else if (nextTitle != null) (if (resumeNext) "ادامه: $nextTitle" else "شروع: $nextTitle") else "شروع مطالعه",
                        style = MaterialTheme.typography.titleMedium, color = c.ac, maxLines = 1,
                    )
                }
            }
            if (runningTitle != null) {
                Box(Modifier.height(66.dp)) {
                    Box(Modifier.matchParentSize().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.22f)))
                    Box(
                        Modifier.height(60.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.28f))
                            .clickable(onClick = onStop).padding(horizontal = 26.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("توقف", style = MaterialTheme.typography.titleMedium, color = Color.White) }
                }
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


@Composable
private fun StudyTotals(savedMillis: Long, liveStart: Long?, goalMin: Int, onCycleGoal: () -> Unit) {
    val c = Clay.c
    val liveMillis by produceState(0L, liveStart, savedMillis) {
        value = 0L
        if (liveStart != null) {
            while (true) {
                value = (System.currentTimeMillis() - liveStart).coerceAtLeast(0)
                delay(1_000L - (savedMillis + value) % 1_000L)
            }
        }
    }
    val seconds = (savedMillis + if (liveStart != null) liveMillis else 0L) / 1_000L
    val time = String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    val fraction = (seconds / (goalMin.coerceAtLeast(1) * 60f)).coerceIn(0f, 1f)

    val digit = MaterialTheme.typography.displaySmall.copy(
        fontFamily = androidx.compose.ui.text.font.FontFamily(
            androidx.compose.ui.text.font.Font(com.haps.app.R.font.vazirmatn_extrabold, FontWeight.ExtraBold),
        ),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 52.sp, lineHeight = 64.sp, color = Color.White, textAlign = TextAlign.Center, textDirection = TextDirection.Ltr,
    )
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            time.map { if (it in '0'..'9') '\u06F0' + (it - '0') else it }.forEach { ch ->
                Box(Modifier.width(if (ch == ':') 16.dp else 32.dp), contentAlignment = Alignment.Center) {
                    Text(ch.toString(), style = digit, maxLines = 1, softWrap = false)
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onCycleGoal),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("هدف امروز: ${(goalMin / 60).fa()} ساعت", style = MaterialTheme.typography.labelMedium, color = Color.White)
            Text("${(fraction * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(fraction).height(10.dp).clip(CircleShape).background(if (c.softSurfaces) c.gold else Color.White))
        }
    }
}
