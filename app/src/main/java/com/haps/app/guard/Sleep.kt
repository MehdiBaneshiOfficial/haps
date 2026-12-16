package com.haps.app.guard

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** خاموشی تدریجی: هر دو شب ۱۵ دقیقه زودتر تا رسیدن به هدف. دقیقه‌ها از ۰۰:۰۰ */
object Sleep {
    private fun prefs(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private fun fromNoon(m: Int) = (m + 720) % 1440          // تا نیمه‌شب مقایسه را خراب نکند
    private fun night(now: LocalDateTime) = now.minusHours(12).toLocalDate().toEpochDay()

    fun set(c: Context, current: Int, goal: Int) = prefs(c).edit()
        .putInt("bedStart", current).putInt("bedGoal", goal)
        .putLong("bedDay", night(LocalDateTime.now())).apply()

    fun off(c: Context) = prefs(c).edit().remove("bedDay").apply()

    /** ساعت خاموشی امشب، یا null اگر برنامه خاموش است */
    fun tonight(c: Context): Int? {
        val p = prefs(c)
        if (!p.contains("bedDay")) return null
        val days = (night(LocalDateTime.now()) - p.getLong("bedDay", 0)).coerceAtLeast(0)
        val rel = (fromNoon(p.getInt("bedStart", 150)) - 15 * (days / 2).toInt())
            .coerceAtLeast(fromNoon(p.getInt("bedGoal", 1320)))
        return (rel + 720) % 1440
    }

    /** آیا الان وقت خاموشی است؟ (۷ ساعت از ساعت خاموشی) */
    fun active(c: Context): Boolean {
        val bed = tonight(c) ?: return false
        val t = LocalDateTime.now()
        return (fromNoon(t.hour * 60 + t.minute) - fromNoon(bed) + 1440) % 1440 < 420
    }

    fun text(m: Int) = "%02d:%02d".format(m / 60, m % 60)
}
