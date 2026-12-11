package com.haps.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.haps.app.HapsApp
import com.haps.app.data.ActivityStatus
import com.haps.app.timer.TimerController
import kotlinx.coroutines.launch

/** The buttons of the start notification (and the "ten minutes later" alarm). */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(StartNotice.EXTRA_ID, -1L)
        if (id < 0) return
        val action = intent.action ?: return
        val app = context.applicationContext as HapsApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                handle(app, action, id)
            } catch (_: Exception) {
                // a failed button press must never crash the app from the background
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(app: HapsApp, action: String, id: Long) {
        val nm = NotificationManagerCompat.from(app)
        when (action) {
            StartNotice.ACTION_START -> {
                nm.cancel(StartNotice.notificationId(id))
                val a = app.repository.getActivity(id) ?: return
                TimerController.start(app, a.id, a.title, a.category, (a.endMinute - a.startMinute).coerceAtLeast(1))
            }
            StartNotice.ACTION_SNOOZE -> {
                nm.cancel(StartNotice.notificationId(id))
                StartNotice.scheduleSnooze(app, id, StartNotice.SNOOZE_MINUTES)
            }
            StartNotice.ACTION_SKIP -> {
                nm.cancel(StartNotice.notificationId(id))
                app.repository.setActivityStatus(id, ActivityStatus.SKIPPED)
            }
            StartNotice.ACTION_SNOOZE_FIRE -> {
                val a = app.repository.getActivity(id) ?: return
                if (a.status != ActivityStatus.PENDING) return   // done or skipped meanwhile
                StartNotice.post(app, a, lead = 0, snoozed = true)
            }
        }
    }
}
