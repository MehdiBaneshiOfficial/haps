package com.haps.app.guard

import android.app.AppOpsManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.HapsTheme
import com.haps.app.ui.theme.isDark
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.delay

/** تنظیمات نگهبان. extra «section»: guard، mentor، study، routines، sleep، sites، permissions */
class GuardActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val section = intent.getStringExtra("section")
        setContent {
            val mode by vm.themeMode.collectAsStateWithLifecycle()
            val palette by vm.palette.collectAsStateWithLifecycle()
            HapsTheme(darkTheme = isDark(mode), theme = palette) { GuardScreen(this, section) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

private fun usageOk(c: Context): Boolean {
    @Suppress("DEPRECATION")
    val mode = c.getSystemService(AppOpsManager::class.java)
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

private fun a11yOk(c: Context): Boolean =
    Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains(c.packageName)

private fun batteryOk(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuardScreen(ctx: Context, section: String?) {
    val c = Clay.c
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    val prefs = remember { ctx.getSharedPreferences("guard", Context.MODE_PRIVATE) }

    // وضعیت‌ها؛ با برگشتن از تنظیمات سیستم دوباره خوانده می‌شوند
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val usage = remember(tick) { usageOk(ctx) }
    val overlay = remember(tick) { Settings.canDrawOverlays(ctx) }
    val a11y = remember(tick) { a11yOk(ctx) }
    val battery = remember(tick) { batteryOk(ctx) }
    var on by remember(tick) { mutableStateOf(prefs.getBoolean("on", false)) }
    var sleepText by remember(tick) { mutableStateOf(Sleep.tonight(ctx)?.let { "خاموشی امشب: ${Sleep.text(it)}" } ?: "برنامه‌ی خواب خاموش است") }
    var routines by remember(tick) { mutableStateOf(Routines.all(ctx)) }
    var sites by remember(tick) { mutableStateOf(SiteBlockService.custom(ctx).toList().sorted()) }
    var goal by remember(tick) { mutableStateOf(Brain.goal(ctx)) }

    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var report by remember { mutableStateOf(false) }
    var goalDialog by remember { mutableStateOf(false) }
    var siteDialog by remember { mutableStateOf(false) }
    var routineDialog by remember { mutableStateOf(false) }

    fun pick(title: String, h: Int, m: Int, done: (Int) -> Unit) =
        TimePickerDialog(ctx, { _, hh, mm -> done(hh * 60 + mm) }, h, m, true).apply { setTitle(title) }.show()

    val scroll = rememberScrollState()
    val offsets = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(section, offsets[section]) {
        if (section != null) offsets[section]?.let { scroll.animateScrollTo((it - 24).coerceAtLeast(0)) }
    }
    val allOk = usage && overlay

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Column(
            Modifier.weight(1f).verticalScroll(scroll).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                Text("نگهبان تمرکز", style = MaterialTheme.typography.headlineSmall, color = c.tx)
                Text("آرام و بی‌سروصدا مراقب تمرکزت است", style = MaterialTheme.typography.bodyMedium, color = c.sub)
            }

            @Composable
            fun Card(key: String, icon: String, title: String, status: String?, ok: Boolean?, body: @Composable () -> Unit) {
                val hl = section == key
                Column(
                    Modifier.fillMaxWidth()
                        .onGloballyPositioned { offsets[key] = it.positionInParent().y.toInt() }
                        .clay(22.dp, 4.dp)
                        .then(if (hl) Modifier.border(BorderStroke(2.dp, c.gold), RoundedCornerShape(22.dp)) else Modifier)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(c.tint2), contentAlignment = Alignment.Center) {
                            Text(icon, fontSize = 20.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(title, style = MaterialTheme.typography.titleMedium, color = c.tx, modifier = Modifier.weight(1f))
                        if (status != null) Pill(status, ok)
                    }
                    body()
                }
            }

            Card("guard", "🛡️", "نگهبان", if (on) "روشن" else "خاموش", on) {
                Text(
                    if (on) "نگهبان در پس‌زمینه کار می‌کند." else if (allOk) "همه‌چیز آماده است؛ فقط روشنش کن." else "اول مجوزهای پایین را بده، بعد روشنش کن.",
                    style = MaterialTheme.typography.bodyMedium, color = c.sub,
                )
                if (!on) PrimaryButton("روشن کردن نگهبان") {
                    if (usageOk(ctx) && Settings.canDrawOverlays(ctx)) {
                        ctx.startForegroundService(Intent(ctx, GuardService::class.java))
                        prefs.edit().putBoolean("on", true).apply()
                        on = true; toast("نگهبان روشن شد")
                    } else toast("اول هر دو مجوز را بده")
                } else SoftButton("خاموش کردن") {
                    confirm = "واقعاً می‌خواهی نگهبانت را خاموش کنی؟" to {
                        ctx.stopService(Intent(ctx, GuardService::class.java))
                        prefs.edit().putBoolean("on", false).apply(); on = false
                    }
                }
            }

            Card("permissions", "🔑", "مجوزها", "${listOf(usage, overlay, a11y, battery).count { it }.toString().toPersianDigits()} از ۴", usage && overlay) {
                Text("دو مجوز اول برای کار نگهبان لازم‌اند؛ دو تای بعدی اختیاری ولی مفیدند.", style = MaterialTheme.typography.bodyMedium, color = c.sub)
                PermRow("۱", "آمار مصرف اپ‌ها", "تا بفهمد کدام اپ باز است", usage) { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                PermRow("۲", "نمایش روی اپ‌ها", "برای پنجره‌ی دروازه و تایمر", overlay) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                }
                PermRow("۳", "مسدودکننده‌ی سایت‌ها", "در دسترس‌پذیری روشنش کن", a11y) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                PermRow("۴", "بدون محدودیت باتری", "تا سیستم نگهبان را نبندد", battery) { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }

            Card("mentor", "🔥", "استاد هاپس", null, null) {
                Text(if (goal.isBlank()) "مهم‌ترین کار امروز هنوز مشخص نشده." else "مهم‌ترین کار امروز: $goal", style = MaterialTheme.typography.bodyLarge, color = c.tx)
                PrimaryButton("صفحه‌ی استاد هاپس") { ctx.startActivity(Intent(ctx, MentorActivity::class.java)) }
            }

            Card("study", "📚", "حالت مطالعه", null, null) {
                Text("ساعت، ماشین‌حساب و بقیه‌ی اپ‌ها بسته می‌شوند تا فقط درس بماند.", style = MaterialTheme.typography.bodyMedium, color = c.sub)
                PrimaryButton("ورود به حالت مطالعه") { ctx.startActivity(Intent(ctx, StudyActivity::class.java)) }
            }

            Card("routines", "🗓️", "روتین‌ها", if (routines.isEmpty()) null else routines.size.toString().toPersianDigits(), true) {
                if (routines.isEmpty()) Text("هنوز روتینی نساخته‌ای.", style = MaterialTheme.typography.bodyMedium, color = c.sub)
                routines.forEach {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tint).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.name, style = MaterialTheme.typography.titleSmall, color = c.tx)
                            Text("${Sleep.text(it.start)} · ${it.length} دقیقه".toPersianDigits(), style = MaterialTheme.typography.labelMedium, color = c.sub)
                        }
                        Text("🔥 ${Routines.streak(ctx, it.name)}".toPersianDigits(), style = MaterialTheme.typography.labelLarge, color = c.gold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { PrimaryButton("افزودن روتین") { routineDialog = true } }
                    if (routines.isNotEmpty()) Box(Modifier.weight(1f)) { SoftButton("پاک کردن همه") { Routines.clear(ctx); routines = emptyList() } }
                }
            }

            Card("sleep", "🌙", "خواب", if (sleepText.startsWith("خاموشی")) "فعال" else "خاموش", sleepText.startsWith("خاموشی")) {
                Text(sleepText.toPersianDigits(), style = MaterialTheme.typography.bodyLarge, color = c.tx)
                Text(
                    if (Sleep.tonight(ctx) != null) "هدف: ${Sleep.text(Sleep.goal(ctx))}. ${Sleep.why(ctx)}".toPersianDigits()
                    else "بعد از ۴ شب خوابِ ثبت‌شده، خودم تنظیمش می‌کنم (مگر اینکه خاموشش کرده باشی).",
                    style = MaterialTheme.typography.labelMedium, color = c.sub,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        PrimaryButton("تنظیم خواب") {
                            pick("الان چه ساعتی می‌خوابی؟", 2, 30) { now ->
                                pick("هدفت چه ساعتی است؟", 22, 0) { goalMin ->
                                    Sleep.set(ctx, now, goalMin)
                                    sleepText = Sleep.tonight(ctx)?.let { "خاموشی امشب: ${Sleep.text(it)}" } ?: "برنامه‌ی خواب خاموش است"
                                    toast("یادت نرود نگهبان روشن باشد")
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) { SoftButton("خاموش کردن") { Sleep.off(ctx); sleepText = "برنامه‌ی خواب خاموش است" } }
                }
            }

            Card("sites", "🚫", "سایت‌های ممنوعه", if (sites.isEmpty()) null else sites.size.toString().toPersianDigits(), true) {
                Text("سایت‌های مستهجن همیشه بسته‌اند. فهرست شخصی خودت هم اینجاست.", style = MaterialTheme.typography.bodyMedium, color = c.sub)
                if (sites.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sites.forEach { Pill(it, null) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { PrimaryButton("افزودن سایت") { siteDialog = true } }
                    if (sites.isNotEmpty()) Box(Modifier.weight(1f)) {
                        SoftButton("پاک کردن فهرست") {
                            confirm = "فهرست شخصی پاک شود؟ (سایت‌های مستهجن همیشه بسته‌اند)" to {
                                prefs.edit().remove("sites").apply(); sites = emptyList()
                            }
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.tint).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("نکته‌های پیشرفته", style = MaterialTheme.typography.titleSmall, color = c.tx)
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("لایه‌ی محکم‌تر برای همه‌ی مرورگرها: تنظیمات ← Private DNS ← family.cloudflare-dns.com", style = MaterialTheme.typography.bodyMedium, color = c.sub)
                        Text("سیاه‌وسفید (اختیاری)، یک بار با کامپیوتر:\nadb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS", style = MaterialTheme.typography.labelMedium, color = c.sub)
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(8.dp))
        }
    }

    confirm?.let { (msg, action) ->
        var left by remember { mutableIntStateOf(30) }
        LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- } }
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = c.bg,
            text = { Text(msg, color = c.tx, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(enabled = left == 0, onClick = { action(); confirm = null }) {
                    Text(if (left > 0) "بله (${left.toString().toPersianDigits()})" else "بله", color = if (left == 0) c.danger else c.sub)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("نه، بماند", color = c.ac) } },
        )
    }
    if (report) AlertDialog(
        onDismissRequest = { report = false }, containerColor = c.bg,
        title = { Text("کارنامه‌ی استاد هاپس", color = c.tx) },
        text = { Text(Mentor.report(ctx), color = c.tx, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { report = false }) { Text("باشه", color = c.ac) } },
    )
    if (goalDialog) {
        var t by remember { mutableStateOf(goal) }
        AlertDialog(
            onDismissRequest = { goalDialog = false }, containerColor = c.bg,
            title = { Text("اگر امروز فقط یک کار بکنی؟", color = c.tx) },
            text = { OutlinedTextField(t, { t = it }, placeholder = { Text("فقط یک کار") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { Brain.setGoal(ctx, t); goal = Brain.goal(ctx); goalDialog = false }) { Text("قبول", color = c.ac) } },
            dismissButton = { TextButton(onClick = { goalDialog = false }) { Text("بی‌خیال", color = c.sub) } },
        )
    }
    if (siteDialog) {
        var t by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { siteDialog = false }, containerColor = c.bg,
            title = { Text("آدرس سایت", color = c.tx) },
            text = { OutlinedTextField(t, { t = it }, placeholder = { Text("example.com") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    SiteBlockService.add(ctx, t); sites = SiteBlockService.custom(ctx).toList().sorted(); siteDialog = false
                }) { Text("ببند", color = c.ac) }
            },
            dismissButton = { TextButton(onClick = { siteDialog = false }) { Text("بی‌خیال", color = c.sub) } },
        )
    }
    if (routineDialog) {
        var name by remember { mutableStateOf("") }
        var len by remember { mutableIntStateOf(30) }
        AlertDialog(
            onDismissRequest = { routineDialog = false }, containerColor = c.bg,
            title = { Text("روتین تازه", color = c.tx) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, placeholder = { Text("مثلاً زبان انگلیسی") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { l ->
                            val sel = l == len
                            Box(
                                Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) c.ac else c.tint).clickable { len = l }.padding(horizontal = 14.dp, vertical = 8.dp),
                            ) { Text("$l دقیقه".toPersianDigits(), color = if (sel) Color.White else c.tx, style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.replace('|', ' ').replace('\n', ' ').trim()
                    if (n.isNotEmpty()) {
                        routineDialog = false
                        pick("ساعت شروع", 6, 0) { s ->
                            Routines.add(ctx, Routine(n, s, len)); routines = Routines.all(ctx)
                            toast("یادت نرود نگهبان روشن باشد")
                        }
                    }
                }) { Text("انتخاب ساعت", color = c.ac) }
            },
            dismissButton = { TextButton(onClick = { routineDialog = false }) { Text("بی‌خیال", color = c.sub) } },
        )
    }
}

@Composable
private fun Pill(text: String, ok: Boolean?) {
    val c = Clay.c
    val fg = when (ok) { true -> c.ac; false -> c.sub; null -> c.tx }
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(if (ok == true) c.tint2 else c.tint).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(50.dp).clayAccent(16.dp, 4.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White) }
}

@Composable
private fun SoftButton(label: String, onClick: () -> Unit) {
    val c = Clay.c
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.tint).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleSmall, color = c.tx) }
}

@Composable
private fun PermRow(num: String, title: String, hint: String, granted: Boolean, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tint).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(if (granted) c.ac else c.tint2),
            contentAlignment = Alignment.Center,
        ) { Text(if (granted) "✓" else num, color = if (granted) Color.White else c.tx, style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(hint, style = MaterialTheme.typography.labelMedium, color = c.sub)
        }
        Text(if (granted) "داده شد" else "بده ›", style = MaterialTheme.typography.labelLarge, color = if (granted) c.ac else c.gold)
    }
}
