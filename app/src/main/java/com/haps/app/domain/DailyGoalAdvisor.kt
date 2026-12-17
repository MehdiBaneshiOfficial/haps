package com.haps.app.domain

/**
 * هدف پیشنهادی امروز، از دو بازخورد: چیزی که کاربر صبح انتخاب کرده (هدف آرمانی)
 * و چیزی که تا آخر شب واقعاً خوانده (هدف اجرایی). همه به دقیقه.
 */
object DailyGoalAdvisor {
    const val STEP = 15
    const val MIN = 30
    const val MAX = 900

    data class Record(val weekday: Int, val chosen: Int, val actual: Int)
    data class Suggestion(val minutes: Int, val why: String)

    private fun median(v: List<Int>) = v.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
    private fun round(m: Int, cap: Int) = ((m + STEP / 2) / STEP * STEP).coerceIn(MIN, cap.coerceIn(MIN, MAX))

    /** [history] روزهای تمام‌شده، قدیمی‌تر اول. [cold] وقتی هنوز داده کم است. [cap] سقف نهایی کاربر. */
    fun suggest(history: List<Record>, weekday: Int, cold: Int, cap: Int): Suggestion {
        if (history.size < 3) return Suggestion(round(cold, cap), "هنوز دارم می‌شناسمت؛ اگه زیاد یا کمه، تغییرش بده.")
        val recent = history.takeLast(7)
        val chosen = median(recent.map { it.chosen })
        val lastFive = history.takeLast(5)
        if (lastFive.size == 5 && lastFive.count { it.actual >= it.chosen * 9 / 10 } >= 4)
            return Suggestion(round(chosen + STEP, cap), "این چند روز به قولت عمل کردی؛ یه قدم جلوتر.")
        val same = history.filter { it.weekday == weekday }.takeLast(4)
        val useSame = same.size >= 3
        val real = median((if (useSame) same else recent).map { it.actual })
        // کمی بالاتر از توانِ واقعی، به سمت خواسته‌ی خودِ کاربر
        val stretch = ((chosen - real) / 3).coerceIn(STEP, 45)
        return Suggestion(
            round(real + stretch, cap),
            if (useSame) "این روزِ هفته معمولاً حدود $real دقیقه می‌خونی؛ کمی بیشترش کردم."
            else "این اواخر حدود $real دقیقه در روز خوندی؛ کمی بیشترش کردم.",
        )
    }
}
