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
fun ChallengesScreen(vm: MainViewModel) {
    val c = Clay.c
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!loggedIn) {
            Text("چالش‌ها", style = MaterialTheme.typography.headlineMedium, color = c.tx)
            LoginCard()
        } else ChallengeList(vm)
        Box(Modifier.height(96.dp)) // clear the floating bottom bar
    }
}

// ───────────────────────── Login ─────────────────────────

@Composable
private fun LoginCard() {
    val c = Clay.c
    var phone by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val botUrl by OnlineManager.botUrl.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    LaunchedEffect(Unit) { OnlineManager.loadBotUrl() }

    // hero
    Column(
        Modifier.fillMaxWidth().clay(24.dp, 5.dp, fill = c.tint2).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.ac), contentAlignment = Alignment.Center) {
            HapsIcon(HapsIconKind.CHALLENGE, Color.White, iconSize = 34.dp)
        }
        Text("با بقیه هم‌مسیر شو", style = MaterialTheme.typography.titleMedium, color = c.tx)
        Text(
            "در چالش‌های گروهی سحرخیزی و مطالعه شرکت کن، هر روز حاضری بزن و پیشرفتت را ببین.",
            style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center,
        )
    }
    Column(Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ورود به حساب", style = MaterialTheme.typography.titleSmall, color = c.tx)
        InputField(phone, { phone = it; error = null }, "شماره موبایل (۰۹…)", KeyboardType.Phone, ImeAction.Next)
        InputField(pass, { pass = it; error = null }, "رمز", KeyboardType.Password, ImeAction.Done, PasswordVisualTransformation())
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger) }
        ActionButton(if (busy) "در حال ورود…" else "ورود", enabled = !busy && phone.isNotBlank() && pass.isNotEmpty()) {
            busy = true
            scope.launch {
                error = OnlineManager.login(phone, pass)
                busy = false
            }
        }
        Text(
            "بقیه‌ی اپ بدون ورود هم کامل کار می‌کند؛ ورود فقط برای چالش‌هاست.",
            style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
    Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("هنوز ثبت‌نام نکرده‌ای؟", style = MaterialTheme.typography.titleSmall, color = c.tx)
        Text(
            "ثبت‌نام و تعیین رمز از طریق ربات تلگرام انجام می‌شود؛ بعد از آن با همان شماره و رمز اینجا وارد شو.",
            style = MaterialTheme.typography.bodySmall, color = c.sub,
        )
        if (botUrl.isNotBlank()) {
            Text(
                "باز کردن ربات تلگرام", style = MaterialTheme.typography.labelLarge, color = c.ac,
                modifier = Modifier.clickable { uri.openUri(botUrl) }.padding(vertical = 8.dp),
            )
        }
    }
}

// ───────────────────────── Fields ─────────────────────────

@Composable
private fun InputField(
    value: String, onChange: (String) -> Unit, hint: String, type: KeyboardType, ime: ImeAction,
    transform: VisualTransformation = VisualTransformation.None,
) {
    val c = Clay.c
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.tx, textAlign = TextAlign.Start),
        cursorBrush = SolidColor(c.ac),
        visualTransformation = transform,
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().inset(16.dp).padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.sub)
                inner()
            }
        },
    )
}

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

    // header
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("چالش‌ها", style = MaterialTheme.typography.headlineMedium, color = c.tx)
            Text(
                if (name.isBlank()) PersianDate.full(LocalDate.now()) else "سلام $name · ${PersianDate.dayMonth(LocalDate.now())}",
                style = MaterialTheme.typography.bodySmall, color = c.sub,
            )
        }
        Text(if (loading) "…" else "به‌روزرسانی", style = MaterialTheme.typography.labelMedium, color = c.ac,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { scope.launch { OnlineManager.refresh(); OnlineManager.sync() } }.padding(8.dp))
        Text("خروج", style = MaterialTheme.typography.labelMedium, color = c.sub,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { OnlineManager.logout() }.padding(8.dp))
    }
    if (offline) Banner("اینترنت در دسترس نیست؛ آخرین اطلاعات ذخیره‌شده را می‌بینی. حاضری‌ها ثبت می‌شوند و بعداً ارسال می‌شوند.", false)
    if (pending > 0) Banner("${pending.fa()} حاضری منتظر ارسال به سرور است.", true)

    // summary
    val mine = list.filter { it.joined && !it.isEnded(today) }
    val doneToday = remember(list, studyToday, version) {
        mine.count { it.myStatus == "active" && today >= it.startDay && (if (it.isCheckin) OnlineManager.checkedToday(it.id) else studyToday >= it.minMinutes) }
    }
    val activeMine = mine.count { it.myStatus == "active" && today >= it.startDay }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(mine.size.fa(), "چالش جاری من", Modifier.weight(1f))
        StatTile("${doneToday.fa()} از ${activeMine.fa()}", "انجام‌شده‌ی امروز", Modifier.weight(1f), highlight = activeMine > 0 && doneToday == activeMine)
        StatTile(list.count { !it.isEnded(today) }.fa(), "چالش باز", Modifier.weight(1f))
    }

    // filters
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Filter.values().forEach { f ->
            val on = filter == f.name
            Text(
                f.label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.tx,
                modifier = Modifier.then(if (on) Modifier.clayAccent(14.dp, 3.dp) else Modifier.clay(14.dp, 3.dp))
                    .clip(RoundedCornerShape(14.dp)).clickable { filter = f.name }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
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

    Column(
        Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // title row
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(ch.soft()), contentAlignment = Alignment.Center) {
                HapsIcon(if (ch.isCheckin) HapsIconKind.SUN else HapsIconKind.STUDY, OnPastel, iconSize = 26.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(ch.title, style = MaterialTheme.typography.titleSmall, color = c.tx)
                Text(
                    if (ch.isCheckin) "سحرخیزی · حاضری روزانه" else "مطالعه · هدف روزانه",
                    style = MaterialTheme.typography.labelMedium, color = c.sub,
                )
            }
            when {
                ended -> Chip("تمام شده", c.sub, c.tint)
                upcoming -> Chip("به‌زودی", OnPastel, ActivityCategory.PERSONAL.pastel())
                ch.joined -> Chip("عضوی", Color.White, c.ac)
                else -> Chip("جاری", c.ac, c.tint2)
            }
        }
        if (ch.description.isNotBlank()) Text(ch.description, style = MaterialTheme.typography.bodySmall, color = c.sub)

        // timeline
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(PersianDate.dayMonth(LocalDate.ofEpochDay(ch.startDay)), style = MaterialTheme.typography.labelMedium, color = c.sub)
                Box(Modifier.weight(1f))
                Text(PersianDate.dayMonth(LocalDate.ofEpochDay(ch.endDay)), style = MaterialTheme.typography.labelMedium, color = c.sub)
            }
            Bar(if (ended) 1f else elapsed.toFloat() / total, if (ended) c.sub else accent)
            Text(
                when {
                    ended -> "${total.fa()} روزه · پایان یافته"
                    upcoming -> "${(ch.startDay - today).fa()} روز تا شروع · ${total.fa()} روزه"
                    else -> "روز ${elapsed.fa()} از ${total.fa()} · ${if (left == 0) "امروز آخرین روز است" else "${left.fa()} روز مانده"}"
                },
                style = MaterialTheme.typography.labelMedium, color = c.tx,
            )
        }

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

@Composable
private fun DetailLine(label: String, value: String) {
    val c = Clay.c
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.sub, modifier = Modifier.size(width = 54.dp, height = 20.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = c.tx, modifier = Modifier.weight(1f))
    }
}
