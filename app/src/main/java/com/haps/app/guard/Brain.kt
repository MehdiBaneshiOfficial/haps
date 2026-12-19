package com.haps.app.guard

import android.content.Context
import java.time.Instant
import java.time.ZoneId

/**
 * یادگیری ساده روی خود گوشی (bandit): چند نوع دخالت را امتحان می‌کند
 * و آن را که برای همین کاربر نتیجه‌ی بهتری دارد بیشتر به کار می‌برد.
 */
object Brain {
    enum class Move(val title: String) { ASK("سؤال ساده"), PAUSE("مکث ده‌ثانیه‌ای"), INTENT("نوشتن هدف"), SHORT("سقف پنج‌دقیقه") }
    data class Plan(val move: Move, val strict: Boolean, val used: Int, val budget: Int)

    private fun prefs(c: Context) = c.getSharedPreferences("brain", Context.MODE_PRIVATE)
    private fun at(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())

    private fun rate(c: Context, m: Move): Double {
        val p = prefs(c)
        return (p.getInt("win_$m", 0) + 1.0) / (p.getInt("try_$m", 0) + 2.0)
    }

    fun learn(c: Context, m: Move, good: Boolean) {
        val p = prefs(c)
        p.edit().putInt("try_$m", p.getInt("try_$m", 0) + 1)
            .putInt("win_$m", p.getInt("win_$m", 0) + if (good) 1 else 0).apply()
    }

    fun plan(c: Context, pkg: String, consumed: Int? = null, dailyBudget: Int? = null): Plan {
        val now = at(System.currentTimeMillis())
        val today = now.toLocalDate()
        val rows = c.getSharedPreferences("guard", Context.MODE_PRIVATE).getString("log", "").orEmpty().lines()
            .mapNotNull {
                val p = it.split('|')
                if (p.size < 4) null else runCatching { Triple(at(p[0].toLong()), p, p[2].toInt()) }.getOrNull()
            }
        val week = rows.filter { it.first.toLocalDate() >= today.minusDays(7) && it.first.toLocalDate() < today }
        // هدف امروز: ده درصد کمتر از میانگین روزهای اخیر
        val days = week.map { it.first.toLocalDate() }.distinct().size
        val budget = dailyBudget ?: if (days == 0) 60 else (week.sumOf { it.third } * 9 / 10 / days).coerceIn(15, 180)
        val used = consumed ?: rows.filter { it.first.toLocalDate() == today }.sumOf { it.third }
        // خطر: سهم «حیف شد» در همین اپ و همین حوالی ساعت
        val near = rows.filter { it.second[1] == pkg && Math.floorMod(it.first.hour - now.hour + 1, 24) <= 2 }
        val risk = (near.count { it.second[3] == "false" } + 1.0) / (near.size + 2.0)
        val strict = used >= budget || risk >= 0.65
        val options = when {
            strict -> listOf(Move.PAUSE, Move.INTENT, Move.SHORT)
            risk < 0.35 -> listOf(Move.ASK)
            else -> Move.values().toList()
        }
        val move = if (Math.random() < 0.15) options.random() else options.maxByOrNull { rate(c, it) }!!
        return Plan(move, strict, used, budget)
    }

    private fun todayKey() = "goal_${java.time.LocalDate.now()}"
    fun goal(c: Context) = prefs(c).getString(todayKey(), "").orEmpty()
    fun setGoal(c: Context, g: String) = prefs(c).edit().putString(todayKey(), g.trim()).apply()

    data class Score(val total: Int, val time: Int, val worth: Int, val level: String)

    /** null یعنی امروز هنوز هیچ ورودی ثبت نشده؛ در این حالت نباید امتیازی (و مخصوصاً ۱۰۰) نشان داد. */
    fun scoreData(c: Context): Score? {
        val today = java.time.LocalDate.now()
        val rows = c.getSharedPreferences("guard", Context.MODE_PRIVATE).getString("log", "").orEmpty().lines()
            .map { it.split('|') }
            .filter { it.size >= 4 && it[0].toLongOrNull()?.let { t -> at(t).toLocalDate() == today } == true }
        if (rows.isEmpty()) return null
        val budget = plan(c, "").budget
        val used = rows.sumOf { it[2].toIntOrNull() ?: 0 }
        val time = if (used <= budget) 60 else 60 * budget / used
        val worth = 40 * rows.count { it[3] == "true" } / rows.size
        val total = time + worth
        val level = when { total >= 85 -> "عالی"; total >= 65 -> "روی مسیر"; else -> "جای بهتر شدن هست" }
        return Score(total, time, worth, level)
    }

    /** متن کوتاه برای منوها؛ بدون داده، هیچ عددی در آن نیست. */
    fun score(c: Context): String {
        val s = scoreData(c) ?: return "امتیاز تمرکز امروز: هنوز داده‌ای نیست"
        return "امتیاز تمرکز امروز: ${s.total} از ۱۰۰ (${s.level})\nزمان: ${s.time} از ۶۰ • ارزش ورودها: ${s.worth} از ۴۰"
    }

    /** کار کوچکِ جایگزین */
    fun swap() = listOf("یک لیوان آب بخور.", "دو دقیقه کشش بده.", "یک صفحه کتاب بخون.",
        "پنج نفس آرام بکش.", "میزت رو مرتب کن.", "یک خط از چیزی که امروز یاد گرفتی بنویس.").random()

    fun insight(c: Context): String {
        val tried = Move.values().filter { prefs(c).getInt("try_$it", 0) >= 3 }
        val best = tried.maxByOrNull { rate(c, it) } ?: return "هنوز دارم روشِ مناسبِ تو رو پیدا می‌کنم."
        return "تا اینجا «${best.title}» روی تو بهتر از بقیه جواب داده."
    }
}
