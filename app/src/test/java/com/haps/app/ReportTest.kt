package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.CategoryReport
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReportTest {
    private val d = LocalDate.of(2026, 12, 1)

    @Test fun doneBlockCountsAndPendingDoesNot() {
        val acts = listOf(
            ActivityEntity(id = 1, title = "a", dateEpochDay = d.toEpochDay(), startMinute = 0, endMinute = 420, category = ActivityCategory.SLEEP, status = ActivityStatus.COMPLETED),
            ActivityEntity(id = 2, title = "b", dateEpochDay = d.toEpochDay(), startMinute = 1320, endMinute = 1440, category = ActivityCategory.SLEEP),
        )
        val days = CategoryReport.days(ActivityCategory.SLEEP, d, d, acts, emptyList())
        assertEquals(420, days[0].minutes)
        assertEquals(540, days[0].plannedMinutes)
        assertEquals(420, CategoryReport.summary(ActivityCategory.SLEEP, days).avgWake)
    }
}
