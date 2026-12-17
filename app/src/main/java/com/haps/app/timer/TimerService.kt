package com.haps.app.timer

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.haps.app.MainActivity
import com.haps.app.domain.TimerMath
import com.haps.app.util.Alarms
import com.haps.app.util.LocalSettings
import com.haps.app.util.Notifications
import com.haps.app.reminders.NotificationAppearance
import com.haps.app.ui.components.PhoenixMood

/**
 * Foreground service of the running timer: ongoing notification with a chronometer and a stop action,
 * plus three sounds (start, almost done, done). The two later sounds are driven by exact alarms so they
 * still fire when the phone is asleep.
 */
class TimerService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP || action == ACTION_COMPLETE) {
            val active = TimerController.session.value
            val expected = intent.getLongExtra(EXTRA_SESSION_START, -1L)
            if (active == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            if (expected != active.startMillis || TimerController.stop(this, complete = action == ACTION_COMPLETE) == null) {
                return START_STICKY
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val session = TimerController.session.value
        // A foreground start must always call startForeground, even if there is nothing left to show.
        startForegroundCompat(build(session, overtime = false))
        if (session == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val now = System.currentTimeMillis()
        val endAt = session.startMillis + session.plannedMinutes * 60_000L
        val warnAt = endAt - TimerMath.warnLeadSeconds(session.plannedMinutes) * 1000L

        when (action) {
            ACTION_START -> beep(Sound.START)
            ACTION_NEAR -> beep(Sound.NEAR)
            ACTION_END -> {
                beep(Sound.END)
                notify(build(session, overtime = true))
            }
        }
        if (now >= endAt) notify(build(session, overtime = true))

        // (Re)arm what is still ahead. Alarms of the same request code replace each other, so this is idempotent.
        if (TimerMath.warnLeadSeconds(session.plannedMinutes) > 0 && warnAt > now) {
            Alarms.schedule(this, warnAt, alarmIntent(this, ACTION_NEAR, REQ_NEAR))
        }
        if (endAt > now) Alarms.schedule(this, endAt, alarmIntent(this, ACTION_END, REQ_END))
        return START_STICKY
    }

    override fun onDestroy() {
        cancelAlarms(this)
        super.onDestroy()
    }

    private fun startForegroundCompat(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    @Suppress("MissingPermission")
    private fun notify(n: Notification) {
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, n)
    }

    private fun build(s: TimerSession?, overtime: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(MainActivity.EXTRA_OPEN, "timer"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun actionIntent(action: String, session: TimerSession): PendingIntent = PendingIntent.getService(
            this, REQ_STOP, Intent(this, TimerService::class.java).setAction(action)
                .setData(android.net.Uri.parse("haps-timer:${session.startMillis}"))
                .putExtra(EXTRA_SESSION_START, session.startMillis),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationAppearance.apply(
            NotificationCompat.Builder(this, Notifications.CHANNEL_TIMER), this, s?.title ?: "تایمر",
            if (overtime) "زمان برنامه‌ریزی‌شده تمام شد؛ تایمر ادامه دارد" else "تایمر در حال اجراست",
            if (overtime) PhoenixMood.BREAK else PhoenixMood.FOCUSED, compact = false,
        ).setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (s != null) {
            b.addAction(0, if (s.activityId != null) "ادامه بعداً" else "توقف و ثبت", actionIntent(ACTION_STOP, s))
            if (s.activityId != null) b.addAction(0, "انجام شد", actionIntent(ACTION_COMPLETE, s))
            b.setUsesChronometer(true).setShowWhen(true).setWhen(s.startMillis)
        }
        return b.build()
    }

    private enum class Sound { START, NEAR, END }

    private fun beep(sound: Sound) {
        if (!LocalSettings.timerSound.value) return
        val (tone, ms) = when (sound) {
            Sound.START -> ToneGenerator.TONE_PROP_ACK to 250
            Sound.NEAR -> ToneGenerator.TONE_PROP_BEEP2 to 400
            Sound.END -> ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 1200
        }
        runCatching {
            val gen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            gen.startTone(tone, ms)
            Handler(Looper.getMainLooper()).postDelayed({ gen.release() }, ms + 200L)
        }
    }

    companion object {
        const val ACTION_START = "com.haps.app.timer.START"
        const val ACTION_RESUME = "com.haps.app.timer.RESUME"
        const val ACTION_STOP = "com.haps.app.timer.STOP"
        const val ACTION_COMPLETE = "com.haps.app.timer.COMPLETE"
        const val ACTION_NEAR = "com.haps.app.timer.NEAR"
        const val ACTION_END = "com.haps.app.timer.END"
        private const val NOTIFICATION_ID = 1
        private const val REQ_NEAR = 11
        private const val REQ_END = 12
        private const val REQ_STOP = 13
        private const val EXTRA_SESSION_START = "session_start"

        private fun alarmIntent(context: Context, action: String, request: Int): PendingIntent =
            PendingIntent.getForegroundService(
                context, request, Intent(context, TimerService::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        private fun cancelAlarms(context: Context) {
            Alarms.cancel(context, alarmIntent(context, ACTION_NEAR, REQ_NEAR))
            Alarms.cancel(context, alarmIntent(context, ACTION_END, REQ_END))
        }
    }
}
