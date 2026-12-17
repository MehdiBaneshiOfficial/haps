package com.haps.app

import com.haps.app.domain.DayPlanLearner
import org.junit.Assert.assertEquals
import org.junit.Test

class DayPlanLearnerTest {
    private fun rec(
        day: Long, subject: String, start: Int, kept: Boolean = true,
        delta: Int = 0, outcome: Int = DayPlanLearner.DONE,
    ) = DayPlanLearner.Record(day, subject, start, kept, delta, outcome)

    @Test fun learnsPreferredStartFromDoneAndMovedParts() {
        val records = listOf(
            rec(100, "math", 540, delta = 60),   // پیشنهاد ۰۹:۰۰، کاربر ۱۰:۰۰ کرد و انجام داد
            rec(101, "math", 540, delta = 60),
            rec(102, "math", 600, delta = 0),
            rec(103, "math", 300, kept = false, outcome = DayPlanLearner.REJECTED), // رد شده؛ ساعتش بی‌اعتبار است
        )
        val learned = DayPlanLearner.learn(records, 4)
        assertEquals(600, learned.preferredStarts["math"]) // میانه‌ی ۶۰۰، ۶۰۰، ۶۰۰
    }

    @Test fun noPreferenceWithTooFewSignals() {
        val records = listOf(
            rec(100, "math", 540, outcome = DayPlanLearner.DONE),
            rec(101, "math", 540, kept = false, outcome = DayPlanLearner.REJECTED),
        )
        assertEquals(null, DayPlanLearner.learn(records, 4).preferredStarts["math"])
    }

    @Test fun highKeptRateKeepsTheCap() {
        val records = (1..10).map { rec(100L + it, "math", 480) }
        assertEquals(4, DayPlanLearner.learn(records, 4).maxNew)
    }

    @Test fun lowKeptRateShrinksThePlan() {
        val records = (1..10).map {
            if (it % 3 == 0) rec(100L + it, "math", 480) else rec(100L + it, "math", 480, kept = false, outcome = DayPlanLearner.REJECTED)
        }
        // ۱۰ نمونه، فقط ۳ پذیرفته → سهم ۰٫۳
        assertEquals(3, DayPlanLearner.learn(records, 4).maxNew)
    }

    @Test fun veryLowKeptRateDropsFarButNotBelowOne() {
        val records = (1..10).map {
            if (it == 5) rec(100L + it, "math", 480) else rec(100L + it, "math", 480, kept = false, outcome = DayPlanLearner.REJECTED)
        }
        assertEquals(2, DayPlanLearner.learn(records, 4).maxNew)
        assertEquals(1, DayPlanLearner.learn(records, 2).maxNew)
    }

    @Test fun fewRecordsKeepTheBaseCap() {
        val records = listOf(rec(100, "math", 480, kept = false, outcome = DayPlanLearner.REJECTED))
        assertEquals(4, DayPlanLearner.learn(records, 4).maxNew)
    }

    @Test fun onlyRecentFourteenDaysCount() {
        // بدون پنجره‌ی ۱۴ روزه سهم پذیرش ۱۰ از ۲۰ (۰٫۵) می‌شد و سقف کم می‌شد
        val recent = (1..10).map { rec(200L + it, "math", 480) }             // همه پذیرفته‌شده
        val old = (1..10).map { rec(50L + it, "math", 480, kept = false, outcome = DayPlanLearner.REJECTED) }
        assertEquals(4, DayPlanLearner.learn(old + recent, 4).maxNew)
    }
}
