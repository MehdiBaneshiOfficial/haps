package com.haps.app.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.annotation.DrawableRes

object Notifications {
    const val CHANNEL_TIMER = "timer"
    const val CHANNEL_REMINDERS = "reminders"
    /** The Phoenix's own messages: suggestions, evening summary, streak guard. */
    const val CHANNEL_COACH = "coach"
    /** Weekly report, countdown milestones: nice to have, never loud. */
    const val CHANNEL_REPORTS = "reports"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, "تایمر", NotificationManager.IMPORTANCE_LOW).apply {
                description = "نوتیفیکیشن دائمی تایمر در حال اجرا"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "شروع برنامه‌ها", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "یادآوری شروع هر بلوک برنامه، با دکمهٔ شروع"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_COACH, "پیشنهادهای ققنوس", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "جمع‌بندی شبانه، نگهبان زنجیره و پیشنهادهای کوتاه"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REPORTS, "گزارش‌ها", NotificationManager.IMPORTANCE_LOW).apply {
                description = "گزارش هفتگی و شمارش معکوس کنکور"
                setShowBadge(false)
            },
        )
    }

    private val mascotCache = HashMap<Int, Bitmap>()

    /** Notifications require a bitmap for the large icon. Draw it from the same vector used in the app. */
    fun mascot(context: Context, @DrawableRes res: Int): Bitmap? {
        synchronized(mascotCache) { mascotCache[res]?.let { return it } }
        return runCatching {
            val icon = ContextCompat.getDrawable(context, res) ?: return@runCatching null
            val bitmap = icon.toBitmap(width = 128, height = 128, config = Bitmap.Config.ARGB_8888)
            synchronized(mascotCache) { mascotCache[res] = bitmap }
            bitmap
        }.getOrNull()
    }
}
