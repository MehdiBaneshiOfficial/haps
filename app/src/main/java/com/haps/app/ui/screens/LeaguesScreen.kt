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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import com.haps.app.ui.components.clay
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
import androidx.compose.material3.AlertDialog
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
private fun rememberWeek(days: Int = 7): List<Int>? {
    val dao = (LocalContext.current.applicationContext as HapsApp).repository.db.timeEntryDao()
    val today by produceState(LocalDate.now().toEpochDay()) {
        while (true) { value = LocalDate.now().toEpochDay(); delay(30_000) }
    }
    val flow = remember(today, days) {
        dao.observeRange(today - days + 1, today).map { entries ->
            val totals = StudyProgress.recordedByDay(entries)
            (today - days + 1..today).map { totals[it] ?: 0 }
        }
    }
    return flow.collectAsStateWithLifecycle(initialValue = null).value
}

private fun time(min: Int) = "%d:%02d".format(min / 60, min % 60)
private fun fa(t: String) = t.map { if (it in '0'..'9') '\u06F0' + (it - '0') else it }.joinToString("")

@Composable
fun LeagueBadge(onClick: () -> Unit) {
    val week = rememberWeek()
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        week?.let {
            val league = League.of(it.sum() / 7)
            Image(painterResource(league.icon), league.heading, Modifier.size(42.dp))
        }
    }
}

private val HallInk = Color(0xFF0C3A1D)
private val HallGold = Color(0xFFF9CE81)
private val HallMuted = Color(0xFFE3F3E8)

/** انیمیشن افتتاحیه فقط یک بار در هر اجرای برنامه خودکار پخش می‌شود؛ دکمه‌ی بالای صفحه دوباره نشانش می‌دهد. */
private var introPlayed = false

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LeaguesScreen(onOpenSignIn: () -> Unit, onOpenStudy: () -> Unit) {
    val c = Clay.c
    val history = rememberWeek(14) ?: run {
        Box(Modifier.fillMaxSize().background(c.bg), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(color = c.ac)
        }
        return
    }
    val week = history.takeLast(7)
    val total = week.sum()
    val average = total / 7
    val current = League.of(average)
    val next = League.entries.getOrNull(current.ordinal + 1)
    var intro by rememberSaveable { mutableStateOf(!introPlayed) }
    if (intro) {
        LeagueOpening(current, average, next, total) { introPlayed = true; intro = false }
        return
    }
    var picked by remember { mutableStateOf<League?>(null) }
    var info by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    var currentY by remember { mutableStateOf(-1f) }
    LaunchedEffect(currentY) { if (currentY >= 0f) scroll.scrollTo((currentY - 260f).toInt().coerceAtLeast(0)) }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            RoadHeader(current, next, average, total, onInfo = { info = true }, onReplay = { intro = true })
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(top = 8.dp, bottom = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                League.entries.reversed().forEach { league ->
                    RoadStage(league, current, total, onPick = { picked = it }, onCurrentY = { currentY = it })
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 14.dp).fillMaxWidth().height(62.dp)) {
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(20.dp)).background(c.acEdge))
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp)).background(c.ac).clickable(onClick = onOpenStudy),
                contentAlignment = Alignment.Center,
            ) { Text("شروع مطالعه", style = MaterialTheme.typography.titleMedium, color = Color.White) }
        }
    }

    picked?.let { league ->
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { picked = null }, containerColor = c.bg) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(painterResource(league.icon), null, Modifier.size(110.dp))
                Text(league.heading, style = MaterialTheme.typography.headlineSmall, color = c.tx)
                Text("برای ورود: میانگین مطالعه‌ی روزانه " + league.range, style = MaterialTheme.typography.bodyMedium, color = c.sub)
                Text(league.blurb, style = MaterialTheme.typography.bodyMedium, color = c.tx, textAlign = TextAlign.Center)
                Text(
                    when {
                        league == current -> "الان توی همین لیگی."
                        league.ordinal < current.ordinal -> "این لیگ رو پشت سر گذاشتی."
                        else -> goal(league, total) + " (روی جمع ۷ روز اخیر)"
                    },
                    style = MaterialTheme.typography.titleSmall, color = c.ac, textAlign = TextAlign.Center,
                )
                if (league == current) {
                    Text("ریتم ۷ روز اخیر", style = MaterialTheme.typography.labelLarge, color = c.tx, modifier = Modifier.padding(top = 8.dp))
                    val peak = (week.maxOrNull() ?: 0).coerceAtLeast(1)
                    val today = LocalDate.now()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        week.forEachIndexed { index, minutes ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.BottomCenter) {
                                    Box(Modifier.fillMaxWidth(.65f).height((58f * minutes / peak).coerceAtLeast(3f).dp)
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
    }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false }, containerColor = c.bg,
            title = { Text("لیگ‌ها چطور کار می‌کنن؟", color = c.tx) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("۱. مطالعه‌ی ثبت‌شده‌ی ۷ روز اخیرت جمع زده می‌شه.", color = c.tx)
                    Text("۲. جمع تقسیم بر ۷ می‌شه تا میانگین روزانه‌ات معلوم بشه.", color = c.tx)
                    Text("۳. هر لیگ یه حداقل میانگین داره؛ بهش برسی، مرحله‌ی بعد باز می‌شه.", color = c.tx)
                    Text("هر روز قدیمی‌ترین روز کنار می‌ره، پس برای موندن توی لیگ باید ادامه بدی.", color = c.sub)
                }
            },
            confirmButton = { TextButton(onClick = { info = false }) { Text("فهمیدم", color = c.ac) } },
        )
    }
}

@Composable
private fun LeaguePanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** ایستگاه ساعتی: لوزی گرد با لبه‌ی برجسته؛ شکلش با گره‌ی دایره‌ای لیگ‌ها فرق دارد. */
@Composable
private fun StationBadge(hours: Int, reached: Boolean, upNext: Boolean) {
    val c = Clay.c
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "station").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1500, easing = androidx.compose.animation.core.LinearEasing)),
        label = "stationPulse",
    )
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val side = 52.dp.toPx()
            val corner = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx())
            val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f - 3.dp.toPx())
            val face = when { reached -> c.ac; upNext -> c.bg; else -> c.tint }
            val edge = when { reached -> c.acEdge; upNext -> c.ac; else -> c.line }
            if (upNext) {
                val grow = 10.dp.toPx() * pulse
                androidx.compose.ui.graphics.drawscope.rotate(45f, Offset(size.width / 2f, size.height / 2f - 3.dp.toPx())) {
                    drawRoundRect(c.ac.copy(alpha = 0.30f * (1f - pulse)), Offset(topLeft.x - grow, topLeft.y - grow),
                        Size(side + 2 * grow, side + 2 * grow), androidx.compose.ui.geometry.CornerRadius(14.dp.toPx() + grow))
                }
            }
            androidx.compose.ui.graphics.drawscope.rotate(45f, Offset(size.width / 2f, size.height / 2f - 3.dp.toPx())) {
                drawRoundRect(edge, Offset(topLeft.x, topLeft.y + 6.dp.toPx()), Size(side, side), corner)
                drawRoundRect(face, topLeft, Size(side, side), corner)
                if (upNext) drawRoundRect(c.ac, topLeft, Size(side, side), corner, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                if (reached) drawRoundRect(c.gold, Offset(topLeft.x + 5.dp.toPx(), topLeft.y + 5.dp.toPx()),
                    Size(side - 10.dp.toPx(), side - 10.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        Column(Modifier.padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (reached) Text("✓", style = MaterialTheme.typography.titleLarge, color = Color.White)
            else {
                Text(fa(hours.toString()), style = MaterialTheme.typography.titleMedium, color = if (upNext) c.ac else c.sub)
                Text("ساعت", style = MaterialTheme.typography.labelSmall, color = if (upNext) c.ac else c.sub)
            }
        }
    }
}

@Composable
private fun RoadHeader(current: League, next: League?, average: Int, total: Int, onInfo: () -> Unit, onReplay: () -> Unit) {
    val c = Clay.c
    val target = if (next == null) 1f else ((total - current.min * 7).toFloat() / ((next.min - current.min) * 7)).coerceIn(0f, 1f)
    val progress by animateFloatAsState(target, tween(900), label = "headerProgress")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(current.icon), null, Modifier.size(46.dp))
            Column(Modifier.weight(1f)) {
                Text(current.heading, style = MaterialTheme.typography.titleMedium, color = c.tx)
                Text("میانگین روزانه: " + fa(time(average)) + " ساعت", style = MaterialTheme.typography.labelMedium, color = c.sub)
            }
            Text("▶", color = c.ac, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.size(40.dp).clay(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onReplay).wrapContentSize())
            Text("؟", color = c.ac, style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.size(40.dp).clay(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onInfo).wrapContentSize())
        }
        if (next != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(c.tint)) {
                    Box(Modifier.fillMaxWidth(progress.coerceAtLeast(0.03f)).fillMaxHeight().clip(CircleShape).background(c.ac))
                }
                Image(painterResource(next.icon), null, Modifier.size(24.dp).alpha(0.7f))
            }
            Text(goal(next, total), style = MaterialTheme.typography.labelMedium, color = c.sub)
        } else Text("به بالاترین لیگ رسیدی!", style = MaterialTheme.typography.labelMedium, color = c.sub)
    }
}

private val RoadPositions = listOf(.5f, .74f, .28f, .72f, .5f)

/** یک مرحله‌ی رودمپ: بنر لیگ، گره‌ی بزرگ، و مسیر نقطه‌چین به مرحله‌ی پایین‌تر. */
@Composable
private fun RoadStage(league: League, current: League, total: Int, onPick: (League) -> Unit, onCurrentY: (Float) -> Unit) {
    val c = Clay.c
    val index = league.ordinal
    val unlocked = index <= current.ordinal
    val isCurrent = league == current
    val isNext = index == current.ordinal + 1
    Column(
        Modifier.fillMaxWidth().onGloballyPositioned { if (isCurrent) onCurrentY(it.positionInParent().y) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "road")
        val bob by transition.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "bob")
        val pulse by transition.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            tween(1600, easing = androidx.compose.animation.core.LinearEasing)), label = "pulse")
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            val offset = (maxWidth - 112.dp).coerceAtLeast(0.dp) * (RoadPositions[index] - .5f)
            Column(Modifier.align(Alignment.TopCenter).absoluteOffset(x = offset).width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(40.dp), contentAlignment = Alignment.BottomCenter) {
                    if (isCurrent || isNext) Text(
                        if (isCurrent) "تو اینجایی!" else "هدف بعدی",
                        style = MaterialTheme.typography.labelLarge, color = if (isCurrent) Color.White else c.ac,
                        modifier = Modifier.graphicsLayer { translationY = -4.dp.toPx() * bob }
                            .clip(RoundedCornerShape(14.dp)).background(if (isCurrent) c.ac else c.tint2)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Box(Modifier.size(112.dp, 108.dp), contentAlignment = Alignment.TopCenter) {
                    if (isCurrent) Canvas(Modifier.matchParentSize()) {
                        drawCircle(c.ac.copy(alpha = 0.35f * (1f - pulse)), 48.dp.toPx() + 12.dp.toPx() * pulse, Offset(center.x, 48.dp.toPx()))
                    }
                    val face = when { isCurrent -> c.ac; unlocked -> c.ac; isNext -> c.bg; else -> c.tint2 }
                    val edge = when { unlocked -> c.acEdge; isNext -> c.line; else -> c.line }
                    Box(Modifier.padding(top = 6.dp).size(96.dp).clip(CircleShape).background(edge))
                    Box(
                        Modifier.size(96.dp).clip(CircleShape).background(face).clickable { onPick(league) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(painterResource(league.icon), league.heading, Modifier.size(70.dp).alpha(if (unlocked || isNext) 1f else 0.4f))
                    }
                    if (unlocked && !isCurrent) Text("✓", color = Color.White, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(c.gold).padding(horizontal = 7.dp, vertical = 2.dp))
                    if (!unlocked && !isNext) Text("🔒", style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
        }
        if (index > 0) {
            val lower = League.entries[index - 1]
            // آستانه‌ها (میانگین روزانه، دقیقه): لیگ پایین، یک ایستگاه برای هر ساعت کامل، لیگ بالا
            val points = listOf(lower.min) + (1..(league.min / 60)).map { it * 60 }.filter { it > lower.min && it < league.min } + league.min
            val topPos = RoadPositions[index]; val bottomPos = RoadPositions[index - 1]
            val n = points.size
            val posList = List(n) { k ->
                val base = bottomPos + (topPos - bottomPos) * (k / (n - 1).toFloat())
                if (k == 0 || k == n - 1) base else (base + if (k % 2 == 0) -.16f else .16f).coerceIn(.14f, .86f)
            }
            var firstPending = true
            for (k in n - 2 downTo 0) {
                val lo = points[k]; val hi = points[k + 1]
                val fraction = ((total - lo * 7).toFloat() / (7 * (hi - lo))).coerceIn(0f, 1f)
                val pTop = posList[k + 1]; val pBottom = posList[k]
                Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                    val span = (size.width - 112.dp.toPx()).coerceAtLeast(0f)
                    for (step in 1..5) {
                        val t = step / 6f
                        val blend = t * t * (3f - 2f * t)
                        val x = center.x + span * (pTop - .5f + (pBottom - pTop) * blend)
                        drawCircle(if ((1f - t) <= fraction) c.ac else c.line, 4.5.dp.toPx(), Offset(x, t * size.height))
                    }
                }
                if (k > 0) {
                    val reached = total >= lo * 7
                    val upNext = !reached && firstPending
                    if (!reached) firstPending = false
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val off = (maxWidth - 112.dp).coerceAtLeast(0.dp) * (posList[k] - .5f)
                        Column(Modifier.align(Alignment.TopCenter).absoluteOffset(x = off).width(112.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            StationBadge(lo / 60, reached, upNext)
                            Text(fa((lo / 60).toString()) + " ساعت" + if (upNext) " · ایستگاه بعدی" else "",
                                style = MaterialTheme.typography.labelMedium, color = if (reached || upNext) c.ac else c.sub,
                                textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        } else Spacer(Modifier.height(16.dp))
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
            disk(16, 1f, Color(0xFF0F4D27))
            disk(11, 1f, light)
            disk(8, 1f, Color(0xFF2E8B57))
            disk(2, .88f, Color(0xFF0B3A1D))
            disk(-3, .88f, light)
            disk(-3, .83f, Color(0xFF1E7A43))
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
        timeline.animateTo(1f, tween(6200, easing = androidx.compose.animation.core.LinearEasing))
        finish()
    }
    fun phase(from: Float, len: Float = .12f) = ((timeline.value - from) / len).coerceIn(0f, 1f)
    val target = if (next == null) 1f else ((total - current.min * 7).toFloat() / ((next.min - current.min) * 7)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(Clay.c.ac, Clay.c.acEdge, Color(0xFF0C3A1D)))).statusBarsPadding().clickable(onClick = finish)) {
        Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(24.dp, 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("کارنامهٔ هفت روز اخیر", Modifier.graphicsLayer { alpha = phase(0f, .06f) },
                color = HallMuted, style = MaterialTheme.typography.titleSmall)
            Stage(current, androidx.compose.animation.core.FastOutSlowInEasing.transform(phase(.06f, .30f)))
            Text(current.heading, Modifier.graphicsLayer {
                alpha = phase(.32f); translationY = 18.dp.toPx() * (1f - alpha)
            }, color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Text("میانگین روزانه  " + fa(time(average)) + " ساعت",
                Modifier.graphicsLayer { alpha = phase(.44f) }, color = HallMuted, style = MaterialTheme.typography.bodyLarge)
            if (next != null) {
                Row(Modifier.fillMaxWidth().graphicsLayer { alpha = phase(.56f) }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(current.icon), null, Modifier.size(34.dp))
                    Box(Modifier.weight(1f).height(12.dp).clip(CircleShape).background(Color.White.copy(alpha = .22f))) {
                        Box(Modifier.fillMaxWidth((target * phase(.62f, .2f)).coerceAtLeast(.03f)).fillMaxHeight()
                            .clip(CircleShape).background(HallGold))
                    }
                    Image(painterResource(next.icon), null, Modifier.size(34.dp).graphicsLayer {
                        val pop = phase(.78f, .1f); scaleX = .6f + .4f * pop; scaleY = scaleX
                    })
                }
                Text(goal(next, total), Modifier.graphicsLayer { alpha = phase(.7f) }, color = HallGold,
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
            } else Text(goal(next, total), color = HallGold, textAlign = TextAlign.Center)
            Text("مسیر پیش رویت رو ببین ↑", Modifier.padding(top = 10.dp).graphicsLayer { alpha = phase(.86f) },
                color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        TextButton(onClick = finish, modifier = Modifier.align(Alignment.TopEnd)) { Text("رد کردن", color = HallMuted) }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(timeline.value).height(4.dp).background(HallGold))
    }
}

@Composable
internal fun StudyClub(onOpenSignIn: () -> Unit) {
    val c = Clay.c
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    val bot by OnlineManager.botUrl.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    var club by remember(loggedIn) { mutableStateOf<Res<LeagueClub>?>(null) }
    var linkIssue by remember { mutableStateOf(false) }
    LaunchedEffect(loggedIn) { if (loggedIn) club = OnlineManager.leagueClub() }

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
            })
 {
                Text(if (!loggedIn) "ورود به حساب"
                    else if (info?.available == true) "دریافت دعوت‌نامه از ربات" else "باز کردن ربات")
            }
            if (linkIssue) Text("باز کردن تلگرام ممکن نشد.", color = c.danger)
        }
}
