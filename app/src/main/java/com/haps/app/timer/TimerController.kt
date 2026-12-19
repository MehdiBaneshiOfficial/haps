package com.haps.app.timer

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.ContextCompat
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.StudyProgress
import com.haps.app.domain.SessionSplitter
import com.haps.app.guard.FocusLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** A running timer. [plannedMinutes] is what the ring counts down; [activityId] links the real time to a plan block. */
data class TimerSession(
    val activityId: Long?,
    val title: String,
    val category: ActivityCategory,
    val startMillis: Long,
    val plannedMinutes: Int,
    val subject: String? = null,
)

/**
 * Single source of truth for the running timer. The session is kept in SharedPreferences so it survives
 * process death; [stop] writes the real time into `time_entries` (split at midnight).
 */
object TimerController {
    private lateinit var sp: SharedPreferences
    private val _session = MutableStateFlow<TimerSession?>(null)
    val session: StateFlow<TimerSession?> = _session
    internal val lastStoppedAt: Long get() = sp.getLong("last_stopped_at", 0L)
    private val persistence = Mutex()
    private val completed = MutableSharedFlow<ActivityEntity>(extraBufferCapacity = 8)
    val completions = completed.asSharedFlow()

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences("haps_timer", Context.MODE_PRIVATE)
        _session.value = load()
        // A timer that was stopped but whose log never reached the database (process killed, DB error) is written now.
        (context.applicationContext as? HapsApp)?.let { app -> app.appScope.launch { flushPending(app) } }
    }

    // ---- durable "stopped but not yet logged" queue: a finished timer is never lost, whatever happens next

    @Synchronized private fun pendingLogs(): List<JSONObject> {
        val a = runCatching { JSONArray(sp.getString("pending_logs", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    @Synchronized private fun removePending(key: String) {
        sp.edit().putString("pending_logs", JSONArray(pendingLogs().filter { it.optString("key") != key }).toString()).apply()
    }

    suspend fun flushPending(app: HapsApp) = persistence.withLock {
        pendingLogs().forEach { rec ->
            try {
                val zone = ZoneId.systemDefault()
                val start = Instant.ofEpochMilli(rec.getLong("start"))
                val end = Instant.ofEpochMilli(rec.getLong("end"))
                val id = rec.optLong("activityId", -1L).takeIf { it > 0 }
                val cat = runCatching { ActivityCategory.valueOf(rec.optString("category")) }.getOrDefault(ActivityCategory.OTHER)
                val key = rec.getString("key")
                val finished = app.repository.saveTimerResult(key, id, rec.optString("title"), cat,
                    rec.optString("subject").takeIf { it.isNotBlank() }, SessionSplitter.recorded(start, end, zone),
                    rec.optBoolean("complete"))
                removePending(key)
                if (finished != null) completed.emit(finished)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the durable entry for the next start or resume.
            }
        }
    }

    suspend fun startActivity(app: HapsApp, id: Long, limitMinutes: Int? = null): Boolean {
        if (session.value?.activityId == id) return true
        flushPending(app)
        val activity = app.repository.getActivity(id) ?: return false
        if (activity.status == ActivityStatus.SKIPPED) return false
        val budget = if (activity.category == ActivityCategory.STUDY && activity.status == ActivityStatus.PENDING) {
            StudyProgress.remaining(activity, app.repository.minutesForActivity(id))
        } else (activity.endMinute - activity.startMinute).coerceAtLeast(1)
        return start(app, id, activity.title, activity.category, minOf(budget, limitMinutes ?: budget), activity.subject)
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
            subject = sp.getString("subject", null),
        )
    }

    private fun SharedPreferences.Editor.clearSession() =
        remove("start").remove("activityId").remove("title").remove("category").remove("planned").remove("subject")

    /** Starts a timer; an existing different timer is paused and logged first. */
    @Synchronized
    fun start(context: Context, activityId: Long?, title: String, category: ActivityCategory,
              plannedMinutes: Int, subject: String? = null): Boolean {
        val app = context.applicationContext
        if (activityId != null && _session.value?.activityId == activityId) return true
        if (_session.value != null && stop(app) == null) return false
        val s = TimerSession(activityId, title.ifBlank { "تایمر آزاد" }, category, System.currentTimeMillis(),
            plannedMinutes.coerceAtLeast(1), subject)
        sp.edit().putLong("start", s.startMillis).putLong("activityId", s.activityId ?: -1L)
            .putString("title", s.title).putString("category", s.category.name)
            .putInt("planned", s.plannedMinutes).putString("subject", subject).apply()
        _session.value = s
        ContextCompat.startForegroundService(app, Intent(app, TimerService::class.java).setAction(TimerService.ACTION_START))
        return true
    }

    /** Re-posts the notification and alarms of a timer that is still running (e.g. after the app was killed). */
    fun resume(context: Context) {
        val app = context.applicationContext
        (app as? HapsApp)?.let { it.appScope.launch { flushPending(it) } }
        if (_session.value == null) return
        ContextCompat.startForegroundService(app, Intent(app, TimerService::class.java).setAction(TimerService.ACTION_RESUME))
    }

    /** Ends the timer and logs the real duration. Returns the ended session, or null if none was running. */
    @Synchronized
    fun stop(context: Context, complete: Boolean = false): TimerSession? {
        val s = _session.value ?: return null
        val app = context.applicationContext
        val end = System.currentTimeMillis()
        val rec = JSONObject().put("key", "${s.startMillis}-$end").put("start", s.startMillis).put("end", end)
            .put("activityId", s.activityId ?: -1L).put("title", s.title).put("category", s.category.name)
            .put("subject", s.subject).put("complete", complete)
        val written = sp.edit().clearSession().putLong("last_stopped_at", end)
            .putString("pending_logs", JSONArray(pendingLogs() + rec).toString()).commit()
        if (!written) return null
        _session.value = null
        (app as HapsApp).appScope.launch {
            flushPending(app)
            if (s.category == ActivityCategory.STUDY) com.haps.app.online.OnlineManager.sync()
        }
        runCatching { FocusLock.releaseTimerLock(app) }
        app.stopService(Intent(app, TimerService::class.java))
        return s
    }
}
