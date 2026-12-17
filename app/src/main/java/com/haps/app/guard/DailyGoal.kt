package com.haps.app.guard

import android.content.Context
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.domain.DailyGoalAdvisor
import com.haps.app.domain.StatsEngine
import com.haps.app.util.LocalSettings
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** هدفِ هر روز: انتخاب‌های کاربر به شکل «روز|دقیقه» نگه داشته می‌شوند. */
object DailyGoal {
    private fun prefs(c: Context) = c.getSharedPreferences("daily_goal", Context.MODE_PRIVATE)
    /** تا ساعت ۴ صبح هنوز «دیروز» است؛ استاد و برنامه‌ی روزانه هم با همین روز کار می‌کنند */
    fun day(): LocalDate = LocalDateTime.now().minusHours(4).toLocalDate()

    private fun choices(c: Context): Map<Long, Int> = prefs(c).getString("log", "").orEmpty().lines().mapNotNull {
        val p = it.split('|')
        runCatching { p[0].toLong() to p[1].toInt() }.getOrNull()
    }.toMap()

    /** برای اینکه صفحه‌ها با هر تغییر تازه شوند */
    val changed = MutableStateFlow(0)

    fun current(c: Context): Int = choices(c)[day().toEpochDay()] ?: StudyGoal.target(c) ?: LocalSettings.studyGoal.value

    fun choose(c: Context, minutes: Int) {
        val all = choices(c) + (day().toEpochDay() to minutes)
        prefs(c).edit().putString("log", all.entries.sortedBy { it.key }.takeLast(60).joinToString("\n") { "${it.key}|${it.value}" }).apply()
        changed.value++
    }

    fun shouldAsk(c: Context) = StudyGoal.enabled(c) && prefs(c).getLong("asked", 0) != day().toEpochDay() &&
        day().toEpochDay() !in choices(c)

    fun markAsked(c: Context) = prefs(c).edit().putLong("asked", day().toEpochDay()).apply()

    suspend fun suggest(c: Context): DailyGoalAdvisor.Suggestion {
        StudyGoal.refresh(c)
        val today: LocalDate = day()
        val data = (c.applicationContext as HapsApp).repository.observeRange(today.minusDays(60), today).first()
        val actual = StatsEngine.spans(data.activities, data.entries).filter { it.cat == ActivityCategory.STUDY }
            .groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.minutes } }
        val history = choices(c).filterKeys { it < today.toEpochDay() }.toSortedMap().map { (d, chosen) ->
            DailyGoalAdvisor.Record(LocalDate.ofEpochDay(d).dayOfWeek.value, chosen, actual[d] ?: 0)
        }
        val cap = LocalSettings.studyGoal.value
        return DailyGoalAdvisor.suggest(history, today.dayOfWeek.value, StudyGoal.target(c) ?: minOf(cap, 120), cap)
    }
}
