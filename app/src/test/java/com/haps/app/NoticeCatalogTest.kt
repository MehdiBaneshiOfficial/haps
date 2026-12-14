package com.haps.app

import com.haps.app.domain.NoticeCatalog
import com.haps.app.domain.NoticeFacts
import com.haps.app.domain.NoticeStage
import com.haps.app.domain.NoticeVoice
import com.haps.app.domain.NotificationCopy
import com.haps.app.domain.PushGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeCatalogTest {
    @Test fun idsAreUniqueAndEverySampleRendersClean() {
        assertEquals(NoticeCatalog.all.size, NoticeCatalog.all.map { it.id }.toSet().size)
        for (spec in NoticeCatalog.all) {
            val facts = NoticeCatalog.sample(spec.id)
            for ((title, body) in NotificationCopy.variants(spec.id, facts)) {
                val all = title + body
                assertFalse("${spec.id} placeholder: $all", all.contains("{") || all.contains("}"))
                assertFalse("${spec.id} latin digit: $all", Regex("[0-9]").containsMatchIn(all))
                assertTrue("${spec.id} empty", title.isNotBlank() && body.isNotBlank())
            }
            val one = NotificationCopy.render(spec.id, facts, emptyList(), 1L)
            assertEquals(NotificationCopy.poolKey(spec.id, facts), one.poolKey)
        }
    }

    @Test fun morningAndEveningAndMilestoneBranch() {
        assertEquals("morning_exam", NotificationCopy.poolKey("morning", NoticeCatalog.sample("morning")))
        assertEquals("morning_plain", NotificationCopy.poolKey("morning", NoticeFacts(first = "زیست", firstMinute = 8 * 60)))
        assertEquals("morning_empty", NotificationCopy.poolKey("morning", NoticeFacts(subject = "شیمی")))
        assertEquals("evening_next", NotificationCopy.poolKey("evening", NoticeCatalog.sample("evening")))
        assertEquals("evening_open", NotificationCopy.poolKey("evening", NoticeFacts(doneMinutes = 40, goalMinutes = 240)))
        assertEquals("milestone_far", NotificationCopy.poolKey("milestone", NoticeFacts(days = 30)))
        assertEquals("milestone_near", NotificationCopy.poolKey("milestone", NoticeFacts(days = 7)))
        assertEquals("milestone_far", NotificationCopy.poolKey("milestone", NoticeFacts(days = 8)))
        assertEquals("focus_over", NotificationCopy.poolKey("focus", NoticeFacts(name = "شیمی", overMinutes = 12)))
        assertEquals("focus_run", NotificationCopy.poolKey("focus", NoticeCatalog.sample("focus")))
    }

    @Test fun branchesHaveNoLatinDigitsEither() {
        val cases = listOf(
            "morning" to NoticeFacts(first = "زیست", firstMinute = 8 * 60 + 15),
            "morning" to NoticeFacts(subject = "شیمی"),
            "evening" to NoticeFacts(doneMinutes = 10, goalMinutes = 240),
            "milestone" to NoticeFacts(days = 3),
            "focus" to NoticeFacts(name = "فیزیک", overMinutes = 15, lengthMinutes = 50),
        )
        for ((id, facts) in cases) for ((title, body) in NotificationCopy.variants(id, facts)) {
            val all = title + body
            assertFalse(all, all.contains("{") || Regex("[0-9]").containsMatchIn(all))
        }
    }

    @Test fun oneUnpromptedVoiceWinsAndPlannedDoesNotCompete() {
        assertEquals("missed", NoticeCatalog.chooseUnprompted(listOf("evening", "missed", "goal"))?.id)
        assertEquals("streak", NoticeCatalog.chooseUnprompted(listOf("streak", "goal", "morning"))?.id)
        assertEquals("weekly", NoticeCatalog.chooseUnprompted(listOf("weekly", "milestone"))?.id)
        assertNull(NoticeCatalog.chooseUnprompted(listOf("block_now", "almost")))
        assertNull(NoticeCatalog.chooseUnprompted(emptyList()))
    }

    @Test fun onlyBlockRemindersAreOnThePhone() {
        val live = NoticeCatalog.all.filter { it.stage == NoticeStage.ON_PHONE }.map { it.id }
        assertEquals(listOf("block_lead", "block_now", "snooze"), live)
        assertTrue(NoticeCatalog.all.filter { it.id in listOf("morning", "almost", "session_done", "weekly") }.all { it.stage == NoticeStage.DESIGNED })
    }

    @Test fun gatesMatchTheThreeVoices() {
        assertEquals(PushGate.ALLOW, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.PLANNED, 2 * 60, 9, focusRunning = true))
        assertEquals(PushGate.QUIET, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.COACH, 23 * 60, 0, false))
        assertEquals(PushGate.FOCUS, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.COACH, 10 * 60, 0, true))
        assertEquals(PushGate.CAPPED, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.COACH, 10 * 60, 4, false))
        assertEquals(PushGate.ALLOW, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.COACH, 6 * 60, 3, false))
        assertEquals(PushGate.ALLOW, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.REPORT, 21 * 60, 4, false))
        assertEquals(PushGate.QUIET, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.REPORT, 1 * 60, 0, false))
        assertEquals(PushGate.FOCUS, com.haps.app.domain.NotifyPolicy.allowsPush(NoticeVoice.REPORT, 21 * 60, 0, true))
    }

    @Test fun windowsAreTheOnesInTheCopy() {
        assertEquals(listOf(100, 60, 30, 14, 7, 3, 1), NoticeCatalog.Windows.MILESTONE_DAYS)
        assertEquals(6 * 60 + 30, NoticeCatalog.Windows.MORNING_FROM)
        assertEquals(21 * 60 + 30, NoticeCatalog.Windows.EVENING_AT)
        assertEquals(5, NoticeCatalog.Windows.WEEKLY_DOW)
        assertTrue(NoticeCatalog.spec("missed").priority > NoticeCatalog.spec("evening").priority)
    }
}
