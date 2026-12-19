package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.CalendarGrid
import com.haps.app.domain.TimerMath
import com.haps.app.domain.Weekdays
import com.haps.app.timer.TimerSession
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.ThemeMode
import com.haps.app.ui.UiState
import com.haps.app.ui.components.ClayIconButton
import com.haps.app.ui.components.DEFAULT_HOUR_DP
import com.haps.app.ui.components.DayTimeline
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.ThemeToggle
import com.haps.app.ui.components.ThemeButton
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.persianDayInitial
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The whole app is this one screen (like Diban): a header, and below it ONE view you zoom between —
 * day (timeline) · month (grid) · year (12 mini months). Tap a day to zoom in, the calendar button to zoom out.
 */
@Suppress("DEPRECATION")
@Composable
fun PlannerScreen(vm: MainViewModel, onEdit: (EditorRequest) -> Unit, onOpenTimer: () -> Unit) {
    val c = Clay.c
    val date by vm.selectedDate.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val today = now.toLocalDate()

    val shift: (Int) -> Unit = { k ->
        vm.selectedDate.value = when (level) {
            0 -> date.plusDays(k.toLong())
            1 -> PersianDate.addMonths(date, k)
            else -> PersianDate.addMonths(date, 12 * k)
        }
    }
    val shiftNow by rememberUpdatedState(shift)
    val zoomOut = { if (level < 2) vm.level.value = level + 1 }
    BackHandler(enabled = level < 2) { vm.level.value = level + 1 }

    val title = when (level) {
        0 -> PersianDate.full(date)
        1 -> PersianDate.monthYear(date)
        else -> "سال " + PersianDate.year(date)
    }
    val inView = when (level) {
        0 -> date == today
        1 -> PersianDate.monthStart(date) == PersianDate.monthStart(today)
        else -> PersianDate.yearStart(date) == PersianDate.yearStart(today)
    }

    var showThemes by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // RTL: the first button sits on the right and means "previous".
            ClayIconButton(Icons.Filled.ArrowForward, "قبلی", { shift(-1) })
            ClayIconButton(Icons.Filled.ArrowBack, "بعدی", { shift(1) })
            Text(
                title, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = zoomOut).padding(vertical = 8.dp),
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge, color = c.tx,
            )
            ThemeButton(onClick = { showThemes = true })
            ThemeToggle(c.dark, onClick = { vm.setTheme(if (c.dark) ThemeMode.LIGHT else ThemeMode.DARK) })
        }
        if (showThemes) ThemeSheet(vm, onClose = { showThemes = false })
        Spacer(Modifier.height(10.dp))
        // Segmented zoom: day · month · year
        Row(Modifier.fillMaxWidth().clay(16.dp, 4.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("روز", "ماه", "سال").forEachIndexed { i, label ->
                val on = level == i
                Text(
                    label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    color = if (on) Color.White else c.sub,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.ac else Color.Transparent)
                        .clickable { vm.level.value = i }.padding(vertical = 8.dp),
                )
            }
        }
        if (level == 0) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CalendarGrid.week(date).forEach { d ->
                    val on = d == date
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (on) c.ac else if (d == today) c.tint2 else c.tint)
                            .clickable { vm.selectedDate.value = d }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(persianDayInitial(d.dayOfWeek), style = MaterialTheme.typography.labelSmall, color = if (on) Color.White else c.sub)
                        Text(PersianDate.dayNumber(d).toPersianDigits(), style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.tx)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                var acc = 0f
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f },
                    onDragCancel = { acc = 0f },
                    onDragEnd = { if (abs(acc) > 120f) shiftNow(if (acc < 0) 1 else -1) },
                    onHorizontalDrag = { _, d -> acc += d },
                )
            },
        ) {
            when (level) {
                0 -> DayBody(vm, date, today, now.hour, showHint = inView, onEdit = onEdit)
                1 -> MonthBody(vm, date, today) { d -> vm.selectedDate.value = d; vm.level.value = 0 }
                else -> YearBody(vm, date, today) { d -> vm.selectedDate.value = d; vm.level.value = 1 }
            }
            if (!inView) {
                Text(
                    "برگرد به امروز", color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(22.dp)).background(c.ac).clickable { vm.selectedDate.value = today }
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
        }

        timer?.let { s ->
            Spacer(Modifier.height(10.dp))
            TimerBar(s, onOpen = onOpenTimer, onStop = { vm.stopTimer() })
        }
    }
}

// ───────────────────────── Day ─────────────────────────

@Composable
private fun DayBody(vm: MainViewModel, date: LocalDate, today: LocalDate, nowHour: Int, showHint: Boolean, onEdit: (EditorRequest) -> Unit) {
    val c = Clay.c
    val state by vm.selectedState.collectAsStateWithLifecycle()
    val observedEntries by vm.selectedEntries.collectAsStateWithLifecycle()
    val entries = remember(observedEntries, date) { observedEntries.filter { it.dateEpochDay == date.toEpochDay() } }
    val snap by vm.snap.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var hourDp by remember { mutableFloatStateOf(DEFAULT_HOUR_DP) }
    val isToday = date == today
    val day = (state as? UiState.Success)?.data?.takeIf { it.date == date }

    LaunchedEffect(date, day != null) {
        if (day == null) return@LaunchedEffect
        withFrameNanos { }
        val hour = if (isToday) (nowHour - 1).coerceAtLeast(0) else 7
        scroll.scrollTo(with(density) { (hourDp.dp * hour).roundToPx() })
    }

    Column(Modifier.fillMaxSize()) {
        if (day != null) {
            val p = day.progress
            Text(
                if (p.total == 0) "هنوز برنامه‌ای نیست" else "${p.completed.fa()} از ${p.total.fa()} انجام شد",
                style = MaterialTheme.typography.bodySmall, color = c.sub,
                modifier = Modifier.padding(horizontal = 6.dp).padding(bottom = 6.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                DayTimeline(
                    activities = day.activities,
                    entries = entries,
                    nowMinute = if (isToday) now.hour * 60 + now.minute else null,
                    scrollState = scroll,
                    hourHeightDp = hourDp,
                    snap = snap,
                    onHourHeightChange = { hourDp = it },
                    onActivityClick = { a -> onEdit(EditorRequest(a.id, a.date)) },
                    onToggleDone = { a ->
                        vm.setStatus(a.id, if (a.status == ActivityStatus.COMPLETED) ActivityStatus.PENDING else ActivityStatus.COMPLETED)
                    },
                    onActivityTimeChange = { a, s, e -> vm.moveActivity(a.id, s, e) },
                    onCreateRange = { s, e -> onEdit(EditorRequest(0, date, s, e)) },
                )
                if (p.total == 0 && entries.isEmpty() && showHint) {
                    Text(
                        "روی خط زمان بزن، یا نگه‌دار و بکش", style = MaterialTheme.typography.labelMedium, color = c.sub,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                    )
                }
            }
        }
    }
}

// ───────────────────────── Month ─────────────────────────

@Composable
private fun MonthBody(vm: MainViewModel, date: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val c = Clay.c
    val acts by vm.overview.collectAsStateWithLifecycle()
    val start = remember(date) { PersianDate.monthStart(date) }
    val len = remember(date) { PersianDate.daysInMonth(date) }
    val cells = remember(start, len) { CalendarGrid.monthCells(start, len) }
    val byDay = remember(acts) { acts.groupBy { it.dateEpochDay } }
    val monthActs = remember(acts, start, len) {
        val a = start.toEpochDay()
        acts.filter { it.dateEpochDay in a until a + len }
    }
    val total = monthActs.size
    val done = monthActs.count { it.status == ActivityStatus.COMPLETED }
    val frac = if (total == 0) 0f else done.toFloat() / total
    val activeDays = monthActs.map { it.dateEpochDay }.distinct().size

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 4.dp)) {
        Column(Modifier.fillMaxWidth().clay(24.dp, 6.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Weekdays.persianOrder.forEach { d ->
                    Text(
                        persianDayInitial(d), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = c.sub,
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    week.forEach { d ->
                        Box(Modifier.weight(1f).aspectRatio(1f)) {
                            if (d != null) {
                                val list = byDay[d.toEpochDay()].orEmpty()
                                val f = if (list.isEmpty()) 0f else list.count { it.status == ActivityStatus.COMPLETED }.toFloat() / list.size
                                DayCell(((d.toEpochDay() - start.toEpochDay()).toInt() + 1).fa(), f, list.isNotEmpty(), d == today) { onDay(d) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Ring(frac, Modifier.fillMaxSize(), stroke = 7.dp)
                Text("${(frac * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelLarge, color = c.tx)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (total == 0) "برنامه‌ای برای این ماه نیست" else "${done.fa()} از ${total.fa()} فعالیت انجام شد",
                    style = MaterialTheme.typography.titleSmall, color = c.tx,
                )
                if (total > 0) Text("${activeDays.fa()} روز برنامه‌دار", style = MaterialTheme.typography.bodySmall, color = c.sub)
            }
        }
        Spacer(Modifier.height(70.dp))
    }
}

@Composable
private fun DayCell(label: String, fraction: Float, has: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val c = Clay.c
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxSize().clay(14.dp, 3.dp).clip(shape)
            .then(
                if (isToday) Modifier.border(2.dp, c.ac, shape)
                else if (has) Modifier.border(1.5.dp, c.ac.copy(alpha = 0.25f), shape) else Modifier,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (fraction > 0f) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(fraction.coerceIn(0f, 1f))
                    .background(c.ac.copy(alpha = 0.38f)),
            )
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.tx)
    }
}

// ───────────────────────── Year ─────────────────────────

@Composable
private fun YearBody(vm: MainViewModel, date: LocalDate, today: LocalDate, onMonth: (LocalDate) -> Unit) {
    val acts by vm.overview.collectAsStateWithLifecycle()
    val months = remember(date) {
        val ys = PersianDate.yearStart(date)
        (0 until 12).map { PersianDate.addMonths(ys, it) }
    }
    val days = remember(acts) { acts.map { it.dateEpochDay }.toHashSet() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        months.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { m ->
                    MiniMonth(m, today, days, Modifier.weight(1f)) {
                        onMonth(if (PersianDate.monthStart(today) == m) today else m)
                    }
                }
            }
        }
        Spacer(Modifier.height(70.dp))
    }
}

@Composable
private fun MiniMonth(start: LocalDate, today: LocalDate, days: Set<Long>, modifier: Modifier, onClick: () -> Unit) {
    val c = Clay.c
    val name = remember(start) { PersianDate.monthName(start) }
    val cells = remember(start) { CalendarGrid.monthCells(start, PersianDate.daysInMonth(start)) }
    Column(
        modifier.clay(18.dp, 4.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(name, style = MaterialTheme.typography.labelMedium, color = c.tx, modifier = Modifier.padding(bottom = 3.dp))
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                week.forEach { d ->
                    val fill = when {
                        d == null -> Color.Transparent
                        d == today -> c.ac
                        d.toEpochDay() in days -> c.tint2
                        else -> c.tint.copy(alpha = 0.6f)
                    }
                    Box(Modifier.weight(1f).aspectRatio(1f).background(fill, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

// ───────────────────────── Timer bar ─────────────────────────

@Composable
private fun TimerBar(s: TimerSession, onOpen: () -> Unit, onStop: () -> Unit) {
    val c = Clay.c
    val nowMs by produceState(System.currentTimeMillis(), s.startMillis) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsed = ((nowMs - s.startMillis) / 1000).coerceAtLeast(0)
    val remaining = TimerMath.remainingSeconds(s.plannedMinutes, elapsed)
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleSmall, color = c.tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${TimerMath.formatClock(elapsed)} گذشته", style = MaterialTheme.typography.labelMedium, color = c.sub)
        }
        Text(
            (if (remaining < 0) "+" else "") + TimerMath.formatClock(remaining),
            style = MaterialTheme.typography.titleMedium, color = if (remaining < 0) c.danger else c.ac,
        )
        StopButton(46.dp, onStop)
    }
}

@Composable
fun StopButton(size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val c = Clay.c
    Box(
        Modifier.size(size).clip(CircleShape).background(c.danger).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(size * 0.3f).background(Color.White, RoundedCornerShape(size * 0.08f))) }
}
