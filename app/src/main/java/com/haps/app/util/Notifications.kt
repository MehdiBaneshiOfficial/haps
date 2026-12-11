package com.haps.app.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.haps.app.R
import com.haps.app.domain.CoachMood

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

    /** The Phoenix in the given mood, scaled down for a notification's large icon. Null if it cannot be decoded. */
    fun mascot(context: Context, mood: CoachMood): Bitmap? {
        val res = when (mood) {
            CoachMood.HAPPY -> R.drawable.phoenix_happy
            CoachMood.FOCUSED -> R.drawable.phoenix_focused
            CoachMood.THINKING -> R.drawable.phoenix_thinking
            CoachMood.SLEEPING -> R.drawable.phoenix_sleeping
            CoachMood.READING -> R.drawable.phoenix_reading
            CoachMood.SURPRISED -> R.drawable.phoenix_surprised
        }
        synchronized(mascotCache) { mascotCache[res]?.let { return it } }
        return runCatching {
            val target = 256
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, res, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) sample *= 2
            val full = BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@runCatching null
            val big = maxOf(full.width, full.height)
            val bmp = if (big > target) {
                val k = target.toFloat() / big
                Bitmap.createScaledBitmap(full, (full.width * k).toInt().coerceAtLeast(1), (full.height * k).toInt().coerceAtLeast(1), true)
            } else full
            synchronized(mascotCache) { mascotCache[res] = bmp }
            bmp
        }.getOrNull()
    }
}
