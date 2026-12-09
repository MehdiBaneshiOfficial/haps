package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.haps.app.domain.CategoryReport
import com.haps.app.domain.DayReport
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.ClayIconButton
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.PhoenixNote
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.color
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.iconKind
import com.haps.app.ui.components.label
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import java.time.LocalDate

private fun hm(min: Int): String = when {
    min <= 0 -> "۰"
    min < 60 -> "${min.fa()} دقیقه"
    min % 60 == 0 -> "${(min / 60).fa()} ساعت"
    else -> "${(min / 60).fa()} ساعت و ${(min % 60).fa()} دقیقه"
}

/** Stats: pick a window (7 / 30 days) → overview of every category → tap one for its full report, tap a day for its exact spans. */
@Composable
fun StatsScreen(vm: MainViewModel) {
    val c = Clay.c
    val days by vm.reportDays.collectAsStateWithLifecycle()
    val state by vm.report.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = selected != null) { selected = null }
    val cat = ActivityCategory.entries.firstOrNull { it.name == selected }
    val today = now.toLocalDate()
    val from = today.minusDays(days - 1L)

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cat != null) ClayIconButton(Icons.Filled.ArrowForward, "برگشت", { selected = null })
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cat != null) HapsIcon(cat.iconKind(), cat.color(), iconSize = 30.dp)
                Text(if (cat == null) "آمار و بینش" else cat.label(), style = MaterialTheme.typography.headlineMedium, color = c.tx)
            }
        }
        Row(Modifier.fillMaxWidth().clay(16.dp, 4.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("۷ روز اخیر" to 7, "۳۰ روز اخیر" to 30).forEach { (label, n) ->
                val on = days == n
                Text(
                    label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) c.ac else Color.Transparent)
                        .clickable { vm.reportDays.value = n }.padding(vertical = 8.dp),
                )
            }
        }

        val data = (state as? UiState.Success)?.data ?: return@Column
        if (cat == null) Overview(data.activities, data.entries, from, today) { selected = it.name }
        else Detail(cat, from, today, data.activities, data.entries)
        Spacer(Modifier.height(8.dp))
    }
}

// ───────────────────────── Overview ─────────────────────────

@Composable
private fun Overview(
    acts: List<com.haps.app.data.ActivityEntity>, entries: List<com.haps.app.data.TimeEntryEntity>,
    from: LocalDate, to: LocalDate, onPick: (ActivityCategory) -> Unit,
) {
    val c = Clay.c
    val rows = ActivityCategory.entries.map { cat ->
        val d = CategoryReport.days(cat, from, to, acts, entries)
        Triple(cat, d, CategoryReport.summary(cat, d))
    }
    val total = rows.sumOf { it.third.totalMinutes }
    if (total == 0) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Phoenix(PhoenixMood.THINKING, Modifier.size(160.dp))
            Text(
                "هنوز چیزی ثبت نشده. برنامه بچین، انجامش بده یا تایمر بزن؛ اینجا گزارشش را می‌بینی.",
                style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center,
            )
        }
        return
    }
    // Share of time: one segmented bar.
    Column(Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("سهم هر دسته از وقتت", style = MaterialTheme.typography.titleSmall, color = c.tx)
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.tint)) {
            rows.filter { it.third.totalMinutes > 0 }.forEach { (cat, _, s) ->
                Box(Modifier.weight(s.totalMinutes.toFloat()).fillMaxHeight().background(cat.color()))
            }
        }
        Text("مجموع ثبت‌شده: ${hm(total)}", style = MaterialTheme.typography.labelMedium, color = c.sub)
    }
    rows.sortedByDescending { it.third.totalMinutes }.forEach { (cat, d, s) ->
        Column(
            Modifier.fillMaxWidth().clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp)).clickable { onPick(cat) }.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HapsIcon(cat.iconKind(), cat.color(), iconSize = 22.dp)
                Text(" " + cat.label(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.tx)
                Text("میانگین ${hm(s.avgPerDay)} در روز", style = MaterialTheme.typography.labelMedium, color = c.sub)
            }
            Bars(d, cat, Modifier.fillMaxWidth().height(36.dp), null) {}
            Text(
                if (s.totalMinutes == 0) "در این بازه چیزی ثبت نشده" else "کل: ${hm(s.totalMinutes)} · ${s.activeDays.fa()} روز فعال",
                style = MaterialTheme.typography.labelSmall, color = c.sub,
            )
        }
    }
}

// ───────────────────────── Detail ─────────────────────────

@Composable
private fun Detail(
    cat: ActivityCategory, from: LocalDate, to: LocalDate,
    acts: List<com.haps.app.data.ActivityEntity>, entries: List<com.haps.app.data.TimeEntryEntity>,
) {
    val c = Clay.c
    val days = remember(cat, from, to, acts, entries) { CategoryReport.days(cat, from, to, acts, entries) }
    val s = remember(days) { CategoryReport.summary(cat, days) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }

    if (cat == ActivityCategory.STUDY && s.totalMinutes > 0) {
        PhoenixNote(PhoenixMood.READING, "در این بازه ${hm(s.totalMinutes)} مطالعه کردی", "میانگین ${hm(s.avgPerDay)} در روز؛ همین‌طور ادامه بده!")
    } else if (cat == ActivityCategory.SLEEP && s.totalMinutes > 0) {
        PhoenixNote(PhoenixMood.SLEEPING, "میانگین خوابت ${hm(s.avgPerDay)} در روز بوده", "خواب کافی یعنی ذهن تازه برای مطالعه")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(Modifier.weight(1f), "کل", hm(s.totalMinutes))
        Tile(Modifier.weight(1f), "میانگین روزانه", hm(s.avgPerDay))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(Modifier.weight(1f), "روزهای فعال", "${s.activeDays.fa()} از ${days.size.fa()}")
        Tile(Modifier.weight(1f), "بهترین روز", s.best?.let { "${PersianDate.dayMonth(it.date)} · ${hm(it.minutes)}" } ?: "—")
    }
    if (cat == ActivityCategory.SLEEP) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Modifier.weight(1f), "میانگین ساعت خواب", s.avgBedtime?.let { formatMinutes(it) } ?: "—")
            Tile(Modifier.weight(1f), "میانگین ساعت بیداری", s.avgWake?.let { formatMinutes(it) } ?: "—")
        }
    }
    if (s.plannedMinutes > 0) {
        Text(
            "از ${hm(s.plannedMinutes)} برنامه‌ریزی‌شده، ${hm(s.totalMinutes)} ثبت شد.",
            style = MaterialTheme.typography.labelMedium, color = c.sub,
        )
    }

    Column(Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("هر روز چقدر؟", style = MaterialTheme.typography.titleSmall, color = c.tx)
        Bars(days, cat, Modifier.fillMaxWidth().height(120.dp), open?.let { LocalDate.ofEpochDay(it) }) { open = it.toEpochDay() }
        Row(Modifier.fillMaxWidth()) {
            Text(PersianDate.dayMonth(days.first().date), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.sub)
            Text(PersianDate.dayMonth(days.last().date), style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
        Text("روی هر ستون یا هر روزِ فهرست بزن تا ساعت دقیقش را ببینی", style = MaterialTheme.typography.labelSmall, color = c.sub)
    }

    days.reversed().forEach { d ->
        val isOpen = open == d.date.toEpochDay()
        Column(
            Modifier.fillMaxWidth().clay(16.dp, 4.dp).clip(RoundedCornerShape(16.dp))
                .clickable { open = if (isOpen) null else d.date.toEpochDay() }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(PersianDate.format(d.date, "EEEE d MMMM"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.tx)
                Text(if (d.minutes == 0) "—" else hm(d.minutes), style = MaterialTheme.typography.labelLarge, color = if (d.minutes == 0) c.sub else cat.color())
            }
            if (isOpen) {
                if (d.spans.isEmpty()) Text("این روز چیزی ثبت نشده", style = MaterialTheme.typography.labelMedium, color = c.sub)
                d.spans.forEach { sp ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.height(28.dp).padding(end = 0.dp).background(cat.color(), RoundedCornerShape(3.dp)).padding(horizontal = 2.dp))
                        Text("${formatMinutes(sp.start)} تا ${formatMinutes(sp.end)}", style = MaterialTheme.typography.bodyMedium, color = c.tx)
                        Text(
                            "${hm(sp.minutes)} · ${sp.title}${if (sp.real) " · واقعی" else ""}",
                            Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.sub, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(modifier: Modifier, label: String, value: String) {
    val c = Clay.c
    Column(modifier.clay(16.dp, 4.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.sub)
        Text(value, style = MaterialTheme.typography.titleSmall, color = c.tx)
    }
}

/** One bar per day (oldest on the right in RTL). Tapping a bar reports its day. */
@Composable
private fun Bars(days: List<DayReport>, cat: ActivityCategory, modifier: Modifier, highlight: LocalDate?, onDay: (LocalDate) -> Unit) {
    val c = Clay.c
    val max = days.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { d ->
            Box(Modifier.weight(1f).fillMaxHeight().clickable { onDay(d.date) }, contentAlignment = Alignment.BottomCenter) {
                val f = if (d.minutes == 0) 0.04f else (d.minutes.toFloat() / max).coerceIn(0.08f, 1f)
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(f).background(
                        when {
                            d.minutes == 0 -> c.tint
                            highlight == d.date -> cat.color()
                            else -> cat.color().copy(alpha = 0.55f)
                        },
                        RoundedCornerShape(3.dp),
                    ),
                )
            }
        }
    }
}
