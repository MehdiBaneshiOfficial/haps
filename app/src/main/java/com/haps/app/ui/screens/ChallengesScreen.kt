package com.haps.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.online.Challenge
import com.haps.app.online.CheckInResult
import com.haps.app.online.OnlineManager
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
import com.haps.app.ui.components.OnPastel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.components.color
import com.haps.app.ui.components.inset
import com.haps.app.ui.components.pastel
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

private enum class Filter(val label: String) { ALL("همه"), MINE("عضو شده‌ها"), ENDED("تمام‌شده") }

/** Challenges tab. The rest of the app works without an account; only this tab asks you to sign in. */
@Composable
fun ChallengesScreen(vm: MainViewModel, onOpenSignIn: () -> Unit = {}) {
    val c = Clay.c
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!loggedIn) {
            Text("چالش‌ها", style = MaterialTheme.typography.headlineMedium, color = c.tx)
            SignedOutCard(onOpenSignIn)
        } else ChallengeList(vm)
        Box(Modifier.height(96.dp)) // clear the floating bottom bar
    }
}

// ───────────────────────── Signed out ─────────────────────────

/** No form here: sign-in lives in the intro slides, which this card reopens on their last page. */
@Composable
private fun SignedOutCard(onOpenSignIn: () -> Unit) {
    val c = Clay.c
    Column(
        Modifier.fillMaxWidth().clay(24.dp, 5.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Phoenix(PhoenixMood.THINKING, Modifier.size(120.dp))
        Text("چالش‌ها به یک حساب نیاز دارند", style = MaterialTheme.typography.titleMedium, color = c.tx, textAlign = TextAlign.Center)
        Text(
            "ثبت‌نام در تلگرام انجام می‌شود و بعد با شماره و رمزت وارد می‌شوی. بقیه‌ی اپ بدون حساب هم کامل کار می‌کند.",
            style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center,
        )
        ActionButton("ورود یا ثبت‌نام", onClick = onOpenSignIn)
    }
    Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("با حساب چه می‌کنی؟", style = MaterialTheme.typography.titleSmall, color = c.tx)
        Perk(HapsIconKind.SUN, ActivityCategory.PERSONAL.pastel(), "سحرخیزی گروهی", "هر روز در بازه‌ی تعیین‌شده حاضری بزن")
        Perk(HapsIconKind.STUDY, ActivityCategory.STUDY.pastel(), "هدف مطالعه", "با تایمر هاپس به هدف روزانه برس")
        Perk(HapsIconKind.CHALLENGE, ActivityCategory.EXERCISE.pastel(), "پیگیری پیشرفت", "وضعیت هر چالش و اعضایش را ببین")
    }
}

@Composable
private fun Perk(kind: HapsIconKind, bg: Color, title: String, body: String) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
            HapsIcon(kind, OnPastel, iconSize = 24.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = c.tx)
            Text(body, style = MaterialTheme.typography.bodySmall, color = c.sub)
        }
    }
}

// ───────────────────────── Fields ─────────────────────────

@Composable
private fun ActionButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Clay.c
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.fillMaxWidth().height(48.dp)
            .then(if (enabled) Modifier.clayAccent(14.dp, 3.dp) else Modifier.clay(14.dp, 3.dp))
            .clip(shape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else c.sub, maxLines = 1)
    }
}

// ───────────────────────── List ─────────────────────────

private fun Challenge.isEnded(today: Long) = status == "closed" || today > endDay
private fun Challenge.accent(): Color = if (isCheckin) ActivityCategory.PERSONAL.color() else ActivityCategory.STUDY.color()
private fun Challenge.soft(): Color = if (isCheckin) ActivityCategory.PERSONAL.pastel() else ActivityCategory.STUDY.pastel()

@Composable
private fun ChallengeList(vm: MainViewModel) {
    val c = Clay.c
    val list by OnlineManager.challenges.collectAsStateWithLifecycle()
    val loading by OnlineManager.loading.collectAsStateWithLifecycle()
    val offline by OnlineManager.offline.collectAsStateWithLifecycle()
    val pending by OnlineManager.pending.collectAsStateWithLifecycle()
    val name by OnlineManager.userName.collectAsStateWithLifecycle()
    val entries by vm.todayEntries.collectAsStateWithLifecycle()
    val studyToday = entries.filter { it.category == ActivityCategory.STUDY }.sumOf { it.minutes }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now().toEpochDay()
    var filter by rememberSaveable { mutableStateOf(Filter.ALL.name) }
    var version by remember { mutableIntStateOf(0) }   // bumped after a check-in so the summary recounts

    LaunchedEffect(Unit) { OnlineManager.refresh(); OnlineManager.sync() }

    val mine = list.filter { it.joined && !it.isEnded(today) }
    val doneToday = remember(list, studyToday, version) {
        mine.count { it.myStatus == "active" && today >= it.startDay && (if (it.isCheckin) OnlineManager.checkedToday(it.id) else studyToday >= it.minMinutes) }
    }
    val activeMine = mine.count { it.myStatus == "active" && today >= it.startDay }
    val openCount = list.count { !it.isEnded(today) }

    Hero(
        name = name, loading = loading, done = doneToday, active = activeMine, mine = mine.size, open = openCount,
        onRefresh = { scope.launch { OnlineManager.refresh(); OnlineManager.sync() } },
        onLogout = { OnlineManager.logout() },
    )
    if (offline) Banner("اینترنت در دسترس نیست؛ آخرین اطلاعات ذخیره‌شده را می‌بینی. حاضری‌ها ثبت می‌شوند و بعداً ارسال می‌شوند.", false)
    if (pending > 0) Banner("${pending.fa()} حاضری منتظر ارسال به سرور است.", true)
    CloudLine()

    // filters: one segmented pill
    Row(Modifier.fillMaxWidth().clay(18.dp, 4.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Filter.values().forEach { f ->
            val on = filter == f.name
            val count = when (f) { Filter.ALL -> list.size; Filter.MINE -> list.count { it.joined }; Filter.ENDED -> list.count { it.isEnded(today) } }
            Row(
                Modifier.weight(1f).height(40.dp).then(if (on) Modifier.clayAccent(13.dp, 3.dp) else Modifier)
                    .clip(RoundedCornerShape(13.dp)).clickable { filter = f.name },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(f.label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub, maxLines = 1)
                if (count > 0) Text(
                    " ${count.fa()}", style = MaterialTheme.typography.labelSmall, color = if (on) Color.White.copy(alpha = 0.8f) else c.sub,
                )
            }
        }
    }

    val shown = list.filter {
        when (Filter.valueOf(filter)) {
            Filter.ALL -> true
            Filter.MINE -> it.joined
            Filter.ENDED -> it.isEnded(today)
        }
    }.sortedWith(compareBy({ it.isEnded(today) }, { !it.joined }, { -it.startDay }))

    if (shown.isEmpty()) {
        EmptyState(
            if (loading) "در حال دریافت…" else when (Filter.valueOf(filter)) {
                Filter.ALL -> "فعلاً چالشی فعال نیست."
                Filter.MINE -> "هنوز عضو هیچ چالشی نشده‌ای. از «همه» یکی را انتخاب کن."
                Filter.ENDED -> "چالش تمام‌شده‌ای وجود ندارد."
            },
        )
    }
    shown.forEach { ch -> ChallengeCard(ch, studyToday, today) { version++ } }
}

@Composable
private fun Banner(text: String, info: Boolean) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (info) c.tint2 else c.tint).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (info) c.ac else c.danger))
        Text(text, style = MaterialTheme.typography.bodySmall, color = c.tx, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val c = Clay.c
    Column(
        modifier.clay(18.dp, 4.dp, fill = if (highlight) c.tint2 else null).padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = if (highlight) c.ac else c.tx, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.sub, textAlign = TextAlign.Center)
    }
}

@Composable
private fun EmptyState(text: String) {
    val c = Clay.c
    Column(
        Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(c.tint), contentAlignment = Alignment.Center) {
            HapsIcon(HapsIconKind.CHALLENGE, c.sub, iconSize = 34.dp)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center)
    }
}

// ───────────────────────── Card ─────────────────────────

@Composable
private fun Chip(text: String, fg: Color, bg: Color) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun Bar(fraction: Float, color: Color, height: androidx.compose.ui.unit.Dp = 10.dp) {
    val c = Clay.c
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "bar")
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(c.tint)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).height(height).clip(RoundedCornerShape(height / 2)).background(color))
    }
}

private fun penaltyText(ch: Challenge): String {
    val unit = if (ch.period == "weekly") "هفته" else "روز"
    return when {
        ch.penalty == "none" || ch.maxMisses <= 0 -> "کوتاهی جریمه‌ای ندارد؛ فقط برای خودت ثبت می‌شود."
        ch.penalty == "remove" -> "اگر ${ch.maxMisses.fa()} بار در یک $unit کوتاهی کنی، از چالش حذف می‌شوی."
        else -> "اگر ${ch.maxMisses.fa()} بار در یک $unit کوتاهی کنی، تا پایان همان $unit از چالش کنار گذاشته می‌شوی."
    }
}

@Composable
private fun ChallengeCard(ch: Challenge, studyToday: Int, today: Long, onChanged: () -> Unit) {
    val c = Clay.c
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(ch.id) { mutableStateOf(false) }
    var doneToday by remember(ch.id) { mutableStateOf(OnlineManager.checkedToday(ch.id)) }
    var nowMin by remember { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); LocalTime.now().let { nowMin = it.hour * 60 + it.minute } } }
    fun say(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    val ended = ch.isEnded(today)
    val upcoming = !ended && today < ch.startDay
    val total = (ch.endDay - ch.startDay + 1).toInt().coerceAtLeast(1)
    val elapsed = (today - ch.startDay + 1).toInt().coerceIn(0, total)
    val left = (ch.endDay - today).toInt().coerceAtLeast(0)
    val accent = ch.accent()

    Column(Modifier.fillMaxWidth().clay(24.dp, 5.dp).clip(RoundedCornerShape(24.dp)).animateContentSize()) {
        CardHeader(ch, ended, upcoming, total, elapsed, left, today)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ch.description.isNotBlank()) Text(ch.description, style = MaterialTheme.typography.bodySmall, color = c.sub)
        DayTrack(total, elapsed, ended, upcoming, if (ended) c.sub else accent)

        // today block
        when {
            ended -> {}
            !ch.joined -> {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tint).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(ch.rule().substringBefore(" · "), style = MaterialTheme.typography.bodyMedium, color = c.tx, modifier = Modifier.weight(1f))
                    Text("${ch.members.fa()} نفر", style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
                ActionButton(if (busy) "…" else "عضویت در چالش", enabled = !busy) {
                    busy = true
                    scope.launch { OnlineManager.setMembership(ch.id, true)?.let { say(it) }; busy = false }
                }
            }
            ch.myStatus == "suspended" -> {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tint).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("فعلاً از این چالش کنار گذاشته شده‌ای", style = MaterialTheme.typography.labelLarge, color = c.danger)
                    Text(penaltyText(ch), style = MaterialTheme.typography.bodySmall, color = c.sub)
                }
            }
            ch.isCheckin -> {
                val (from, to) = ch.windowMinutes()
                val inWindow = nowMin in from..to
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (doneToday) c.tint2 else c.tint).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        when { doneToday -> "حاضری امروز ثبت شد"; upcoming -> "هنوز شروع نشده"; else -> "حاضری امروز" },
                        style = MaterialTheme.typography.labelLarge, color = if (doneToday) c.ac else c.tx,
                    )
                    Text(
                        "بازه: ${formatMinutes(from)} تا ${formatMinutes(to)}" + when {
                            doneToday || upcoming -> ""
                            inWindow -> " · الان داخل بازه‌ای"
                            nowMin < from -> " · ${formatMinutes(from)} شروع می‌شود"
                            else -> " · بازه‌ی امروز تمام شده"
                        },
                        style = MaterialTheme.typography.bodySmall, color = c.sub,
                    )
                }
                ActionButton(
                    when { doneToday -> "امروز ثبت شد ✓"; upcoming -> "هنوز شروع نشده"; else -> "ثبت حاضری" },
                    enabled = !upcoming && !doneToday,
                ) {
                    when (OnlineManager.checkIn(ch)) {
                        CheckInResult.RECORDED -> { doneToday = true; onChanged(); say("حاضری ثبت شد") }
                        CheckInResult.OUTSIDE_WINDOW -> say("الان خارج از بازه‌ی حاضری است")
                        CheckInResult.ALREADY_DONE -> { doneToday = true; onChanged(); say("امروز قبلاً ثبت کرده‌ای") }
                        CheckInResult.NOT_ACTIVE -> say("این چالش الان فعال نیست")
                        CheckInResult.NOT_MEMBER -> say("ابتدا عضو شو")
                    }
                }
            }
            else -> {
                val frac = if (ch.minMinutes > 0) (studyToday.toFloat() / ch.minMinutes).coerceIn(0f, 1f) else 0f
                val ringF by animateFloatAsState(frac, label = "ring")
                val met = frac >= 1f
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (met) c.tint2 else c.tint).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
                        Ring(ringF, Modifier.fillMaxSize(), stroke = 8.dp, color = if (met) c.ac else accent, track = c.bg)
                        Text("${(frac * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelLarge, color = c.tx)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (met) "هدف امروز کامل شد" else "مطالعه‌ی امروز", style = MaterialTheme.typography.labelLarge, color = if (met) c.ac else c.tx)
                        Text(
                            "${(studyToday / 60).fa()} ساعت و ${(studyToday % 60).fa()} دقیقه از ${(ch.minMinutes / 60).fa()} ساعت" +
                                if (ch.minMinutes % 60 != 0) " و ${(ch.minMinutes % 60).fa()} دقیقه" else "",
                            style = MaterialTheme.typography.bodySmall, color = c.sub,
                        )
                        if (!met && studyToday > 0) Text(
                            "${((ch.minMinutes - studyToday)).fa()} دقیقه تا هدف", style = MaterialTheme.typography.labelMedium, color = c.tx,
                        )
                    }
                }
                Text("فقط مطالعه‌ای که با تایمر خود اپ ثبت می‌کنی حساب می‌شود.", style = MaterialTheme.typography.bodySmall, color = c.sub)
            }
        }

        // footer: members + details toggle
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${ch.members.fa()} نفر عضو", style = MaterialTheme.typography.labelMedium, color = c.sub)
            Box(Modifier.weight(1f))
            Text(
                if (expanded) "بستن جزئیات" else "قوانین و جزئیات", style = MaterialTheme.typography.labelMedium, color = c.ac,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { expanded = !expanded }.padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().inset(14.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailLine("قانون", ch.rule().substringBefore(" · "))
                DetailLine("بازه", "${PersianDate.dayMonth(LocalDate.ofEpochDay(ch.startDay))} تا ${PersianDate.dayMonth(LocalDate.ofEpochDay(ch.endDay))} (${total.fa()} روز)")
                DetailLine("ارزیابی", if (ch.period == "weekly") "هفتگی" else "روزانه")
                DetailLine("کوتاهی", penaltyText(ch))
                if (ch.joined && !ended) {
                    Text(
                        if (confirmLeave) "مطمئنی؟ دوباره بزن تا خارج شوی" else "خروج از چالش",
                        style = MaterialTheme.typography.labelMedium, color = if (confirmLeave) c.danger else c.sub,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                            if (!confirmLeave) confirmLeave = true
                            else scope.launch { OnlineManager.setMembership(ch.id, false)?.let { say(it) }; confirmLeave = false }
                        }.padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val c = Clay.c
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.sub, modifier = Modifier.size(width = 54.dp, height = 20.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = c.tx, modifier = Modifier.weight(1f))
    }
}

// ───────────────────────── New look ─────────────────────────

/** Brand-colored top card: greeting, today's progress ring across my challenges, quick counts. */
@Composable
private fun Hero(
    name: String, loading: Boolean, done: Int, active: Int, mine: Int, open: Int,
    onRefresh: () -> Unit, onLogout: () -> Unit,
) {
    val c = Clay.c
    val frac = if (active == 0) 0f else done.toFloat() / active
    val ringF by animateFloatAsState(frac, label = "hero")
    val white = Color.White
    Column(
        Modifier.fillMaxWidth().clay(26.dp, 5.dp, fill = c.ac, lip = c.acEdge).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(c.ac, c.acEdge))).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("چالش‌ها", style = MaterialTheme.typography.headlineMedium, color = white)
                Text(
                    if (name.isBlank()) PersianDate.full(LocalDate.now()) else "سلام $name · ${PersianDate.dayMonth(LocalDate.now())}",
                    style = MaterialTheme.typography.bodySmall, color = white.copy(alpha = 0.85f),
                )
            }
            GlassPill(if (loading) "…" else "به‌روزرسانی", onRefresh)
            GlassPill("خروج", onLogout)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Ring(ringF, Modifier.fillMaxSize(), stroke = 10.dp, color = white, track = white.copy(alpha = 0.22f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (active == 0) "—" else "${done.fa()}/${active.fa()}", style = MaterialTheme.typography.titleLarge, color = white)
                    Text("امروز", style = MaterialTheme.typography.labelSmall, color = white.copy(alpha = 0.8f))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when {
                        active == 0 && mine == 0 -> "هنوز به چالشی نپیوسته‌ای"
                        active == 0 -> "چالش‌هایت به‌زودی شروع می‌شوند"
                        done == active -> "همه‌ی چالش‌های امروز انجام شد!"
                        done == 0 -> "امروز هنوز شروع نکرده‌ای"
                        else -> "${(active - done).fa()} چالش دیگر برای امروز"
                    },
                    style = MaterialTheme.typography.titleSmall, color = white,
                )
                Text(
                    if (active > 0 && done == active) "ققنوس بهت افتخار می‌کند." else "هر روز یک قدم؛ زنجیره را نشکن.",
                    style = MaterialTheme.typography.bodySmall, color = white.copy(alpha = 0.85f),
                )
            }
            Phoenix(
                if (active > 0 && done == active) PhoenixMood.HAPPY else if (active == 0) PhoenixMood.THINKING else PhoenixMood.FOCUSED,
                Modifier.size(64.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassStat("${mine.fa()}", "چالش من", Modifier.weight(1f))
            GlassStat("${open.fa()}", "چالش باز", Modifier.weight(1f))
            GlassStat(if (active == 0) "—" else "${(frac * 100).toInt().fa()}٪", "پیشرفت امروز", Modifier.weight(1f))
        }
    }
}

@Composable
private fun GlassPill(text: String, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun GlassStat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.16f)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
    }
}

/** Colored band on top of each challenge: icon, title, status and a big countdown. */
@Composable
private fun CardHeader(ch: Challenge, ended: Boolean, upcoming: Boolean, total: Int, elapsed: Int, left: Int, today: Long) {
    val c = Clay.c
    val accent = ch.accent()
    val top = if (ended) c.tint else ch.soft()
    val bottom = if (ended) c.tint else accent.copy(alpha = 0.55f)
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(top, bottom))).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                HapsIcon(if (ch.isCheckin) HapsIconKind.SUN else HapsIconKind.STUDY, if (ended) c.sub else accent, iconSize = 28.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ch.title, style = MaterialTheme.typography.titleMedium, color = if (ended) c.tx else OnPastel, maxLines = 2)
                Text(
                    if (ch.isCheckin) "سحرخیزی · حاضری روزانه" else "مطالعه · هدف روزانه",
                    style = MaterialTheme.typography.labelMedium, color = if (ended) c.sub else OnPastel.copy(alpha = 0.7f),
                )
            }
            when {
                ended -> Chip("تمام شده", c.sub, c.bg)
                upcoming -> Chip("به‌زودی", OnPastel, Color.White.copy(alpha = 0.85f))
                ch.joined -> Chip("عضوی ✓", Color.White, OnPastel)
                else -> Chip("در جریان", OnPastel, Color.White.copy(alpha = 0.85f))
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val big = when { ended -> total; upcoming -> (ch.startDay - today).toInt(); else -> left }
            Text(big.fa(), style = MaterialTheme.typography.displaySmall, color = if (ended) c.tx else OnPastel)
            Text(
                when { ended -> "روز طول کشید"; upcoming -> "روز تا شروع"; left == 0 -> "امروز روز آخر است"; else -> "روز مانده" },
                style = MaterialTheme.typography.labelLarge, color = if (ended) c.sub else OnPastel.copy(alpha = 0.75f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Box(Modifier.weight(1f))
            MemberStack(ch.members, if (ended) c.sub else accent)
        }
    }
}

/** A few overlapping circles + the member count. */
@Composable
private fun MemberStack(count: Int, accent: Color) {
    val tones = listOf(accent, ActivityCategory.EXERCISE.color(), ActivityCategory.WORK.color())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width((18 + 14 * (minOf(count, 3) - 1).coerceAtLeast(0)).dp).height(26.dp)) {
            repeat(minOf(count, 3)) { i ->
                Box(
                    Modifier.offset(x = (i * 14).dp).size(26.dp).clip(CircleShape).background(Color.White)
                        .padding(2.dp).clip(CircleShape).background(tones[i % tones.size]),
                )
            }
        }
        Text(
            " ${count.fa()} نفر", style = MaterialTheme.typography.labelMedium, color = OnPastel,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** One pill per day of the challenge (bar for long ones): past filled, today dark, future empty. */
@Composable
private fun DayTrack(total: Int, elapsed: Int, ended: Boolean, upcoming: Boolean, color: Color) {
    val c = Clay.c
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (total <= 45) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(total) { i ->
                    val state = when {
                        ended -> 0
                        upcoming -> 2
                        i < elapsed - 1 -> 0
                        i == elapsed - 1 -> 1
                        else -> 2
                    }
                    Box(
                        Modifier.weight(1f).height(if (state == 1) 12.dp else 8.dp).clip(RoundedCornerShape(4.dp))
                            .background(when (state) { 0 -> color; 1 -> c.tx; else -> c.tint }),
                    )
                }
            }
        } else Bar(if (ended) 1f else elapsed.toFloat() / total, color)
        Text(
            when {
                ended -> "${total.fa()} روزه · پایان یافته"
                upcoming -> "${total.fa()} روزه · هنوز شروع نشده"
                else -> "روز ${elapsed.fa()} از ${total.fa()}"
            },
            style = MaterialTheme.typography.labelMedium, color = c.sub,
        )
    }
}

/** One line under the account hero: where the cloud backup stands, with a manual "sync now". */
@Composable
private fun CloudLine() {
    val c = Clay.c
    val st by com.haps.app.online.CloudSync.state.collectAsStateWithLifecycle()
    val last by com.haps.app.online.CloudSync.lastSyncMs.collectAsStateWithLifecycle()
    val err by com.haps.app.online.CloudSync.lastError.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val text = when (st) {
        com.haps.app.online.CloudState.SYNCING -> "☁ در حال همگام‌سازی…"
        com.haps.app.online.CloudState.OFFLINE -> "☁ بدون اینترنت؛ تغییرات بعداً روی حسابت ذخیره می‌شن"
        com.haps.app.online.CloudState.ERROR -> "☁ همگام‌سازی نشد؛ دوباره امتحان می‌کنم" + (err?.let { " ($it)" } ?: "")
        else -> if (last > 0) {
            val mins = ((System.currentTimeMillis() - last) / 60_000).toInt()
            "☁ اطلاعاتت روی حسابت ذخیره شده · " + when {
                mins < 1 -> "همین الان"; mins < 60 -> "${mins.fa()} دقیقه پیش"; mins < 1440 -> "${(mins / 60).fa()} ساعت پیش"
                else -> "${(mins / 1440).fa()} روز پیش"
            }
        } else "☁ هنوز همگام‌سازی نشده"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = if (st == com.haps.app.online.CloudState.ERROR) c.danger else c.sub)
        if (st != com.haps.app.online.CloudState.SYNCING) Text(
            "همگام‌سازی", style = MaterialTheme.typography.labelLarge, color = c.ac,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { scope.launch { com.haps.app.online.CloudSync.syncNow() } }.padding(8.dp),
        )
    }
}
