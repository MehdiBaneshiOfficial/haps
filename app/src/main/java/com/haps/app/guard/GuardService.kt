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
import com.haps.app.reminders.NotificationAppearance
import com.haps.app.ui.components.PhoenixMood

/** دروازه‌ی اپ‌های محرک: سؤال ورود، تایمر شناور و بازتاب بعد از خروج. */
class GuardService : Service() {
    private val targets = mapOf(
        "org.telegram.messenger" to "تلگرام", "org.telegram.messenger.web" to "تلگرام",
        "org.thunderdog.challegram" to "تلگرام", "org.telegram.plus" to "تلگرام", "ir.ilmili.telegraph" to "تلگرام",
        "com.instagram.android" to "اینستاگرام", "com.google.android.youtube" to "یوتیوب"
    )
    private val nightExtra = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.twitter.android", "com.whatsapp", "com.whatsapp.w4b", "com.snapchat.android",
        "com.reddit.frontpage", "tv.twitch.android.app", "com.discord", "com.facebook.katana")
    private val browsers by lazy {
        val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://haps-browser-check.invalid"))
        packageManager.queryIntentActivities(web, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }.toSet()
    }
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var fg: String? = null
    private var raw: String? = null      // آخرین اپِ گزارش‌شده توسط سیستم
    private var lastQuery = 0L
    private var lastEvent = 0L
    private var lastInApp = 0L
    private var app: String? = null      // اپِ جلسه‌ی فعلی
    private var start = 0L
    private var limit = 0L
    private var awayTicks = 0
    private var panel: View? = null
    private var chip: TextView? = null
    private var snoozeUntil = 0L
    private var plan: Brain.Plan? = null
    private var extended = false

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
        val title = if (sleepOnly) "برنامهٔ خواب فعال است" else "نگهبان تمرکز فعال است"
        val body = if (sleepOnly) "در ساعت خاموشی، برنامه‌های حواس‌پرت‌کن بسته می‌شوند."
            else "هاپس استفاده از برنامه‌های انتخاب‌شده را پیگیری می‌کند."
        val notice = NotificationAppearance.apply(
            NotificationCompat.Builder(this, "guard"), this, title, body,
            if (sleepOnly) PhoenixMood.SLEEPING else PhoenixMood.FOCUSED, compact = false,
        ).setOngoing(true).setOnlyAlertOnce(true).build()
        startForeground(77, notice)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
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
        if (!FocusLock.ready(this)) {
            stopSelf()
            return
        }
        if (!getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            closePanel()
            chip?.visibility = View.GONE
            return
        }
        readForeground()
        fg = raw
        val pkg = fg
        val dialer = getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage
        if (pkg != null && (pkg == dialer || listOf("dialer", "incallui", "telecom").any { it in pkg })) {
            chip?.visibility = View.GONE
            closePanel()
            return
        }
        if (Sleep.active(this) && pkg != null && pkg != packageName && (pkg in targets || pkg in nightExtra || pkg in browsers)) {
            app = null
            plan = null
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
            app = null; closeChip(); closePanel(); gray(false)
            val pkg = fg ?: return
            val allowed = pkg == packageName || pkg == dialer || pkg == "android" ||
                listOf("dialer", "incallui", "telecom", "systemui", "duolingo").any { it in pkg }
            if (!allowed) {
                fg = null; raw = null
                startActivity(Intent(this, StudyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return
        }
        if (!GuardStatus.on(this)) {
            app = null
            plan = null
            closeChip()
            closePanel()
            gray(false)
            if (Sleep.tonight(this) == null) stopSelf()
            return
        }
        val routine = Routines.due(this)
        if (routine == null && panel?.tag == "routine") closePanel()
        if (routine != null && fg != null) {
            if (SystemClock.elapsedRealtime() >= snoozeUntil) {
                if (panel?.tag != "routine") { app = null; closeChip(); gray(false); routinePrompt(routine) }
                return
            }
            if (targets.containsKey(fg)) { home(); toast("اول ${routine.name}، بعد بقیه‌ی چیزها 🌱"); return }
        }
        val name = targets[fg]
        val current = app
        if (current == null) {
            if (name != null && panel == null) gate(fg!!, name)
            else if (fg != null && name == null && panel?.tag == "gate") {
                plan?.let { Brain.learn(this, it.move, true) }; plan = null; closePanel()
            }
            return
        }
        if (fg != current) {
            chip?.visibility = View.GONE
            if (!getSystemService(PowerManager::class.java).isInteractive) { awayTicks = 0; return }
            if (++awayTicks >= 5 && getSystemService(PowerManager::class.java).isInteractive) finish(current)
            return
        }
        awayTicks = 0
        lastInApp = SystemClock.elapsedRealtime()
        val left = (limit - (SystemClock.elapsedRealtime() - start)) / 1000
        chip?.visibility = View.VISIBLE
        chip?.text = if (left >= 0) "⏳ %d:%02d  ◐".format(left / 60, left % 60) else "⏰ وقت تمومه  ◐"
        chip?.background = shape(if (left >= 0) 0xEE1F2937.toInt() else 0xEEB91C1C.toInt(), 22)
        if (left in -1L..0L && panel == null) timeUp()
    }

    private fun gate(pkg: String, name: String) {
        val p = Brain.plan(this, pkg)
        plan = p; extended = false
        val reason = if (p.move == Brain.Move.INTENT)
            styledInput("دقیقاً دنبال چی می‌ری؟") else null
        fun go(min: Int) {
            if (reason != null && reason.text.toString().trim().length < 3) { toast("اول هدفت رو بنویس"); return }
            app = pkg; start = SystemClock.elapsedRealtime(); lastInApp = start; limit = min * 60_000L; awayTicks = 0
            closePanel(); showChip()
        }
        val times = if (p.move == Brain.Move.SHORT) listOf(5) else if (p.strict) listOf(5, 10) else listOf(5, 15, 30)
        val goal = Brain.goal(this)
        val focus = if (goal.isEmpty()) emptyList() else listOf("🎯 اول «$goal» (۲۵ دقیقه)" to {
            Brain.learn(this, p.move, true); plan = null; closePanel()
            Study.start(this, 25)
            startActivity(Intent(this, StudyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        val buttons = focus + times.map { m -> "$m دقیقه" to { go(m) } } + ("نمیرم 💪" to {
            Brain.learn(this, p.move, true); plan = null; closePanel(); home(); toast("آفرین! یه برد کوچیک 🌱 " + Brain.swap())
        })
        val warn = if (p.used >= p.budget) "\nسهم امروزت تموم شده." else ""
        show("gate", "می‌خوای بری $name.\nامروز ${p.used} از ${p.budget} دقیقه.$warn" + Mentor.nudge(this, pkg),
            *buttons.toTypedArray(), extra = reason)
        if (p.move == Brain.Move.PAUSE) {
            val locked = panelButtons.drop(focus.size).take(times.size)
            locked.forEach { it.isEnabled = false; it.alpha = 0.4f }
            toast("ده ثانیه نفس بکش…")
            handler.postDelayed({ locked.forEach { it.isEnabled = true; it.alpha = 1f } }, 10_000)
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

    private fun timeUp() {
        val out = "بریم بیرون" to { closePanel(); home() }
        if (plan?.strict == true || extended) show("time", "وقتی که خودت انتخاب کردی تموم شد.", out)
        else show("time", "خب، خوش گذشت؟", out,
            "۵ دقیقه‌ی دیگه" to { extended = true; limit += 5 * 60_000L; closePanel() })
    }

    private fun finish(pkg: String) {
        val minutes = ((lastInApp - start) / 60_000).coerceAtLeast(1)
        app = null; closeChip(); closePanel(); gray(false)
        val input = styledInput("چی یاد گرفتی؟ چه سودی داشت؟")
        fun save(again: Boolean) {
            val prefs = getSharedPreferences("guard", MODE_PRIVATE)
            val log = prefs.getString("log", "").orEmpty()
            val note = input.text.toString().replace('\n', ' ').replace('|', ' ')
            prefs.edit().putString("log",
                "${System.currentTimeMillis()}|$pkg|$minutes|$again|$note\n$log".take(20_000)).apply()
            plan?.let { Brain.learn(this, it.move, again && !extended) }; plan = null
            closePanel()
            toast(if (again) "ثبت شد. آگاهانه بودنش مهمه ✨" else "همین که فهمیدی یعنی داری قوی‌تر می‌شی 🌱")
        }
        show("reflect", "$minutes دقیقه توی ${targets[pkg]} بودی.\nاگه برمی‌گشتی قبلش، بازم می‌رفتی؟",
            "آره، ارزشش رو داشت" to { save(true) }, "نه، حیف شد" to { save(false) }, extra = input)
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
        root.addView(card, LinearLayout.LayoutParams(-1, -2))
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
