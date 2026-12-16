package com.haps.app.guard

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.Settings
import android.view.*
import android.widget.*

/** حالت مطالعه: گوشی فقط ساعت، زمان باقی‌مانده، ماشین‌حساب و تلفن است. */
class StudyActivity : Activity() {
    private var timer: CountDownTimer? = null
    private val prefs by lazy { getSharedPreferences("guard", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (prefs.getLong("studyUntil", 0) <= System.currentTimeMillis()) choose()
    }

    private var shownUntil = 0L

    // صفحه ممکن است از قبل باز باشد و مطالعه‌ی تازه‌ای از بیرون شروع شده باشد
    override fun onResume() {
        super.onResume()
        val until = prefs.getLong("studyUntil", 0)
        if (until > System.currentTimeMillis() && until != shownUntil) study()
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(48, 48, 48, 48); setBackgroundColor(Color.BLACK)
    }

    private fun label(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
    }

    private fun LinearLayout.button(s: String, action: () -> Unit) =
        addView(Button(context).apply { text = s; setOnClickListener { action() } }, -1, -2)

    private fun choose() {
        val box = column()
        box.addView(label("چقدر می‌خوای مطالعه کنی؟", 22f))
        listOf(25, 50, 90).forEach { m ->
            box.button("$m دقیقه") {
                if (!Settings.canDrawOverlays(this)) {
                    Toast.makeText(this, "اول مجوزهای نگهبان رو بده", Toast.LENGTH_LONG).show()
                } else {
                    Study.start(this, m)
                    startForegroundService(Intent(this, GuardService::class.java))
                    study()
                }
            }
        }
        setContentView(box)
    }

    private fun study() {
        shownUntil = prefs.getLong("studyUntil", 0)
        val box = column()
        box.addView(TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 64f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        }, -1, -2)
        val left = label("", 28f)
        box.addView(left)
        box.button("ماشین‌حساب") { calculator() }
        box.button("تماس") { startActivity(Intent(Intent.ACTION_DIAL)) }
        box.button("پایان زودتر") {
            AlertDialog.Builder(this).setMessage("واقعاً می‌خوای نصفه رهاش کنی؟")
                .setPositiveButton("ادامه می‌دم", null)
                .setNegativeButton("تموم کن") { _, _ -> end() }.show()
        }
        setContentView(box)
        timer?.cancel()
        timer = object : CountDownTimer(prefs.getLong("studyUntil", 0) - System.currentTimeMillis(), 1000) {
            override fun onTick(ms: Long) { left.text = "%d:%02d مونده".format(ms / 60000, ms / 1000 % 60) }
            override fun onFinish() {
                Study.end(this@StudyActivity)
                celebrate()
            }
        }.start()
    }

    private fun celebrate() {
        val box = column()
        val bird = ImageView(this).apply {
            setImageResource(com.haps.app.R.drawable.phoenix_happy); scaleX = 0.3f; scaleY = 0.3f
        }
        box.addView(bird, 600, 600)
        box.addView(label("آفرین! تمومش کردی 🌱\nاین حس خوب رو خودت ساختی.", 24f))
        box.button("ادامه") { finish() }
        setContentView(box)
        bird.animate().scaleX(1f).scaleY(1f).setDuration(700)
            .setInterpolator(android.view.animation.OvershootInterpolator()).start()
        box.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun end() {
        Study.end(this)
        timer?.cancel(); finish()
    }

    private fun calculator() {
        val screen = label("0", 32f).apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
        var total = 0.0; var op = '+'; var num = ""
        fun press(k: Char) {
            if (k.isDigit() || k == '.') { num += k; screen.text = num; return }
            if (k == 'C') { total = 0.0; op = '+'; num = ""; screen.text = "0"; return }
            num.toDoubleOrNull()?.let {
                total = when (op) { '+' -> total + it; '−' -> total - it; '×' -> total * it; '÷' -> total / it; else -> it }
            }
            num = ""; op = k
            screen.text = total.toString().removeSuffix(".0")
        }
        val box = column()
        box.addView(screen, -1, -2)
        listOf("789÷", "456×", "123−", "C0.+", "=").forEach { row ->
            val line = LinearLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
            row.forEach { k ->
                line.addView(Button(this).apply { text = k.toString(); setOnClickListener { press(k) } },
                    LinearLayout.LayoutParams(0, -2, 1f))
            }
            box.addView(line, -1, -2)
        }
        AlertDialog.Builder(this).setView(box).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (prefs.getLong("studyUntil", 0) <= System.currentTimeMillis()) finish()
    }

    override fun onDestroy() { timer?.cancel(); super.onDestroy() }
}
