package com.haps.app

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.haps.app.data.HapsDatabase
import com.haps.app.data.HapsRepository
import com.haps.app.online.OnlineManager
import com.haps.app.reminders.Reminders
import com.haps.app.timer.TimerController
import com.haps.app.util.LocalSettings
import com.haps.app.util.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Lets a notification tap tell the UI which screen to open. */
object AppIntents {
    val target = MutableStateFlow<String?>(null)
    /** Group code from an opened invite link; the ranking tab consumes it (it waits there until the user is signed in). */
    val invite = MutableStateFlow<String?>(null)
}

class HapsApp : Application() {
    internal val awayActivityLog by lazy { AwayActivityLog(this) }
    val repository: HapsRepository by lazy { HapsRepository(HapsDatabase.create(this)) }

    /** For work that must outlive screens (writing a finished timer, arming reminders). */
    val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            // a failed background write must never take the whole app down
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.e("Haps", "background task failed", e) },
    )

    override fun onCreate() {
        super.onCreate()
        LocalSettings.init(this)
        OnlineManager.init(this)
        com.haps.app.online.CloudSync.init(this)
        TimerController.init(this)
        com.haps.app.online.startRankingPresence(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(awayActivityLog)
        Notifications.createChannels(this)
        Reminders.reschedule(this)
        com.haps.app.reminders.CoachNotices.arm(this)
    }
}
