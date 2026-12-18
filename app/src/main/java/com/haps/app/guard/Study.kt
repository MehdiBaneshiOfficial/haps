package com.haps.app.guard

import android.content.Context
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.TimeEntryEntity
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/** شروع و پایان حالت مطالعه؛ زمان مطالعه در آمار و لیگ ثبت می‌شود. */
object Study {
    private fun prefs(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)

    internal fun recordedThrough(c: Context, now: Long): Long {
        val p = prefs(c)
        return maxOf(p.getLong("studyLastEnd", 0L), minOf(p.getLong("studyUntil", 0L), now))
    }

    fun start(c: Context, minutes: Int, routine: String? = null) {
        end(c)
        val now = System.currentTimeMillis()
        val e = prefs(c).edit().putLong("studyStart", now).putLong("studyUntil", now + minutes * 60_000L)
        if (routine != null) e.putString("routine", routine)
        e.apply()
    }

    /** چند بار صدا زدن بی‌خطر است: فقط اولین بار ثبت می‌کند */
    fun end(c: Context) {
        val p = prefs(c)
        val start = p.getLong("studyStart", 0)
        val until = p.getLong("studyUntil", 0)
        if (until == 0L) return
        val now = System.currentTimeMillis()
        if (now >= until) Routines.complete(c)
        p.edit().remove("studyStart").remove("studyUntil").remove("routine")
            .putLong("studyLastEnd", minOf(now, until)).apply()
        val minutes = ((minOf(now, until) - start) / 60_000L).toInt()
        if (start == 0L || minutes < 1) return
        val t = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault())
        val day = t.toLocalDate().toEpochDay()
        val from = t.hour * 60 + t.minute
        fun entry(d: Long, a: Int, b: Int) = TimeEntryEntity(
            title = "مطالعه", category = ActivityCategory.STUDY, dateEpochDay = d, startMinute = a, endMinute = b)
        val list = mutableListOf(entry(day, from, minOf(from + minutes, 1440)))
        if (from + minutes > 1440) list += entry(day + 1, 0, from + minutes - 1440)
        val app = c.applicationContext as HapsApp
        app.appScope.launch { runCatching { app.repository.db.timeEntryDao().insertAll(list) } }
    }
}
