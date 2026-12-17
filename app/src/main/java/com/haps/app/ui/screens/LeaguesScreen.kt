package com.haps.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.online.LeagueClub
import com.haps.app.online.Res
import com.haps.app.domain.StudyProgress
import com.haps.app.util.persianDayInitial
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.haps.app.HapsApp
import com.haps.app.R
import com.haps.app.online.LeaderEntry
import com.haps.app.online.LeaderResult
import com.haps.app.online.OnlineManager
import com.haps.app.ui.components.Ring
import com.haps.app.ui.theme.Clay
import java.time.LocalDate

/** [min] حداقل میانگین مطالعه‌ی روزانه در ۷ روز اخیر، به دقیقه */
private enum class League(val title: String, val range: String, val min: Int, val icon: Int, val blurb: String) {
    EMBER("سهراب", "زیر ۴ ساعت", 0, R.drawable.league_badge_ember, "جرقه‌ی اول؛ هر راه بزرگی از همین‌جا شروع می‌شود."),
    FLAME("لیگ سرخ", "۴+ ساعت", 240, R.drawable.league_badge_flame, "عادت جان می‌گیرد و روزهایت پشت هم می‌آیند."),
    WING("شاهین", "۶+ ساعت", 360, R.drawable.league_badge_wing, "تمرکزت از جمع جدا شده و بالا می‌روی."),
    SUN("مهر", "۸+ ساعت", 480, R.drawable.league_badge_sun, "مطالعه‌ی جدی؛ کمتر کسی تا اینجا می‌رسد."),
    PHOENIX("سیمرغ", "۱۰+ ساعت", 600, R.drawable.league_badge_phoenix, "اوج راه؛ از خاکستر خودت دوباره برمی‌خیزی.");

    val heading get() = if (title.startsWith("لیگ ")) title else "لیگ " + title

    companion object { fun of(avg: Int) = values().last { avg >= it.min } }
}

/** مطالعه‌ی هر یک از ۷ روز اخیر (قدیمی‌ترین اول، امروز آخر)، به دقیقه */
@Composable
private fun rememberWeek(): List<Int> {
    val dao = (LocalContext.current.applicationContext as HapsApp).repository.db.timeEntryDao()
    val today by produceState(LocalDate.now().toEpochDay()) {
        while (true) { value = LocalDate.now().toEpochDay(); delay(30_000) }
    }
    val flow = remember(today) { dao.observeRange(today - 6, today) }
    val entries by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    return remember(entries, today) {
        val totals = StudyProgress.recordedByDay(entries)
        (today - 6..today).map { totals[it] ?: 0 }
    }
}

private fun time(min: Int) = "%d:%02d".format(min / 60, min % 60)
private fun fa(t: String) = t.map { if (it in '0'..'9') '\u06F0' + (it - '0') else it }.joinToString("")

/** نشان گوشه‌ی صفحه‌ی اصلی: نشان لیگ با حلقه‌ی پیشرفت تا لیگ بعد؛ لمس = رفتن به تب لیگ‌ها */
@Composable
fun LeagueBadge(onClick: () -> Unit = {}, onHero: Boolean = false) {
    val avg = rememberWeek().sum() / 7
    val league = League.of(avg)
    val next = League.values().firstOrNull { it.min > avg }
    val frac = next?.let { ((avg - league.min).toFloat() / (it.min - league.min)).coerceIn(0f, 1f) } ?: 1f
    val c = Clay.c
    val bg = if (onHero) Color.White.copy(alpha = 0.22f) else c.tint2
    val fg = if (onHero) Color.White else c.tx
    val sub = if (onHero) Color.White.copy(alpha = 0.85f) else c.sub
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(bg).clickable(onClick = onClick)
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Ring(frac, Modifier.fillMaxSize(), stroke = 3.dp, color = if (onHero) Color.White else c.ac, track = if (onHero) Color.White.copy(alpha = 0.25f) else c.tint)
            Image(painterResource(league.icon), null, Modifier.size(24.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(league.title, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
            Text(
                if (next != null) "مسیر " + next.title else "اوج لیگ‌ها",
                style = MaterialTheme.typography.labelSmall, color = sub, maxLines = 1,
            )
        }
    }
}

private val HallInk = Color(0xFF101825)
private val HallGold = Color(0xFFF9CE81)
private val HallMuted = Color(0xFFD8DFED)

@Composable
fun LeaguesScreen(onOpenSignIn: () -> Unit, onOpenStudy: () -> Unit) {
    val c = Clay.c
    val week = rememberWeek()
    val total = week.sum()
    val average = total / 7
    val current = League.of(average)
    val next = League.entries.getOrNull(current.ordinal + 1)
    var selected by remember(current) { mutableStateOf(current) }
    var showAll by remember(selected) { mutableStateOf(false) }
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    val bot by OnlineManager.botUrl.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    var ranking by remember(loggedIn) { mutableStateOf<List<LeaderEntry>?>(null) }
    var rankError by remember(loggedIn) { mutableStateOf(false) }
    var club by remember(loggedIn) { mutableStateOf<Res<LeagueClub>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var linkIssue by remember { mutableStateOf(false) }
    LaunchedEffect(loggedIn, reload) {
        if (!loggedIn) return@LaunchedEffect
        rankError = false
        launch { club = OnlineManager.leagueClub() }
        launch {
            OnlineManager.sync()
            val today = LocalDate.now().toEpochDay()
            when (val result = OnlineManager.leaderboard(today - 6, today, "minutes")) {
                is LeaderResult.Ok -> ranking = result.data.entries
                is LeaderResult.Err -> rankError = true
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("لیگ‌های هاپس", style = MaterialTheme.typography.headlineMedium, color = c.tx)
        LeagueHero(current, next, average, total, onOpenStudy)
        LeaguePanel {
            Text("کلاب تلگرام", style = MaterialTheme.typography.titleMedium, color = c.tx)
            val info = (club as? Res.Ok)?.data
            val subtitle = when {
                !loggedIn -> "برای دیدن تیم تعیین‌شده وارد حساب شو."
                club == null -> "در حال بررسی وضعیت تیم…"
                info == null -> "وضعیت تیم در دسترس نیست. از ربات بررسی کن."
                info.state == "unlinked" -> "ربات هنوز تیمی برای این حساب ثبت نکرده."
                info.state == "trial" -> "دورهٔ آزمایشی · " + info.name
                else -> "تیم تعیین‌شده · " + info.name
            }
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.sub)
            TextButton(onClick = {
                if (!loggedIn) onOpenSignIn()
                else {
                    linkIssue = false
                    runCatching { uri.openUri(bot.trimEnd('/') + "?start=club") }.onFailure { linkIssue = true }
                }
            }) {
                Text(if (!loggedIn) "ورود به حساب"
                    else if (info?.available == true) "دریافت دعوت‌نامه از ربات" else "باز کردن ربات")
            }
            if (linkIssue) Text("باز کردن تلگرام ممکن نشد.", color = c.danger)
        }

        if (next != null) LeaguePanel {
            Text("پیش‌نمایش " + next.heading, style = MaterialTheme.typography.titleMedium, color = c.tx)
            Text(next.blurb, color = c.tx, style = MaterialTheme.typography.bodyMedium)
            Text("حدنصاب سطح مطالعه، میانگین روزانهٔ " + fa(time(next.min)) + " در هفت روز اخیر.",
                color = c.sub, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { selected = next }) { Text("انتخاب جدول " + next.title) }
        }

        Text("جدول لیگ‌ها", style = MaterialTheme.typography.titleLarge, color = c.tx)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            League.entries.forEach { level ->
                val picked = level == selected
                Column(
                    Modifier.width(67.dp).clip(RoundedCornerShape(15.dp))
                        .background(if (picked) c.tint2 else c.tint)
                        .clickable { selected = level }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Image(painterResource(level.icon), null, Modifier.size(30.dp))
                    Text(level.title, color = if (picked) c.ac else c.tx, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        LeaguePanel {
            Text(selected.heading, style = MaterialTheme.typography.titleMedium, color = c.tx)
            Text("میانگین روزانه " + selected.range + " · هفت روز اخیر", color = c.sub,
                style = MaterialTheme.typography.bodySmall)
            when {
                !loggedIn -> TextButton(onClick = onOpenSignIn) { Text("ورود و دیدن جدول") }
                rankError -> TextButton(onClick = { reload++ }) { Text("تلاش دوباره برای دریافت جدول") }
                ranking == null -> Text("در حال دریافت رتبه‌ها…", color = c.sub)
                else -> {
                    val rows = ranking.orEmpty().filter { League.of(it.value / 7) == selected }
                    val mine = rows.indexOfFirst { it.me }
                    val shown = if (showAll) rows else if (mine < 4) rows.take(5) else rows.take(3) +
                        rows.subList((mine - 1).coerceAtLeast(3), (mine + 2).coerceAtMost(rows.size))
                    if (rows.isEmpty()) Text("برای این لیگ نتیجه‌ای در جدول فعلی نیست.", color = c.sub)
                    shown.forEach { entry ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (entry.me) c.tint2 else c.tint).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(fa(entry.rank.toString()), color = if (entry.me) c.ac else c.sub,
                                modifier = Modifier.widthIn(min = 28.dp))
                            Text(if (entry.me) "تو" else entry.name, color = c.tx, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(fa(time(entry.value / 7)), color = c.tx, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (showAll || shown.size < rows.size) {
                        TextButton(onClick = { showAll = !showAll }) {
                            Text(if (showAll) "نمایش خلاصهٔ جدول" else "نمایش همهٔ نتیجه‌های این لیگ")
                        }
                    }
                    if (rows.isNotEmpty()) Text("عدد کنار اسم، رتبه در جدول کل است.", color = c.sub,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        LeaguePanel {
            Text("ریتم هفت روز اخیر", style = MaterialTheme.typography.titleMedium, color = c.tx)
            Text(fa(week.count { it > 0 }.toString()) + " روز مطالعهٔ ثبت‌شده", color = c.sub)
            val peak = (week.maxOrNull() ?: 0).coerceAtLeast(1)
            val today = LocalDate.now()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                week.forEachIndexed { index, minutes ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth(.65f).height((62f * minutes / peak).coerceAtLeast(3f).dp)
                                .clip(RoundedCornerShape(6.dp)).background(if (index == 6) c.ac else c.tint2))
                        }
                        Text(persianDayInitial(today.minusDays((6 - index).toLong()).dayOfWeek),
                            color = c.sub, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaguePanel(content: @Composable ColumnScope.() -> Unit) {
    val c = Clay.c
    androidx.compose.material3.Surface(color = c.bg, shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, c.line)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun LeagueHero(current: League, next: League?, average: Int, total: Int, onOpenStudy: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(HallInk)) {
        Image(painterResource(R.drawable.league_hall), null,
            Modifier.fillMaxWidth().height(205.dp), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxWidth().height(207.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, HallInk))))
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("سطح مطالعهٔ تو", color = HallMuted, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(94.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(58.dp).clip(CircleShape).background(HallGold.copy(alpha = .14f)),
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(current.icon), null, Modifier.size(42.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(current.heading, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                    Text(fa(time(average)) + " میانگین روزانه · هفت روز اخیر",
                        color = HallMuted, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (next != null) {
                val fraction = (average - current.min).toFloat() / (next.min - current.min)
                val remaining = (next.min * 7 - total).coerceAtLeast(0)
                val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "league progress")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("لیگ بعدی · " + next.title, color = HallGold, style = MaterialTheme.typography.titleSmall)
                    Image(painterResource(next.icon), null, Modifier.size(26.dp))
                }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = .18f))) {
                    Box(Modifier.fillMaxWidth(animated).fillMaxHeight().background(HallGold))
                }
                Text(fa(time(remaining)) + " فاصله تا حدنصاب مجموع این بازه", color = Color.White,
                    style = MaterialTheme.typography.bodyMedium)
                Text("با شروع هر روز، قدیمی‌ترین روز از محاسبه خارج می‌شه. عضویت تلگرام را ربات تعیین می‌کند.",
                    color = HallMuted, style = MaterialTheme.typography.bodySmall)
            } else {
                Text("بالاترین سطح مطالعه", color = HallGold, style = MaterialTheme.typography.titleMedium)
            }
            Button(onClick = onOpenStudy, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = HallGold, contentColor = HallInk)) {
                Text("رفتن به صفحهٔ مطالعه")
            }
        }
    }
}
