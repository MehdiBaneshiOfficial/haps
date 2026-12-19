package com.haps.app.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.haps.app.reminders.NotificationAppearance
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.util.Alarms
import java.time.ZonedDateTime

class BedtimeReminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val bed = Sleep.tonight(context) ?: return
        val now = ZonedDateTime.now()
        val soon = (bed - (now.hour * 60 + now.minute) + 1440) % 1440 in 1..30
        if (intent.action == START) GuardStatus.sync(context)
        if ((intent.action == START && Sleep.active(context)) || (intent.action == WIND_DOWN && soon)) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "برنامهٔ خواب", NotificationManager.IMPORTANCE_DEFAULT))
            val screen = Intent(context, GuardActivity::class.java).putExtra("section", "sleep")
            val open = PendingIntent.getActivity(context, 52, screen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val title = if (intent.action == START) "وقت خاموشی است 🌙" else "نیم ساعت تا خاموشی 🌙"
            val message = if (intent.action == START) "گوشی را کنار بگذار و برای خواب آماده شو."
                else "خاموشی ساعت " + Sleep.text(bed) + " شروع می‌شود."
            val notice = NotificationAppearance.apply(
                NotificationCompat.Builder(context, CHANNEL), context, title, message, PhoenixMood.SLEEPING,
            ).setContentIntent(open).setAutoCancel(true).build()
            if (manager.areNotificationsEnabled()) manager.notify(NOTICE, notice)
        }
        arm(context)
    }

    companion object {
        private const val CHANNEL = "bedtime_schedule"
        private const val START = "com.haps.app.BEDTIME_START"
        private const val WIND_DOWN = "com.haps.app.BEDTIME_WIND_DOWN"
        private const val NOTICE = 53

        private fun alarm(context: Context, action: String) = PendingIntent.getBroadcast(
            context, 0, Intent(context, BedtimeReminder::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
        )

        fun arm(context: Context) {
            val bed = Sleep.tonight(context) ?: return
            val now = ZonedDateTime.now()
            for ((action, minute) in listOf(START to bed, WIND_DOWN to (bed + 1410) % 1440)) {
                val time = now.toLocalDate().atTime(minute / 60, minute % 60)
                val today = time.atZone(now.zone)
                val next = if (today.isAfter(now)) today else time.plusDays(1).atZone(now.zone)
                Alarms.schedule(context, next.toInstant().toEpochMilli(), alarm(context, action))
            }
        }

        fun cancel(context: Context) {
            Alarms.cancel(context, alarm(context, START))
            Alarms.cancel(context, alarm(context, WIND_DOWN))
            context.getSystemService(NotificationManager::class.java).cancel(NOTICE)
        }
    }
}