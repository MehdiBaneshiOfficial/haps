package com.haps.app.guard

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime

data class Routine(val name: String, val start: Int, val length: Int)

object Routines {
    private fun prefs(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toEpochDay()

    fun all(c: Context) = prefs(c).getString("routines", "").orEmpty().lines().mapNotNull {
        val p = it.split('|')
        if (p.size == 3) Routine(p[0], p[1].toInt(), p[2].toInt()) else null
    }

    fun add(c: Context, r: Routine) = save(c, all(c).filter { it.name != r.name } + r)
    fun clear(c: Context) = save(c, emptyList())
    private fun save(c: Context, list: List<Routine>) = prefs(c).edit()
        .putString("routines", list.joinToString("\n") { "${it.name}|${it.start}|${it.length}" }).apply()

    /** روتینی که الان وقتشه و امروز انجام نشده */
    fun due(c: Context): Routine? {
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        return all(c).firstOrNull {
            Math.floorMod(now - it.start, 1440) < it.length && prefs(c).getLong("done_${it.name}", 0) != today()
        }
    }

    fun streak(c: Context, name: String): Int {
        val p = prefs(c)
        return if (today() - p.getLong("done_$name", 0) <= 1) p.getInt("streak_$name", 0) else 0
    }

    /** وقتی زمان کاملِ روتین تمام شد. اگر روتینی در جریان نباشد کاری نمی‌کند. */
    fun complete(c: Context) {
        val p = prefs(c)
        val name = p.getString("routine", null) ?: return
        p.edit().putInt("streak_$name", streak(c, name) + if (p.getLong("done_$name", 0) == today()) 0 else 1)
            .putLong("done_$name", today()).remove("routine").apply()
    }
}
