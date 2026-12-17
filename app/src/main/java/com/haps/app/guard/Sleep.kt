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
    fun set(c: Context, current: Int, goal: Int) {
        prefs(c).edit().putInt("bedGoal", goal).remove("bedOptOut").remove("bedDay").apply()
        save(c, current, "از ساعتی که خودت گفتی شروع می‌کنیم.")
    }

    fun off(c: Context) = prefs(c).edit().remove("bedTarget").remove("bedDay").remove("bedWhy")
        .putBoolean("bedOptOut", true).apply()

    /** ساعت خاموشی امشب، یا null اگر برنامه خاموش است */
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
        val app = c.applicationContext as HapsApp
        val today = LocalDate.now()
        val data = app.repository.observeRange(today.minusDays(28), today).first()
        val nights = SleepPlanner.nights(UserProfile.nights(StatsEngine.spans(data.activities, data.entries)))
        val current = tonight(c)
        val step = when {
            current != null -> SleepPlanner.adjust(current, goal(c), prefs(c).getLong("bedSince", 0), nights)
            prefs(c).getBoolean("bedOptOut", false) -> null
            else -> SleepPlanner.start(nights, goal(c))
        } ?: return
        save(c, step.target, step.why)
    }

    /** آیا الان وقت خاموشی است؟ (۷ ساعت از ساعت خاموشی) */
    fun active(c: Context): Boolean {
        val bed = tonight(c) ?: return false
        val t = LocalDateTime.now()
        return (fromNoon(t.hour * 60 + t.minute) - fromNoon(bed) + 1440) % 1440 < 420
    }

    fun text(m: Int) = "%02d:%02d".format(m / 60, m % 60)
}
