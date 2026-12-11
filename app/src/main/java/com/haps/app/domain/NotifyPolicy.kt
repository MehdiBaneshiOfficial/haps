package com.haps.app.domain

/**
 * When the Phoenix may speak unprompted (coach messages, summaries). Start-of-block reminders and the running
 * timer are things the user planned or started themselves, so they are never held back by these rules.
 */
object NotifyPolicy {
    const val DAILY_CAP = 4
    const val QUIET_FROM = 23 * 60
    const val QUIET_TO = 6 * 60

    fun inQuietHours(minuteOfDay: Int, from: Int = QUIET_FROM, to: Int = QUIET_TO): Boolean =
        if (from > to) minuteOfDay >= from || minuteOfDay < to else minuteOfDay in from until to

    fun canSpeak(minuteOfDay: Int, sentToday: Int, from: Int = QUIET_FROM, to: Int = QUIET_TO, cap: Int = DAILY_CAP): Boolean =
        sentToday < cap && !inQuietHours(minuteOfDay, from, to)
}
