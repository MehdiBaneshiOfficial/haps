package com.haps.app.domain

/**
 * یادگیری از انتخاب‌های کاربر درباره‌ی پیشنهادهای روزانه، همه روی خود گوشی:
 *  - ساعتِ دلخواه هر درس: از پارت‌هایی که کاربر پذیرفت و جابه‌جا کرد یا انجام داد.
 *  - سقف تعداد پارت: از نرخ پذیرش پیشنهادها در دو هفته‌ی اخیر (پذیرشِ کم = پیشنهادِ سبک‌تر).
 * خالص و بدون Android.
 */
object DayPlanLearner {
    /** سرنوشت یک پارت پیشنهادی در آخر شب */
    const val DONE = 1
    const val LEFT = 0
    const val DELETED = -1
    const val REJECTED = -2

    data class Record(
        val day: Long,
        val subject: String,
        /** ساعتی که استاد پیشنهاد داد (و کاربر پذیرفت) */
        val offeredStart: Int,
        /** پارت را در پیشنهاد نگه داشت یا حذفش کرد */
        val kept: Boolean,
        /** جابه‌جایی ساعت بعد از پذیرش (دقیقه) */
        val movedDelta: Int,
        val outcome: Int,
    )

    data class Learned(val preferredStarts: Map<String, Int>, val maxNew: Int)

    fun learn(records: List<Record>, baseMaxNew: Int): Learned {
        val preferred = mutableMapOf<String, Int>()
        records.groupBy { it.subject }.forEach { (subject, list) ->
            // فقط نمونه‌هایی که چیزی درباره‌ی ساعت می‌گویند: انجام‌شده‌ها و جابه‌جاشده‌ها
            val finals = list.filter { it.kept && (it.outcome == DONE || it.movedDelta != 0) }
                .map { (it.offeredStart + it.movedDelta + 1440) % 1440 }
            if (finals.size >= 2) preferred[subject] = median(finals)
        }

        val days = records.map { it.day }.distinct().sorted().takeLast(14)
        val recent = records.filter { it.day in days }
        val maxNew = if (recent.size < 5) baseMaxNew else {
            val keptShare = recent.count { it.kept }.toFloat() / recent.size
            when {
                keptShare >= 0.6f -> baseMaxNew
                keptShare >= 0.3f -> baseMaxNew - 1
                else -> baseMaxNew - 2
            }
        }
        return Learned(preferred, maxNew.coerceIn(1, baseMaxNew))
    }

    private fun median(v: List<Int>): Int = v.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
}
