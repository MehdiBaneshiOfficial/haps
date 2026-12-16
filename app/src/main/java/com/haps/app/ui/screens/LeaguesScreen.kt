package com.haps.app.ui.screens

import androidx.compose.foundation.Image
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
import com.haps.app.data.ActivityCategory
import com.haps.app.online.LeaderEntry
import com.haps.app.online.LeaderResult
import com.haps.app.online.OnlineManager
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import androidx.compose.ui.draw.alpha
import java.time.LocalDate

/** [min] حداقل میانگین مطالعه‌ی روزانه در ۷ روز اخیر، به دقیقه */
private enum class League(val title: String, val range: String, val min: Int, val icon: Int, val blurb: String) {
    EMBER("اخگر", "زیر ۴ ساعت", 0, R.drawable.ic_league_ember, "جرقه‌ی اول؛ هر راه بزرگی از همین‌جا شروع می‌شود."),
    FLAME("شعله", "۴+ ساعت", 240, R.drawable.ic_league_flame, "عادت جان می‌گیرد و روزهایت پشت هم می‌آیند."),
    WING("پرواز", "۶+ ساعت", 360, R.drawable.ic_league_wing, "تمرکزت از جمع جدا شده و بالا می‌روی."),
    SUN("خورشید", "۸+ ساعت", 480, R.drawable.ic_league_sun, "مطالعه‌ی جدی؛ کمتر کسی تا اینجا می‌رسد."),
    PHOENIX("ققنوس", "۱۰+ ساعت", 600, R.drawable.ic_league_phoenix, "اوج راه؛ از خاکستر خودت دوباره برمی‌خیزی.");

    companion object { fun of(avg: Int) = values().last { avg >= it.min } }
}

/** مطالعه‌ی هر یک از ۷ روز اخیر (قدیمی‌ترین اول، امروز آخر)، به دقیقه */
@Composable
private fun rememberWeek(): List<Int> {
    val dao = (LocalContext.current.applicationContext as HapsApp).repository.db.timeEntryDao()
    val today = LocalDate.now().toEpochDay()
    val flow = remember(today) { dao.observeRange(today - 6, today) }
    val entries by flow.collectAsState(initial = emptyList())
    return (0..6).map { i ->
        val day = today - 6 + i
        entries.filter { it.category == ActivityCategory.STUDY && it.dateEpochDay == day }.sumOf { it.minutes }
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
                if (next != null) "${fa(time(next.min - avg))} تا ${next.title}" else "اوج لیگ‌ها",
                style = MaterialTheme.typography.labelSmall, color = sub, maxLines = 1,
            )
        }
    }
}

@Composable
fun LeaguesScreen(onOpenSignIn: () -> Unit) {
    val c = Clay.c
    val week = rememberWeek()
    val mine = week.sum() / 7
    val my = League.of(mine)
    val next = League.values().firstOrNull { it.min > mine }
    var open by remember { mutableStateOf(my) }
    LaunchedEffect(my) { open = my }
    val loggedIn by OnlineManager.loggedIn.collectAsState()
    var users by remember { mutableStateOf(emptyList<LeaderEntry>()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(loggedIn) {
        if (loggedIn) {
            OnlineManager.sync()
            val today = LocalDate.now().toEpochDay()
            when (val r = OnlineManager.leaderboard(today - 6, today, "minutes")) {
                is LeaderResult.Ok -> { users = r.data.entries; error = null }
                is LeaderResult.Err -> error = r.message
            }
        }
    }
    val todayDow = LocalDate.now().dayOfWeek
    fun dayLetter(back: Int) = when (todayDow.minus(back.toLong())) {
        java.time.DayOfWeek.SATURDAY -> "ش"; java.time.DayOfWeek.SUNDAY -> "ی"; java.time.DayOfWeek.MONDAY -> "د"
        java.time.DayOfWeek.TUESDAY -> "س"; java.time.DayOfWeek.WEDNESDAY -> "چ"; java.time.DayOfWeek.THURSDAY -> "پ"
        else -> "ج"
    }
    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
        // هدر: لیگ من و راه تا لیگ بعد
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                .background(c.ac)
                .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("لیگ‌ها", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                Ring(
                    next?.let { ((mine - my.min).toFloat() / (it.min - my.min)).coerceIn(0f, 1f) } ?: 1f,
                    Modifier.fillMaxSize(), stroke = 6.dp, color = Color.White, track = Color.White.copy(alpha = 0.25f),
                )
                Image(painterResource(my.icon), null, Modifier.size(82.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("لیگ ${my.title}", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(my.blurb, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                if (next != null) "${fa(time(next.min - mine))} در روز تا لیگ ${next.title}" else "به بالاترین لیگ رسیده‌ای 🔥",
                style = MaterialTheme.typography.titleSmall, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // آمار هفته
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "میانگین روزانه" to fa(time(mine)),
                    "بهترین روز" to fa(time(week.maxOrNull() ?: 0)),
                    "روز فعال" to "${fa("${week.count { it > 0 }}")} از ${fa("7")}",
                ).forEach { (label, value) ->
                    Column(Modifier.weight(1f).clay(18.dp, 4.dp).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, style = MaterialTheme.typography.titleMedium, color = c.ac)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = c.sub, maxLines = 1)
                    }
                }
            }
            // نمودار ۷ روز
            Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("۷ روز اخیر", style = MaterialTheme.typography.titleSmall, color = c.tx)
                val scale = maxOf(week.maxOrNull() ?: 0, next?.min ?: 600, 60)
                Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    week.forEachIndexed { i, m ->
                        val isToday = i == 6
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            if (m > 0) Text(fa(time(m)), style = MaterialTheme.typography.labelSmall, color = c.sub, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Box(
                                Modifier.fillMaxWidth().height((88.dp * (m.toFloat() / scale)).coerceAtLeast(4.dp))
                                    .clip(RoundedCornerShape(8.dp)).background(if (isToday) c.ac else if (m > 0) c.tint2 else c.tint),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(dayLetter(6 - i), style = MaterialTheme.typography.labelMedium, color = if (isToday) c.ac else c.sub)
                        }
                    }
                }
            }

            if (!loggedIn) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.tint2).clickable(onClick = onOpenSignIn).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("برای دیدن بقیه‌ی لیگ‌نشین‌ها وارد شو", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.tx)
                Text("ورود ›", style = MaterialTheme.typography.labelLarge, color = c.ac)
            }
            error?.let { Text(it, color = c.sub, style = MaterialTheme.typography.labelMedium) }

            Text("نردبان لیگ‌ها", style = MaterialTheme.typography.titleSmall, color = c.tx, modifier = Modifier.padding(top = 4.dp))
            League.values().reversed().forEach { league ->
                val reached = league.ordinal <= my.ordinal
                val isMy = league == my
                val rows = users.filter { League.of(it.value / 7) == league }
                Column(
                    Modifier.fillMaxWidth().clay(22.dp, 4.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (isMy) c.tint2 else Color.Transparent)
                        .clickable { open = if (open == league) my else league }.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(league.icon), null, Modifier.size(52.dp).alpha(if (reached) 1f else 0.4f))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(league.title, style = MaterialTheme.typography.titleMedium, color = if (reached) c.tx else c.sub)
                            Text("میانگین روزانه ${league.range}", style = MaterialTheme.typography.labelMedium, color = c.sub)
                        }
                        if (isMy) Text(
                            "تو", style = MaterialTheme.typography.labelLarge, color = Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(c.ac).padding(horizontal = 12.dp, vertical = 4.dp),
                        ) else if (!reached) Text("🔒", style = MaterialTheme.typography.titleMedium)
                        else Text("✓", style = MaterialTheme.typography.titleMedium, color = c.ac)
                    }
                    Text(league.blurb, style = MaterialTheme.typography.bodyMedium, color = c.sub)
                    if (!reached) {
                        val base = League.values()[league.ordinal - 1].min
                        val f = ((mine - base).toFloat() / (league.min - base)).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(c.tint)) {
                            Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(50)).background(c.ac))
                        }
                        Text("${fa(time(league.min - mine))} در روز مانده", style = MaterialTheme.typography.labelMedium, color = c.ac)
                    }
                    if (open == league && loggedIn) {
                        if (rows.isEmpty()) Text("هنوز کسی اینجا نیست", style = MaterialTheme.typography.labelMedium, color = c.sub)
                        rows.forEachIndexed { i, u ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(fa("${i + 1}"), Modifier.width(28.dp), style = MaterialTheme.typography.labelLarge, color = c.sub)
                                Text(u.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (u.me) c.ac else c.tx)
                                Text(fa(time(u.value / 7)), style = MaterialTheme.typography.labelLarge, color = c.sub)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
