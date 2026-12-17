package com.haps.app.domain

/**
 * افزایش تدریجی مطالعه. هدفِ خود کاربر سقف است؛ استاد یک «هدف این هفته» می‌سازد که از عادت واقعی شروع می‌شود.
 * همه چیز به دقیقه در روز.
 */
object StudyPlanner {
    const val STEP = 15
    const val MIN = 30
    private const val WEEK = 7

    data class Step(val target: Int, val why: String)

    /** [days] مطالعه‌ی روزهای تمام‌شده، قدیمی‌تر اول (روز بدون مطالعه = صفر) */
    fun start(days: List<Int>, goal: Int): Step? {
        if (days.size < WEEK || goal < MIN) return null
        val studied = days.takeLast(WEEK).filter { it > 0 }.sorted()
        if (studied.size < 3) return null
        val usual = studied[studied.size / 2] / STEP * STEP
        if (usual >= goal) return null
        return Step((usual + STEP).coerceIn(MIN, goal), "از عادت واقعی‌ات شروع می‌کنیم، فقط کمی بیشتر.")
    }

    /** [since] = روزهای تمام‌شده از وقتی [target] برقرار است. هر ۷ روز یک تصمیم. */
    fun adjust(target: Int, goal: Int, since: List<Int>): Step? {
        if (target > goal) return Step(goal, "هدفت رو کمتر کردی؛ من هم هماهنگ شدم.")
        if (since.size < WEEK) return null
        val met = since.takeLast(WEEK).count { it >= target * 9 / 10 }
        return when {
            met >= 5 && target < goal -> Step(minOf(target + STEP, goal), "$met روز از ۷ روز رسیدی؛ $STEP دقیقه بیشتر.")
            met <= 1 && target > MIN -> Step(maxOf(target - STEP, MIN), "هفته‌ی سختی بود؛ کمی سبک‌ترش کردم.")
            else -> null
        }
    }
}
