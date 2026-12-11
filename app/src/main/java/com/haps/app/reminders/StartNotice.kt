package com.haps.app.reminders

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.haps.app.MainActivity
import com.haps.app.R
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.domain.NotificationCopy
import com.haps.app.domain.StartInfo
import com.haps.app.timer.TimerController
import com.haps.app.util.Alarms
import com.haps.app.util.Notifications
import com.haps.app.util.NotifyLog
import com.haps.app.util.fa

/**
 * "Your block starts" notification in the Phoenix's voice, with buttons that do the thing:
 * start the timer, push it back ten minutes, or skip the block.
 */
object StartNotice {
    const val ACTION_START = "com.haps.app.reminders.START_BLOCK"
    const val ACTION_SNOOZE = "com.haps.app.reminders.SNOOZE_BLOCK"
    const val ACTION_SKIP = "com.haps.app.reminders.SKIP_BLOCK"
    const val ACTION_SNOOZE_FIRE = "com.haps.app.reminders.SNOOZE_FIRE"
    const val EXTRA_ID = "activity_id"
    const val SNOOZE_MINUTES = 10

    fun notificationId(activityId: Long) = 1000 + (activityId % 100_000).toInt()

    // Pending intents are told apart by request code (extras do not count), so every (block, button) gets its own.
    private fun requestCode(id: Long, k: Int) = 1_000_000 + (id % 100_000).toInt() * 4 + k

    private fun actionPi(c: Context, action: String, id: Long, k: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, requestCode(id, k),
            Intent(c, ReminderActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    @SuppressLint("MissingPermission")
    fun post(context: Context, a: ActivityEntity, lead: Int, snoozed: Boolean = false) {
        // Already running this very block: nothing to remind about.
        if (TimerController.session.value?.activityId == a.id) return
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return

        val info = StartInfo(a.title, a.category, a.startMinute, (a.endMinute - a.startMinute).coerceAtLeast(1), lead, snoozed)
        val key = NotificationCopy.startPoolKey(info)
        val t = NotificationCopy.startReminder(info, NotifyLog.recent(context, key), System.currentTimeMillis())
        NotifyLog.remember(context, t.poolKey, t.index)

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, Notifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_haps)
            .setContentTitle(t.title)
            .setContentText(t.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(t.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        Notifications.mascot(context, t.mood)?.let { b.setLargeIcon(it) }
        if (a.category != ActivityCategory.SLEEP) b.addAction(0, "▶ شروع", actionPi(context, ACTION_START, a.id, 0))
        b.addAction(0, "${SNOOZE_MINUTES.fa()} دقیقه بعد", actionPi(context, ACTION_SNOOZE, a.id, 1))
        b.addAction(0, "ردش کن", actionPi(context, ACTION_SKIP, a.id, 2))
        nm.notify(notificationId(a.id), b.build())
    }

    fun scheduleSnooze(context: Context, id: Long, minutes: Int) {
        Alarms.schedule(context, System.currentTimeMillis() + minutes * 60_000L, actionPi(context, ACTION_SNOOZE_FIRE, id, 3))
    }
}
