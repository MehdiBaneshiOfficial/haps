package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserProfileTest {
    private fun e(day: Long, a: Int, b: Int, c: ActivityCategory) =
        TimeEntryEntity(title = "x", category = c, dateEpochDay = day, startMinute = a, endMinute = b)

    @Test fun emptyDataKnowsNothing() {
        val p = UserProfile.build(emptyList(), emptyList(), 100)
        assertNull(p.bedMinute)
        assertNull(p.studyPerDay)
        assertEquals(0, p.knowledge)
    }

    @Test fun joinsNightsAcrossMidnightAndAveragesStudy() {
        val list = (90L until 100L).flatMap { d ->
            listOf(
                e(d, 1430, 1440, ActivityCategory.SLEEP), e(d + 1, 0, 420, ActivityCategory.SLEEP),
                e(d, 600, 660, ActivityCategory.STUDY),
            )
        }
        val p = UserProfile.build(emptyList(), list, 100)
        assertEquals(1430, p.bedMinute)
        assertEquals(420, p.wakeMinute)
        assertEquals(430, p.sleepMinutes)
        assertEquals(60, p.studyPerDay)
        assertEquals(100, p.studyDaysPercent)
    }
}
