package com.haps.app.guard

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

/** نقطه‌ی مشترک «قفل تمرکز» (حالت مطالعه) برای تایمر، صفحه‌ی اصلی و منو. */
object FocusLock {
    private fun p(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)

    fun until(c: Context) = p(c).getLong("studyUntil", 0)
    fun active(c: Context) = until(c) > System.currentTimeMillis()

    /** هر دو مجوز لازم برای کار نگهبان */
    fun ready(c: Context) = Settings.canDrawOverlays(c) && GuardStatus.usage(c)

    /** با شروع تایمر مطالعه خودش فعال شود؟ */
    fun auto(c: Context) = p(c).getBoolean("autoLock", false)
    fun setAuto(c: Context, v: Boolean) = p(c).edit().putBoolean("autoLock", v).apply()

    /** آخرین مدتی که کاربر انتخاب کرده (دقیقه) */
    fun lastMinutes(c: Context) = p(c).getInt("lastStudyMin", 45)

    fun enable(c: Context, minutes: Int, byTimer: Boolean): Boolean {
        if (!ready(c)) return false
        val m = minutes.coerceIn(1, 600)
        Study.start(c, m)
        p(c).edit().putBoolean("lockByTimer", byTimer).putInt("lastStudyMin", m).putBoolean("on", true).apply()
        c.startForegroundService(Intent(c, GuardService::class.java))
        return true
    }

    fun disable(c: Context) = Study.end(c)

    /** وقتی تایمر تمام می‌شود، فقط قفلی که خود تایمر روشن کرده برداشته می‌شود */
    fun releaseTimerLock(c: Context) { if (active(c) && p(c).getBoolean("lockByTimer", false)) disable(c) }
}

/** وضعیت مجوزها و نگهبان، برای منو و کارت‌ها */
object GuardStatus {
    fun usage(c: Context): Boolean {
        @Suppress("DEPRECATION")
        val mode = c.getSystemService(AppOpsManager::class.java)
            .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }
    fun overlay(c: Context) = Settings.canDrawOverlays(c)
    fun battery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    fun granted(c: Context) = listOf(usage(c), overlay(c), battery(c)).count { it }
    fun on(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE).getBoolean("on", false)

    fun sync(c: Context) {
        val intent = Intent(c, GuardService::class.java)
        if (FocusLock.ready(c) && (on(c) || Sleep.tonight(c) != null || FocusLock.active(c) || SiteFilter.enabled(c))) {
            runCatching { c.startForegroundService(intent) }
        } else {
            c.stopService(intent)
        }
    }

    fun turnOn(c: Context): Boolean {
        if (!FocusLock.ready(c)) return false
        c.getSharedPreferences("guard", Context.MODE_PRIVATE).edit().putBoolean("on", true).apply()
        c.startForegroundService(Intent(c, GuardService::class.java))
        return true
    }
}
