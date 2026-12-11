package com.haps.app.util

import android.content.Context

/** Small bookkeeping for notifications: which text variants were used lately, and how many coach messages went out today. */
object NotifyLog {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("haps_notify", Context.MODE_PRIVATE)

    fun recent(c: Context, key: String): List<Int> =
        (sp(c).getString("recent_$key", "") ?: "").split(',').mapNotNull { it.toIntOrNull() }

    fun remember(c: Context, key: String, index: Int) {
        val l = (recent(c, key) + index).takeLast(6)
        sp(c).edit().putString("recent_$key", l.joinToString(",")).apply()
    }

    fun coachSentToday(c: Context, epochDay: Long): Int =
        if (sp(c).getLong("coach_day", -1L) == epochDay) sp(c).getInt("coach_count", 0) else 0

    fun recordCoachSent(c: Context, epochDay: Long) {
        val n = coachSentToday(c, epochDay) + 1
        sp(c).edit().putLong("coach_day", epochDay).putInt("coach_count", n).apply()
    }
}
