package com.haps.app

import com.haps.app.domain.NotifyPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyPolicyTest {
    @Test fun quietHoursWrapAroundMidnight() {
        assertTrue(NotifyPolicy.inQuietHours(23 * 60 + 30))
        assertTrue(NotifyPolicy.inQuietHours(0))
        assertTrue(NotifyPolicy.inQuietHours(5 * 60 + 59))
        assertFalse(NotifyPolicy.inQuietHours(6 * 60))
        assertFalse(NotifyPolicy.inQuietHours(12 * 60))
        assertFalse(NotifyPolicy.inQuietHours(22 * 60 + 59))
    }

    @Test fun quietHoursWithoutWrap() {
        assertTrue(NotifyPolicy.inQuietHours(13 * 60, from = 13 * 60, to = 15 * 60))
        assertFalse(NotifyPolicy.inQuietHours(15 * 60, from = 13 * 60, to = 15 * 60))
    }

    @Test fun capAndQuietHoursBothBlock() {
        assertTrue(NotifyPolicy.canSpeak(20 * 60, 0))
        assertTrue(NotifyPolicy.canSpeak(20 * 60, NotifyPolicy.DAILY_CAP - 1))
        assertFalse(NotifyPolicy.canSpeak(20 * 60, NotifyPolicy.DAILY_CAP))
        assertFalse(NotifyPolicy.canSpeak(2 * 60, 0))
    }
}
