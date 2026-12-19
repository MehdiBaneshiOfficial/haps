package com.haps.app.guard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.HapsTheme
import com.haps.app.ui.theme.isDark
import com.haps.app.util.fa
import com.haps.app.util.toPersianDigits
import com.haps.app.util.formatDuration
import com.haps.app.util.persianDayInitial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class PhoneControlActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by vm.themeMode.collectAsStateWithLifecycle()
            val palette by vm.palette.collectAsStateWithLifecycle()
            HapsTheme(darkTheme = isDark(theme), theme = palette) { PhoneScreen() }
        }
    }

    @Composable
    private fun PhoneScreen() {
        val c = Clay.c
        var revision by remember { mutableIntStateOf(0) }
        var resumed by remember { mutableStateOf(false) }
        var ready by remember { mutableStateOf(FocusLock.ready(this)) }
        var guardOn by remember { mutableStateOf(GuardStatus.on(this)) }
        var catalog by remember { mutableStateOf<List<PhoneControl.App>>(emptyList()) }
        var meter by remember { mutableStateOf<PhoneControl.Snapshot?>(null) }
        var settingsOpen by remember { mutableStateOf(false) }
        var budgetOpen by remember { mutableStateOf(false) }
        var stopOpen by remember { mutableStateOf(false) }
        LifecycleResumeEffect(Unit) {
            resumed = true
            ready = FocusLock.ready(this@PhoneControlActivity)
            guardOn = GuardStatus.on(this@PhoneControlActivity)
            revision++
            onPauseOrDispose { resumed = false }
        }

        val mode = remember(revision) { PhoneControl.mode(this) }
        val managed = remember(catalog, revision) { catalog.filter { PhoneControl.limited(this, it) } }
        LaunchedEffect(resumed) {
            if (!resumed) return@LaunchedEffect
            catalog = withContext(Dispatchers.IO) { PhoneControl.catalog(this@PhoneControlActivity) }
            while (true) {
                delay(20_000)
                revision++
            }
        }
        LaunchedEffect(managed, revision, resumed) {
            if (!resumed) return@LaunchedEffect
            meter = withContext(Dispatchers.IO) {
                PhoneControl.snapshot(this@PhoneControlActivity, managed.map { it.pkg }.toSet())
            }
        }

        LazyColumn(
            Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("مدیریت گوشی", Modifier.weight(1f), color = c.tx, style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = { finish() }) { Text("بازگشت", color = c.ac) }
                }
            }
            item {
                PhoneCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Phoenix(PhoenixMood.FOCUSED, Modifier.size(60.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (guardOn && ready) "نگهبان زمان فعال است" else "نگهبان زمان خاموش است",
                                color = c.tx, style = MaterialTheme.typography.titleMedium)
                            Text("برای برنامه‌های محدود، قبل از ورود مدت استفاده را انتخاب می‌کنی.",
                                color = c.sub, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (!ready) Button(onClick = {
                        startActivity(Intent(this@PhoneControlActivity, GuardActivity::class.java).putExtra("section", "permissions"))
                    }) { Text("تنظیم مجوزها") }
                    else if (!guardOn) Button(onClick = {
                        guardOn = GuardStatus.turnOn(this@PhoneControlActivity)
                    }) { Text("روشن کردن نگهبان زمان") }
                    else TextButton(onClick = { stopOpen = true }) { Text("خاموش کردن نگهبان زمان", color = c.sub) }
                }
            }
            item {
                PhoneCard {
                    Text("روش مدیریت", color = c.tx, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhoneControl.Mode.entries.forEach { option ->
                            FilterChip(selected = mode == option, modifier = Modifier.weight(1f), label = { Text(option.label) },
                                onClick = {
                                    PhoneControl.setMode(this@PhoneControlActivity, option, meter?.budget ?: 120)
                                    revision++
                                })
                        }
                    }
                    if (mode == PhoneControl.Mode.AUTO) {
                        Text(if (meter?.learning != false) "برای تنظیم سقف شخصی، دست‌کم دو روز آمار مصرف لازم است."
                            else "سقف از مصرف خودت شروع می‌شود. وقتی چند روز به آن نزدیک شدی، قدم بعدی برداشته می‌شود.",
                            color = c.sub, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text("سقف تفریح امروز " + formatDuration(PhoneControl.manualBudget(this@PhoneControlActivity)) +
                            " · هر نوبت تا " + PhoneControl.manualVisit(this@PhoneControlActivity).fa() + " دقیقه",
                            color = c.tx, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { budgetOpen = true }) { Text("تنظیم سقف‌ها", color = c.ac) }
                    }
                }
            }
            item {
                PhoneCard {
                    Text("مصرف برنامه‌های محدود", color = c.tx, style = MaterialTheme.typography.titleMedium)
                    val current = meter
                    if (current != null && GuardStatus.usage(this@PhoneControlActivity)) {
                        Text(formatDuration(current.used) + " تفریح امروز از " + formatDuration(current.budget),
                            color = c.tx, style = MaterialTheme.typography.titleSmall)
                        UsageChart(current)
                    } else Text("با مجوز آمار مصرف، نمودار اینجا نمایش داده می‌شود.", color = c.sub)
                }
            }
            item {
                PhoneCard {
                    Text("برنامه‌های زیر نظر", color = c.tx, style = MaterialTheme.typography.titleMedium)
                    Text("تلگرام، اینستاگرام و بازی‌های شناخته‌شده پیش‌فرض محدودند. فهرست را در هر دو حالت می‌توانی تغییر بدهی.",
                        color = c.sub, style = MaterialTheme.typography.bodyMedium)
                    if (managed.isNotEmpty()) Text(managed.take(4).joinToString("، ") { it.name } +
                        if (managed.size > 4) " و " + (managed.size - 4).fa() + " برنامهٔ دیگر" else "",
                        color = c.tx, style = MaterialTheme.typography.bodyMedium)
                    Text("ورود درسی برای اپ‌های انتخابی جدا حساب می‌شود. تا ۳ نوبت ۴۵ دقیقه‌ای در روز.",
                        color = c.sub, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { settingsOpen = true }) { Text("مدیریت فهرست و ورود درسی") }
                }
            }
        }

        if (settingsOpen) AppRules(catalog, revision, { revision++ }, { settingsOpen = false })
        if (budgetOpen) {
            var budget by remember { mutableIntStateOf(PhoneControl.manualBudget(this)) }
            var visit by remember { mutableIntStateOf(PhoneControl.manualVisit(this)) }
            AlertDialog(onDismissRequest = { budgetOpen = false }, containerColor = c.bg,
                title = { Text("سقف استفادهٔ تفریحی", color = c.tx) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberRow("سقف روزانه", formatDuration(budget),
                            { budget = (budget - 15).coerceAtLeast(15) }, { budget = (budget + 15).coerceAtMost(720) })
                        NumberRow("مدت هر ورود", visit.fa() + " دقیقه",
                            { visit = (visit - 5).coerceAtLeast(5) }, { visit = (visit + 5).coerceAtMost(30) })
                    }
                },
                confirmButton = { TextButton(onClick = {
                    PhoneControl.setManualBudget(this@PhoneControlActivity, budget)
                    PhoneControl.setManualVisit(this@PhoneControlActivity, visit)
                    revision++
                    budgetOpen = false
                }) { Text("ذخیره", color = c.ac) } },
                dismissButton = { TextButton(onClick = { budgetOpen = false }) { Text("لغو", color = c.sub) } })
        }
        if (stopOpen) AlertDialog(
            onDismissRequest = { stopOpen = false }, containerColor = c.bg,
            title = { Text("نگهبان زمان خاموش شود؟", color = c.tx) },
            text = { Text("تا روشن کردن دوباره، زمان ورود به این اپ‌ها محدود نمی‌شود.", color = c.sub) },
            confirmButton = { TextButton(onClick = {
                getSharedPreferences("guard", MODE_PRIVATE).edit().putBoolean("on", false).apply()
                GuardStatus.sync(this@PhoneControlActivity)
                guardOn = false
                revision++
                stopOpen = false
            }) { Text("خاموش کردن", color = c.danger) } },
            dismissButton = { TextButton(onClick = { stopOpen = false }) { Text("فعال بماند", color = c.ac) } },
        )
    }

    @Composable
    private fun AppRules(apps: List<PhoneControl.App>, revision: Int, onChange: () -> Unit, onClose: () -> Unit) {
        val c = Clay.c
        var search by remember { mutableStateOf("") }
        var all by remember { mutableStateOf(false) }
        var removal by remember { mutableStateOf<PhoneControl.App?>(null) }
        val visible = remember(apps, search, all, revision) {
            apps.filter { (all || PhoneControl.limited(this, it)) && it.name.contains(search.trim(), ignoreCase = true) }
        }
        AlertDialog(onDismissRequest = onClose, containerColor = c.bg, title = { Text("قوانین برنامه‌ها", color = c.tx) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(search, { search = it; all = true }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("جست‌وجوی برنامه") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!all, { all = false }, { Text("محدود") })
                        FilterChip(all, { all = true }, { Text("همهٔ برنامه‌ها") })
                    }
                    if (visible.isEmpty()) Text("برنامه‌ای در این فهرست نیست.", color = c.sub)
                    LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(visible, key = { it.pkg }) { app ->
                            val limited = PhoneControl.limited(this@PhoneControlActivity, app)
                            val deadline = PhoneControl.pendingRemoval(this@PhoneControlActivity, app.pkg)
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tint).padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(app.name, Modifier.weight(1f), color = c.tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    TextButton(onClick = {
                                        if (limited && deadline == null) removal = app
                                        else { PhoneControl.changeLimit(this@PhoneControlActivity, app, true); onChange() }
                                    }) { Text(if (deadline != null) "لغو خروج" else if (limited) "برداشتن" else "محدود کن",
                                        color = c.ac) }
                                }
                                if (deadline != null) {
                                    val time = android.text.format.DateFormat.getTimeFormat(this@PhoneControlActivity).format(deadline)
                                    Text(("تا " + time + " محدود است").toPersianDigits(), color = c.sub, style = MaterialTheme.typography.labelSmall)
                                }
                                if (limited) {
                                    val enabled = remember(app.pkg, revision) { PhoneControl.educationAllowed(this@PhoneControlActivity, app.pkg) }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("اجازهٔ ورود درسی", Modifier.weight(1f), color = c.sub)
                                        Switch(checked = enabled, onCheckedChange = {
                                            PhoneControl.setEducation(this@PhoneControlActivity, app.pkg, it)
                                            onChange()
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("تمام", color = c.ac) } },
        )
        removal?.let { app ->
            AlertDialog(onDismissRequest = { removal = null }, containerColor = c.bg,
                title = { Text("محدودیت " + app.name + " برداشته شود؟", color = c.tx) },
                text = { Text(if (GuardStatus.on(this@PhoneControlActivity)) "با نگهبان روشن، تغییر ۳۰ دقیقه بعد اجرا می‌شود."
                    else "این برنامه از فهرست محدودیت خارج می‌شود.", color = c.sub) },
                confirmButton = { TextButton(onClick = {
                    PhoneControl.changeLimit(this@PhoneControlActivity, app, false)
                    removal = null
                    onChange()
                }) { Text("تأیید", color = c.danger) } },
                dismissButton = { TextButton(onClick = { removal = null }) { Text("لغو", color = c.sub) } },
            )
        }
    }
}

@Composable
private fun PhoneCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
private fun NumberRow(title: String, value: String, less: () -> Unit, more: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Clay.c.tx)
            Text(value, color = Clay.c.sub)
        }
        OutlinedButton(onClick = less) { Text("−") }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(onClick = more) { Text("+") }
    }
}

@Composable
private fun UsageChart(meter: PhoneControl.Snapshot) {
    val c = Clay.c
    val peak = maxOf(1, meter.budget, meter.days.maxOfOrNull { it.leisure + it.education } ?: 0)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        meter.days.forEach { day ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.fillMaxWidth().height(80.dp), verticalArrangement = Arrangement.Bottom) {
                    if (day.education > 0) Box(Modifier.fillMaxWidth().height((76f * day.education / peak).coerceAtLeast(2f).dp)
                        .background(c.gold, RoundedCornerShape(4.dp)))
                    if (day.leisure > 0) Box(Modifier.fillMaxWidth().height((76f * day.leisure / peak).coerceAtLeast(2f).dp)
                        .background(c.ac, RoundedCornerShape(4.dp)))
                    if (day.leisure == 0 && day.education == 0) Box(Modifier.fillMaxWidth().height(2.dp).background(c.line))
                }
                Text(persianDayInitial(day.date.dayOfWeek), color = c.sub, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("● تفریح", color = c.ac, style = MaterialTheme.typography.labelMedium)
        Text("● ورود درسی", color = c.gold, style = MaterialTheme.typography.labelMedium)
    }
}