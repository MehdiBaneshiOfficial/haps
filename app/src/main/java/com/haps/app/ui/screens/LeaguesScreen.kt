package com.haps.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.haps.app.ui.theme.Clay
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

/** نشان کوچک گوشه‌ی صفحه‌ی اصلی */
@Composable
fun LeagueBadge() {
    val avg = rememberMyAverage()
    val league = League.of(avg)
    val c = Clay.c
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(c.tint2).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(league.icon), null, Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text("لیگ ${league.title}", style = MaterialTheme.typography.labelLarge, color = c.tx)
    }
}

@Composable
fun LeaguesScreen(onOpenSignIn: () -> Unit) {
    val c = Clay.c
    val mine = rememberMyAverage()
    val my = League.of(mine)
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
    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("لیگ‌ها", style = MaterialTheme.typography.headlineSmall, color = c.tx)
        Text("میانگین روزانه‌ی تو در ۷ روز اخیر: ${time(mine)}", color = c.sub)
        if (!loggedIn) TextButton(onClick = onOpenSignIn) { Text("برای دیدن بقیه وارد شو") }
        error?.let { Text(it, color = c.sub) }
        League.values().reversed().forEach { league ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (league == my) c.tint2 else c.bg)
                .clickable { open = league }.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(league.icon), null, Modifier.size(48.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(league.title + if (league == my) " (تو)" else "", style = MaterialTheme.typography.titleMedium, color = c.tx)
                        Text(league.range, style = MaterialTheme.typography.labelMedium, color = c.sub)
                    }
                }
                if (open == league) users.filter { League.of(it.value / 7) == league }.forEachIndexed { i, u ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("${i + 1}. ${u.name}", Modifier.weight(1f), color = if (u.me) c.ac else c.tx)
                        Text(time(u.value / 7), color = c.sub)
                    }
                }
            }
        }
    }
}
