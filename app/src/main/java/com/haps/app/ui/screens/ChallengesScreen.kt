package com.haps.app.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.components.inset
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import kotlinx.coroutines.launch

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
        Text("چالش‌ها", style = MaterialTheme.typography.headlineMedium, color = c.tx)
        if (!loggedIn) LoginCard() else ChallengeList(vm)
        Box(Modifier.height(8.dp))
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

    Column(Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("برای شرکت در چالش‌ها وارد شو", style = MaterialTheme.typography.titleSmall, color = c.tx)
        Text(
            "بقیه‌ی اپ بدون ورود هم کامل کار می‌کند؛ ورود فقط برای چالش‌هاست.",
            style = MaterialTheme.typography.bodySmall, color = c.sub,
        )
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
        if (botUrl.isNotBlank()) {
            Text(
                "هنوز ثبت‌نام نکرده‌ای؟ از ربات تلگرام ثبت‌نام کن",
                style = MaterialTheme.typography.labelLarge, color = c.ac, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { uri.openUri(botUrl) }.padding(vertical = 6.dp),
            )
        } else {
            Text(
                "ثبت‌نام و تعیین رمز از طریق ربات تلگرام انجام می‌شود.",
                style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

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

    LaunchedEffect(Unit) { OnlineManager.refresh(); OnlineManager.sync() }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (name.isBlank()) "وارد شده‌ای" else "سلام $name", style = MaterialTheme.typography.titleSmall, color = c.tx, modifier = Modifier.weight(1f))
        Text("به‌روزرسانی", style = MaterialTheme.typography.labelMedium, color = c.ac,
            modifier = Modifier.clickable { scope.launch { OnlineManager.refresh(); OnlineManager.sync() } }.padding(6.dp))
        Text("خروج", style = MaterialTheme.typography.labelMedium, color = c.sub,
            modifier = Modifier.clickable { OnlineManager.logout() }.padding(6.dp))
    }
    if (offline) Banner("اینترنت در دسترس نیست؛ آخرین اطلاعات ذخیره‌شده را می‌بینی. حاضری‌ها ثبت می‌شوند و بعداً ارسال می‌شوند.")
    if (pending > 0) Banner("${pending.fa()} حاضری منتظر ارسال به سرور است.")

    if (list.isEmpty()) {
        Text(
            if (loading) "در حال دریافت…" else "فعلاً چالشی فعال نیست.",
            style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
    list.forEach { ch -> ChallengeCard(ch, studyToday) }
}

@Composable
private fun Banner(text: String) {
    val c = Clay.c
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = c.tx,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tint2).padding(12.dp),
    )
}

@Composable
private fun ChallengeCard(ch: Challenge, studyToday: Int) {
    val c = Clay.c
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var doneToday by remember(ch.id) { mutableStateOf(OnlineManager.checkedToday(ch.id)) }
    fun say(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()
    val today = java.time.LocalDate.now().toEpochDay()

    Column(Modifier.fillMaxWidth().clay(20.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ch.title, style = MaterialTheme.typography.titleSmall, color = c.tx, modifier = Modifier.weight(1f))
            Text(
                if (ch.isCheckin) "حاضری" else "مطالعه", style = MaterialTheme.typography.labelSmall, color = c.ac,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.tint2).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        if (ch.description.isNotBlank()) Text(ch.description, style = MaterialTheme.typography.bodySmall, color = c.sub)
        Text(ch.rule(), style = MaterialTheme.typography.bodyMedium, color = c.tx)
        Text("${ch.dates()} · ${ch.members.fa()} نفر", style = MaterialTheme.typography.labelMedium, color = c.sub)

        when {
            ch.status == "closed" || today > ch.endDay -> Text("این چالش تمام شده.", style = MaterialTheme.typography.labelLarge, color = c.sub)

            !ch.joined -> ActionButton(if (busy) "…" else "عضویت در چالش", enabled = !busy) {
                busy = true
                scope.launch { OnlineManager.setMembership(ch.id, true)?.let { say(it) }; busy = false }
            }

            ch.myStatus == "suspended" -> Text("فعلاً از این چالش حذف شده‌ای.", style = MaterialTheme.typography.labelLarge, color = c.danger)

            else -> {
                if (ch.isCheckin) {
                    val started = today >= ch.startDay
                    ActionButton(
                        when { doneToday -> "امروز ثبت شد ✓"; !started -> "هنوز شروع نشده"; else -> "ثبت حاضری" },
                        enabled = started && !doneToday,
                    ) {
                        when (OnlineManager.checkIn(ch)) {
                            CheckInResult.RECORDED -> { doneToday = true; say("حاضری ثبت شد") }
                            CheckInResult.OUTSIDE_WINDOW -> say("الان خارج از بازه‌ی حاضری است")
                            CheckInResult.ALREADY_DONE -> { doneToday = true; say("امروز قبلاً ثبت کرده‌ای") }
                            CheckInResult.NOT_ACTIVE -> say("این چالش الان فعال نیست")
                            CheckInResult.NOT_MEMBER -> say("ابتدا عضو شو")
                        }
                    }
                } else {
                    val frac = if (ch.minMinutes > 0) (studyToday.toFloat() / ch.minMinutes).coerceIn(0f, 1f) else 0f
                    Text(
                        "امروز: ${(studyToday / 60).fa()} ساعت و ${(studyToday % 60).fa()} دقیقه از ${(ch.minMinutes / 60).fa()} ساعت",
                        style = MaterialTheme.typography.labelLarge, color = c.tx,
                    )
                    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.tint)) {
                        if (frac > 0f) Box(Modifier.weight(frac).height(12.dp).background(c.ac))
                        if (frac < 1f) Box(Modifier.weight(1f - frac).height(12.dp))
                    }
                    Text("فقط مطالعه‌ای که با تایمر خود اپ ثبت می‌کنی حساب می‌شود.", style = MaterialTheme.typography.bodySmall, color = c.sub)
                }
                Text(
                    if (confirmLeave) "مطمئنی؟ دوباره بزن تا خارج شوی" else "خروج از چالش",
                    style = MaterialTheme.typography.labelMedium, color = if (confirmLeave) c.danger else c.sub,
                    modifier = Modifier.clickable {
                        if (!confirmLeave) confirmLeave = true
                        else scope.launch { OnlineManager.setMembership(ch.id, false)?.let { say(it) }; confirmLeave = false }
                    }.padding(vertical = 4.dp),
                )
            }
        }
    }
}
