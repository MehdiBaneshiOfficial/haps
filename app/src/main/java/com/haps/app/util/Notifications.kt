package com.haps.app.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifications {
    const val CHANNEL_TIMER = "timer"
    const val CHANNEL_REMINDERS = "reminders"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, "تایمر", NotificationManager.IMPORTANCE_LOW).apply {
                description = "نوتیفیکیشن دائمی تایمر در حال اجرا"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "یادآور فعالیت‌ها", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "یادآوری شروع فعالیت‌های برنامه"
            },
        )
    }
}
