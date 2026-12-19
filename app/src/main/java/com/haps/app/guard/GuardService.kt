package com.haps.app.guard

import android.Manifest
import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import com.haps.app.domain.PhoneBudget
import com.haps.app.util.fa
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.haps.app.reminders.NotificationAppearance
import com.haps.app.ui.components.PhoenixMood

/** دروازه‌ی اپ‌های محرک: سؤال ورود، تایمر شناور و بازتاب بعد از خروج. */
class GuardService : Service() {
    private val nightTargets = mapOf(
        "org.telegram.messenger" to "تلگرام", "org.telegram.messenger.web" to "تلگرام",
        "org.thunderdog.challegram" to "تلگرام", "org.telegram.plus" to "تلگرام", "ir.ilmili.telegraph" to "تلگرام",
        "com.instagram.android" to "اینستاگرام", "com.google.android.youtube" to "یوتیوب"
    )
    private val nightExtra = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.twitter.android", "com.whatsapp", "com.whatsapp.w4b", "com.snapchat.android",
        "com.reddit.frontpage", "tv.twitch.android.app", "com.discord", "com.facebook.katana")
    private val browsers by lazy {
        val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://haps-browser-check.invalid"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        packageManager.queryIntentActivities(web, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }.toSet()
    }
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var fg: String? = null
    private var raw: String? = null      // آخرین اپِ گزارش‌شده توسط سیستم
    private var lastQuery = 0L
    private var lastEvent = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var apps = emptyList<PhoneControl.App>()
    private var catalogAt = -60_000L
    private var visit: Visit? = null
    private var feedback: Feedback? = null
    private var gatePackage: String? = null
    private var panel: View? = null
    private var chip: TextView? = null
    private var snoozeUntil = 0L

    private data class Visit(
        val app: PhoneControl.App, val started: Long, val wallStart: Long, val limit: Long,
        val education: Boolean, val move: Brain.Move, var lastSeen: Long = started, var recorded: Long = 0,
    )

    private data class Feedback(val visit: Visit, val millis: Long)

    private fun limitedApps(): List<PhoneControl.App> {
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - catalogAt >= 60_000L) {
            apps = PhoneControl.catalog(this)
            catalogAt = elapsed
        }
        return apps.filter { PhoneControl.limited(this, it) }
    }

    private val tick = object : Runnable {
        override fun run() {
            runCatching { step() }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("guard", "نگهبان تمرکز", NotificationManager.IMPORTANCE_MIN))
        // اگر سرویس وسط حالت سیاه‌وسفید بسته شده باشد، رنگ را برمی‌گرداند
        if (getSharedPreferences("guard", MODE_PRIVATE).getBoolean("gray", false)) { grayOn = true; gray(false) }
        lastQuery = System.currentTimeMillis() - 12 * 60 * 60_000L
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val sleepOnly = !GuardStatus.on(this) && Sleep.tonight(this) != null
        val sitesOnly = !GuardStatus.on(this) && !sleepOnly && SiteFilter.enabled(this)
        val title = when {
            sleepOnly -> "برنامهٔ خواب فعال است"
            sitesOnly -> "محافظ سایت‌های هاپس فعال است"
            else -> "نگهبان تمرکز فعال است"
        }
        val body = if (sleepOnly) "در ساعت خاموشی، برنامه‌های حواس‌پرت‌کن بسته می‌شوند."
            else if (sitesOnly) "مرور امن از داخل هاپس در دسترس است."
            else "هاپس استفاده از برنامه‌های انتخاب‌شده را پیگیری می‌کند."
        val notice = NotificationAppearance.apply(
            NotificationCompat.Builder(this, "guard"), this, title, body,
            if (sleepOnly) PhoenixMood.SLEEPING else PhoenixMood.FOCUSED, compact = false,
        ).setOngoing(true).setOnlyAlertOnce(true).build()
        startForeground(77, notice)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        settleVisit()
        closePanel(); closeChip(); gray(false)
        super.onDestroy()
    }

    private fun readForeground() {
        val now = System.currentTimeMillis()
        val events = getSystemService(UsageStatsManager::class.java).queryEvents(minOf(lastQuery, now) - 2000, now) ?: return
        if (now < lastQuery) lastEvent = 0
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED && e.timeStamp > lastEvent) {
                raw = e.packageName; lastEvent = e.timeStamp
            }
        }
        lastQuery = now
    }

    private fun step() {
        SiteFilter.refresh(this)
        if (!FocusLock.ready(this)) {
            stopSelf()
            return
        }
        if (!getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            settleVisit(); closePanel()
            return
        }
        readForeground()
        fg = raw
        val pkg = fg
        val dialer = getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage
        if (pkg != null && (pkg == dialer || listOf("dialer", "incallui", "telecom").any { it in pkg })) {
            settleVisit()
            closePanel()
            return
        }
        if (Sleep.active(this) && pkg != null && pkg != packageName && (pkg in nightTargets || pkg in nightExtra || pkg in browsers)) {
            settleVisit()
            closeChip()
            gray(false)
            if (panel?.tag != "sleep") {
                val wake = Sleep.text(Sleep.wake(this))
                show("sleep", "وقت خاموشی است 🌙\nبرنامه‌های حواس‌پرت‌کن تا ساعت $wake بسته‌اند.",
                    "برگشت به صفحهٔ اصلی" to { closePanel(); home() })
            }
            return
        }
        if (panel?.tag == "sleep") closePanel()

        val until = getSharedPreferences("guard", MODE_PRIVATE).getLong("studyUntil", 0)
        if (until in 1..System.currentTimeMillis()) Study.end(this)
        if (until > System.currentTimeMillis()) {
            settleVisit(); closePanel(); gray(false)
            val pkg = fg ?: return
            val allowed = pkg == packageName || pkg == dialer || pkg == "android" ||
                listOf("dialer", "incallui", "telecom", "systemui", "duolingo").any { it in pkg }
            if (!allowed) {
                fg = null; raw = null
                startActivity(Intent(this, StudyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return
        }
        if (SiteFilter.enabled(this) && pkg != null && pkg != packageName && pkg in browsers) {
            settleVisit()
            closeChip()
            gray(false)
            if (panel?.tag != "sites") {
                show("sites", "مرورگر بیرونی بسته است\nبرای باز کردن سایت‌های مجاز از مرور امن هاپس استفاده کن.",
                    "مرور امن هاپس" to {
                        closePanel()
                        startActivity(Intent(this, FilteredBrowserActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    "بازگشت به صفحهٔ اصلی" to { closePanel(); home() })
            }
            return
        }
        if (panel?.tag == "sites") closePanel()

        if (!GuardStatus.on(this)) {
            settleVisit()
            closeChip()
            closePanel()
            gray(false)
            if (Sleep.tonight(this) == null && !SiteFilter.enabled(this)) stopSelf()
            return
        }
        val limited = limitedApps()
        val target = limited.firstOrNull { it.pkg == pkg }
        val routine = Routines.due(this)
        if (routine == null && panel?.tag == "routine") closePanel()
        if (routine != null && fg != null) {
            if (SystemClock.elapsedRealtime() >= snoozeUntil) {
                if (panel?.tag != "routine") { settleVisit(); gray(false); routinePrompt(routine) }
                return
            }
            if (target != null) { home(); toast("اول ${routine.name}، بعد بقیه‌ی چیزها 🌱"); return }
        }
        val current = visit
        val now = SystemClock.elapsedRealtime()
        if (current != null) {
            if (target?.pkg == current.app.pkg) {
                current.lastSeen = now
                if (current.education && now - current.started - current.recorded >= 15_000L) recordEducation(current)
                val left = current.limit - (now - current.started)
                if (left <= 0) {
                    settleVisit()
                    timeUp(current.app.pkg)
                } else {
                    val seconds = (left + 999) / 1000
                    val clock = "%d:%02d".format(seconds / 60, seconds % 60).toPersianDigits()
                    chip?.text = if (current.education) "درس · " + clock else "⏳ " + clock
                }
                return
            }
            settleVisit()
        }
        if (gatePackage != pkg && panel?.tag in setOf("gate", "gate_wait", "time", "reflect")) closePanel()

        val pending = feedback
        if (panel == null && pending != null && pkg != null && (pkg == packageName || target != null || isLauncher(pkg))) {
            reflect(pending, pkg)
        } else if (target != null && panel == null) {
            gate(target, limited.map { it.pkg }.toSet())
        }
    }

    private fun isLauncher(pkg: String): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
        return packageManager.resolveActivity(home, 0) != null
    }

    private fun gate(target: PhoneControl.App, packages: Set<String>) {
        gatePackage = target.pkg
        show("gate_wait", "در حال بررسی زمان امروز", "برگشت" to { closePanel(); home() })
        val placeholder = panel
        scope.launch {
            val meter = runCatching { withContext(Dispatchers.IO) { PhoneControl.snapshot(this@GuardService, packages) } }
                .getOrNull()
            if (panel !== placeholder || fg != target.pkg) return@launch
            if (meter == null) {
                show("gate", "آمار مصرف در دسترس نیست", "برگشت به صفحهٔ اصلی" to { closePanel(); home() })
            } else showGate(target, meter)
        }
    }

    private fun showGate(target: PhoneControl.App, meter: PhoneControl.Snapshot) {
        val automatic = PhoneControl.mode(this) == PhoneControl.Mode.AUTO
        val plan = Brain.plan(this, target.pkg, meter.used, meter.budget)
        val ceiling = if (!automatic) PhoneControl.manualVisit(this) else when {
            plan.move == Brain.Move.SHORT -> 5
            plan.strict || meter.used * 4 >= meter.budget * 3 -> 10
            meter.budget >= 240 -> 20
            else -> 15
        }
        val remaining = (meter.budget - meter.used).coerceAtLeast(0)
        val choices = PhoneBudget.visitOptions(remaining, ceiling)
        val continuing = PhoneControl.educationRemaining(this, target.pkg) > 0
        val education = continuing || (PhoneControl.educationAllowed(this, target.pkg) && PhoneControl.educationLeft(this) > 0)
        val reason = if ((education && !continuing) || plan.move == Brain.Move.INTENT) styledInput("دقیقاً برای چه کاری می‌روی؟") else null

        fun enter(minutes: Int, forStudy: Boolean) {
            readForeground()
            if (raw != target.pkg || !GuardStatus.on(this) || !PhoneControl.limited(this, target)) {
                closePanel()
                return
            }
            val needsReason = if (forStudy) PhoneControl.educationRemaining(this, target.pkg) == 0L
                else plan.move == Brain.Move.INTENT
            if (needsReason && reason?.text?.toString()?.trim().orEmpty().length < 5) {
                toast("کار مشخصی را که می‌خواهی انجام بدهی بنویس.")
                return
            }
            val duration = if (forStudy) PhoneControl.reserveEducation(this, target.pkg) else minutes * 60_000L
            if (duration <= 0L) {
                toast("سهم ورود درسی امروز تمام شده است.")
                return
            }
            val now = SystemClock.elapsedRealtime()
            visit = Visit(target, now, System.currentTimeMillis(), duration, forStudy, plan.move)
            closePanel()
            showChip()
        }

        val options = choices.map { minutes -> (minutes.fa() + " دقیقه تفریح") to { enter(minutes, false) } }
        val study = if (education) listOf((if (continuing) "ادامهٔ ورود درسی" else "ورود درسی · ۴۵ دقیقه") to {
            enter(PhoneControl.EDUCATION_MINUTES, true)
        }) else emptyList()
        val leave = "نمیرم · بازگشت" to {
            Brain.learn(this, plan.move, true)
            closePanel()
            home()
        }
        val title = if (remaining > 0) "ورود به " + target.name + "\n" + remaining.fa() + " دقیقه از سهم تفریح امروز مانده."
            else "سهم تفریح امروز تمام شد\nاگر دسترسی درسی تنظیم کرده‌ای، می‌توانی از سهم درس استفاده کنی."
        show("gate", title, *(options + study + leave).toTypedArray(), extra = reason)
        if (automatic && choices.isNotEmpty()) {
            val buttons = panelButtons.take(choices.size)
            buttons.forEach { it.isEnabled = false; it.alpha = 0.4f }
            val pause = if (plan.strict || plan.move == Brain.Move.PAUSE) 10_000L else 5_000L
            handler.postDelayed({ buttons.forEach { it.isEnabled = true; it.alpha = 1f } }, pause)
        }
    }

    private fun routinePrompt(r: Routine) {
        fun begin(min: Int, full: Boolean) {
            Study.start(this, min, if (full) r.name else null); closePanel()
            startActivity(Intent(this, StudyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val days = Routines.streak(this, r.name)
        show("routine", "وقتِ ${r.name}ـه ⏰\n" +
            if (days > 0) "$days روز پشت‌سرهم اومدی، زنجیره رو نگه دار!" else "امروز اولین حلقه‌ی زنجیره‌ست.",
            "شروع می‌کنم (${r.length} دقیقه)" to { begin(r.length, true) },
            "فقط ۲ دقیقه" to { begin(2, false) },
            "۵ دقیقه‌ی دیگه" to { snoozeUntil = SystemClock.elapsedRealtime() + 300_000; closePanel() })
    }

    private fun timeUp(pkg: String) {
        gatePackage = pkg
        show("time", "زمان این نوبت تمام شد\nبرای ادامه باید دوباره از دروازهٔ ورود بگذری.",
            "برگشت به صفحهٔ اصلی" to { closePanel(); home() })
    }

    private fun settleVisit() {
        val current = visit ?: return
        visit = null
        closeChip()
        gray(false)
        val used = (current.lastSeen - current.started).coerceIn(0, current.limit)
        if (current.education) {
            recordEducation(current)
        } else if (used >= 1_000) {
            feedback = Feedback(current, used)
        }
    }

    private fun recordEducation(current: Visit) {
        val total = (current.lastSeen - current.started).coerceIn(0, current.limit)
        val delta = total - current.recorded
        if (delta <= 0) return
        PhoneControl.recordEducation(this, current.app.pkg, current.wallStart + current.recorded, delta)
        current.recorded = total
    }

    private fun reflect(pending: Feedback, foreground: String) {
        gatePackage = foreground
        val minutes = pending.millis / 60_000L
        val duration = if (minutes > 0) minutes.toString().toPersianDigits() + " دقیقه" else "کمتر از یک دقیقه"
        val input = styledInput("اگه خواستی، دلیلش را بنویس.")
        fun save(worthIt: Boolean) {
            val prefs = getSharedPreferences("guard", MODE_PRIVATE)
            val log = prefs.getString("log", "").orEmpty()
            val note = input.text.toString().replace('\n', ' ').replace('|', ' ').take(200)
            val entry = listOf(System.currentTimeMillis(), pending.visit.app.pkg, minutes, worthIt, note).joinToString("|")
            prefs.edit().putString("log", (entry + "\n" + log).take(20_000)).apply()
            Brain.learn(this, pending.visit.move, worthIt)
            feedback = null
            closePanel()
        }
        show("reflect", "این وقت به کارت آمد؟\n" + duration + " در " + pending.visit.app.name +
            " بودی. اگر دوباره انتخاب می‌کردی، همین زمان را می‌گذاشتی؟",
            "ارزشش را داشت" to { save(true) }, "می‌توانستم بهتر استفاده کنم" to { save(false) }, extra = input)
    }

    private fun params(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)

    // ---------- ظاهر پنجره‌ها (View و drawable) ----------
    private val gold = 0xFFE0B44C.toInt()
    private val font by lazy { runCatching { resources.getFont(com.haps.app.R.font.vazirmatn_regular) }.getOrNull() }
    private val fontBold by lazy { runCatching { resources.getFont(com.haps.app.R.font.vazirmatn_bold) }.getOrNull() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(fill: Int, radius: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat(); if (stroke != 0) setStroke(dp(1), stroke)
    }
    private var panelButtons: List<Button> = emptyList()

    private fun styledInput(hintText: String) = EditText(this).apply {
        hint = hintText; textSize = 15f; setTextColor(Color.WHITE); setHintTextColor(0xFF8A8F9C.toInt())
        typeface = font; background = shape(0xFF252932.toInt(), 14, 0xFF343946.toInt())
        setPadding(dp(16), dp(12), dp(16), dp(12)); gravity = Gravity.CENTER
    }

    private fun mascot(tag: String) = when (tag) {
        "sleep" -> com.haps.app.R.drawable.phoenix_sleeping
        "sites" -> com.haps.app.R.drawable.phoenix_focused
        "routine" -> com.haps.app.R.drawable.phoenix_focused
        "time" -> com.haps.app.R.drawable.phoenix_surprised
        "reflect" -> com.haps.app.R.drawable.phoenix_reading
        else -> com.haps.app.R.drawable.phoenix_thinking
    }

    private fun show(tag: String, title: String, vararg buttons: Pair<String, () -> Unit>, extra: View? = null) {
        closePanel()
        val root = LinearLayout(this).apply {
            gravity = Gravity.CENTER; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(24), dp(24), dp(24), dp(24)); setBackgroundColor(0xF2090B0F.toInt()); this.tag = tag
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = shape(0xFF171A21.toInt(), 28, 0xFF2A2F3A.toInt())
            setPadding(dp(22), dp(20), dp(22), dp(22))
        }
        card.addView(ImageView(this).apply { setImageResource(mascot(tag)) }, dp(104), dp(104))
        val head = title.substringBefore('\n'); val rest = title.substringAfter('\n', "")
        card.addView(TextView(this).apply {
            text = head; textSize = 21f; typeface = fontBold; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(6))
        }, -1, -2)
        if (rest.isNotBlank()) card.addView(TextView(this).apply {
            text = rest; textSize = 15f; typeface = font; setTextColor(0xFFB5BAC6.toInt()); gravity = Gravity.CENTER
            setLineSpacing(0f, 1.2f)
        }, -1, -2)
        card.addView(View(this), -1, dp(16))
        extra?.let { card.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }) }
        val primary = buttons.indexOfFirst { it.first.startsWith("نمیرم") }.takeIf { it >= 0 } ?: 0
        val made = buttons.mapIndexed { i, (label, action) ->
            Button(this).apply {
                text = label; textSize = 16f; typeface = fontBold; isAllCaps = false
                stateListAnimator = null
                if (i == primary) { setTextColor(0xFF1B1405.toInt()); background = shape(gold, 18) }
                else { setTextColor(Color.WHITE); background = shape(0xFF1F232C.toInt(), 18, 0xFF343946.toInt()) }
                setOnClickListener { action() }
            }
        }
        panelButtons = made
        made.forEach { card.addView(it, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) }) }
        root.addView(ScrollView(this).apply { addView(card) }, LinearLayout.LayoutParams(-1, -2))
        wm.addView(root, params(-1, -1, 0))
        panel = root
    }

    private fun showChip() {
        closeChip()
        val view = TextView(this).apply {
            textSize = 15f; setTextColor(Color.WHITE); typeface = fontBold
            setPadding(dp(18), dp(8), dp(18), dp(8)); elevation = dp(6).toFloat()
            background = shape(0xEE1F2937.toInt(), 22)
            setOnClickListener { toggleGray() }
        }
        val p = params(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        p.y = dp(28)
        wm.addView(view, p)
        chip = view
    }

    private fun closePanel() { panel?.let { wm.removeView(it) }; panel = null }
    private fun closeChip() { chip?.let { wm.removeView(it) }; chip = null }

    private fun canGray() =
        checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private var grayOn = false
    private fun gray(on: Boolean) {
        if (!canGray() || on == grayOn) return
        Settings.Secure.putInt(contentResolver, "accessibility_display_daltonizer", if (on) 0 else -1)
        Settings.Secure.putInt(contentResolver, "accessibility_display_daltonizer_enabled", if (on) 1 else 0)
        grayOn = on
        getSharedPreferences("guard", MODE_PRIVATE).edit().putBoolean("gray", on).apply()
    }

    private fun toggleGray() {
        if (canGray()) gray(!grayOn) else toast("برای سیاه‌وسفید، مجوز ADB لازمه (صفحه‌ی نگهبان رو ببین)")
    }

    private fun home() {
        fg = null; raw = null
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
