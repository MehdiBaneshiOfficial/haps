package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity

enum class DayPart(val title: String) { MORNING("صبح"), NOON("ظهر و بعدازظهر"), EVENING("عصر"), NIGHT("شب") }

/**
 * آنچه استاد هاپس از کاربر می‌داند. هر مقدارِ null یعنی «هنوز داده‌ی کافی ندارم»؛
 * تصمیم‌های بعدی (خواب، حجم مطالعه، روتین‌ها) نباید روی حدس ساخته شوند.
 * دقیقه‌ها از ۰۰:۰۰.
 */
data class UserProfile(
    val observedDays: Int,
    val bedMinute: Int?,
    val wakeMinute: Int?,
    /** پراکندگی ساعت خواب (میانگین فاصله از میانه)، به دقیقه */
    val bedSpread: Int?,
    val sleepMinutes: Int?,
    /** میانگین مطالعه در روز، روزهای بدون مطالعه هم حساب می‌شوند */
    val studyPerDay: Int?,
    val studyDaysPercent: Int?,
    val bestPart: DayPart?,
    val completionPercent: Int?,
) {
    /** ۰ تا ۱۰۰: چقدر شناخت کامل شده است */
    val knowledge: Int
        get() {
            val known = listOf(bedMinute, studyPerDay, bestPart, completionPercent).count { it != null }
            return known * 15 + observedDays.coerceAtMost(WINDOW) * 40 / WINDOW
        }

    companion object {
        const val WINDOW = 28
        private const val MIN_NIGHTS = 4
        private const val MIN_DAYS = 5
        private const val MIN_PART_PLANS = 4
        private const val MIN_PLANS = 8

        /** شب‌های کامل (حداقل ۳ ساعت) به دقیقه‌ی مطلق؛ تکه‌های دو طرف نیمه‌شب به هم می‌چسبند. */
        fun nights(spans: List<StatSpan>): List<LongArray> {
            val out = mutableListOf<LongArray>()
            spans.filter { it.cat == ActivityCategory.SLEEP }
                .map { longArrayOf(it.day * 1440 + it.start, it.day * 1440 + it.end) }
                .sortedBy { it[0] }
                .forEach { s ->
                    val last = out.lastOrNull()
                    if (last != null && s[0] - last[1] <= 30) last[1] = maxOf(last[1], s[1]) else out += s
                }
            return out.filter { it[1] - it[0] >= 180 }
        }

        fun partOf(minute: Int): DayPart = when (minute / 60) {
            in 5..11 -> DayPart.MORNING
            in 12..16 -> DayPart.NOON
            in 17..20 -> DayPart.EVENING
            else -> DayPart.NIGHT
        }

        /** فقط روزهای تمام‌شده‌ی پنجره‌ی اخیر (بدون امروز) دیده می‌شوند. */
        fun build(acts: List<ActivityEntity>, entries: List<TimeEntryEntity>, today: Long): UserProfile {
            val from = today - WINDOW
            val past = from until today
            val plans = acts.filter { it.dateEpochDay in past && it.category != ActivityCategory.SLEEP && it.category != ActivityCategory.REST }
            val spans = StatsEngine.spans(acts, entries)
            val logs = spans.filter { it.day in past }
            val days = (plans.map { it.dateEpochDay } + logs.map { it.day }).distinct()
            val observed = days.size
            val span = days.minOrNull()?.let { (today - it).toInt() } ?: 0

            // امروز صبح هم حساب است
            val main = nights(spans.filter { it.day in from..today })
            val enough = main.size >= MIN_NIGHTS
            // ساعت خواب با مبدأ ظهر، تا ۲۳:۵۰ و ۰۰:۱۰ کنار هم بمانند
            val beds = main.map { ((it[0] + 720) % 1440).toInt() }
            val bed = if (enough) median(beds) else null

            val study = logs.filter { it.cat == ActivityCategory.STUDY }
            val studyOk = span >= MIN_DAYS && study.isNotEmpty()

            val studyPlans = plans.filter { it.category == ActivityCategory.STUDY }
            val best = studyPlans.groupBy { partOf(it.startMinute) }
                .filterValues { it.size >= MIN_PART_PLANS }
                .maxByOrNull { (_, l) -> (l.count { it.status == ActivityStatus.COMPLETED } + 1.0) / (l.size + 2) }
                ?.takeIf { (_, l) -> l.any { it.status == ActivityStatus.COMPLETED } }
                ?.key

            return UserProfile(
                observedDays = observed,
                bedMinute = bed?.let { (it + 720) % 1440 },
                wakeMinute = if (enough) median(main.map { (it[1] % 1440).toInt() }) else null,
                bedSpread = bed?.let { m -> beds.sumOf { kotlin.math.abs(it - m) } / beds.size },
                sleepMinutes = if (enough) median(main.map { (it[1] - it[0]).toInt() }) else null,
                studyPerDay = if (studyOk) study.sumOf { it.minutes } / span else null,
                studyDaysPercent = if (studyOk) study.map { it.day }.distinct().size * 100 / span else null,
                bestPart = best,
                completionPercent = if (plans.size >= MIN_PLANS)
                    plans.count { it.status == ActivityStatus.COMPLETED } * 100 / plans.size else null,
            )
        }

        private fun median(v: List<Int>): Int = v.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
    }

    /** جمله‌های «چیزی که از تو می‌دانم» */
    fun facts(): List<String> {
        fun clock(m: Int) = "%02d:%02d".format(java.util.Locale.US, m / 60, m % 60)
        fun dur(m: Int) = if (m < 60) "$m دقیقه" else "${m / 60} ساعت" + if (m % 60 > 0) " و ${m % 60} دقیقه" else ""
        val out = mutableListOf<String>()
        if (bedMinute != null && wakeMinute != null && sleepMinutes != null) {
            out += "🌙 معمولاً حدود ${clock(bedMinute)} می‌خوابی و ${clock(wakeMinute)} بیدار می‌شی (${dur(sleepMinutes)})."
            if (bedSpread != null && bedSpread > 45) out += "ساعت خوابت نامنظمه؛ حدود ${dur(bedSpread)} بالا و پایین می‌شه."
        }
        if (studyPerDay != null) out += "📚 میانگین مطالعه‌ات روزی ${dur(studyPerDay)}ه و $studyDaysPercent٪ روزها درس خوندی."
        if (bestPart != null) out += "⚡ پارت‌های درسیِ ${bestPart.title} رو بیشتر از بقیه تموم می‌کنی."
        if (completionPercent != null) out += "✅ از برنامه‌هایی که می‌چینی $completionPercent٪ رو انجام می‌دی."
        return out
    }
}
