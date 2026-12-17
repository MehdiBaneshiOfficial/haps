package com.haps.app.domain

/**
 * مرحله‌ی ۶: برنامه‌ی روزانه‌ی پویا. پارت‌های درسی را در ساعت‌های خالیِ امروز می‌چیند،
 * با مرورها، روتین‌ها و برنامه‌های موجود تداخل نمی‌کند و به خاموشی شب نمی‌خورد.
 * خالص و بدون Android؛ دقیقه‌ها از ۰۰:۰۰.
 *
 * قواعد:
 *  - سقفِ پیشنهاد = هدف امروز منهایِ آنچه از قبل برای امروز چیده شده.
 *  - پارت‌های عقب‌افتاده (روزهای قبل) اول و فقط تعداد محدودی در روز پیشنهاد می‌شوند، نه همه یک‌جا.
 *  - بین پارت‌ها استراحت هست و هیچ پارتی روی «taken» (برنامه‌ی فعلی + پارت‌های پیشنهادی قبلی) نمی‌افتد.
 *  - ساعتِ بهتر: اول ساعت دلخواهِ یادگرفته‌شده‌ی همان درس، بعد بهترین بازه‌ی روز کاربر.
 */
object DailyPlanAdvisor {
    /** استراحت بین پارت‌های پشت سر هم */
    const val REST = 10
    /** پارت کوتاه‌تر از این ارزش چیدن ندارد */
    const val MIN_PART = 30
    /** سقف پارت جدید در هر روز، تا برنامه منفجر نشود */
    const val MAX_NEW_PER_DAY = 4
    /** سقف پارت عقب‌افتاده در هر روز */
    const val MAX_BACKLOG_PER_DAY = 3
    /** کوتاه‌ترین بازه‌ی قابل‌تریم برای پر کردن آخرین دقیقه‌های هدف */
    private const val MIN_TRIM = 30

    data class PartSpec(
        val title: String,
        val subject: String?,
        val minutes: Int,
        /** 0 = پارت جدید؛ عدد دیگر = شناسه‌ی پارت عقب‌افتاده‌ای که باید به امروز منتقل شود */
        val activityId: Long = 0,
        /** روزی که پارت عقب‌افتاده از آن مانده؛ null = پارت جدید */
        val backlogDay: Long? = null,
        val taskType: String? = "lesson",
        /** بزرگ‌تر = مهم‌تر (مثلاً درس کم‌خوانده‌شده) */
        val priority: Int = 0,
        /** جمله‌ی «چرا این پارت؟» برای نمایش به کاربر */
        val why: String = "",
    )

    data class Placed(val spec: PartSpec, val start: Int, val end: Int) {
        val minutes: Int get() = end - start
    }

    data class Proposal(
        val parts: List<Placed>,
        val deferred: List<PartSpec>,
        val goalMinutes: Int,
        /** دقایق درسی که از قبل برای امروز چیده شده بود */
        val alreadyPlannedMinutes: Int,
    ) {
        val placedMinutes: Int get() = parts.sumOf { it.minutes }
    }

    /**
     * [busy] هر بازه‌ی امروزی که نباید رویش چید (فعالیت‌های موجود؛ SKIPPEDها از قبل حذف شده‌اند).
     * [bedMinute] خاموشی امشب؛ بعد از نیمه‌شب باشد یعنی شب تا ۲۴:۰۰ ادامه دارد.
     */
    fun plan(
        nowMinute: Int,
        goalMinutes: Int,
        plannedStudyToday: Int,
        wakeMinute: Int?,
        bedMinute: Int?,
        bestPart: DayPart?,
        busy: List<Pair<Int, Int>>,
        newParts: List<PartSpec>,
        backlog: List<PartSpec>,
        preferredStarts: Map<String, Int> = emptyMap(),
        restMinutes: Int = REST,
        maxNew: Int = MAX_NEW_PER_DAY,
        maxBacklog: Int = MAX_BACKLOG_PER_DAY,
    ): Proposal {
        val from = maxOf((nowMinute + 14) / 15 * 15, (wakeMinute ?: 7 * 60) + 15)
        // خاموشیِ بعد از نیمه‌شب یعنی وقتِ امروز تا ۲۴:۰۰ باز است؛ قبل از ۴ صبح فقط تا ۲۴:۰۰.
        val limit = when {
            bedMinute == null -> 22 * 60
            bedMinute < 4 * 60 -> 1440
            else -> bedMinute - 15
        }.coerceIn(from, 1440)

        var remaining = (goalMinutes - plannedStudyToday).coerceAtLeast(0)
        val taken = busy.filter { it.second > it.first }.toMutableList()
        val parts = mutableListOf<Placed>()
        val deferred = mutableListOf<PartSpec>()

        // عقب‌افتاده‌ها (قدیمی‌تر اول) پیش از پارت‌های جدید، و هر دو با سقف تعداد.
        val queue = backlog.sortedBy { it.backlogDay ?: 0 }.take(maxBacklog) +
            newParts.sortedByDescending { it.priority }.take(maxNew)

        for (spec in queue) {
            var minutes = spec.minutes
            if (minutes <= 0) { deferred += spec; continue }
            if (minutes > remaining) {
                minutes = if (remaining >= MIN_TRIM) remaining / 5 * 5 else 0
            }
            if (minutes <= 0) { deferred += spec; continue }
            val start = candidates(from, limit, taken, minutes)
                .minByOrNull { s -> score(s, spec.subject, preferredStarts, bestPart) * 1440L + s }
            if (start == null) { deferred += spec; continue }
            parts += Placed(spec, start, start + minutes)
            remaining -= minutes
            // جای این پارت + استراحتش رزرو می‌شود تا پارت بعدی رویش نیفتد و فاصله بماند
            taken += (start - restMinutes).coerceAtLeast(0) to (start + minutes + restMinutes).coerceAtMost(1440)
        }
        return Proposal(parts, deferred, goalMinutes, plannedStudyToday)
    }

    /** شروع‌های ۱۵ دقیقه‌ایِ ممکن در بازه‌های خالی. */
    private fun candidates(from: Int, limit: Int, taken: List<Pair<Int, Int>>, minutes: Int): List<Int> =
        freeIntervals(from, limit, taken).flatMap { (a, b) ->
            (a..b - minutes step 15).filter { it >= from }
        }

    private fun freeIntervals(from: Int, limit: Int, taken: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        var cursor = from
        taken.sortedBy { it.first }.forEach { (a, b) ->
            if (a > cursor && a < limit) out += cursor to a
            if (b > cursor) cursor = b
        }
        if (cursor < limit) out += cursor to limit
        return out
    }

    /** جریمه‌ی شروع در [s]: ساعتِ یادگرفته‌شده‌ی همین درس، بعد بهترین بازه‌ی روز، بعد زودتر بهتر. */
    private fun score(s: Int, subject: String?, preferred: Map<String, Int>, best: DayPart?): Int {
        val p = subject?.let { preferred[it] }
        return when {
            p != null -> kotlin.math.abs(s - p).coerceAtMost(720)
            best != null -> if (UserProfile.partOf(s) == best) 0 else 240
            else -> 0
        }
    }
}
