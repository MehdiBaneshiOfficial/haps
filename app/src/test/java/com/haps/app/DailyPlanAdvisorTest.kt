package com.haps.app

import com.haps.app.domain.DailyPlanAdvisor
import com.haps.app.domain.DayPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyPlanAdvisorTest {
    private fun spec(title: String, minutes: Int, subject: String? = null, priority: Int = 0, backlogDay: Long? = null) =
        DailyPlanAdvisor.PartSpec(title = title, subject = subject, minutes = minutes, priority = priority, backlogDay = backlogDay)

    private fun plan(
        nowMinute: Int = 8 * 60,
        goal: Int = 180,
        plannedToday: Int = 0,
        wake: Int? = 7 * 60,
        bed: Int? = 23 * 60,
        best: DayPart? = null,
        busy: List<Pair<Int, Int>> = emptyList(),
        newParts: List<DailyPlanAdvisor.PartSpec> = emptyList(),
        backlog: List<DailyPlanAdvisor.PartSpec> = emptyList(),
        preferred: Map<String, Int> = emptyMap(),
    ) = DailyPlanAdvisor.plan(
        nowMinute, goal, plannedToday, wake, bed, best, busy, newParts, backlog,
        preferredStarts = preferred,
    )

    @Test fun placesInFreeTimeWithRestBetween() {
        val p = plan(
            busy = listOf(600 to 660), // ۱۰ تا ۱۱
            newParts = listOf(spec("ریاضی", 60), spec("شیمی", 60)),
        )
        assertEquals(2, p.parts.size)
        assertEquals(480, p.parts[0].start) // ۰۸:۰۰
        assertEquals(660, p.parts[1].start) // بعد از بلوک پر و استراحت
        // هیچ هم‌پوشانی و کمتر از استراحت فاصله نیست
        assertTrue(p.parts[1].start - p.parts[0].end >= DailyPlanAdvisor.REST)
        p.parts.forEach { assertTrue(it.end <= 1365) } // خاموشی ۲۳:۰۰ با حاشیه
    }

    @Test fun goalCapsThePlan() {
        val p = plan(goal = 60, newParts = listOf(spec("ریاضی", 60), spec("شیمی", 60)))
        assertEquals(1, p.parts.size)
        assertEquals(1, p.deferred.size)
        assertEquals(60, p.placedMinutes)
    }

    @Test fun alreadyPlannedStudyCountsAgainstGoal() {
        val p = plan(plannedToday = 120, newParts = listOf(spec("ریاضی", 60), spec("شیمی", 60)))
        assertEquals(1, p.parts.size) // فقط ۶۰ دقیقه از هدف مانده
    }

    @Test fun backlogFirstAndCapped() {
        val back = (1..5).map { spec("عقب $it", 30, backlogDay = 20_000L + it) }
        val p = plan(goal = 300, backlog = back, newParts = listOf(spec("جدید", 60)))
        assertEquals(DailyPlanAdvisor.MAX_BACKLOG_PER_DAY, p.parts.count { it.spec.backlogDay != null })
        assertEquals(p.parts[0].spec.backlogDay, 20_001L) // قدیمی‌تر اول
        assertEquals(1, p.parts.count { it.spec.backlogDay == null })
    }

    @Test fun prefersBestPartOfDay() {
        val p = plan(best = DayPart.NOON, busy = listOf(600 to 660), newParts = listOf(spec("ریاضی", 60)))
        assertEquals(720, p.parts[0].start) // ۱۲:۰۰ داخل ظهر، نه ۰۸:۰۰
    }

    @Test fun learnedPreferredStartWins() {
        val p = plan(
            best = DayPart.MORNING,
            preferred = mapOf("math" to 19 * 60),
            newParts = listOf(spec("ریاضی", 60, subject = "math")),
        )
        assertEquals(19 * 60, p.parts[0].start)
    }

    @Test fun bedAfterMidnightKeepsEveningOpen() {
        val p = plan(
            nowMinute = 21 * 60, wake = 7 * 60, bed = 30, // خاموشی ۰۰:۳۰
            busy = listOf(0 to 22 * 60),
            newParts = listOf(spec("ریاضی", 60)),
        )
        assertEquals(22 * 60, p.parts[0].start) // ۲۲:۰۰ تا ۲۳:۰۰، قبل از ۲۴:۰۰
    }

    @Test fun noRoomDefersEverything() {
        val p = plan(busy = listOf(0 to 1440), newParts = listOf(spec("ریاضی", 60)))
        assertEquals(0, p.parts.size)
        assertEquals(1, p.deferred.size)
    }

    @Test fun longPartIsTrimmedToRemainingGoal() {
        val p = plan(goal = 90, newParts = listOf(spec("ریاضی", 60), spec("شیمی", 45)))
        assertEquals(2, p.parts.size)
        assertEquals(30, p.parts[1].minutes) // فقط ۳۰ دقیقه از هدف مانده بود
        assertEquals(90, p.placedMinutes)
    }

    @Test fun neglectedSubjectComesFirst() {
        val p = plan(
            goal = 60,
            newParts = listOf(spec("زیست", 60, priority = 0), spec("حسابان", 60, priority = 1)), // حسابان کم‌خوانده‌شده
        )
        assertEquals("حسابان", p.parts[0].spec.title)
    }

    @Test fun neverOverlapsBusyEvenMidDay() {
        val p = plan(
            nowMinute = 10 * 60, wake = 7 * 60,
            busy = listOf(480 to 600, 660 to 900),
            newParts = listOf(spec("ریاضی", 60)),
        )
        assertTrue(p.parts[0].start >= 600 || p.parts[0].end <= 480)
        assertTrue(p.parts[0].start + 60 <= 660 || p.parts[0].start >= 900)
    }
}
