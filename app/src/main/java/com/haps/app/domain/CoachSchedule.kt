package com.haps.app.domain

/** همین حالا کدام اعلان‌های خودجوشِ [NoticeCatalog] وقتشان است. خالص و قابل تست. */
object CoachSchedule {
    val MILESTONES = setOf(100, 60, 30, 14, 7, 3, 1)

    data class State(
        val minute: Int,
        val friday: Boolean = false,
        val doneMinutes: Int = 0,
        val goalMinutes: Int = 240,
        val streak: Int = 0,
        val daysToExam: Int = 0,
        val hasMissed: Boolean = false,
    )

    /** حد زنجیره: نصف هدف روزانه، حداقل ۳۰ دقیقه */
    fun streakMinimum(goal: Int) = maxOf(goal / 2, 30)

    fun due(s: State): List<String> = buildList {
        if (s.minute in 390 until 660) add("morning")
        if (s.hasMissed) add("missed")
        if (s.goalMinutes > 0 && s.doneMinutes >= s.goalMinutes) add("goal")
        if (s.minute in 1230 until 1380 && s.streak >= 3 && s.doneMinutes < streakMinimum(s.goalMinutes)) add("streak")
        if (s.minute in 1290 until 1380) add("evening")
        if (s.minute in 600 until 720 && s.daysToExam in MILESTONES) add("milestone")
        if (s.friday && s.minute in 1260 until 1380) add("weekly")
    }

    /** آیا [minute] در [length] دقیقه‌ی بعد از [from] است (با عبور از نیمه‌شب) */
    fun within(minute: Int, from: Int, length: Int) = Math.floorMod(minute - from, 1440) < length
}
