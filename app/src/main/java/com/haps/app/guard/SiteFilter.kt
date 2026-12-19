package com.haps.app.guard

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import com.haps.app.util.Alarms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opt-in browser guard with a persistent one-hour delay before deactivation. */
internal object SiteFilter {
    private const val HOUR_MS = 60 * 60_000L
    private const val ENABLED = "enabled"
    private const val DEADLINE = "shutdown_at"
    private const val ELAPSED_DEADLINE = "elapsed_shutdown_at"
    private const val BOOT = "shutdown_boot"
    private val status = MutableStateFlow(Status(false))
    val state = status.asStateFlow()

    data class Status(val enabled: Boolean, val shutdownAt: Long? = null)

    private fun prefs(context: Context) = context.getSharedPreferences("site_browser_guard", Context.MODE_PRIVATE)

    fun enabled(context: Context) = prefs(context).getBoolean(ENABLED, false)

    fun enable(context: Context) {
        if (enabled(context) || !FocusLock.ready(context)) return
        prefs(context).edit().putBoolean(ENABLED, true).apply()
        status.value = Status(true)
        GuardStatus.sync(context)
    }

    fun requestShutdown(context: Context): Boolean {
        val prefs = prefs(context)
        if (!enabled(context) || prefs.contains(DEADLINE)) return false
        val deadline = System.currentTimeMillis() + HOUR_MS
        prefs.edit().putLong(DEADLINE, deadline)
            .putLong(ELAPSED_DEADLINE, SystemClock.elapsedRealtime() + HOUR_MS)
            .putInt(BOOT, bootCount(context)).apply()
        status.value = Status(true, deadline)
        Alarms.schedule(context, deadline, alarm(context))
        return true
    }

    fun refresh(context: Context, rearm: Boolean = false) {
        val prefs = prefs(context)
        val wallDeadline = prefs.getLong(DEADLINE, 0)
        if (!enabled(context) || wallDeadline == 0L) {
            status.value = Status(enabled(context))
            return
        }

        val boot = bootCount(context)
        val elapsedDeadline = prefs.getLong(ELAPSED_DEADLINE, 0)
        val remaining = if (boot >= 0 && prefs.getInt(BOOT, -1) == boot && elapsedDeadline > 0) {
            elapsedDeadline - SystemClock.elapsedRealtime()
        } else {
            wallDeadline - System.currentTimeMillis()
        }
        if (remaining <= 0L) {
            prefs.edit().clear().apply()
            status.value = Status(false)
            Alarms.cancel(context, alarm(context))
        } else if (rearm || status.value.shutdownAt == null) {
            val deadline = System.currentTimeMillis() + remaining.coerceAtMost(HOUR_MS)
            status.value = Status(true, deadline)
            if (rearm) Alarms.schedule(context, deadline, alarm(context))
        }
    }

    private fun bootCount(context: Context) =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context, 78, Intent(context, SiteFilterShutdownReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
}

class SiteFilterShutdownReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SiteFilter.refresh(context, rearm = true)
        GuardStatus.sync(context)
    }
}