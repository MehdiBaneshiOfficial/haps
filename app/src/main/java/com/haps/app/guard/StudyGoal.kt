package com.haps.app.guard

import android.content.Context
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.domain.StatsEngine
import com.haps.app.domain.StudyPlanner
import com.haps.app.util.LocalSettings
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** نگه‌داری «هدف این هفته»؛ تصمیم‌ها در [StudyPlanner] گرفته می‌شوند. */
object StudyGoal {
    private fun prefs(c: Context) = c.getSharedPreferences("study_step", Context.MODE_PRIVATE)

    fun target(c: Context): Int? = prefs(c).getInt("target", 0).takeIf { it > 0 }
    fun why(c: Context) = prefs(c).getString("why", "").orEmpty()
    fun enabled(c: Context) = !prefs(c).getBoolean("off", false)

    fun setEnabled(c: Context, on: Boolean) = prefs(c).edit().clear().putBoolean("off", !on).apply()

    suspend fun refresh(c: Context) {
        if (!enabled(c)) return
        val today = LocalDate.now()
        val day = today.toEpochDay()
        val data = (c.applicationContext as HapsApp).repository.observeRange(today.minusDays(28), today).first()
        val spans = StatsEngine.spans(data.activities, data.entries)
        // از اولین روزی که کاربر چیزی ثبت کرده؛ امروز هنوز تمام نشده
        val first = spans.minOfOrNull { it.day } ?: return
        val perDay = spans.filter { it.cat == ActivityCategory.STUDY }.groupBy { it.day }
            .mapValues { (_, l) -> l.sumOf { it.minutes } }
        fun days(from: Long) = (from until day).map { perDay[it] ?: 0 }
        val goal = LocalSettings.studyGoal.value
        val current = target(c)
        val step = if (current == null) StudyPlanner.start(days(first), goal)
        else StudyPlanner.adjust(current, goal, days(maxOf(prefs(c).getLong("since", day), first)))
        if (step != null) prefs(c).edit().putInt("target", step.target).putString("why", step.why).putLong("since", day).apply()
    }
}
