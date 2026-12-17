package com.haps.app.domain

import com.haps.app.data.ActivityCategory

/** روتین‌هایی که استاد پیشنهاد می‌دهد؛ کوچک شروع می‌شوند و بدون تأیید کاربر چیده نمی‌شوند. */
object RoutineAdvisor {
    data class Idea(val id: String, val title: String, val category: ActivityCategory, val minutes: Int, val why: String)
    data class Suggestion(val idea: Idea, val start: Int)

    val IDEAS = listOf(
        Idea("language", "زبان روزانه", ActivityCategory.STUDY, 20, "زبان با تکرار کوتاهِ هر روز بهتر می‌مونه تا با جلسه‌های طولانیِ گاه‌به‌گاه."),
        Idea("exercise", "ورزش روزانه", ActivityCategory.EXERCISE, 20, "کمی حرکتِ هر روز به خواب و تمرکزت کمک می‌کنه."),
    )

    /**
     * [titles] عنوان روتین‌های فعلی، [busy] بازه‌های پر روزهای پیش رو.
     * ساعتی پیدا می‌شود که بین بیداری و خواب خالی باشد؛ اگر جایی نبود پیشنهادی داده نمی‌شود.
     */
    fun suggest(titles: List<String>, busy: List<Pair<Int, Int>>, wake: Int?, bed: Int?): List<Suggestion> {
        val from = ((wake ?: 7 * 60) + 30).coerceIn(5 * 60, 14 * 60)
        // خوابِ بعد از نیمه‌شب هم روتین را دیرتر از ۲۲ نمی‌برد
        val to = if (bed == null || bed < 12 * 60) 22 * 60 else minOf(bed - 30, 22 * 60)
        val taken = busy.toMutableList()
        return IDEAS.mapNotNull { idea ->
            val word = if (idea.id == "language") "زبان" else "ورزش"
            if (titles.any { word in it }) return@mapNotNull null
            val preferred = if (idea.id == "language") 19 * 60 else 17 * 60
            val start = (from..to - idea.minutes step 15)
                .filter { s -> taken.none { (a, b) -> s < b && s + idea.minutes > a } }
                .minByOrNull { kotlin.math.abs(it - preferred) } ?: return@mapNotNull null
            taken += start to start + idea.minutes
            Suggestion(idea, start)
        }
    }
}
