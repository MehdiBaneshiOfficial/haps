package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import com.haps.app.online.publicRankPresenceKey
import com.haps.app.ui.sharingPreferences
import com.haps.app.AppIntents
import com.haps.app.data.ActivityCategory
import com.haps.app.domain.TimerMath
import com.haps.app.timer.TimerController
import com.haps.app.domain.MonthCalendar
import com.haps.app.domain.RankPeriod
import com.haps.app.domain.RankRange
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

@Composable
private fun RankingHeader() {
    val c = Clay.c
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(c.tint2), contentAlignment = Alignment.Center) {
            HapsIcon(HapsIconKind.RANK, c.ac)
        }
        Text("رتبه‌بندی", style = MaterialTheme.typography.headlineMedium, color = c.tx)
    }
}

@Composable
internal fun FilterBar(f: RankFilters, onChange: (RankFilters) -> Unit) {
    val c = Clay.c
    val shape = RoundedCornerShape(15.dp)
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(c.tint).selectableGroup().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RankPeriod.entries.forEach { period ->
                val selected = period == f.period
                Box(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(11.dp))
                        .then(if (selected) Modifier.background(c.tint2) else Modifier)
                        .selectable(selected = selected, role = Role.Tab) { onChange(f.copy(period = period)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(period.label, style = MaterialTheme.typography.labelLarge, color = if (selected) c.tx else c.sub)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RankDropdown(f.metric.label, "معیار رتبه‌بندی", Modifier.weight(1f),
                Metric.entries.map { item -> item.label to { onChange(f.copy(metric = item)) } })
            RankDropdown(periodTitle(f.period, f.anchor), "تاریخ رتبه‌بندی", Modifier.weight(1.6f), listOf(
                "بازهٔ قبل" to { onChange(f.copy(anchor = RankRange.shift(f.period, f.anchor, -1, MONTHS))) },
                "بازهٔ امروز" to { onChange(f.copy(anchor = LocalDate.now())) },
                "بازهٔ بعد" to { onChange(f.copy(anchor = RankRange.shift(f.period, f.anchor, 1, MONTHS))) },
            ), showFullLabel = true)
        }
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

@Composable
internal fun RankingFocus() {
    val timer by TimerController.session.collectAsStateWithLifecycle()
    val study = timer?.takeIf { it.category == ActivityCategory.STUDY } ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val elapsed by produceState(0L, study.startMillis, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = ((System.currentTimeMillis() - study.startMillis) / 1_000L).coerceAtLeast(0L)
                delay(1_000L)
            }
        }
    }
    val c = Clay.c
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.tint2).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("زمان مطالعهٔ جاری", style = MaterialTheme.typography.labelLarge, color = c.sub)
            Text(TimerMath.formatClock(elapsed), style = MaterialTheme.typography.headlineMedium, color = c.tx)
        }
        HapsIcon(HapsIconKind.TIMER, c.ac, iconSize = 34.dp)
    }
}
/** Individual ranking and the user's own place. */
@Composable
private fun Board(f: RankFilters) {
    val c = Clay.c
    var reload by remember { mutableStateOf(0) }
    var result by remember(f, reload) { mutableStateOf<LeaderResult?>(null) }
    val m = f.metric
    val (from, to) = f.bounds()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(f, reload, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val response = OnlineManager.leaderboard(from, to, m.key)
                if (response is LeaderResult.Ok || result !is LeaderResult.Ok) result = response
                delay(30_000)
            }
        }
    }
    val prefs = sharingPreferences(androidx.compose.ui.platform.LocalContext.current)
    val sharingKey = publicRankPresenceKey()
    var sharing by remember(sharingKey) { mutableStateOf(prefs.getBoolean(sharingKey, false)) }
    NavText(if (sharing) "خاموش کردن نمایش عمومی وضعیت من" else "نمایش عمومی وضعیت من") {
        sharing = !sharing
        prefs.edit().putBoolean(sharingKey, sharing).apply()
    }

    when (val r = result) {
        null -> Hint("در حال دریافت رتبه‌ها…")
        is LeaderResult.Err -> {
            Hint(r.message)
            NavText("تلاش دوباره") { reload++ }
        }
        is LeaderResult.Ok -> {
            val ranked = r.data.entries.sortedBy { it.rank }
            RankingFocus()
            MyCard(r.data, m)
            if (ranked.isEmpty()) Hint("برای این بازه هنوز رکوردی ثبت نشده.")
            else {
                RankTiles(
                    ranked.map { RankTile(it.rank, it.name, it.value, it.activity, it.todayMinutes, mine = it.me) },
                    m, "رقابت فردی", ranked.count { it.activity == "study" }.fa() + " نفر در حال مطالعه",
                )
            }
            if (r.data.total > ranked.size) Text(
                "نمایش " + ranked.size.fa() + " نفر برتر از " + r.data.total.fa() + " نفر",
                style = MaterialTheme.typography.labelSmall, color = c.sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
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
