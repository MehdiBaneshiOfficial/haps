package com.haps.app.domain

/** مرور فاصله‌دار: ۱، ۳، ۷ و ۳۰ روز بعد، فقط برای پارتی که خود کاربر خواسته. دقیقه‌ها از ۰۰:۰۰. */
object ReviewPlanner {
    val OFFSETS = listOf(1, 3, 7, 30)
    /** سقف مرور در هر روز، تا برنامه منفجر نشود */
    const val MAX_PER_DAY = 3
    const val TITLE_PREFIX = "🔁 مرور: "
    private const val DAY_START = 8 * 60
    private const val DAY_END = 22 * 60

    data class Slot(val day: Long, val start: Int, val end: Int)
    data class Day(val busy: List<Pair<Int, Int>>, val reviews: Int)

    /** یک‌سومِ پارت اصلی، بین ۱۰ تا ۳۰ دقیقه */
    fun length(original: Int) = (original / 3).coerceIn(10, 30)

    /** اگر روزی پر باشد، مرور به روز بعد می‌رود. */
    fun plan(today: Long, originalStart: Int, originalLength: Int, day: (Long) -> Day): List<Slot> {
        val len = length(originalLength)
        val preferred = originalStart.coerceIn(DAY_START, DAY_END - len)
        val out = mutableListOf<Slot>()
        for (offset in OFFSETS) {
            var d = maxOf(today + offset, (out.lastOrNull()?.day ?: today) + 1)
            for (attempt in 0 until 7) {
                val info = day(d)
                val start = if (info.reviews >= MAX_PER_DAY) null else
                    ((preferred..DAY_END - len step 15) + (DAY_START until preferred step 15))
                        .firstOrNull { s -> info.busy.none { (a, b) -> s < b && s + len > a } }
                if (start != null) { out += Slot(d, start, start + len); break }
                d++
            }
        }
        return out
    }
}
