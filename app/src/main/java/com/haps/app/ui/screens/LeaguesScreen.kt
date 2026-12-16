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
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import androidx.compose.ui.draw.alpha
import java.time.LocalDate

/** [min] حداقل میانگین مطالعه‌ی روزانه در ۷ روز اخیر، به دقیقه */
private enum class League(val title: String, val range: String, val min: Int, val icon: Int) {
    EMBER("اخگر", "زیر ۴ ساعت", 0, R.drawable.ic_league_ember),
    FLAME("شعله", "۴+ ساعت", 240, R.drawable.ic_league_flame),
    WING("بال آتشین", "۶+ ساعت", 360, R.drawable.ic_league_wing),
    SUN("خورشید", "۸+ ساعت", 480, R.drawable.ic_league_sun),
    PHOENIX("ققنوس", "۱۰+ ساعت", 600, R.drawable.ic_league_phoenix);

    companion object { fun of(avg: Int) = values().last { avg >= it.min } }
}

@Composable
private fun rememberMyAverage(): Int {
    val dao = (LocalContext.current.applicationContext as HapsApp).repository.db.timeEntryDao()
    val today = LocalDate.now().toEpochDay()
    val flow = remember(today) { dao.observeRange(today - 6, today) }
    val entries by flow.collectAsState(initial = emptyList())
    return entries.filter { it.category == ActivityCategory.STUDY }.sumOf { it.minutes } / 7
}

private fun time(min: Int) = "%d:%02d".format(min / 60, min % 60)

/** نشان کوچک گوشه‌ی صفحه‌ی اصلی؛ لمس = رفتن به تب لیگ‌ها */
@Composable
fun LeagueBadge(onClick: () -> Unit = {}, onHero: Boolean = false) {
    val avg = rememberMyAverage()
    val league = League.of(avg)
    val c = Clay.c
    val bg = if (onHero) Color.White.copy(alpha = 0.22f) else c.tint2
    val fg = if (onHero) Color.White else c.tx
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(bg).clickable(onClick = onClick)
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(league.icon), null, Modifier.size(26.dp))
        Spacer(Modifier.width(6.dp))
        Text(league.title, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

@Composable
fun LeaguesScreen(onOpenSignIn: () -> Unit) {
    val c = Clay.c
    val mine = rememberMyAverage()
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
    fun fa(t: String) = t.map { if (it in '0'..'9') '\u06F0' + (it - '0') else it }.joinToString("")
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
            Box(Modifier.size(112.dp).clip(RoundedCornerShape(36.dp)).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Image(painterResource(my.icon), null, Modifier.size(84.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("لیگ ${my.title}", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text("میانگین ۷ روز اخیر: ${fa(time(mine))} در روز", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f))
            Spacer(Modifier.height(14.dp))
            if (next != null) {
                val frac = ((mine - my.min).toFloat() / (next.min - my.min)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color.White))
                }
                Spacer(Modifier.height(6.dp))
                Text("${fa(time(next.min - mine))} تا لیگ ${next.title}", style = MaterialTheme.typography.labelMedium, color = Color.White)
            } else {
                Text("به بالاترین لیگ رسیده‌ای 🔥", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!loggedIn) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.tint2).clickable(onClick = onOpenSignIn).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("برای دیدن بقیه‌ی لیگ‌نشین‌ها وارد شو", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.tx)
                Text("ورود ›", style = MaterialTheme.typography.labelLarge, color = c.ac)
            }
            error?.let { Text(it, color = c.sub, style = MaterialTheme.typography.labelMedium) }
            League.values().reversed().forEach { league ->
                val reached = league.ordinal <= my.ordinal
                val isMy = league == my
                val rows = users.filter { League.of(it.value / 7) == league }
                Column(
                    Modifier.fillMaxWidth().clay(22.dp, 4.dp, fill = if (isMy) c.tint2 else null).clip(RoundedCornerShape(22.dp))
                        .clickable { open = if (open == league) my else league }.padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(league.icon), null, Modifier.size(52.dp).alpha(if (reached) 1f else 0.4f))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(league.title, style = MaterialTheme.typography.titleMedium, color = if (reached) c.tx else c.sub)
                            Text(league.range, style = MaterialTheme.typography.labelMedium, color = c.sub)
                        }
                        if (isMy) Text(
                            "تو", style = MaterialTheme.typography.labelLarge, color = Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(c.ac).padding(horizontal = 12.dp, vertical = 4.dp),
                        ) else if (!reached) Text("🔒", style = MaterialTheme.typography.titleMedium)
                    }
                    if (open == league && loggedIn) {
                        Spacer(Modifier.height(8.dp))
                        if (rows.isEmpty()) Text("هنوز کسی اینجا نیست", style = MaterialTheme.typography.labelMedium, color = c.sub)
                        rows.forEachIndexed { i, u ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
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
