package com.haps.app.reminders

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.haps.app.HapsApp
import com.haps.app.domain.ReminderPlanner
import com.haps.app.util.Alarms
import com.haps.app.util.LocalSettings
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Activity reminders with AlarmManager. Only the next reminder is armed; when it fires, [fireDue] posts
 * everything that is due and [scheduleNext] arms the following one. Any change to activities or settings,
 * app start, boot and clock changes call [reschedule].
 */
object Reminders {
    private const val REQUEST = 100
    private const val LOOKAHEAD_DAYS = 7L
    private const val MAX_LATE_MINUTES = 10L
    private val mutex = Mutex()

    private fun zone() = ZoneId.systemDefault()
    private fun toMillis(t: LocalDateTime) = t.atZone(zone()).toInstant().toEpochMilli()
    private fun toTime(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone())

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Fire-and-forget: re-arms the next reminder from the current data and settings. */
    fun reschedule(context: Context) {
        val app = context.applicationContext as HapsApp
        app.appScope.launch { scheduleNext(app) }
    }

    suspend fun scheduleNext(app: HapsApp) = mutex.withLock {
        Alarms.cancel(app, alarmIntent(app))
        if (!LocalSettings.reminderEnabled.value) return@withLock
        val now = LocalDateTime.now()
        val list = app.repository.pendingActivities(now.toLocalDate().minusDays(1), now.toLocalDate().plusDays(LOOKAHEAD_DAYS))
        val next = ReminderPlanner.next(list, LocalSettings.reminderLead.value, now) ?: return@withLock
        Alarms.schedule(app, toMillis(next.triggerAt), alarmIntent(app))
    }

    /** Posts every reminder that became due since the last check (but never anything older than ten minutes). */
    suspend fun fireDue(app: HapsApp) = mutex.withLock {
        val now = LocalDateTime.now()
        val last = toTime(LocalSettings.lastReminderMillis)
        val after = maxOf(last, now.minusMinutes(MAX_LATE_MINUTES))
        LocalSettings.lastReminderMillis = toMillis(now)
        if (!LocalSettings.reminderEnabled.value) return@withLock
        val list = app.repository.pendingActivities(now.toLocalDate().minusDays(1), now.toLocalDate().plusDays(LOOKAHEAD_DAYS))
        val due = ReminderPlanner.due(list, LocalSettings.reminderLead.value, after, now)
        if (due.isEmpty()) return@withLock
        val byId = list.associateBy { it.id }
        due.forEach { r -> byId[r.activityId]?.let { StartNotice.post(app, it, LocalSettings.reminderLead.value) } }
    }
}
