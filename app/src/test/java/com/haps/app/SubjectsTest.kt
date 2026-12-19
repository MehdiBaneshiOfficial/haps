package com.haps.app

import com.haps.app.data.ActivityCategory
import com.haps.app.data.RecurrenceRuleEntity
import com.haps.app.domain.ExamCountdown
import com.haps.app.domain.RecurrenceEngine
import com.haps.app.domain.Subjects
import com.haps.app.domain.TaskTitle
import com.haps.app.domain.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectsTest {
    @Test fun everyTrackHasUniqueIdsAndNames() {
        for (t in Track.entries) {
            val d = Subjects.defaults(t)
            assertTrue(d.size >= 8)
            assertEquals(d.size, d.map { it.id }.toSet().size)
            assertEquals(d.size, d.map { it.name }.toSet().size)
        }
    }

    @Test fun defaultsIncludeTrackSpecificAndCommonBooks() {
        val math = Subjects.defaults(Track.MATH).map { it.id }.toSet()
        val science = Subjects.defaults(Track.SCIENCE).map { it.id }.toSet()
        val humanities = Subjects.defaults(Track.HUMANITIES).map { it.id }.toSet()
        assertTrue(math.containsAll(listOf("calculus", "probability", "discrete", "lab")))
        assertTrue(science.containsAll(listOf("biology", "geology", "lab")))
        assertTrue(humanities.containsAll(listOf("literary_sciences", "logic", "philosophy")))
        assertTrue("biology" !in math)
        assertTrue("calculus" !in science)
        assertTrue("lab" !in humanities)
        assertTrue(math.intersect(science).intersect(humanities).containsAll(
            listOf("writing", "environment", "defense", "health", "family", "english_workbook"),
        ))
    }

    @Test fun oldHardCodedIdsStillResolve() {
        for (id in listOf("math", "physics", "chemistry", "biology", "literature", "arabic", "religion", "english")) {
            assertTrue(Subjects.legacyName(id) != null)
        }
        assertEquals("سایر", Subjects.legacyName("other"))
        assertNull(Subjects.legacyName("c123"))
    }

    @Test fun humanitiesMathIsStatistics() {
        assertEquals("ریاضی و آمار", Subjects.defaults(Track.HUMANITIES).first { it.id == "math" }.name)
        assertEquals("ریاضی", Subjects.defaults(Track.MATH).first { it.id == "math" }.name)
    }

    @Test fun newIdAvoidsTakenIds() {
        val a = Subjects.newId(1000, emptySet())
        val b = Subjects.newId(1000, setOf(a))
        assertNotEquals(a, b)
    }

    @Test fun nextColorPrefersUnused() {
        assertEquals(Subjects.PALETTE[0], Subjects.nextColor(emptyList()))
        assertEquals(Subjects.PALETTE[1], Subjects.nextColor(listOf(Subjects.PALETTE[0])))
        assertEquals(Subjects.PALETTE[0], Subjects.nextColor(Subjects.PALETTE))
    }

    @Test fun autoTitle() {
        assertEquals("شیمی · 20 تست", TaskTitle.auto("شیمی", "test", 20))
        assertEquals("شیمی · مرور", TaskTitle.auto("شیمی", "review", 20))
        assertEquals("شیمی", TaskTitle.auto("شیمی", null, 20))
        assertEquals("", TaskTitle.auto(null, "test", 20))
    }

    @Test fun seriesKeepsStudyFields() {
        val rule = RecurrenceRuleEntity(
            id = 1, title = "شیمی · 20 تست", startMinute = 480, endMinute = 540, category = ActivityCategory.STUDY,
            weekdayMask = 1, fromEpochDay = 100, subject = "chemistry", taskType = "test", quantity = 20,
        )
        val a = RecurrenceEngine.toActivity(rule, 100)
        assertEquals("chemistry", a.subject)
        assertEquals("test", a.taskType)
        assertEquals(20, a.quantity)
        assertEquals("chemistry", RecurrenceEngine.applyRule(a.copy(subject = null), rule).subject)
    }

    @Test fun examCountdown() {
        assertNull(ExamCountdown.daysLeft(null, 100))
        assertEquals(50, ExamCountdown.daysLeft(150, 100))
        assertEquals(0, ExamCountdown.daysLeft(90, 100))
        assertEquals(150, ExamCountdown.parseDays("۱۵۰"))
        assertEquals(30, ExamCountdown.parseDays(" 30 "))
        assertNull(ExamCountdown.parseDays("abc"))
        assertNull(ExamCountdown.parseDays("5000"))
    }
}
