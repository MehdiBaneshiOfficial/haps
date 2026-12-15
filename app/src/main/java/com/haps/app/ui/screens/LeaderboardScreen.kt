package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.MonthCalendar
import com.haps.app.domain.RankPeriod
import com.haps.app.domain.RankRange
import com.haps.app.online.LeaderEntry
import com.haps.app.online.LeaderResult
import com.haps.app.online.Leaderboard
import com.haps.app.online.OnlineManager
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import java.time.LocalDate

private val MONTHS = MonthCalendar(PersianDate::monthStart, PersianDate::addMonths, PersianDate::daysInMonth)

private enum class Metric(val key: String, val label: String) { MINUTES("minutes", "ساعت مطالعه"), TESTS("tests", "تعداد تست") }

/** Ranking tab. Signed-out users see an invitation; signed-in users see the top 50 and their own place. */
@Composable
fun LeaderboardScreen(onOpenSignIn: () -> Unit = {}) {
    val c = Clay.c
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("رتبه‌بندی", style = MaterialTheme.typography.headlineMedium, color = c.tx)
        if (!loggedIn) SignedOut(onOpenSignIn) else Board()
        Box(Modifier.height(96.dp)) // clear the bottom bar
    }
}

@Composable
private fun SignedOut(onOpenSignIn: () -> Unit) {
    val c = Clay.c
    Column(
        Modifier.fillMaxWidth().clay(24.dp, 5.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Phoenix(PhoenixMood.THINKING, Modifier.size(120.dp))
        Text("برای دیدن رتبه‌بندی وارد شو", style = MaterialTheme.typography.titleMedium, color = c.tx, textAlign = TextAlign.Center)
        Text(
            "با حساب هاپس، ساعت مطالعه و تست‌هایت با بقیه‌ی اعضای کمپ مقایسه می‌شود.",
            style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center,
        )
        Box(
            Modifier.fillMaxWidth().height(48.dp).clayAccent(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpenSignIn),
            contentAlignment = Alignment.Center,
        ) { Text("ورود یا ثبت‌نام", style = MaterialTheme.typography.labelLarge, color = Color.White) }
    }
}

@Composable
private fun Board() {
    val c = Clay.c
    val today = LocalDate.now()
    var period by rememberSaveable { mutableStateOf(RankPeriod.DAY.name) }
    var metric by rememberSaveable { mutableStateOf(Metric.MINUTES.name) }
    var anchorDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    var reload by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<LeaderResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var synced by remember { mutableStateOf(false) }

    val p = RankPeriod.valueOf(period)
    val m = Metric.valueOf(metric)
    val anchor = LocalDate.ofEpochDay(anchorDay)
    val (from, to) = RankRange.bounds(p, anchor, MONTHS)

    // A change of filter cancels the request in flight; the last list stays on screen (dimmed) until the new one arrives.
    LaunchedEffect(p, m, anchorDay, reload) {
        loading = true
        if (!synced) { OnlineManager.sync(); synced = true }   // push my own latest numbers first, once per visit
        result = OnlineManager.leaderboard(from, to, m.key)
        loading = false
    }

    Segmented(RankPeriod.values().map { it.label }, RankPeriod.values().indexOf(p)) { period = RankPeriod.values()[it].name }
    Segmented(Metric.values().map { it.label }, Metric.values().indexOf(m)) { metric = Metric.values()[it].name }

    // period navigator: "previous" sits on the right in RTL
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NavText("قبلی") { anchorDay = RankRange.shift(p, anchor, -1, MONTHS).toEpochDay() }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(periodTitle(p, anchor), style = MaterialTheme.typography.titleSmall, color = c.tx, textAlign = TextAlign.Center)
            if (!RankRange.containsToday(p, anchor, today, MONTHS)) {
                Text("برگرد به امروز", style = MaterialTheme.typography.labelSmall, color = c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { anchorDay = today.toEpochDay() }.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        NavText("بعدی") { anchorDay = RankRange.shift(p, anchor, 1, MONTHS).toEpochDay() }
    }

    when (val r = result) {
        null -> Hint(if (loading) "در حال دریافت…" else "")
        is LeaderResult.Err -> {
            Hint(r.message)
            NavText("تلاش دوباره") { reload++ }
        }
        is LeaderResult.Ok -> Column(Modifier.alpha(if (loading) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MyCard(r.data, m)
            if (r.data.entries.isEmpty()) Hint("برای این بازه هنوز کسی چیزی ثبت نکرده.")
            else {
                Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    r.data.entries.forEach { LeaderRow(it, m) }
                }
                Text(
                    "${r.data.total.fa()} نفر در این بازه فعالیت داشته‌اند" + if (r.data.total > r.data.entries.size) " · ${r.data.entries.size.fa()} نفر برتر نمایش داده می‌شود" else "",
                    style = MaterialTheme.typography.labelSmall, color = c.sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun periodTitle(p: RankPeriod, anchor: LocalDate): String = when (p) {
    RankPeriod.DAY -> PersianDate.full(anchor)
    RankPeriod.WEEK -> RankRange.weekStart(anchor).let { "${PersianDate.dayMonth(it)} تا ${PersianDate.dayMonth(it.plusDays(6))}" }
    RankPeriod.MONTH -> PersianDate.monthYear(anchor)
}

private fun valueText(minutesOrTests: Int, m: Metric): String = when (m) {
    Metric.TESTS -> "${minutesOrTests.fa()} تست"
    Metric.MINUTES -> {
        val h = minutesOrTests / 60; val mm = minutesOrTests % 60
        if (h == 0) "${mm.fa()} دقیقه" else if (mm == 0) "${h.fa()} ساعت" else "${h.fa()} ساعت و ${mm.fa()} دقیقه"
    }
}

@Composable
private fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Clay.c
    Row(Modifier.fillMaxWidth().clay(18.dp, 4.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(40.dp).then(if (on) Modifier.clayAccent(13.dp, 3.dp) else Modifier)
                    .clip(RoundedCornerShape(13.dp)).clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub, maxLines = 1) }
        }
    }
}

@Composable
private fun NavText(text: String, onClick: () -> Unit) {
    val c = Clay.c
    Text(text, style = MaterialTheme.typography.labelLarge, color = c.ac,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
}

@Composable
private fun Hint(text: String) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Phoenix(PhoenixMood.THINKING, Modifier.size(96.dp))
        if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MyCard(d: Leaderboard, m: Metric) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 4.dp, fill = c.tint2).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("رتبه‌ی تو", style = MaterialTheme.typography.labelMedium, color = c.sub)
            if (d.myRank == null) Text("در این بازه چیزی ثبت نکرده‌ای", style = MaterialTheme.typography.titleSmall, color = c.tx)
            else Text(valueText(d.myValue, m), style = MaterialTheme.typography.titleSmall, color = c.tx)
        }
        if (d.myRank != null) Text(d.myRank.fa(), style = MaterialTheme.typography.headlineMedium, color = c.ac)
    }
}

@Composable
private fun LeaderRow(e: LeaderEntry, m: Metric) {
    val c = Clay.c
    val medal = when (e.rank) { 1 -> c.gold; 2 -> Color(0xFFC3CAD2); 3 -> Color(0xFFD99A5B); else -> null }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (e.me) Modifier.background(c.tint2) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(medal ?: c.tint), contentAlignment = Alignment.Center) {
            Text(e.rank.fa(), style = MaterialTheme.typography.labelLarge, color = if (medal != null) Color(0xFF10231A) else c.sub)
        }
        Text(
            e.name + if (e.me) " (تو)" else "", style = MaterialTheme.typography.bodyLarge, color = c.tx,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(valueText(e.value, m), style = MaterialTheme.typography.labelLarge, color = if (e.me) c.ac else c.sub, maxLines = 1)
    }
}
