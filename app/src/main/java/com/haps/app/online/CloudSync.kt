package com.haps.app.online

import android.app.Application
import android.content.Context
import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import java.util.concurrent.atomic.AtomicLong
import com.haps.app.HapsApp
import com.haps.app.data.BackupCodec
import com.haps.app.data.BackupSnapshot
import com.haps.app.util.LocalSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

enum class CloudState { OFF, IDLE, SYNCING, OFFLINE, ERROR }

/** Shown when the server copy and this phone's copy both changed; the user picks one. */
data class CloudConflict(val serverUpdatedMs: Long, val serverRev: Int, val localAllowed: Boolean = true)

/**
 * Keeps one full copy of the user's data on the server, tied to their account.
 * - Any change to the database marks the phone "dirty"; 20 s later (or when the app goes to the background) it is uploaded.
 * - On login / app start: if the server has a newer copy and this phone has nothing unsent, it is restored silently;
 *   a phone with no real data yet (fresh install) always takes the server copy.
 * - If both sides changed, nothing is overwritten: [conflict] is set and the user chooses.
 */
object CloudSync {
    private lateinit var app: Application
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var debounce: Job? = null
    /** Database invalidations right after a restore are our own writes, not user changes. */
    private val changes = AtomicLong()
    private var owner: Int
        get() = sp.getInt("owner", 0)
        set(value) { sp.edit().putInt("owner", value).apply() }

    private val _state = MutableStateFlow(CloudState.OFF)
    private val _lastSyncMs = MutableStateFlow(0L)
    private val _conflict = MutableStateFlow<CloudConflict?>(null)
    val state: StateFlow<CloudState> = _state
    val lastSyncMs: StateFlow<Long> = _lastSyncMs
    val conflict: StateFlow<CloudConflict?> = _conflict
    private val _lastError = MutableStateFlow<String?>(null)
    /** Why the last sync failed (HTTP code + server key), so a silent failure can be seen and reported. */
    val lastError: StateFlow<String?> = _lastError
    private var retry: Job? = null

    private val sp by lazy { app.getSharedPreferences("haps_cloud", Context.MODE_PRIVATE) }
    private var rev: Int
        get() = sp.getInt("rev", 0)
        set(v) { sp.edit().putInt("rev", v).apply() }
    private var dirty: Boolean
        get() = sp.getBoolean("dirty", true)
        set(v) { sp.edit().putBoolean("dirty", v).apply() }
    private val device: String
        get() = sp.getString("device", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("device", it).apply() }

    private val db get() = (app as HapsApp).repository.db

    fun init(application: Application) {
        app = application
        _lastSyncMs.value = sp.getLong("last_ms", 0L)
        db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(
            arrayOf("activities", "recurrence_rules", "time_entries", "daily_goals", "subjects", "exams", "exam_scores", "user_preferences"),
        ) {
            override fun onInvalidated(tables: Set<String>) {
                markDirty()
            }
        })
        if (OnlineStore.token != null) { _state.value = CloudState.IDLE; scope.launch { syncNow() } }
    }

    /** Exam day / goal live in LocalSettings, not Room, so their setters call this. */
    fun markDirty() { changes.incrementAndGet(); dirty = true; schedule(1_500) }

    /** App went to the background: send what is pending right away. */
    fun flush() { if (dirty) schedule(0) }

    /** A failed upload must not wait for the next edit: try again in a minute (kept apart from [debounce]). */
    private fun scheduleRetry() {
        if (OnlineStore.token == null) return
        retry?.cancel()
        retry = scope.launch { delay(30_000); scope.launch { syncNow() } }
    }

    private fun schedule(ms: Long) {
        if (OnlineStore.token == null) return
        debounce?.cancel()
        debounce = scope.launch { delay(ms); scope.launch { syncNow() } }
    }

    /** Called after login. A new account on this phone starts from rev 0, so the server copy is considered. */
    fun onLogin() { _conflict.value = null; _state.value = CloudState.SYNCING; scope.launch { syncNow() } }

    fun onLogout() { debounce?.cancel(); retry?.cancel(); _conflict.value = null; _state.value = CloudState.OFF }

    /** Safe to call any time. */
    suspend fun syncNow() = lock.withLock {
        val token = OnlineStore.token ?: return@withLock
        _state.value = CloudState.SYNCING
        try {
            syncLocked(token)
        } catch (e: CancellationException) {
            if (_state.value == CloudState.SYNCING) _state.value = CloudState.IDLE
            throw e
        } catch (e: Exception) {
            // Bad/unexpected server reply (HTML error page, broken JSON) or a DB error: report it, never crash the app.
            dirty = true
            _lastError.value = e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")
            _state.value = CloudState.ERROR
            scheduleRetry()
        }
    }

    private suspend fun syncLocked(token: String) {
        if (OnlineStore.userId == 0) {
            when (val profile = Api.call("GET", "/me", token = token)) {
                is ApiResult.Ok -> if (token == OnlineStore.token) {
                    OnlineStore.userId = JSONObject(profile.body).getInt("id")
                    if (owner == 0 && rev > 0) owner = OnlineStore.userId
                }
                is ApiResult.Fail -> return failed(token, profile)
            }
        }
        val meta = when (val r = Api.call("GET", "/backup/meta", token = token)) {
            is ApiResult.Ok -> JSONObject(r.body)
            is ApiResult.Fail -> return failed(token, r)
        }
        val serverRev = meta.optInt("rev")
        if (token != OnlineStore.token) return
        val localEmpty = db.backupDao().contentCount() == 0
        val account = OnlineStore.userId
        if (account == 0) { _state.value = CloudState.ERROR; return }
        when (backupDecision(serverRev, rev, owner, account, localEmpty, dirty)) {
            BackupDecision.DOWNLOAD -> download(token)
            BackupDecision.OTHER_ACCOUNT -> {
                _lastError.value = "local_account_mismatch"
                _state.value = CloudState.ERROR
            }
            BackupDecision.UPLOAD -> upload(token, force = false, base = serverRev)
            BackupDecision.CURRENT -> done()
            BackupDecision.CONFLICT -> {
                _conflict.value = CloudConflict(meta.optLong("updated_ms"), serverRev, owner == 0 || owner == account)
                _state.value = CloudState.IDLE
            }
        }
    }

    /** The user's answer to [conflict]. */
    fun resolve(keepServer: Boolean) {
        val choice = _conflict.value ?: return
        scope.launch {
            lock.withLock {
                val token = OnlineStore.token ?: return@withLock
                try {
                    // an empty phone must never replace the account's data
                    if (_conflict.value != choice) return@withLock
                    _conflict.value = null
                    if (keepServer || db.backupDao().contentCount() == 0) download(token)
                    else if (owner == 0 || owner == OnlineStore.userId) {
                        if (choice.serverRev < 0) syncLocked(token)
                        else upload(token, force = false, base = choice.serverRev)
                    } else { _lastError.value = "local_account_mismatch"; _state.value = CloudState.ERROR }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    dirty = true
                    _lastError.value = e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")
                    _state.value = CloudState.ERROR
                    scheduleRetry()
                }
            }
        }
    }

    private suspend fun upload(token: String, force: Boolean, base: Int = rev) {
        val generation = changes.get()
        val account = OnlineStore.userId
        val snap = db.withTransaction { BackupSnapshot(
            subjects = db.backupDao().subjects(), activities = db.backupDao().activities(), rules = db.backupDao().rules(),
            entries = db.backupDao().entries(), goals = db.backupDao().goals(), exams = db.backupDao().exams(),
            scores = db.backupDao().scores(), prefs = db.backupDao().prefs(), settings = LocalSettings.backupValues() + guardBackup(),
        ) }
        if (token != OnlineStore.token) return
        val body = JSONObject().put("data", BackupCodec.encode(snap)).put("base_rev", base).put("device", device).put("force", force)
        when (val r = Api.call("PUT", "/backup", body, token)) {
            is ApiResult.Ok -> if (token == OnlineStore.token) {
                owner = account
                rev = JSONObject(r.body).optInt("rev", base + 1)
                dirty = changes.get() != generation
                if (changes.get() != generation) dirty = true
                done()
            }
            is ApiResult.Fail -> {
                if (token != OnlineStore.token) return
                dirty = true
                if (r.code == 409) {
                    // someone else uploaded meanwhile: ask (meta is re-read on the next sync)
                    when (val meta = Api.call("GET", "/backup/meta", token = token)) {
                        is ApiResult.Ok -> {
                            val obj = JSONObject(meta.body)
                            _conflict.value = CloudConflict(obj.optLong("updated_ms"), obj.optInt("rev"))
                            _state.value = CloudState.IDLE
                        }
                        is ApiResult.Fail -> failed(token, meta)
                    }
                } else failed(token, r)
            }
        }
    }

    private suspend fun download(token: String) {
        val generation = changes.get()
        val account = OnlineStore.userId
        when (val r = Api.call("GET", "/backup", token = token)) {
            is ApiResult.Ok -> {
                val o = JSONObject(r.body)
                val snap = BackupCodec.decode(o.getString("data"))
                val restored = db.withTransaction {
                    if (token != OnlineStore.token || changes.get() != generation) return@withTransaction false
                    keepSafetyCopy()
                    if (token != OnlineStore.token || changes.get() != generation) return@withTransaction false
                    db.backupDao().replaceAll(snap)
                    true
                }
                if (!restored) {
                    if (token == OnlineStore.token) {
                        _conflict.value = CloudConflict(o.optLong("updated_ms"), o.optInt("rev"))
                        _state.value = CloudState.IDLE
                    }
                    return
                }
                LocalSettings.restoreBackupValues(snap.settings)
                if (snap.subjects.isNotEmpty()) {
                    LocalSettings.subjectsReady = true
                    LocalSettings.onboardingSeen = true
                }
                guardRestore(snap.settings)
                owner = account; rev = o.optInt("rev"); if (changes.get() == generation) dirty = false
                done()
            }
            is ApiResult.Fail -> failed(token, r)
        }
    }

    /** Before a restore replaces local data, keep what was here (last 3 files) so a wrong choice can be undone by hand. */
    private suspend fun keepSafetyCopy() {
        if (db.backupDao().contentCount() == 0) return
        runCatching {
            val snap = BackupSnapshot(
                subjects = db.backupDao().subjects(), activities = db.backupDao().activities(), rules = db.backupDao().rules(),
                entries = db.backupDao().entries(), goals = db.backupDao().goals(), exams = db.backupDao().exams(),
                scores = db.backupDao().scores(), prefs = db.backupDao().prefs(), settings = LocalSettings.backupValues() + guardBackup(),
            )
            val dir = java.io.File(app.filesDir, "safety").apply { mkdirs() }
            java.io.File(dir, "before_restore_${System.currentTimeMillis()}.bak").writeText(BackupCodec.encode(snap))
            dir.listFiles()?.sortedBy { it.name }?.dropLast(3)?.forEach { it.delete() }
        }
    }

    // The guard's own data (routines + streaks, mindful-visit log, blocked sites) lives in SharedPreferences "guard".
    private fun guardBackup(): Map<String, String> {
        val g = app.getSharedPreferences("guard", Context.MODE_PRIVATE)
        return buildMap {
            for ((k, v) in g.all) when {
                k == "routines" || k == "log" -> put("g.$k", v.toString())
                k == "sites" -> put("g.sites", (v as? Set<*>)?.joinToString("\n").orEmpty())
                k.startsWith("streak_") || k.startsWith("done_") -> put("g.$k", v.toString())
            }
        }
    }

    private fun guardRestore(m: Map<String, String>) {
        val e = app.getSharedPreferences("guard", Context.MODE_PRIVATE).edit()
        for ((key, v) in m) {
            if (!key.startsWith("g.")) continue
            val k = key.removePrefix("g.")
            when {
                k == "routines" || k == "log" -> e.putString(k, v)
                k == "sites" -> e.putStringSet(k, v.lines().filter { it.isNotBlank() }.toSet())
                k.startsWith("streak_") -> v.toIntOrNull()?.let { e.putInt(k, it) }
                k.startsWith("done_") -> v.toLongOrNull()?.let { e.putLong(k, it) }
            }
        }
        e.apply()
    }

    private fun done() {
        _lastError.value = null
        if (_conflict.value != null) _conflict.value = null
        retry?.cancel()
        val now = System.currentTimeMillis()
        sp.edit().putLong("last_ms", now).apply()
        _lastSyncMs.value = now
        _state.value = CloudState.IDLE
    }

    private fun failed(token: String, r: ApiResult.Fail) {
        if (token != OnlineStore.token) return
        if (r.code == 401) { OnlineManager.logout(); return }
        _lastError.value = if (r.code == 0) null else "${r.code} ${r.error}"
        _state.value = if (r.code == 0) CloudState.OFFLINE else CloudState.ERROR
        scheduleRetry()
    }
}
