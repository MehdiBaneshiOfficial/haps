package com.haps.app.guard

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import com.haps.app.HapsApp
import com.haps.app.domain.SleepPlanner
import com.haps.app.domain.StatsEngine
import com.haps.app.domain.UserProfile
import kotlinx.coroutines.flow.first

/** خاموشی تدریجی و خودکار؛ تصمیم‌ها در [SleepPlanner] گرفته می‌شوند. دقیقه‌ها از ۰۰:۰۰ */
object Sleep {
    private fun prefs(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private fun fromNoon(m: Int) = (m + 720) % 1440          // تا نیمه‌شب مقایسه را خراب نکند

    private fun save(c: Context, target: Int, why: String) = prefs(c).edit()
        .putInt("bedTarget", target).putString("bedWhy", why)
        .putLong("bedSince", LocalDate.now().toEpochDay()).apply()

    /** تنظیم دستی؛ از این به بعد هم خودکار از همین‌جا ادامه می‌دهد */
    @Synchronized
    fun set(c: Context, current: Int, goal: Int, wake: Int) {
        prefs(c).edit().putInt("bedGoal", goal).putInt("bedWake", wake).remove("bedOptOut").remove("bedDay").apply()
        save(c, current, "از ساعتی که خودت گفتی شروع می‌کنیم.")
        GuardStatus.sync(c)
        BedtimeReminder.arm(c)
    }

    @Synchronized
    fun off(c: Context) {
        prefs(c).edit().remove("bedTarget").remove("bedDay").remove("bedWhy")
            .putBoolean("bedOptOut", true).apply()
        BedtimeReminder.cancel(c)
        GuardStatus.sync(c)
    }

    fun wake(c: Context) = prefs(c).getInt("bedWake", 7 * 60)

    /** ساعت خاموشی امشب، یا null اگر برنامه خاموش است */
    @Synchronized
    fun tonight(c: Context): Int? {
        val p = prefs(c)
        if (p.contains("bedTarget")) return p.getInt("bedTarget", 0)
        if (!p.contains("bedDay")) return null
        // برنامه‌ی نسخه‌ی قبل: هر جا رسیده، از همان‌جا ادامه می‌دهد
        val days = (LocalDate.now().toEpochDay() - p.getLong("bedDay", 0)).coerceAtLeast(0)
        val rel = (fromNoon(p.getInt("bedStart", 150)) - 15 * (days / 2).toInt())
            .coerceAtLeast(fromNoon(p.getInt("bedGoal", SleepPlanner.DEFAULT_GOAL)))
        val target = (rel + 720) % 1440
        save(c, target, "")
        p.edit().remove("bedDay").apply()
        return target
    }

    fun why(c: Context) = prefs(c).getString("bedWhy", "").orEmpty()
    fun goal(c: Context) = prefs(c).getInt("bedGoal", SleepPlanner.DEFAULT_GOAL)

    /** با خواب‌های ثبت‌شده، برنامه را خودکار شروع یا تنظیم می‌کند */
    suspend fun refresh(c: Context) {
        val current = tonight(c) ?: return
        val since = prefs(c).getLong("bedSince", 0)
        val app = c.applicationContext as HapsApp
        val today = LocalDate.now()
        val data = app.repository.observeRange(today.minusDays(28), today).first()
        val nights = SleepPlanner.nights(UserProfile.nights(StatsEngine.spans(data.activities, data.entries)))
        synchronized(this) {
            if (tonight(c) != current || prefs(c).getLong("bedSince", 0) != since) return
            val step = SleepPlanner.adjust(current, goal(c), since, nights) ?: return
            if ((wake(c) - step.target + 1440) % 1440 !in 60..960) return
            save(c, step.target, step.why)
            BedtimeReminder.arm(c)
        }
    }

    /** آیا الان وقت خاموشی است؟ (۷ ساعت از ساعت خاموشی) */
    fun active(c: Context): Boolean {
        val bed = tonight(c) ?: return false
        val t = LocalDateTime.now()
        val elapsed = (t.hour * 60 + t.minute - bed + 1440) % 1440
        return elapsed < (wake(c) - bed + 1440) % 1440
    }

    fun text(m: Int) = "%02d:%02d".format(m / 60, m % 60)
}
