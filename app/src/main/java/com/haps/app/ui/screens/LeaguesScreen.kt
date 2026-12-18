package com.haps.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.map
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
private fun rememberWeek(): List<Int>? {
    val dao = (LocalContext.current.applicationContext as HapsApp).repository.db.timeEntryDao()
    val today by produceState(LocalDate.now().toEpochDay()) {
        while (true) { value = LocalDate.now().toEpochDay(); delay(30_000) }
    }
    val flow = remember(today) {
        dao.observeRange(today - 6, today).map { entries ->
            val totals = StudyProgress.recordedByDay(entries)
            (today - 6..today).map { totals[it] ?: 0 }
        }
    }
    return flow.collectAsStateWithLifecycle(initialValue = null).value
}

private fun time(min: Int) = "%d:%02d".format(min / 60, min % 60)
private fun fa(t: String) = t.map { if (it in '0'..'9') '\u06F0' + (it - '0') else it }.joinToString("")

/** نشان گوشه‌ی صفحه‌ی اصلی: نشان لیگ با حلقه‌ی پیشرفت تا لیگ بعد؛ لمس = رفتن به تب لیگ‌ها */
@Composable
fun LeagueBadge(onClick: () -> Unit = {}, onHero: Boolean = false) {
    val avg = rememberWeek().orEmpty().sum() / 7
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
    val week = rememberWeek() ?: run {
        Box(Modifier.fillMaxSize().background(HallInk), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(color = HallGold)
        }
        return
    }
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

    var intro by rememberSaveable { mutableStateOf(true) }
    if (intro) {
        LeagueOpening(current, average, next, total) { intro = false }
        return
    }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("لیگ‌های هاپس", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = c.tx)
            TextButton(onClick = { intro = true }) { Text("پخش دوباره") }
        }
        LeagueHero(current, next, average, total, onOpenStudy)
        LeagueTrail(current, selected, total, { selected = it },
            rhythm = {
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
            },
            ranking = {
                LeaguePanel {
                    Text("جدول " + selected.heading, style = MaterialTheme.typography.titleMedium, color = c.tx)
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
            },
            club = {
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
            })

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
private fun Stage(league: League, reveal: Float) {
    val light = league.light
    Box(Modifier.fillMaxWidth().height(204.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize()) {
            val x = center.x
            val y = size.height * .82f
            val radius = minOf(x * .67f, 119.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(light.copy(alpha = .46f * reveal),
                Color.Transparent), center, size.height * .65f), size.height * .65f)
            for (i in 1..36) {
                val point = Offset(size.width * ((i * 43) % 97) / 97f,
                    y * ((i * 67) % 101) / 101f - reveal * 9.dp.toPx())
                drawCircle(light.copy(alpha = reveal * .7f), (1 + i % 3 * .45f).dp.toPx(), point)
            }
            fun disk(down: Int, scale: Float, color: Color) {
                val w = radius * scale
                drawOval(color, Offset(x - w, y + down.dp.toPx() - w * .15f), Size(w * 2, w * .3f))
            }
            disk(16, 1f, Color(0xFF293650))
            disk(11, 1f, light)
            disk(8, 1f, Color(0xFF465675))
            disk(2, .88f, Color(0xFF1F2840))
            disk(-3, .88f, light)
            disk(-3, .83f, Color(0xFF374461))
            disk(-3, .62f, light.copy(alpha = .28f))
        }
        Image(painterResource(league.icon), null, Modifier.size(166.dp).graphicsLayer {
            alpha = reveal
            scaleX = .4f + reveal * .6f
            scaleY = scaleX
            translationY = -65.dp.toPx() * (1f - reveal)
            rotationY = 180f * (1f - reveal)
        })
    }
}

private val League.light get() = when (this) {
    League.EMBER -> Color(0xFFFFB579)
    League.FLAME -> Color(0xFFFF8580)
    League.WING -> Color(0xFF79DEFF)
    League.SUN -> HallGold
    League.PHOENIX -> Color(0xFFE6ACFF)
}

private fun goal(next: League?, total: Int): String {
    if (next == null) return "به بالاترین لیگ رسیدی!"
    val minutes = next.min * 7 - total
    val duration = listOfNotNull(
        if (minutes >= 60) "${minutes / 60} ساعت" else null,
        if (minutes % 60 != 0) "${minutes % 60} دقیقه" else null
    ).joinToString(" و ")
    return fa("$duration تا ${next.heading}")
}

@Composable
private fun LeagueOpening(current: League, average: Int, next: League?, total: Int, finish: () -> Unit) {
    val timeline = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        timeline.animateTo(1f, tween(5400, easing = androidx.compose.animation.core.LinearEasing))
        finish()
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(Color(0xFF1E2A47), HallInk, Color(0xFF090E1B)))).statusBarsPadding()) {
        Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(24.dp, 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("کارنامهٔ هفت روز اخیر", color = HallMuted)
            Stage(current, androidx.compose.animation.core.FastOutSlowInEasing.transform(
                ((timeline.value - .06f) / .32f).coerceIn(0f, 1f)))
            Text(current.heading, Modifier.graphicsLayer { alpha = (timeline.value * 9 - 2.7f).coerceIn(0f, 1f) },
                color = current.light, style = MaterialTheme.typography.headlineMedium)
            Text("میانگین روزانه  " + fa(time(average)),
                Modifier.graphicsLayer { alpha = (timeline.value * 9 - 4f).coerceIn(0f, 1f) }, color = Color.White)
            if (next != null) {
                Image(painterResource(next.icon), null, Modifier.size(58.dp).graphicsLayer {
                    alpha = (timeline.value * 9 - 5.4f).coerceIn(0f, 1f)
                    translationY = 16.dp.toPx() * (1f - alpha)
                    scaleX = .7f + .3f * alpha
                    scaleY = scaleX
                })
            }
            Text(goal(next, total), Modifier.graphicsLayer { alpha = (timeline.value * 9 - 5.4f).coerceIn(0f, 1f) },
                color = HallGold, textAlign = TextAlign.Center)
        }
        TextButton(onClick = finish, modifier = Modifier.align(Alignment.TopEnd)) { Text("رد کردن", color = HallMuted) }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(timeline.value).height(3.dp).background(current.light))
    }
}

@Composable
private fun LeagueHero(current: League, next: League?, average: Int, total: Int, onOpenStudy: () -> Unit) {
    val target = if (next == null) 1f else (total - current.min * 7).toFloat() / ((next.min - current.min) * 7)
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { ready = true }
    val progress by animateFloatAsState(if (ready) target else 0f, tween(850), label = "progress")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(HallInk).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Stage(current, 1f)
        Text(current.heading, color = current.light, style = MaterialTheme.typography.headlineMedium)
        Text("میانگین روزانه  " + fa(time(average)) + "  ·  هفت روز اخیر", color = HallMuted)
        Text(goal(next, total), color = Color.White, textAlign = TextAlign.Center)
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = .15f))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(current.light))
        }
        Button(onClick = onOpenStudy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = current.light, contentColor = HallInk)) {
            Text("شروع مطالعه", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun LeagueTrail(
    current: League,
    selected: League,
    total: Int,
    choose: (League) -> Unit,
    rhythm: @Composable () -> Unit,
    ranking: @Composable () -> Unit,
    club: @Composable () -> Unit,
) {
    val positions = listOf(.5f, .76f, .31f, .71f, .5f)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFF273C61), HallInk, Color(0xFF231C36))))
        .padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("مسیر صعود", color = Color.White, style = MaterialTheme.typography.titleLarge)
        Text("برای دیدن جدول هر لیگ، نشانش رو لمس کن", color = HallMuted,
            style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(18.dp))
        League.entries.forEachIndexed { index, league ->
            val position = positions[index]
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val offset = (maxWidth - 132.dp).coerceAtLeast(0.dp) * (position - .5f)
                val status = when {
                    league == current -> "اینجایی"
                    index < current.ordinal -> "پشت سر گذاشتی"
                    index == current.ordinal + 1 -> "هدف بعدی"
                    else -> league.range
                }
                Column(Modifier.align(Alignment.TopCenter).absoluteOffset(x = offset)
                    .width(132.dp).clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF142039))
                    .clickable { choose(league) }.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(88.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(league.light.copy(alpha = .55f), HallInk))),
                        contentAlignment = Alignment.Center) {
                        Image(painterResource(league.icon), null, Modifier.size(74.dp))
                    }
                    Text(league.title, color = league.light, style = MaterialTheme.typography.titleSmall)
                    Text(status, color = HallMuted, style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center)
                }
            }
            if (league == current || league == selected) Spacer(Modifier.height(10.dp))
            if (league == current) rhythm()
            if (league == current && league == selected) Spacer(Modifier.height(8.dp))
            if (league == selected) {
                LeaguePanel {
                    val colors = Clay.c
                    Text(league.blurb, color = colors.tx)
                    Text("میانگین روزانه در ۷ روز اخیر · " + league.range, color = colors.sub)
                    if (index > current.ordinal) Text(goal(league, total), color = colors.tx)
                }
                Spacer(Modifier.height(8.dp))
                ranking()
            }
            val next = League.entries.getOrNull(index + 1)
            if (next != null) {
                val fraction = (total - league.min * 7).toFloat() / (7 * (next.min - league.min))
                Canvas(Modifier.fillMaxWidth().height(126.dp)) {
                    val span = (size.width - 132.dp.toPx()).coerceAtLeast(0f)
                    for (step in 1..13) {
                        val t = step / 14f
                        val blend = t * t * (3f - 2f * t)
                        val x = center.x + span * (position - .5f + (positions[index + 1] - position) * blend)
                        val point = Offset(x, t * size.height)
                        if (t <= fraction) drawCircle(league.light.copy(alpha = .22f), 7.dp.toPx(), point)
                        drawCircle(if (t <= fraction) league.light else Color(0xFF657693), 3.dp.toPx(), point)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        club()
        Spacer(Modifier.height(8.dp))
        Text("هر روز قدیمی‌ترین روز از محاسبه خارج می‌شه. عضویت کلاب رو ربات تعیین می‌کنه.",
            color = HallMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
