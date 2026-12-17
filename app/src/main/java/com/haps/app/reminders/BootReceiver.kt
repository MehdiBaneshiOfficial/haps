package com.haps.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.haps.app.HapsApp
import com.haps.app.timer.TimerController
import kotlinx.coroutines.launch

/**
 * Alarms are lost on reboot, app update and clock changes; this arms the next reminder again.
 * After a reboot or an app update a running timer also loses its notification and alarms, so those come back too.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HapsApp
        // goAsync keeps the process alive until the database read and the alarm are done.
        val pending = goAsync()
        CoachNotices.arm(context)
        app.appScope.launch {
            try {
                Reminders.scheduleNext(app)
            } catch (_: Exception) {
                // a failed re-arm is retried the next time the app starts; it must never crash the process
            } finally {
                pending.finish()
            }
        }
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { TimerController.resume(context) }
            if (context.getSharedPreferences("guard", Context.MODE_PRIVATE).getBoolean("on", false)) runCatching {
                context.startForegroundService(Intent(context, com.haps.app.guard.GuardService::class.java))
            }
        }
    }
}
