package com.haps.app.guard

import android.app.Activity
import android.app.AppOpsManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.View
import android.widget.*

class GuardActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(48, 120, 48, 48)
        }
        fun button(label: String, action: () -> Unit) =
            box.addView(Button(this).apply { text = label; setOnClickListener { action() } }, -1, -2)

        button("🦉 استاد هاپس چی می‌گه؟") {
            android.app.AlertDialog.Builder(this).setTitle("استاد هاپس")
                .setMessage(Mentor.report(this)).setPositiveButton("باشه", null).show()
        }
        button("🎯 مهم‌ترین کار امروز") {
            val input = EditText(this).apply { setText(Brain.goal(this@GuardActivity)); hint = "فقط یک کار" }
            android.app.AlertDialog.Builder(this).setTitle("اگه امروز فقط یک کار بکنی؟").setView(input)
                .setPositiveButton("قبول") { _, _ -> Brain.setGoal(this, input.text.toString()) }.show()
        }
        button("۱. مجوز آمار مصرف") { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        button("۲. مجوز نمایش روی اپ‌ها") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button("۳. روشن کردن نگهبان") {
            if (hasUsage() && Settings.canDrawOverlays(this)) {
                startForegroundService(Intent(this, GuardService::class.java))
                getSharedPreferences("guard", MODE_PRIVATE).edit().putBoolean("on", true).apply()
                toast("نگهبان روشن شد")
            } else toast("اول هر دو مجوز رو بده")
        }
        button("خاموش کردن") {
            slowConfirm("واقعاً می‌خوای نگهبانت رو خاموش کنی؟") {
                stopService(Intent(this, GuardService::class.java))
                getSharedPreferences("guard", MODE_PRIVATE).edit().putBoolean("on", false).apply()
            }
        }
        button("🚫 روشن کردن مسدودکننده‌ی سایت‌ها") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("افزودن سایت ممنوعه") {
            val input = EditText(this).apply { hint = "example.com" }
            android.app.AlertDialog.Builder(this).setTitle("آدرس سایت").setView(input)
                .setPositiveButton("ببند") { _, _ -> SiteBlockService.add(this, input.text.toString()) }.show()
        }
        button("پاک کردن فهرست سایت‌های من") {
            slowConfirm("فهرست شخصی پاک بشه؟ (سایت‌های مستهجن همیشه بسته‌ان)") {
                getSharedPreferences("guard", MODE_PRIVATE).edit().remove("sites").apply()
            }
        }
        button("🔋 برداشتن محدودیت باتری") { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        box.addView(TextView(this).apply {
            text = "لایه‌ی محکم‌تر برای همه‌ی مرورگرها: تنظیمات ← Private DNS ←\nfamily.cloudflare-dns.com"
            setTextIsSelectable(true)
        })
        button("📚 حالت مطالعه") { startActivity(Intent(this, StudyActivity::class.java)) }
        val status = TextView(this)
        fun refresh() {
            status.text = Sleep.tonight(this)?.let { "خاموشی امشب: ${Sleep.text(it)}" } ?: "برنامه‌ی خواب خاموشه"
        }
        fun pick(title: String, h: Int, m: Int, done: (Int) -> Unit) =
            android.app.TimePickerDialog(this, { _, hh, mm -> done(hh * 60 + mm) }, h, m, true)
                .apply { setMessage(title) }.show()
        button("🌙 تنظیم خواب") {
            pick("الان چه ساعتی می‌خوابی؟", 2, 30) { now ->
                pick("هدفت چه ساعتیه؟", 22, 0) { goal ->
                    Sleep.set(this, now, goal); refresh()
                    toast("یادت نره نگهبان روشن باشه")
                }
            }
        }
        button("خاموش کردن برنامه‌ی خواب") { Sleep.off(this); refresh() }
        refresh(); box.addView(status)
        val list = TextView(this)
        fun showRoutines() {
            list.text = Routines.all(this).joinToString("\n") {
                "${it.name} • ${Sleep.text(it.start)} • ${it.length} دقیقه • زنجیره: ${Routines.streak(this, it.name)}"
            }
        }
        button("🔁 افزودن روتین") {
            val name = EditText(this).apply { hint = "مثلاً زبان انگلیسی" }
            android.app.AlertDialog.Builder(this).setTitle("اسم روتین").setView(name)
                .setPositiveButton("بعدی") { _, _ ->
                    val n = name.text.toString().replace('|', ' ').replace('\n', ' ').trim()
                    if (n.isNotEmpty()) android.app.TimePickerDialog(this, { _, h, m ->
                        val lengths = intArrayOf(15, 30, 60)
                        android.app.AlertDialog.Builder(this).setTitle("چند دقیقه؟")
                            .setItems(lengths.map { "$it دقیقه" }.toTypedArray()) { _, i ->
                                Routines.add(this, Routine(n, h * 60 + m, lengths[i])); showRoutines()
                                toast("یادت نره نگهبان روشن باشه")
                            }.show()
                    }, 6, 0, true).show()
                }.show()
        }
        button("پاک کردن روتین‌ها") { Routines.clear(this); showRoutines() }
        showRoutines(); box.addView(list)
        box.addView(TextView(this).apply {
            text = "\nسیاه‌وسفید (اختیاری)، یک بار با کامپیوتر:\nadb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
            setTextIsSelectable(true)
        })
        setContentView(ScrollView(this).apply { addView(box) })
    }

    /** تأیید با سی ثانیه مکث، تا تصمیم لحظه‌ای نباشد */
    private fun slowConfirm(message: String, action: () -> Unit) {
        val dialog = android.app.AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("بله") { _, _ -> action() }.setNegativeButton("نه، بمونه", null).show()
        val yes = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
        yes.isEnabled = false
        yes.postDelayed({ yes.isEnabled = true }, 30_000)
    }

    private fun hasUsage(): Boolean {
        @Suppress("DEPRECATION")
        val mode = getSystemService(AppOpsManager::class.java)
            .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
