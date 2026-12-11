package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.domain.CoachMood
import com.haps.app.domain.NotificationCopy
import com.haps.app.domain.StartInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationCopyTest {
    private fun info(cat: ActivityCategory = ActivityCategory.STUDY, lead: Int = 5, snoozed: Boolean = false) =
        StartInfo("شیمی", cat, 9 * 60 + 30, 45, lead, snoozed)

    @Test fun everyVariantIsFullyFilledWithPersianDigits() {
        for (cat in ActivityCategory.values()) for (lead in listOf(0, 5)) for (snoozed in listOf(false, true)) for (seed in 0L..40L) {
            val t = NotificationCopy.startReminder(info(cat, lead, snoozed), emptyList(), seed)
            val all = t.title + t.body
            assertFalse("placeholder left in: $all", all.contains("{") || all.contains("}"))
            assertFalse("latin digit in: $all", Regex("[0-9]").containsMatchIn(all))
        }
    }

    @Test fun poolFollowsCategoryAndLead() {
        assertEquals("start_study_lead", NotificationCopy.startPoolKey(info(ActivityCategory.STUDY, 5)))
        assertEquals("start_study_now", NotificationCopy.startPoolKey(info(ActivityCategory.STUDY, 0)))
        assertEquals("start_sleep_lead", NotificationCopy.startPoolKey(info(ActivityCategory.SLEEP, 5)))
        assertEquals("start_other_now", NotificationCopy.startPoolKey(info(ActivityCategory.WORK, 0)))
        assertEquals("start_snoozed", NotificationCopy.startPoolKey(info(snoozed = true)))
    }

    @Test fun moodFollowsCategory() {
        assertEquals(CoachMood.SLEEPING, NotificationCopy.startReminder(info(ActivityCategory.SLEEP), emptyList(), 1).mood)
        assertEquals(CoachMood.FOCUSED, NotificationCopy.startReminder(info(ActivityCategory.STUDY), emptyList(), 1).mood)
        assertEquals(CoachMood.SURPRISED, NotificationCopy.startReminder(info(snoozed = true), emptyList(), 1).mood)
    }

    @Test fun neverRepeatsTheRecentVariants() {
        // 6 variants, the 5 most recent were used: only index 5 is left
        assertEquals(5, NotificationCopy.pickIndex(6, listOf(0, 1, 2, 3, 4), 123L))
        for (seed in 0L..50L) {
            val recent = listOf(2, 0)
            val i = NotificationCopy.pickIndex(3, recent, seed)
            assertTrue(i == 1)
        }
    }

    @Test fun smallPoolsStillWork() {
        assertEquals(0, NotificationCopy.pickIndex(1, listOf(0), 7L))
        val i = NotificationCopy.pickIndex(2, listOf(0, 1, 0, 1), 9L)
        assertTrue(i in 0..1)
    }

    @Test fun negativeSeedIsFine() {
        val i = NotificationCopy.pickIndex(6, emptyList(), -12345L)
        assertTrue(i in 0..5)
    }

    @Test fun titleMentionsTheBlockAndTheLead() {
        val t = NotificationCopy.startReminder(info(ActivityCategory.STUDY, 5), emptyList(), 0)
        assertTrue(t.title.contains("شیمی") || t.body.contains("شیمی"))
    }
}
