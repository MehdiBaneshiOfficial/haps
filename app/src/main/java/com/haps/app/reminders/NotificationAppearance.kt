package com.haps.app.reminders

import android.content.Context
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.haps.app.R
import com.haps.app.data.ActivityCategory
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.util.Notifications

internal object NotificationAppearance {
    private const val LAPIS = 0xFF354D9B.toInt()

    fun activity(category: ActivityCategory) = when (category) {
        ActivityCategory.SLEEP -> PhoenixMood.SLEEPING
        ActivityCategory.REST -> PhoenixMood.BREAK
        else -> PhoenixMood.REMINDER
    }

    fun coach(id: String, fallback: PhoenixMood) = when (id) {
        "morning", "missed", "replan", "dayplan" -> PhoenixMood.REPLAN
        "goal", "streak", "session_done" -> PhoenixMood.ACHIEVEMENT
        "bedtime", "bedplan" -> PhoenixMood.SLEEPING
        "milestone", "routine", "almost" -> PhoenixMood.REMINDER
        else -> fallback
    }

    /** Use the compact design at standard text sizes. Keep the system's full-text expansion and actions. */
    fun apply(
        builder: NotificationCompat.Builder,
        context: Context,
        title: String,
        body: String,
        pose: PhoenixMood,
        compact: Boolean = true,
    ): NotificationCompat.Builder {
        val summary = body.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        builder.setSmallIcon(R.drawable.ic_stat_haps)
            .setColor(LAPIS)
            .setContentTitle(title)
            .setContentText(summary)
        val mascot = Notifications.mascot(context, pose.res)
        if (mascot != null) builder.setLargeIcon(mascot)

        if (compact) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
            if (context.resources.configuration.fontScale <= 1.15f) {
                val card = RemoteViews(context.packageName, R.layout.notification_haps_compact).apply {
                    if (mascot != null) setImageViewBitmap(R.id.haps_notice_mascot, mascot)
                    else setImageViewResource(R.id.haps_notice_mascot, pose.res)
                    setTextViewText(R.id.haps_notice_title, title)
                    setTextViewText(R.id.haps_notice_body, summary)
                }
                builder.setCustomContentView(card)
            }
        }
        return builder
    }
}
