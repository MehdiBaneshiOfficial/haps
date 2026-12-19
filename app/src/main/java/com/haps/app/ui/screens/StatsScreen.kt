package com.haps.app.ui.screens

import com.haps.app.util.toPersianDigits
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityStatus
import com.haps.app.data.ActivityEntity
import com.haps.app.data.RangeData
import com.haps.app.domain.CategoryReport
import com.haps.app.domain.StatSpan
import com.haps.app.domain.StatsEngine
import com.haps.app.domain.StudyWeek
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.StatsPeriod
import com.haps.app.ui.StatsWindow
import com.haps.app.ui.UiState
import com.haps.app.ui.components.ClayIconButton
import com.haps.app.ui.components.Columns
import com.haps.app.ui.components.DayDial
import com.haps.app.ui.components.DaySeg
import com.haps.app.ui.components.Donut
import com.haps.app.ui.components.HBar
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HeatGrid
import com.haps.app.ui.components.LineCompare
import com.haps.app.ui.components.OnPastel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.PlanActualStrip
import com.haps.app.ui.components.StackedBars
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.components.color
import com.haps.app.ui.components.iconKind
import com.haps.app.ui.components.label
import com.haps.app.ui.components.pastel
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import com.haps.app.util.persianDayInitial
import com.haps.app.util.persianDayName
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// ───────────────────────── formatting ─────────────────────────

private fun hm(min: Int): String = when {
    min <= 0 -> "۰"
    min < 60 -> "${min.fa()} دقیقه"
    min % 60 == 0 -> "${(min / 60).fa()} ساعت"
    else -> "${(min / 60).fa()} ساعت و ${(min % 60).fa()} دقیقه"
}

/** Compact: "۳:۲۰" style for tight places. */
private fun hmShort(min: Int): String = when {
    min <= 0 -> "۰"
    min < 60 -> "${min.fa()}د"
    else -> "${(min / 60).fa()}:${"%02d".format(min % 60).let { s -> s.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("") }}"
}

private fun pct(f: Float) = "${(f * 100).toInt().fa()}٪"

private val PERIODS = listOf(StatsPeriod.DAY to "امروز", StatsPeriod.WEEK to "هفته", StatsPeriod.MONTH to "ماه", StatsPeriod.YEAR to "سال")

private fun shift(p: StatsPeriod, a: LocalDate, dir: Int): LocalDate = when (p) {
    StatsPeriod.DAY -> a.plusDays(dir.toLong())
    StatsPeriod.WEEK -> a.plusDays(7L * dir)
    StatsPeriod.MONTH -> PersianDate.addMonths(a, dir)
    StatsPeriod.YEAR -> PersianDate.addMonths(a, 12 * dir)
}

private fun windowLabel(w: StatsWindow, today: LocalDate): String = when (w.period) {
    StatsPeriod.DAY -> when (w.from) {
        today -> "امروز · ${PersianDate.format(w.from, "EEEE d MMMM")}"
        today.minusDays(1) -> "دیروز · ${PersianDate.format(w.from, "EEEE d MMMM")}"
        else -> PersianDate.format(w.from, "EEEE d MMMM yyyy")
    }
    StatsPeriod.WEEK -> (if (!today.isBefore(w.from) && !today.isAfter(w.to)) "این هفته · " else "") + "${PersianDate.dayMonth(w.from)} تا ${PersianDate.dayMonth(w.to)}"
    StatsPeriod.MONTH -> PersianDate.monthYear(w.from)
    StatsPeriod.YEAR -> "سال ${PersianDate.year(w.from)}"
}

// ───────────────────────── screen ─────────────────────────

/** Stats: opens on today. Period tabs + a date stepper on top, a category filter that every chart obeys, then many views of the same data. */
@Composable
fun StatsScreen(
    vm: MainViewModel,
    onOpenBlock: (EditorRequest) -> Unit = {},
    onOpenRecovery: () -> Unit = {},
) {
    val c = Clay.c
    val w by vm.statsWindow.collectAsStateWithLifecycle()
    val state by vm.statsData.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val today = now.toLocalDate()
    val nowMin = now.hour * 60 + now.minute
    var catName by rememberSaveable { mutableStateOf<String?>(null) }
    val cat = ActivityCategory.entries.firstOrNull { it.name == catName }
    // keep showing the last data while the next window loads, so the screen never flashes empty
    val lastData = remember { arrayOfNulls<RangeData>(1) }
    (state as? UiState.Success)?.data?.let { lastData[0] = it }
    val data = lastData[0]?.takeIf { it.from == w.prevFrom && it.to == w.to }
    val linked by vm.statsBlockMinutes.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("آمار", style = MaterialTheme.typography.headlineMedium, color = c.tx)

        // period tabs
        Row(Modifier.fillMaxWidth().clay(18.dp, 4.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PERIODS.forEach { (p, label) ->
                val on = w.period == p
                Box(
                    Modifier.weight(1f).height(40.dp)
                        .then(if (on) Modifier.clayAccent(13.dp, 3.dp) else Modifier)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable { vm.statsPeriod.value = p; vm.statsAnchor.value = today },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub) }
            }
        }

        // date stepper (RTL: the right arrow goes back in time)
        val atNow = !today.isBefore(w.from) && !today.isAfter(w.to)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClayIconButton(Icons.Filled.ArrowForward, "قبلی", { vm.statsAnchor.value = shift(w.period, vm.statsAnchor.value, -1) })
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(windowLabel(w, today), style = MaterialTheme.typography.titleSmall, color = c.tx, textAlign = TextAlign.Center, maxLines = 1)
                if (!atNow) Text(
                    "برگشت به ${PERIODS.first { it.first == w.period }.second.let { if (w.period == StatsPeriod.DAY) "امروز" else "$it جاری" }}",
                    style = MaterialTheme.typography.labelMedium, color = c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.statsAnchor.value = today }.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            ClayIconButton(Icons.Filled.ArrowBack, "بعدی", { vm.statsAnchor.value = shift(w.period, vm.statsAnchor.value, 1) }, enabled = !atNow && w.to.isBefore(today))
        }

        if (w.period == StatsPeriod.WEEK) {
            if (data != null) {
                val model = remember(data, linked, w, today, nowMin) {
                    StudyWeek.build(data.activities, data.entries, w.from.toEpochDay(), today.toEpochDay(), nowMin, linked)
                }
                WeeklyStudyCard(model, today, onOpenBlock, onOpenRecovery)
                SubjectStatsSection(vm, w, data)
            }
        }

        if (w.period == StatsPeriod.DAY) {
            val notes by vm.studyResults.collectAsStateWithLifecycle()
            val zone = java.time.ZoneId.systemDefault()
            notes.filter { java.time.Instant.ofEpochMilli(it.optLong("start")).atZone(zone).toLocalDate() == w.from }
                .sortedBy { it.optLong("start") }.forEach { log ->
                val subject = log.optString("subject")
                val topic = listOf(log.optString("grade"), subject, log.optString("chapter"), log.optString("topic")).filter { it.isNotBlank() }.joinToString(" · ")
                Card(topic.ifBlank { "مطالعهٔ آزاد" }, "نتیجهٔ پارت") {
                    Text(listOf("tests" to "تست", "written" to "سؤال تشریحی").filter { log.has(it.first) }
                        .joinToString(" · ") { log.optInt(it.first).fa() + " " + it.second }.ifBlank { "زمان مطالعه ثبت شد" })
                }
            }
            val example = notes.filter { (it.optInt("tests") > 0) != (it.optInt("written") > 0) && it.optString("subject").isNotBlank() }
                .maxByOrNull { it.optLong("start") }
            if (example != null && w.from == today && data != null) {
                val name = example.optString("subject")
                val testing = example.optInt("tests") > 0
                val countKey = if (testing) "tests" else "written"
                val unit = if (testing) "تست" else "سؤال تشریحی"
                val samples = notes.filter { it.optString("subject") == name &&
                    it.optString("grade") == example.optString("grade") &&
                    it.optString("chapter") == example.optString("chapter") &&
                    it.optString("track") == example.optString("track") &&
                    it.optString("topic") == example.optString("topic") &&
                    it.optInt(countKey) > 0 && it.optInt(if (testing) "written" else "tests") == 0 }

                if (samples.size >= 3) {
                    val duration = (samples.sumOf { (it.optLong("end") - it.optLong("start")).coerceAtLeast(0L) } /
                        60000.0 * 10 / samples.sumOf { it.optInt(countKey) }).toInt().coerceIn(1, 1440)
                    val blocks = data.activities.filter { it.dateEpochDay == today.toEpochDay() && it.status != ActivityStatus.SKIPPED }
                    val start = (nowMin + 1..1440 - duration).firstOrNull { m -> blocks.none { m < it.endMinute && m + duration > it.startMinute } }
                    Card("تخمین استاد برای $name", "بر اساس ${samples.size.fa()} پارت ثبت‌شده") {
                        Text("برای ۱۰ $unit حدود ${duration.fa()} دقیقه کنار بذار.")
                        if (start != null) TextButton(onClick = { onOpenBlock(EditorRequest(0, today, start, start + duration, name, if (testing) "test" else "exercise")) }) {
                            Text("چیدن این پارت")
                        }
                    }
                }
            }
        }
        // category filter
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip("همه", null, cat == null) { catName = null }
            ActivityCategory.entries.forEach { k -> FilterChip(k.label(), k, cat == k) { catName = if (cat == k) null else k.name } }
        }

        if (data == null) {
            Text("داریم آمار رو حساب می‌کنیم…", style = MaterialTheme.typography.bodyMedium, color = c.sub, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
        } else {
            val acts = remember(data, cat) { if (cat == null) data.activities else data.activities.filter { it.category == cat } }
            val spans = remember(data, cat) {
                StatsEngine.spans(data.activities, data.entries)
                    .filter { (cat == null || it.cat == cat) && (it.real || it.cat != ActivityCategory.STUDY) }
            }
            // stage 4: subjects lead the screen (hidden when a non-study category is filtered)
            if (w.period != StatsPeriod.WEEK && (cat == null || cat == ActivityCategory.STUDY)) SubjectStatsSection(vm, w, data)
            AnimatedContent(w, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "period") { win ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (win.period == StatsPeriod.DAY) DayStats(win, spans, acts, today, nowMin, cat)
                    else PeriodStats(win, spans, acts, data, today, nowMin, cat) { catName = it.name }
                }
            }
        }
        Spacer(Modifier.height(96.dp)) // clear the floating bottom bar
    }
}

@Composable
private fun WeeklyStudyCard(
    week: StudyWeek,
    today: LocalDate,
    onOpenBlock: (EditorRequest) -> Unit,
    onOpenRecovery: () -> Unit,
) {
    val c = Clay.c
    val current = today.toEpochDay()
    var selected by remember(week.days.first().day) { mutableStateOf<Long?>(null) }
    val shown = week.days.firstOrNull { it.day == selected } ?: week.days.lastOrNull { it.day <= current }
    val scale = week.days.maxOf { maxOf(it.scheduled, it.recorded) }.coerceAtLeast(1)
    Card("مطالعهٔ هفته") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(Modifier.weight(1f), "زمان ثبت‌شده", hm(week.recorded))
            Tile(Modifier.weight(1f), "زمان برنامه تا امروز", hm(week.scheduled))
        }
        Text(if (week.due == 0) "هنوز موعد هیچ پارت درسی نرسیده."
            else "${week.completed.fa()} از ${week.due.fa()} پارتِ موعدگذشته انجام شده", color = c.tx)
        if (week.completedWithoutTime > 0) {
            Text("${week.completedWithoutTime.fa()} پارت انجام شد و زمان مطالعه‌اش ثبت نشده.", color = c.sub,
                style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            week.days.forEach { day ->
                val date = LocalDate.ofEpochDay(day.day)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if (shown?.day == day.day) c.tint else Color.Transparent)
                        .clickable(enabled = day.day <= current) { selected = day.day }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.height(78.dp), verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.width(6.dp).height((78f * day.scheduled / scale).dp)
                            .clip(RoundedCornerShape(4.dp)).background(c.line))
                        Box(Modifier.width(6.dp).height((78f * day.recorded / scale).dp)
                            .clip(RoundedCornerShape(4.dp)).background(c.ac))
                    }
                    Text(persianDayInitial(date.dayOfWeek), color = c.sub, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Legend(c.line, "برنامه")
            Legend(c.ac, "ثبت‌شده")
        }
        shown?.let { day ->
            Text("${PersianDate.dayMonth(LocalDate.ofEpochDay(day.day))} · ${hm(day.scheduled)} برنامه · ${hm(day.recorded)} ثبت‌شده",
                color = c.sub, style = MaterialTheme.typography.bodySmall)
        }
    }

    if (week.overdue.isNotEmpty()) {
        val todayOverdue = week.overdue.count { it.dateEpochDay == current && com.haps.app.domain.RecoveryPlanner.canMove(it) }
        Card("پارت‌های عقب‌افتاده", "${week.overdue.size.fa()} پارت هنوز باز است") {
            week.overdue.take(3).forEach { part ->
                TextButton(onClick = { onOpenBlock(EditorRequest(part.id, part.date)) }) {
                    Text(part.title + if (part.id in week.partial) " · نیمه‌کاره" else "")
                }
            }
            if (todayOverdue > 0) {
                TextButton(onClick = onOpenRecovery) { Text("بازچینی پارت‌های امروز") }
            }
        }
    }
}

@Composable
private fun FilterChip(text: String, cat: ActivityCategory?, on: Boolean, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.then(if (on) Modifier.clay(14.dp, 3.dp, fill = cat?.pastel() ?: c.tint2, lip = cat?.color() ?: c.ac) else Modifier.clay(14.dp, 3.dp))
            .clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (cat != null) HapsIcon(cat.iconKind(), if (on) OnPastel else cat.color(), iconSize = 18.dp)
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (on && cat != null) OnPastel else if (on) c.ac else c.tx)
    }
}

@Composable
private fun Card(title: String, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
        content()
    }
}

/** Number tile with an optional change badge (▲ / ▼ percent). */
@Composable
private fun Tile(modifier: Modifier, label: String, value: String, delta: Int? = null, note: String? = null) {
    val c = Clay.c
    Column(modifier.clay(18.dp, 4.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.sub, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, color = c.tx, maxLines = 1)
        if (delta != null) DeltaBadge(delta) else if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = c.sub, maxLines = 1)
    }
}

@Composable
private fun DeltaBadge(delta: Int) {
    val c = Clay.c
    val up = delta >= 0
    val col = if (delta == 0) c.sub else if (up) c.ac else c.danger
    Text(
        (if (delta == 0) "بدون تغییر" else (if (up) "▲ " else "▼ ") + "${kotlin.math.abs(delta).fa()}٪"),
        style = MaterialTheme.typography.labelSmall, color = col,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(col.copy(alpha = 0.12f)).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun Legend(color: Color, text: String, dashed: Boolean = false) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(width = if (dashed) 14.dp else 10.dp, height = if (dashed) 3.dp else 10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(text, style = MaterialTheme.typography.labelSmall, color = c.sub)
    }
}

@Composable
private fun AxisLabels(labels: List<String>) {
    val c = Clay.c
    Row(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, s ->
            Text(
                s, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.sub, maxLines = 1,
                textAlign = when (i) { 0 -> TextAlign.Start; labels.lastIndex -> TextAlign.End; else -> TextAlign.Center },
            )
        }
    }
}

@Composable
private fun EmptyCard(text: String) {
    val c = Clay.c
    Column(
        Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Phoenix(PhoenixMood.THINKING, Modifier.size(110.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center)
    }
}

private fun catColor(cat: ActivityCategory?, c: com.haps.app.ui.theme.ClayPalette) = cat?.color() ?: c.ac

// ───────────────────────── one day ─────────────────────────

@Composable
private fun DayStats(w: StatsWindow, all: List<StatSpan>, acts: List<ActivityEntity>, today: LocalDate, nowMin: Int, cat: ActivityCategory?) {
    val c = Clay.c
    val day = w.from
    val isToday = day == today
    val ep = day.toEpochDay()
    val spans = remember(all, ep) { all.filter { it.day == ep } }
    val prev = remember(all, w) { StatsEngine.inRange(all, w.prevFrom, w.prevTo) }
    val dayActs = remember(acts, ep) { acts.filter { it.dateEpochDay == ep }.sortedBy { it.startMinute } }
    val total = StatsEngine.total(spans)
    val prevAvg = StatsEngine.total(prev) / 7
    val plan = remember(acts, day, nowMin) { StatsEngine.plan(acts, day, day, today, nowMin) }
    val focus = spans.filter { it.real }.sumOf { it.minutes }
    val sessions = spans.count { it.real }

    if (day.isAfter(today)) { EmptyCard("این روز هنوز نرسیده. برنامه‌اش را از برنامه‌ریز بچین."); return }

    if (cat == null) {
        Card("۲۴ ساعت روز", "بازه‌های خالی یعنی زمانی که چیزی براش ثبت نشده.") {
            val actual = remember(spans) { spans.filter { it.real } }
            Text("هر خونه ۱۰ دقیقه‌ست. رنگ پررنگ‌تر یعنی زمان ثبت‌شدهٔ بیشتر.", color = c.sub)
            for (row in 0 until 6) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text((row * 4).fa(), Modifier.width(22.dp), color = c.sub, style = MaterialTheme.typography.labelSmall)
                    for (column in 0 until 24) {
                        val start = row * 240 + column * 10
                        val filled = (start until start + 10).count { minute -> actual.any { minute >= it.start && minute < it.end } }
                        Box(Modifier.weight(1f).height(11.dp).background(
                            if (filled == 0) c.tint else c.ac.copy(alpha = .25f + filled * .075f)))
                    }
                }
            }
            var cursor = 0
            fun clock(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60).toPersianDigits()
            for (record in spans.filter { it.real }.sortedBy { it.start }) {
                if (record.start > cursor) Text("${clock(cursor)} تا ${clock(record.start)} · ثبت نشده", color = c.sub)
                Text("${clock(record.start)} تا ${clock(record.end)} · ${record.title}", color = c.tx)
                cursor = maxOf(cursor, record.end)
            }
            val limit = if (isToday) nowMin else 1440
            if (cursor < limit) Text("${clock(cursor)} تا ${clock(limit)} · ثبت نشده", color = c.sub)
            if (isToday) Text("${clock(nowMin)} تا ۲۴:۰۰ · باقی امروز", color = c.sub)
        }
    }
    // hero: 24h dial
    Column(Modifier.fillMaxWidth().clay(24.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DayDial(spans.map { DaySeg(it.start, it.end, it.cat.color()) }, if (isToday) nowMin else null, Modifier.size(176.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(hmShort(total), style = MaterialTheme.typography.headlineSmall, color = c.tx)
                    Text(if (total < 60) "دقیقه ثبت‌شده" else "ساعت ثبت‌شده", style = MaterialTheme.typography.labelSmall, color = c.sub)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("در برابر میانگین ۷ روز قبل", if (prevAvg == 0) "—" else hm(prevAvg)) { StatsEngine.delta(total, prevAvg)?.let { DeltaBadge(it) } }
                MiniStat("برنامه‌های انجام‌شده", if (plan.total == 0) "برنامه‌ای نبود" else "${plan.done.fa()} از ${plan.total.fa()}")
                MiniStat("تمرکز با تایمر", if (focus == 0) "—" else "${hm(focus)} · ${sessions.fa()} جلسه")
            }
        }
        // category ribbon of today
        val byCat = StatsEngine.byCategory(spans).filterValues { it > 0 }.toList().sortedByDescending { it.second }
        if (byCat.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.tint)) {
                byCat.forEach { (k, m) -> Box(Modifier.weight(m.toFloat()).fillMaxSize().background(k.color())) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                byCat.forEach { (k, m) -> Legend(k.color(), "${k.label()} ${pct(m / total.toFloat())}") }
            }
        }
    }

    if (spans.isEmpty() && dayActs.isEmpty()) {
        EmptyCard(if (isToday) "امروز هنوز چیزی ثبت نشده. یک تایمر بزن یا برنامه‌ای را تیک بزن تا اینجا جان بگیرد." else "برای این روز چیزی ثبت نشده.")
        return
    }

    Card("برنامه یا واقعیت؟", "بالا: چیزی که برنامه ریخته بودی · پایین: چیزی که واقعاً انجام شد") {
        PlanActualStrip(
            dayActs.map { DaySeg(it.startMinute, it.endMinute, it.category.color()) },
            spans.map { DaySeg(it.start, it.end, it.cat.color()) },
            if (isToday) nowMin else null,
        )
        AxisLabels(listOf("۰۰", "۰۶", "۱۲", "۱۸", "۲۴"))
        if (plan.plannedMinutes > 0) {
            val f = (total.toFloat() / plan.plannedMinutes).coerceAtMost(9.99f)
            Text("${hm(total)} از ${hm(plan.plannedMinutes)} برنامه‌ریزی‌شده (${pct(f)})", style = MaterialTheme.typography.labelMedium, color = c.tx)
        }
    }

    // per category: actual vs planned vs usual
    val planned = remember(acts, day) { StatsEngine.plannedByCategory(acts, day, day) }
    val actual = StatsEngine.byCategory(spans)
    val usual = StatsEngine.byCategory(prev).mapValues { it.value / 7 }
    val rows = ActivityCategory.entries.filter { (actual[it] ?: 0) > 0 || (planned[it] ?: 0) > 0 }
    if (rows.isNotEmpty()) Card("هر دسته چقدر؟", "خط سیاه = برنامه · درصد = نسبت به میانگین هفته‌ی قبل") {
        val scale = rows.maxOf { maxOf(actual[it] ?: 0, planned[it] ?: 0) }.coerceAtLeast(1)
        rows.sortedByDescending { actual[it] ?: 0 }.forEach { k ->
            val a = actual[k] ?: 0; val p = planned[k] ?: 0
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HapsIcon(k.iconKind(), k.color(), iconSize = 18.dp)
                    Text(k.label(), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.tx)
                    Text(hm(a), style = MaterialTheme.typography.labelMedium, color = if (a > 0) k.color() else c.sub)
                    StatsEngine.delta(a, usual[k] ?: 0)?.let { DeltaBadge(it) }
                }
                HBar(a / scale.toFloat(), k.color(), marker = if (p > 0) p / scale.toFloat() else null)
            }
        }
    }

    // hour by hour
    if (spans.isNotEmpty()) {
        val hours = StatsEngine.hourly(spans)
        val peak = hours.indices.maxByOrNull { hours[it] } ?: 0
        Card("ساعت به ساعت", "پرکارترین ساعت: ${formatMinutes(peak * 60)} تا ${formatMinutes((peak + 1) * 60)} · ${hm(hours[peak])}") {
            Columns(hours, catColor(cat, c), Modifier.fillMaxWidth().height(90.dp), highlight = peak)
            AxisLabels(listOf("۰۰", "۰۶", "۱۲", "۱۸", "۲۴"))
        }
    }

    // the exact log
    if (spans.isNotEmpty()) Card("ریز کارها", "${spans.size.fa()} بازه · ${hm(total)}") {
        spans.forEach { s -> SpanRow(s) }
    }
    val missed = dayActs.filter { it.status == com.haps.app.data.ActivityStatus.SKIPPED || (it.status == com.haps.app.data.ActivityStatus.PENDING && (!isToday || it.endMinute <= nowMin)) }
    if (missed.isNotEmpty()) Card("جا مانده‌ها", "برنامه‌هایی که انجام نشدند") {
        missed.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c.danger))
                Text("${formatMinutes(a.startMinute)}–${formatMinutes(a.endMinute)}", style = MaterialTheme.typography.labelMedium, color = c.sub)
                Text(a.title, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.tx, maxLines = 1)
                Text(if (a.status == com.haps.app.data.ActivityStatus.SKIPPED) "رد شد" else "انجام نشد", style = MaterialTheme.typography.labelSmall, color = c.danger)
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, extra: @Composable () -> Unit = {}) {
    val c = Clay.c
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.sub)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(value, style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1)
            extra()
        }
    }
}

@Composable
private fun SpanRow(s: StatSpan) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(s.cat.color()))
        Column(Modifier.weight(1f)) {
            Text(s.title.ifBlank { s.cat.label() }, style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1)
            Text("${formatMinutes(s.start)} تا ${formatMinutes(s.end)} · ${if (s.real) "تایمر" else "تیک برنامه"}", style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
        Text(hm(s.minutes), style = MaterialTheme.typography.labelMedium, color = s.cat.color())
    }
}

// ───────────────────────── week / month / year ─────────────────────────

private class Bucket(val label: String, val from: LocalDate, val to: LocalDate)

private fun buckets(w: StatsWindow): List<Bucket> =
    if (w.period == StatsPeriod.YEAR) (0 until 12).map { i ->
        val s = PersianDate.addMonths(w.from, i)
        Bucket(PersianDate.monthName(s), s, PersianDate.addMonths(s, 1).minusDays(1))
    } else {
        val n = ChronoUnit.DAYS.between(w.from, w.to).toInt() + 1
        (0 until n).map { val d = w.from.plusDays(it.toLong()); Bucket(PersianDate.dayNumber(d), d, d) }
    }

@Composable
private fun PeriodStats(
    w: StatsWindow, all: List<StatSpan>, acts: List<ActivityEntity>, data: RangeData,
    today: LocalDate, nowMin: Int, cat: ActivityCategory?, onPickCat: (ActivityCategory) -> Unit,
) {
    val c = Clay.c
    if (w.from.isAfter(today)) { EmptyCard("این بازه هنوز نرسیده."); return }
    val end = if (w.to.isAfter(today)) today else w.to
    val days = ChronoUnit.DAYS.between(w.from, end).toInt() + 1
    val prevDays = ChronoUnit.DAYS.between(w.prevFrom, w.prevTo).toInt() + 1
    val cur = remember(all, w) { StatsEngine.inRange(all, w.from, w.to) }
    val prev = remember(all, w) { StatsEngine.inRange(all, w.prevFrom, w.prevTo) }
    val total = StatsEngine.total(cur)
    val prevTotal = StatsEngine.total(prev)
    val avg = total / days
    val prevAvg = prevTotal / prevDays
    val activeDays = cur.map { it.day }.distinct().size
    val plan = remember(acts, w, nowMin) { StatsEngine.plan(acts, w.from, w.to, today, nowMin) }
    val prevPlan = remember(acts, w) { StatsEngine.plan(acts, w.prevFrom, w.prevTo, today, nowMin) }
    val streak = remember(all, today) { StatsEngine.streaks(all, today) }
    val color = catColor(cat, c)

    if (total == 0 && plan.total == 0) {
        EmptyCard("در این بازه چیزی ثبت نشده. برنامه بچین، انجامش بده یا تایمر بزن؛ اینجا گزارشش را می‌بینی.")
        return
    }

    // headline tiles
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(Modifier.weight(1f), "کل زمان ثبت‌شده", hm(total), StatsEngine.delta(total, prevTotal))
        Tile(Modifier.weight(1f), "میانگین روزانه", hm(avg), StatsEngine.delta(avg, prevAvg))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(Modifier.weight(1f), "روزهای فعال", "${activeDays.fa()} از ${days.fa()}", note = pct(activeDays / days.toFloat()) + " از روزها")
        Tile(
            Modifier.weight(1f), "انجام برنامه", if (plan.total == 0) "—" else pct(plan.rate),
            if (plan.total == 0 || prevPlan.total == 0) null else ((plan.rate - prevPlan.rate) * 100).toInt(),
            note = if (plan.total == 0) "برنامه‌ای نبود" else null,
        )
    }
    Row(
        Modifier.fillMaxWidth().clay(18.dp, 4.dp, fill = c.tint2).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Phoenix(if (streak.current >= 3) PhoenixMood.HAPPY else PhoenixMood.FOCUSED, Modifier.size(54.dp))
        Column(Modifier.weight(1f)) {
            Text(if (streak.current > 0) "${streak.current.fa()} روز پشت‌سرهم فعال بودی" else "زنجیره‌ات را امروز شروع کن", style = MaterialTheme.typography.labelLarge, color = c.tx)
            Text("بیشترین رکوردت: ${streak.longest.fa()} روز", style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
    }

    // share of each category
    if (cat == null && total > 0) {
        val share = StatsEngine.byCategory(cur).filterValues { it > 0 }.toList().sortedByDescending { it.second }
        val prevShare = StatsEngine.byCategory(prev)
        Card("وقتت کجا رفت؟", "روی هر دسته بزن تا همه‌ی نمودارها فقط آن را نشان دهند") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Donut(share.map { it.first.color() to it.second.toFloat() }, Modifier.size(150.dp), stroke = 22.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(hmShort(total), style = MaterialTheme.typography.titleLarge, color = c.tx)
                        Text("مجموع", style = MaterialTheme.typography.labelSmall, color = c.sub)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    share.forEach { (k, m) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPickCat(k) }.padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(k.color()))
                            Text(k.label(), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = c.tx, maxLines = 1)
                            Text(pct(m / total.toFloat()), style = MaterialTheme.typography.labelMedium, color = c.sub)
                        }
                    }
                }
            }
            // biggest movers vs previous period
            val movers = share.mapNotNull { (k, m) -> StatsEngine.delta(m, prevShare[k] ?: 0)?.let { k to it } }.sortedByDescending { kotlin.math.abs(it.second) }.take(2)
            movers.forEach { (k, d) ->
                Text(
                    "${k.label()}: ${if (d >= 0) "${d.fa()}٪ بیشتر" else "${(-d).fa()}٪ کمتر"} از دوره‌ی قبل",
                    style = MaterialTheme.typography.labelSmall, color = if (d >= 0) c.ac else c.danger,
                )
            }
        }
    }

    // stacked columns per day / month + tap for detail
    val bks = remember(w) { buckets(w) }
    var sel by remember(w, cat) { mutableStateOf<Int?>(bks.indexOfFirst { !today.isBefore(it.from) && !today.isAfter(it.to) }.takeIf { it >= 0 }) }
    val cols = remember(cur, bks) {
        bks.map { b ->
            val list = StatsEngine.inRange(cur, b.from, b.to)
            StatsEngine.byCategory(list).filterValues { it > 0 }.toList().sortedByDescending { it.second }.map { it.first.color() to it.second }
        }
    }
    Card(if (w.period == StatsPeriod.YEAR) "ماه به ماه" else "روز به روز", "برای دیدن جزئیات هر روز یا ماه، روی ستونش بزن") {
        StackedBars(cols, sel, Modifier.fillMaxWidth().height(150.dp), goal = if (w.period == StatsPeriod.YEAR) null else avg.takeIf { it > 0 }) { i -> sel = if (sel == i) null else i }
        AxisLabels(
            if (bks.size <= 12) bks.map { it.label.take(if (w.period == StatsPeriod.YEAR) 3 else 2) }
            else listOf(bks.first().label, bks[bks.size / 2].label, bks.last().label),
        )
        if (w.period != StatsPeriod.YEAR) Legend(c.ac, "خط‌چین = میانگین روزانه‌ات", dashed = true)
        sel?.let { i -> bks.getOrNull(i)?.let { b -> BucketDetail(b, StatsEngine.inRange(cur, b.from, b.to), w.period == StatsPeriod.YEAR) } }
    }

    // trend vs previous period
    val curSeries = remember(cur, w, end) {
        if (w.period == StatsPeriod.YEAR) bks.filter { !it.from.isAfter(end) }.map { StatsEngine.total(StatsEngine.inRange(cur, it.from, it.to)) }
        else StatsEngine.daily(cur, w.from, end).map { it.second.values.sum() }
    }
    val prevSeries = remember(prev, w) {
        if (w.period == StatsPeriod.YEAR) (0 until 12).map { i -> val s = PersianDate.addMonths(w.prevFrom, i); StatsEngine.total(StatsEngine.inRange(prev, s, PersianDate.addMonths(s, 1).minusDays(1))) }
        else StatsEngine.daily(prev, w.prevFrom, w.prevTo).map { it.second.values.sum() }
    }
    if (curSeries.size >= 2 || prevSeries.size >= 2) Card("روند", "این دوره در برابر دوره‌ی قبل") {
        LineCompare(curSeries, prevSeries, color, Modifier.fillMaxWidth().height(130.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(color, "این دوره · ${hm(total)}")
            Legend(c.sub, "دوره‌ی قبل · ${hm(prevTotal)}", dashed = true)
        }
    }

    // calendar heat
    if (w.period == StatsPeriod.MONTH) Card("تقویم فعالیت", "هر چه پررنگ‌تر، بیشتر") { MonthCalendar(w, cur, today, color) }
    if (w.period == StatsPeriod.YEAR) Card("سال در یک نگاه", "هر مربع یک روز · ستون‌ها هفته‌اند") { YearGrid(w, cur, color) }

    // weekday × hour
    if (total > 0) {
        val grid = remember(cur) { StatsEngine.weekHourGrid(cur) }
        var bw = 0; var bh = 0
        for (r in 0 until 7) for (h in 0 until 24) if (grid[r][h] > grid[bw][bh]) { bw = r; bh = h }
        Card("ساعت‌های طلایی", "کی بیشتر کار می‌کنی؟ پرکارترین: ${persianDayName(StatsEngine.WEEK[bw])}ها، ${formatMinutes(bh * 60)}") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.height(140.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    StatsEngine.WEEK.forEach { Text(persianDayInitial(it), style = MaterialTheme.typography.labelSmall, color = c.sub) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeatGrid(grid, color, Modifier.fillMaxWidth().height(140.dp))
                    AxisLabels(listOf("۰۰", "۰۶", "۱۲", "۱۸", "۲۴"))
                }
            }
        }

        if (w.period != StatsPeriod.WEEK) {
            val wd = remember(cur, w, end) { StatsEngine.weekdayAverage(cur, w.from, end) }
            val best = wd.indices.maxByOrNull { wd[it] } ?: 0
            Card("روزهای هفته", "میانگین هر روز هفته · بهترین: ${persianDayName(StatsEngine.WEEK[best])} با ${hm(wd[best])}") {
                Columns(wd, color, Modifier.fillMaxWidth().height(90.dp), highlight = best)
                AxisLabels(StatsEngine.WEEK.map { persianDayInitial(it) })
            }
        }
    }

    // plan adherence
    if (plan.total > 0) Card("پایبندی به برنامه", "${plan.total.fa()} برنامه که وقتش رسیده بود") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Donut(
                listOf(c.ac to plan.done.toFloat(), c.danger to plan.skipped.toFloat(), c.line to plan.pending.toFloat()),
                Modifier.size(120.dp), stroke = 16.dp,
            ) { Text(pct(plan.rate), style = MaterialTheme.typography.titleMedium, color = c.tx) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Legend(c.ac, "انجام شد: ${plan.done.fa()}")
                Legend(c.danger, "رد شد: ${plan.skipped.fa()}")
                Legend(c.line, "بی‌جواب ماند: ${plan.pending.fa()}")
            }
        }
        val planned = remember(acts, w) { StatsEngine.plannedByCategory(acts, w.from, end) }
        val actual = StatsEngine.byCategory(cur)
        val rows = ActivityCategory.entries.filter { (planned[it] ?: 0) > 0 }
        if (rows.isNotEmpty()) {
            Text("برنامه در برابر واقعیت، هر دسته", style = MaterialTheme.typography.labelMedium, color = c.tx)
            val scale = rows.maxOf { maxOf(planned[it] ?: 0, actual[it] ?: 0) }.coerceAtLeast(1)
            rows.forEach { k ->
                val a = actual[k] ?: 0; val p = planned[k] ?: 0
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row {
                        Text(k.label(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.tx)
                        Text("${hmShort(a)} از ${hmShort(p)}", style = MaterialTheme.typography.labelSmall, color = if (a >= p) c.ac else c.sub)
                    }
                    HBar(a / scale.toFloat(), k.color(), height = 8.dp, marker = p / scale.toFloat())
                }
            }
        }
    }

    // focus sessions
    val real = cur.filter { it.real }
    if (real.isNotEmpty()) {
        val bucketsN = StatsEngine.sessionBuckets(cur)
        val longest = real.maxBy { it.minutes }
        Card("جلسه‌های تمرکز", "فقط زمان‌هایی که با تایمر ثبت شده‌اند") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Modifier.weight(1f), "تعداد جلسه", real.size.fa())
                Tile(Modifier.weight(1f), "میانگین هر جلسه", hm(real.sumOf { it.minutes } / real.size))
            }
            Text(
                "طولانی‌ترین: ${hm(longest.minutes)} · ${longest.title} · ${PersianDate.dayMonth(LocalDate.ofEpochDay(longest.day))}",
                style = MaterialTheme.typography.labelMedium, color = c.tx,
            )
            Columns(bucketsN, color, Modifier.fillMaxWidth().height(80.dp), highlight = bucketsN.indices.maxByOrNull { bucketsN[it] })
            AxisLabels(listOf("<۱۵د", "۱۵–۳۰", "۳۰–۶۰", "۶۰–۹۰", "۹۰+"))
        }
    }

    // top activities
    val top = remember(cur) { StatsEngine.topTitles(cur) }
    if (top.isNotEmpty()) Card("بیشترین وقت را پای چه گذاشتی؟") {
        val mx = top.first().third.coerceAtLeast(1)
        top.forEachIndexed { i, (title, k, m) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${(i + 1).fa()}.", style = MaterialTheme.typography.labelMedium, color = c.sub)
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1)
                    Text(hm(m), style = MaterialTheme.typography.labelMedium, color = k.color())
                }
                HBar(m / mx.toFloat(), k.color(), height = 8.dp)
            }
        }
    }

    // sleep
    if (cat == null || cat == ActivityCategory.SLEEP) {
        val sleepDays = remember(data, w, end) { CategoryReport.days(ActivityCategory.SLEEP, w.from, end, data.activities, data.entries) }
        val s = remember(sleepDays) { CategoryReport.summary(ActivityCategory.SLEEP, sleepDays) }
        if (s.totalMinutes > 0) Card("خواب", "میانگین هر شب: ${hm(s.totalMinutes / s.activeDays.coerceAtLeast(1))}") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Modifier.weight(1f), "معمولاً می‌خوابی", s.avgBedtime?.let { formatMinutes(it) } ?: "—")
                Tile(Modifier.weight(1f), "معمولاً بیدار می‌شوی", s.avgWake?.let { formatMinutes(it) } ?: "—")
            }
            if (w.period != StatsPeriod.YEAR) {
                Columns(sleepDays.map { it.minutes }.toIntArray(), ActivityCategory.SLEEP.color(), Modifier.fillMaxWidth().height(80.dp))
                Text("کمترین: ${hm(sleepDays.filter { it.minutes > 0 }.minOfOrNull { it.minutes } ?: 0)} · بیشترین: ${hm(s.best?.minutes ?: 0)}", style = MaterialTheme.typography.labelSmall, color = c.sub)
            }
        }
    }

    // a few plain-language takeaways
    val notes = buildList {
        StatsEngine.delta(total, prevTotal)?.let { add(if (it >= 0) "نسبت به دوره‌ی قبل ${it.fa()}٪ بیشتر وقت ثبت کرده‌ای." else "نسبت به دوره‌ی قبل ${(-it).fa()}٪ کمتر وقت ثبت کرده‌ای.") }
        val bestDay = StatsEngine.daily(cur, w.from, end).maxByOrNull { it.second.values.sum() }
        if (bestDay != null && bestDay.second.values.sum() > 0) add("پربارترین روزت ${PersianDate.format(bestDay.first, "EEEE d MMMM")} بود با ${hm(bestDay.second.values.sum())}.")
        if (plan.total >= 3 && plan.rate < 0.5f) add("کمتر از نصف برنامه‌ها انجام شده؛ شاید برنامه‌ها را کوتاه‌تر و واقعی‌تر بچینی.")
        if (plan.total >= 3 && plan.rate >= 0.8f) add("بیش از ۸۰٪ برنامه‌ها را انجام دادی. عالیه!")
        if (activeDays < days / 2) add("در بیش از نیمی از روزها چیزی ثبت نشده؛ ثبت منظم، آمار دقیق‌تری می‌سازد.")
    }
    if (notes.isNotEmpty()) Row(
        Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Phoenix(PhoenixMood.THINKING, Modifier.size(64.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ققنوس می‌گوید", style = MaterialTheme.typography.titleSmall, color = c.tx)
            notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = c.tx) }
        }
    }
}

@Composable
private fun BucketDetail(b: Bucket, spans: List<StatSpan>, month: Boolean) {
    val c = Clay.c
    val total = StatsEngine.total(spans)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tint).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (month) PersianDate.monthYear(b.from) else PersianDate.format(b.from, "EEEE d MMMM"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.tx)
            Text(hm(total), style = MaterialTheme.typography.labelLarge, color = c.ac)
        }
        if (spans.isEmpty()) Text("چیزی ثبت نشده", style = MaterialTheme.typography.labelMedium, color = c.sub)
        else if (month) {
            StatsEngine.byCategory(spans).filterValues { it > 0 }.toList().sortedByDescending { it.second }.forEach { (k, m) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(k.color()))
                    Text(k.label(), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = c.tx)
                    Text(hm(m), style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
            }
        } else {
            PlanActualStrip(emptyList(), spans.map { DaySeg(it.start, it.end, it.cat.color()) }, null)
            spans.forEach { SpanRow(it) }
        }
    }
}

@Composable
private fun MonthCalendar(w: StatsWindow, spans: List<StatSpan>, today: LocalDate, color: Color) {
    val c = Clay.c
    val perDay = remember(spans) { spans.groupBy { it.day }.mapValues { e -> e.value.sumOf { it.minutes } } }
    val max = (perDay.values.maxOrNull() ?: 0).coerceAtLeast(1)
    val lead = StatsEngine.weekIndex(w.from)
    val n = ChronoUnit.DAYS.between(w.from, w.to).toInt() + 1
    val cells = List(lead) { null as LocalDate? } + (0 until n).map { w.from.plusDays(it.toLong()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row { StatsEngine.WEEK.forEach { Text(persianDayInitial(it), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.sub, textAlign = TextAlign.Center) } }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val m = perDay[d.toEpochDay()] ?: 0
                            val future = d.isAfter(today)
                            val bg = when { future -> Color.Transparent; m == 0 -> c.tint; else -> color.copy(alpha = 0.2f + 0.8f * m / max) }
                            Box(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)).background(bg)
                                    .then(if (d == today) Modifier.clay(9.dp, 2.dp, fill = Color.Transparent, lip = c.tx) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    PersianDate.dayNumber(d), style = MaterialTheme.typography.labelSmall,
                                    color = when { future -> c.line; m > max / 2 -> Color.White; else -> c.tx },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearGrid(w: StatsWindow, spans: List<StatSpan>, color: Color) {
    val c = Clay.c
    val start = w.from.minusDays(StatsEngine.weekIndex(w.from).toLong())
    val weeks = (ChronoUnit.DAYS.between(start, w.to).toInt() / 7) + 1
    val grid = remember(spans, w) {
        val per = spans.groupBy { it.day }.mapValues { e -> e.value.sumOf { it.minutes } }
        Array(7) { r -> IntArray(weeks) { k -> per[start.plusDays(k * 7L + r).toEpochDay()] ?: 0 } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(Modifier.height(96.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf(0, 3, 6).forEach { Text(persianDayInitial(StatsEngine.WEEK[it]), style = MaterialTheme.typography.labelSmall, color = c.sub) }
        }
        HeatGrid(grid, color, Modifier.weight(1f).height(96.dp), gapDp = 1.5.dp)
    }
    AxisLabels(listOf(PersianDate.monthName(w.from), PersianDate.monthName(PersianDate.addMonths(w.from, 6)), PersianDate.monthName(PersianDate.addMonths(w.from, 11))))
}
