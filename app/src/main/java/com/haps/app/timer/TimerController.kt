package com.haps.app.timer

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.ContextCompat
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.domain.SessionSplitter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** A running timer. [plannedMinutes] is what the ring counts down; [activityId] links the real time to a plan block. */
data class TimerSession(
    val activityId: Long?,
    val title: String,
    val category: ActivityCategory,
    val startMillis: Long,
    val plannedMinutes: Int,
)

/**
 * Single source of truth for the running timer. The session is kept in SharedPreferences so it survives
 * process death; [stop] writes the real time into `time_entries` (split at midnight).
 */
object TimerController {
    private lateinit var sp: SharedPreferences
    private val _session = MutableStateFlow<TimerSession?>(null)
    val session: StateFlow<TimerSession?> = _session

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences("haps_timer", Context.MODE_PRIVATE)
        _session.value = load()
    }

    private fun load(): TimerSession? {
        val start = sp.getLong("start", 0L)
        if (start == 0L) return null
        val id = sp.getLong("activityId", -1L)
        return TimerSession(
            activityId = if (id < 0) null else id,
            title = sp.getString("title", "") ?: "",
            category = runCatching { ActivityCategory.valueOf(sp.getString("category", "") ?: "") }.getOrDefault(ActivityCategory.OTHER),
            startMillis = start,
            plannedMinutes = sp.getInt("planned", 25).coerceAtLeast(1),
        )
    }

    private fun save(s: TimerSession?) {
        val e = sp.edit()
        if (s == null) e.clear() else {
            e.putLong("start", s.startMillis).putLong("activityId", s.activityId ?: -1L).putString("title", s.title)
                .putString("category", s.category.name).putInt("planned", s.plannedMinutes)
        }
        e.apply()
    }

    /** Starts a timer; a timer that is already running is stopped and logged first. */
    fun start(context: Context, activityId: Long?, title: String, category: ActivityCategory, plannedMinutes: Int) {
        val app = context.applicationContext
        if (_session.value != null) stop(app)
        val s = TimerSession(activityId, title.ifBlank { "تایمر آزاد" }, category, System.currentTimeMillis(), plannedMinutes.coerceAtLeast(1))
        save(s)
        _session.value = s
        ContextCompat.startForegroundService(app, Intent(app, TimerService::class.java).setAction(TimerService.ACTION_START))
    }

    /** Re-posts the notification and alarms of a timer that is still running (e.g. after the app was killed). */
    fun resume(context: Context) {
        if (_session.value == null) return
        val app = context.applicationContext
        ContextCompat.startForegroundService(app, Intent(app, TimerService::class.java).setAction(TimerService.ACTION_RESUME))
    }

    /** Ends the timer and logs the real duration. Returns the ended session, or null if none was running. */
    fun stop(context: Context): TimerSession? {
        val s = _session.value ?: return null
        val app = context.applicationContext
        save(null)
        _session.value = null
        val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.startMillis), ZoneId.systemDefault())
        val slices = SessionSplitter.split(start, LocalDateTime.now())
        val haps = app as HapsApp
        haps.appScope.launch { haps.repository.logTime(s.activityId, s.title, s.category, slices) }
        app.stopService(Intent(app, TimerService::class.java))
        return s
    }
}
