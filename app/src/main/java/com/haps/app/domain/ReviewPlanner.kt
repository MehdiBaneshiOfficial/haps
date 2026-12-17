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
        return place(today, originalStart, length(originalLength), OFFSETS, day)
    }

    /** Find a slot for a single adaptive review, starting on its due date. */
    fun next(due: Long, earliestMinute: Int = DAY_START, day: (Long) -> Day): Slot? =
        place(due, 16 * 60, 15, listOf(0), day, earliestMinute).firstOrNull()

    private fun place(
        today: Long, originalStart: Int, len: Int, offsets: List<Int>, day: (Long) -> Day, firstDayStart: Int = DAY_START,
    ): List<Slot> {
        val preferred = originalStart.coerceIn(DAY_START, DAY_END - len)
        val out = mutableListOf<Slot>()
        for (offset in offsets) {
            var d = maxOf(today + offset, out.lastOrNull()?.day?.plus(1) ?: today)
            for (attempt in 0 until 7) {
                val info = day(d)
                val start = if (info.reviews >= MAX_PER_DAY) null else
                    ((preferred..DAY_END - len step 15) + (DAY_START until preferred step 15))
                        .firstOrNull { s -> (d != today || s >= firstDayStart) && info.busy.none { (a, b) -> s < b && s + len > a } }
                if (start != null) { out += Slot(d, start, start + len); break }
                d++
            }
        }
        return out
    }
}
