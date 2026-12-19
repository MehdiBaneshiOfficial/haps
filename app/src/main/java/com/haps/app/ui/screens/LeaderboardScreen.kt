package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import java.time.LocalDate

internal val MONTHS = MonthCalendar(PersianDate::monthStart, PersianDate::addMonths, PersianDate::daysInMonth)

internal enum class Metric(val key: String, val label: String) { MINUTES("minutes", "ساعت مطالعه"), TESTS("tests", "تعداد تست") }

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
    val selectedMetric = Metric.entries.firstOrNull { it.name == metric } ?: Metric.MINUTES
    val filters = RankFilters(RankPeriod.valueOf(period), selectedMetric, LocalDate.ofEpochDay(anchorDay))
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
            RankingHeader()
            SignedOut(onOpenSignIn, hasInvite = invite != null)
        } else if (openGroup >= 0) {
            GroupDetailPage(openGroup, filters, setFilters, onBack = { openGroup = -1 })
        } else {
            RankingHeader()
            Segmented(listOf("رقابت فردی", "رقابت گروهی"), mode) { mode = it }
            if (!ready) Hint("در حال دریافت…")
            else {
                FilterBar(filters, setFilters)
                if (mode == 0) {
                    Board(filters)
                } else {
                    GroupBoardPage(filters, onOpen = { openGroup = it })
                    StudyClub(onOpenSignIn)
                }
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

private val ArenaGold = Color(0xFFFFD583)
private val ArenaSilver = Color(0xFFD8E4EF)
private val ArenaBronze = Color(0xFFE8AC7E)

@Composable
private fun RankingHeader() {
    val c = Clay.c
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF103D35)), contentAlignment = Alignment.Center) {
            HapsIcon(HapsIconKind.RANK, ArenaGold)
        }
        Text("رتبه‌بندی", style = MaterialTheme.typography.headlineMedium, color = c.tx)
    }
}

@Composable
internal fun FilterBar(f: RankFilters, onChange: (RankFilters) -> Unit) {
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RankDropdown(f.period.label, "بازهٔ رتبه‌بندی", Modifier.weight(0.8f),
            RankPeriod.entries.map { item -> item.label to { onChange(f.copy(period = item)) } })
        RankDropdown(f.metric.label, "معیار رتبه‌بندی", Modifier.weight(1.05f),
            Metric.entries.map { item -> item.label to { onChange(f.copy(metric = item)) } })
        RankDropdown(periodTitle(f.period, f.anchor), "تاریخ رتبه‌بندی", Modifier.weight(1.4f), listOf(
            "بازهٔ قبل" to { onChange(f.copy(anchor = RankRange.shift(f.period, f.anchor, -1, MONTHS))) },
            "بازهٔ امروز" to { onChange(f.copy(anchor = today)) },
            "بازهٔ بعد" to { onChange(f.copy(anchor = RankRange.shift(f.period, f.anchor, 1, MONTHS))) },
        ), showFullLabel = true)
    }
}

@Composable
private fun RankDropdown(
    label: String, description: String, modifier: Modifier, choices: List<Pair<String, () -> Unit>>,
    showFullLabel: Boolean = false,
) {
    val c = Clay.c
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().height(42.dp).clip(shape).background(c.tint).border(1.dp, c.line, shape)
                .semantics { contentDescription = description + "، " + label }
                .clickable { expanded = true }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = c.tx,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾", style = MaterialTheme.typography.labelMedium, color = c.ac)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (showFullLabel) DropdownMenuItem(text = { Text(label) }, onClick = {}, enabled = false)
            choices.forEach { (text, select) ->
                DropdownMenuItem(text = { Text(text, color = if (text == label) c.ac else c.tx) }, onClick = {
                    expanded = false
                    select()
                })
            }
        }
    }
}

/** Individual ranking: top 50 plus the user's own place. */
@Composable
private fun Board(f: RankFilters) {
    val c = Clay.c
    var reload by remember { mutableStateOf(0) }
    var result by remember(f, reload) { mutableStateOf<LeaderResult?>(null) }
    val m = f.metric
    val (from, to) = f.bounds()
    LaunchedEffect(f, reload) { result = OnlineManager.leaderboard(from, to, m.key) }

    when (val r = result) {
        null -> Hint("در حال دریافت رتبه‌ها…")
        is LeaderResult.Err -> {
            Hint(r.message)
            NavText("تلاش دوباره") { reload++ }
        }
        is LeaderResult.Ok -> {
            val ranked = r.data.entries.sortedBy { it.rank }
            val podium = ranked.take(3).map { PodiumEntry(it.rank, it.name, it.value, if (it.me) "تو" else null) }
            if (podium.isNotEmpty()) CompetitionPodium(podium, m, "سکوی برترین‌ها", r.data.total.fa() + " شرکت‌کننده")
            MyCard(r.data, m)
            if (ranked.isEmpty()) Hint("برای این بازه هنوز رکوردی ثبت نشده.")
            val rest = ranked.drop(3)
            if (rest.isNotEmpty()) {
                Text("جدول رقابت", style = MaterialTheme.typography.titleMedium, color = c.tx)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.tint).padding(5.dp)) {
                    rest.forEachIndexed { index, entry ->
                        if (index != 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = c.line)
                        LeaderRow(entry, m)
                    }
                }
            }
            if (r.data.total > ranked.size) Text(
                "نمایش " + ranked.size.fa() + " نفر برتر از " + r.data.total.fa() + " نفر",
                style = MaterialTheme.typography.labelSmall, color = c.sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
        }
    }
}

internal data class PodiumEntry(
    val rank: Int, val name: String, val value: Int, val badge: String? = null, val onOpen: (() -> Unit)? = null,
)

@Composable
internal fun CompetitionPodium(entries: List<PodiumEntry>, metric: Metric, title: String, subtitle: String) {
    val podiumShape = RoundedCornerShape(25.dp)
    val displayOrder = when (entries.size) {
        1 -> entries
        2 -> listOf(entries[1], entries[0])
        else -> listOf(entries[1], entries[0], entries[2])
    }
    Box(Modifier.fillMaxWidth().clip(podiumShape)
        .background(Brush.linearGradient(listOf(Color(0xFF194C3E), Color(0xFF0A2628), Color(0xFF0A191B))))
        .border(1.dp, Color(0xFF35635A), podiumShape)) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.54f)
            drawCircle(Brush.radialGradient(listOf(ArenaGold.copy(alpha = 0.24f), Color.Transparent),
                center = center, radius = (size.width * 0.48f).coerceAtLeast(1f)), center = center)
            repeat(8) { i ->
                val x = size.width * (0.03f + i * 0.11f)
                drawLine(ArenaGold.copy(alpha = 0.08f), Offset(x, size.height), Offset(x + size.width * 0.27f, 0f))
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, color = Color(0xFFC6DDD3), style = MaterialTheme.typography.labelMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                displayOrder.forEach { entry ->
                    PodiumPlace(entry, metric, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PodiumPlace(entry: PodiumEntry, metric: Metric, modifier: Modifier) {
    val medal = when (entry.rank) {
        1 -> ArenaGold
        2 -> ArenaSilver
        else -> ArenaBronze
    }
    val height = when (entry.rank) {
        1 -> 64.dp
        2 -> 46.dp
        else -> 36.dp
    }
    val name = entry.name.ifBlank { "عضو هاپس" }
    val touch = entry.onOpen?.let { Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = it) } ?: Modifier
    Column(modifier.then(touch), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(if (entry.rank == 1) 54.dp else 42.dp).clip(CircleShape)
            .background(medal.copy(alpha = 0.15f)).border(1.5.dp, medal, CircleShape), contentAlignment = Alignment.Center) {
            Text(name.take(1), style = MaterialTheme.typography.titleLarge, color = medal)
        }
        Text(name + (entry.badge?.let { " (" + it + ")" } ?: ""), style = MaterialTheme.typography.labelLarge,
            color = Color.White, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val fullValue = valueText(entry.value, metric)
        val compact = if (metric == Metric.MINUTES && entry.value >= 60 && entry.value % 60 != 0) {
            (entry.value / 60).fa() + "س " + (entry.value % 60).fa() + "د"
        } else fullValue
        Text(compact, Modifier.semantics { contentDescription = fullValue }, style = MaterialTheme.typography.labelMedium,
            color = medal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
        Box(Modifier.fillMaxWidth().height(height).clip(shape).background(
            Brush.verticalGradient(listOf(medal.copy(alpha = 0.92f), medal.copy(alpha = 0.38f)))),
            contentAlignment = Alignment.Center) {
            Text(entry.rank.fa(), style = MaterialTheme.typography.headlineSmall, color = Color(0xFF102721))
        }
    }
}

internal fun periodTitle(p: RankPeriod, anchor: LocalDate): String = when (p) {
    RankPeriod.DAY -> PersianDate.full(anchor)
    RankPeriod.WEEK -> RankRange.weekStart(anchor).let { "${PersianDate.dayMonth(it)} تا ${PersianDate.dayMonth(it.plusDays(6))}" }
    RankPeriod.MONTH -> PersianDate.monthYear(anchor)
}

internal fun valueText(minutesOrTests: Int, m: Metric): String = when (m) {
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
    val rank = d.myRank
    val next = rank?.let { current -> d.entries.firstOrNull { it.rank == current - 1 } }
    val gap = next?.value?.minus(d.myValue)?.takeIf { it > 0 }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.tint2).border(1.dp, c.line, shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(c.ac), contentAlignment = Alignment.Center) {
            if (rank != null) Text(rank.fa(), style = MaterialTheme.typography.titleLarge, color = Color.White)
            else HapsIcon(HapsIconKind.RANK, Color.White, iconSize = 23.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("جایگاه تو", style = MaterialTheme.typography.labelLarge, color = c.sub)
            Text(if (rank == null) "هنوز رکوردی ثبت نکرده‌ای"
                else valueText(d.myValue, m) + " · از میان " + d.total.fa() + " نفر",
                style = MaterialTheme.typography.titleSmall, color = c.tx)
            if (gap != null && next != null) Text(valueText(gap, m) + " تا برابری با رتبهٔ " + next.rank.fa(),
                color = c.ac, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun LeaderRow(e: LeaderEntry, m: Metric) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).then(if (e.me) Modifier.background(c.tint2) else Modifier)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (e.me) c.ac else c.bg),
            contentAlignment = Alignment.Center) {
            Text(e.rank.fa(), style = MaterialTheme.typography.labelLarge, color = if (e.me) Color.White else c.sub)
        }
        Text(e.name + if (e.me) " (تو)" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = c.tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(valueText(e.value, m), style = MaterialTheme.typography.labelLarge,
            color = if (e.me) c.ac else c.tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
