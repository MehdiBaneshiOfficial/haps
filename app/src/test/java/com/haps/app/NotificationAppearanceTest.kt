package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.reminders.NotificationAppearance
import com.haps.app.ui.components.PhoenixMood
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationAppearanceTest {
    @Test fun plannedRemindersMatchTheActivity() {
        assertEquals(PhoenixMood.REMINDER, NotificationAppearance.activity(ActivityCategory.STUDY))
        assertEquals(PhoenixMood.SLEEPING, NotificationAppearance.activity(ActivityCategory.SLEEP))
        assertEquals(PhoenixMood.BREAK, NotificationAppearance.activity(ActivityCategory.REST))
    }

    @Test fun coachUsesSpecificArtworkAndPreservesFallbacks() {
        assertEquals(PhoenixMood.REPLAN, NotificationAppearance.coach("missed", PhoenixMood.SURPRISED))
        assertEquals(PhoenixMood.ACHIEVEMENT, NotificationAppearance.coach("goal", PhoenixMood.HAPPY))
        assertEquals(PhoenixMood.READING, NotificationAppearance.coach("weekly", PhoenixMood.READING))
    }
}
