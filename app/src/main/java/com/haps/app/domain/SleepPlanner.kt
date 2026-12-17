package com.haps.app.domain

/**
 * تنظیم تدریجی خواب بر اساس خواب واقعی. ساعت‌ها دقیقه از ۰۰:۰۰.
 * فقط وقتی کاربر واقعاً به ساعت فعلی رسیده باشد یک قدم جلوتر می‌رود؛ اگر خیلی سخت بوده، کمی عقب می‌آید.
 */
object SleepPlanner {
    const val STEP = 15
    const val DEFAULT_GOAL = 23 * 60
    private const val TOLERANCE = 20
    private const val NIGHTS = 3
    private const val FIRST_NIGHTS = 4

    /** [night] = روزی که شب از عصرِ آن شروع می‌شود */
    data class Night(val night: Long, val bedMinute: Int)
    data class Step(val target: Int, val why: String)

    // مبدأ ظهر، تا ساعت‌های دو طرف نیمه‌شب درست مقایسه شوند
    private fun rel(m: Int) = (m + 720) % 1440
    private fun abs(r: Int) = (r + 720) % 1440
    private fun median(v: List<Int>) = v.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }

    fun nights(spans: List<LongArray>): List<Night> =
        spans.map { Night((it[0] - 720) / 1440, (it[0] % 1440).toInt()) }

    /** شروع خودکار: یک قدم زودتر از عادت فعلی. null یعنی داده کم است یا لازم نیست. */
    fun start(nights: List<Night>, goal: Int): Step? {
        if (nights.size < FIRST_NIGHTS) return null
        val usual = median(nights.takeLast(7).map { rel(it.bedMinute) })
        if (usual <= rel(goal) + TOLERANCE) return null
        return Step(abs(maxOf(usual - STEP, rel(goal))), "از عادت فعلی‌ات فقط کمی زودتر شروع می‌کنیم.")
    }

    /** [since] = اولین شبی که [target] فعلی برقرار بوده. null یعنی فعلاً تغییری لازم نیست. */
    fun adjust(target: Int, goal: Int, since: Long, nights: List<Night>): Step? {
        val recent = nights.filter { it.night >= since }.takeLast(NIGHTS)
        if (recent.size < NIGHTS) return null
        val t = rel(target)
        val made = recent.count { rel(it.bedMinute) <= t + TOLERANCE }
        if (made >= 2) {
            val next = maxOf(t - STEP, rel(goal))
            return if (next < t) Step(abs(next), "$made شب از $NIGHTS شب به موقع خوابیدی؛ $STEP دقیقه زودتر.") else null
        }
        val usual = median(recent.map { rel(it.bedMinute) })
        if (made == 0 && usual > t + 45) return Step(abs(minOf(t + STEP, usual)), "این ساعت فعلاً سخت بود؛ کمی آسون‌ترش کردم.")
        return null
    }
}
