package com.haps.app.domain

/**
 * When the Phoenix may speak unprompted. Start-of-block reminders and the running timer are things the user
 * planned or started, so they are never held back by these rules — see [allowsPush].
 */
object NotifyPolicy {
    const val DAILY_CAP = 4
    const val QUIET_FROM = 23 * 60
    const val QUIET_TO = 6 * 60

    fun inQuietHours(minuteOfDay: Int, from: Int = QUIET_FROM, to: Int = QUIET_TO): Boolean =
        if (from > to) minuteOfDay >= from || minuteOfDay < to else minuteOfDay in from until to

    fun canSpeak(minuteOfDay: Int, sentToday: Int, from: Int = QUIET_FROM, to: Int = QUIET_TO, cap: Int = DAILY_CAP): Boolean =
        sentToday < cap && !inQuietHours(minuteOfDay, from, to)

    /**
     * Gate for a push. [focusRunning] holds coach messages and reports until the timer stops;
     * a planned reminder (the user's own block or timer) still comes through.
     */
    fun allowsPush(
        voice: NoticeVoice,
        minuteOfDay: Int,
        coachSentToday: Int,
        focusRunning: Boolean,
        from: Int = QUIET_FROM,
        to: Int = QUIET_TO,
        cap: Int = DAILY_CAP,
    ): PushGate {
        if (voice == NoticeVoice.PLANNED) return PushGate.ALLOW
        if (inQuietHours(minuteOfDay, from, to)) return PushGate.QUIET
        if (focusRunning) return PushGate.FOCUS
        if (voice == NoticeVoice.COACH && coachSentToday >= cap) return PushGate.CAPPED
        return PushGate.ALLOW
    }
}

enum class PushGate { ALLOW, QUIET, CAPPED, FOCUS }
