package com.haps.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.haps.app.HapsApp
import kotlinx.coroutines.launch

/** Alarm target of [Reminders]. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HapsApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                if (intent.action == CoachNotices.ACTION_TICK) CoachNotices.tick(app)
                else {
                    Reminders.fireDue(app)
                    Reminders.scheduleNext(app)
                }
            } catch (_: Exception) {
                // a database / notification error must not crash the app from a background alarm
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.haps.app.reminders.FIRE"
    }
}
