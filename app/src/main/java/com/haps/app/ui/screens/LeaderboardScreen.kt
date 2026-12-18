package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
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
import com.haps.app.AppIntents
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

internal val MONTHS = MonthCalendar(PersianDate::monthStart, PersianDate::addMonths, PersianDate::daysInMonth)

internal enum class Metric(val key: String, val label: String) { MINUTES("minutes", "ساعت مطالعه"), TESTS("tests", "تعداد تست"), GOALS("goal_days", "روزهای رسیدن به هدف") }

/** Period + metric + the day/week/month being looked at. Shared by the individual and the group ranking. */
internal data class RankFilters(val period: RankPeriod, val metric: Metric, val anchor: LocalDate) {
    fun bounds(): Pair<Long, Long> = RankRange.bounds(period, anchor, MONTHS)
}

/** Ranking tab: individual or group competition. Signed-out users see an invitation; signed-in users see the lists. */
@Composable
fun LeaderboardScreen(onOpenSignIn: () -> Unit = {}) {
    val c = Clay.c
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    val invite by AppIntents.invite.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(0) }            // 0 = individual, 1 = groups
    var openGroup by rememberSaveable { mutableStateOf(-1) }       // >= 0: that group's page is open
    var period by rememberSaveable { mutableStateOf(RankPeriod.DAY.name) }
    var metric by rememberSaveable { mutableStateOf(Metric.MINUTES.name) }
    var anchorDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var ready by remember { mutableStateOf(false) }
    val filters = RankFilters(RankPeriod.valueOf(period), Metric.valueOf(metric), LocalDate.ofEpochDay(anchorDay))
    val setFilters: (RankFilters) -> Unit = { period = it.period.name; metric = it.metric.name; anchorDay = it.anchor.toEpochDay() }

    // Push my own latest numbers first (once per visit) so the lists below already contain them.
    LaunchedEffect(loggedIn) {
        if (loggedIn) OnlineManager.sync()
        ready = loggedIn
    }
    BackHandler(enabled = openGroup >= 0) { openGroup = -1 }

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!loggedIn) {
            Text("رتبه‌بندی", style = MaterialTheme.typography.headlineMedium, color = c.tx)
            SignedOut(onOpenSignIn, hasInvite = invite != null)
        } else if (openGroup >= 0) {
            GroupDetailPage(openGroup, filters, setFilters, onBack = { openGroup = -1 })
        } else {
            Text("رتبه‌بندی", style = MaterialTheme.typography.headlineMedium, color = c.tx)
            Segmented(listOf("رقابت فردی", "رقابت گروهی"), mode) { mode = it }
            if (mode == 1) StudyClub(onOpenSignIn)
            if (!ready) Hint("در حال دریافت…")
            else {
                FilterBar(filters, setFilters)
                if (mode == 0) Board(filters) else GroupBoardPage(filters, onOpen = { openGroup = it })
            }
        }
        Box(Modifier.height(96.dp)) // clear the bottom bar
    }

    val code = invite
    if (loggedIn && code != null) {
        InviteDialog(code, onJoined = { id -> AppIntents.invite.value = null; mode = 1; openGroup = id }, onDismiss = { AppIntents.invite.value = null })
    }
}

@Composable
private fun SignedOut(onOpenSignIn: () -> Unit, hasInvite: Boolean) {
    val c = Clay.c
    Column(
        Modifier.fillMaxWidth().clay(24.dp, 5.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Phoenix(PhoenixMood.THINKING, Modifier.size(120.dp))
        Text(
            if (hasInvite) "برای پیوستن به گروه وارد شو" else "برای دیدن رتبه‌بندی وارد شو",
            style = MaterialTheme.typography.titleMedium, color = c.tx, textAlign = TextAlign.Center,
        )
        Text(
            if (hasInvite) "دعوت‌نامه‌ی گروه ذخیره شده؛ بعد از ورود همین‌جا بهت نشان داده می‌شود."
            else "با حساب هاپس، ساعت مطالعه و تست‌هایت با بقیه‌ی اعضای کمپ مقایسه می‌شود.",
            style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center,
        )
        Box(
            Modifier.fillMaxWidth().height(48.dp).clayAccent(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpenSignIn),
            contentAlignment = Alignment.Center,
        ) { Text("ورود یا ثبت‌نام", style = MaterialTheme.typography.labelLarge, color = Color.White) }
    }
}

/** Period / metric switches and the previous-next navigator. "previous" sits on the right in RTL. */
@Composable
internal fun FilterBar(f: RankFilters, onChange: (RankFilters) -> Unit) {
    val c = Clay.c
    val today = LocalDate.now()
    Segmented(RankPeriod.values().map { it.label }, RankPeriod.values().indexOf(f.period)) { onChange(f.copy(period = RankPeriod.values()[it])) }
    Segmented(Metric.values().map { it.label }, Metric.values().indexOf(f.metric)) { onChange(f.copy(metric = Metric.values()[it])) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NavText("قبلی") { onChange(f.copy(anchor = RankRange.shift(f.period, f.anchor, -1, MONTHS))) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(periodTitle(f.period, f.anchor), style = MaterialTheme.typography.titleSmall, color = c.tx, textAlign = TextAlign.Center)
            if (!RankRange.containsToday(f.period, f.anchor, today, MONTHS)) {
                Text("برگرد به امروز", style = MaterialTheme.typography.labelSmall, color = c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChange(f.copy(anchor = today)) }.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        NavText("بعدی") { onChange(f.copy(anchor = RankRange.shift(f.period, f.anchor, 1, MONTHS))) }
    }
}

/** Individual ranking: top 50 plus the user's own place. */
@Composable
private fun Board(f: RankFilters) {
    val c = Clay.c
    var reload by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<LeaderResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    val m = f.metric
    val (from, to) = f.bounds()

    // A change of filter cancels the request in flight; the last list stays on screen (dimmed) until the new one arrives.
    LaunchedEffect(f, reload) {
        loading = true
        result = OnlineManager.leaderboard(from, to, m.key)
        loading = false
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

internal fun periodTitle(p: RankPeriod, anchor: LocalDate): String = when (p) {
    RankPeriod.DAY -> PersianDate.full(anchor)
    RankPeriod.WEEK -> RankRange.weekStart(anchor).let { "${PersianDate.dayMonth(it)} تا ${PersianDate.dayMonth(it.plusDays(6))}" }
    RankPeriod.MONTH -> PersianDate.monthYear(anchor)
}

internal fun valueText(minutesOrTests: Int, m: Metric): String = when (m) {
    Metric.GOALS -> "${minutesOrTests.fa()} روز"
    Metric.TESTS -> "${minutesOrTests.fa()} تست"
    Metric.MINUTES -> {
        val h = minutesOrTests / 60; val mm = minutesOrTests % 60
        if (h == 0) "${mm.fa()} دقیقه" else if (mm == 0) "${h.fa()} ساعت" else "${h.fa()} ساعت و ${mm.fa()} دقیقه"
    }
}

@Composable
internal fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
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
internal fun NavText(text: String, onClick: () -> Unit) {
    val c = Clay.c
    Text(text, style = MaterialTheme.typography.labelLarge, color = c.ac,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
}

@Composable
internal fun Hint(text: String) {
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
