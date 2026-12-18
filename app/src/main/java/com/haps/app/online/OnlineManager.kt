package com.haps.app.online

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import java.util.UUID

enum class CheckInResult { RECORDED, OUTSIDE_WINDOW, ALREADY_DONE, NOT_ACTIVE, NOT_MEMBER }

/**
 * Online side of Haps. The planner never needs it; only the Challenges tab does.
 * Offline-first: a check-in is stamped with the phone's clock, queued, and sent whenever a connection exists.
 */
object OnlineManager {
    private lateinit var app: Application
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()

    private val _loggedIn = MutableStateFlow(false)
    private val _userName = MutableStateFlow("")
    private val _challenges = MutableStateFlow<List<Challenge>>(emptyList())
    private val _loading = MutableStateFlow(false)
    private val _offline = MutableStateFlow(false)
    private val _pending = MutableStateFlow(0)
    private val _botUrl = MutableStateFlow(OnlineConfig.FALLBACK_BOT_URL)

    val loggedIn: StateFlow<Boolean> = _loggedIn
    val userName: StateFlow<String> = _userName
    val challenges: StateFlow<List<Challenge>> = _challenges
    val loading: StateFlow<Boolean> = _loading
    val offline: StateFlow<Boolean> = _offline
    val pending: StateFlow<Int> = _pending
    val botUrl: StateFlow<String> = _botUrl

    fun init(application: Application) {
        app = application
        OnlineStore.init(application)
        _loggedIn.value = OnlineStore.token != null
        _userName.value = OnlineStore.userName
        _challenges.value = parseChallenges(OnlineStore.challengesJson)
        _pending.value = OnlineStore.pending().size
        runCatching {
            val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { scope.launch { sync(); CloudSync.syncNow() } }
            })
        }
        scope.launch { sync() }
    }

    private fun parseChallenges(json: String): List<Challenge> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { Challenge.parse(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    /** Persian message for a failed call. */
    fun message(error: String): String = when (error) {
        "network" -> "به سرور وصل نشدم. اینترنتت را چک کن."
        "wrong_phone_or_password" -> "شماره یا رمز اشتباه است. اگه هنوز ثبت‌نام نکرده‌ای، از ربات ثبت‌نام کن."
        "too_many_attempts" -> "تلاش‌های ناموفق زیاد بود. چند دقیقه بعد دوباره امتحان کن."
        "phone_and_password_required" -> "شماره و رمز را وارد کن."
        "challenge_not_active" -> "این چالش فعال نیست."
        "bad_response" -> "جواب سرور درست نبود. چند دقیقه بعد دوباره امتحان کن."
        "no_such_group" -> "این گروه پیدا نشد. شاید حذف شده یا کد عوض شده."
        "group_full" -> "ظرفیت این گروه پر است."
        "group_is_private" -> "این گروه خصوصی است؛ فقط با لینک دعوت می‌شود وارد شد."
        "too_many_owned_groups" -> "حداکثر ۵ گروه می‌توانی بسازی."
        "too_many_joined_groups" -> "حداکثر در ۱۰ گروه می‌توانی عضو باشی. از یکی خارج شو."
        "bad_group_name" -> "نام گروه باید بین ۲ تا ۴۰ حرف باشد."
        "not_group_owner" -> "این کار فقط با مدیر گروه است."
        "owner_cannot_be_removed" -> "مدیر را نمی‌شود حذف کرد."
        else -> "خطا ($error). دوباره امتحان کن."
    }

    suspend fun loadBotUrl() {
        when (val r = Api.call("GET", "/ping")) {
            is ApiResult.Ok -> runCatching { JSONObject(r.body).optString("bot_url", "") }.getOrNull()
                ?.takeIf { it.startsWith("https://") }?.let { _botUrl.value = it }
            else -> {}
        }
    }

    /** Returns null on success, otherwise a Persian error message. */
    suspend fun login(phone: String, password: String): String? {
        val body = JSONObject().put("phone", phone.trim()).put("password", password)
        return when (val r = Api.call("POST", "/auth/login", body)) {
            is ApiResult.Ok -> {
                val o = try { JSONObject(r.body) } catch (_: Exception) { return message("bad_response") }
                val token = o.optString("token")
                if (token.isEmpty()) return message("bad_response")
                OnlineStore.userId = o.optJSONObject("user")?.optInt("id") ?: 0
                OnlineStore.token = token
                OnlineStore.userName = o.optJSONObject("user")?.optString("name", "") ?: ""
                _userName.value = OnlineStore.userName
                _loggedIn.value = true
                CloudSync.onLogin()
                scope.launch { refresh(); sync() }
                null
            }
            is ApiResult.Fail -> message(r.error)
        }
    }

    fun logout() {
        OnlineStore.clearSession()
        CloudSync.onLogout()
        _loggedIn.value = false; _userName.value = ""; _challenges.value = emptyList(); _pending.value = 0
    }

    suspend fun refresh() {
        val token = OnlineStore.token ?: return
        _loading.value = true
        try {
            when (val r = Api.call("GET", "/challenges", token = token)) {
                is ApiResult.Ok -> {
                    OnlineStore.challengesJson = r.body
                    _challenges.value = parseChallenges(r.body)
                    _offline.value = false
                }
                is ApiResult.Fail -> { if (r.code == 401) logout() else _offline.value = r.code == 0 }
            }
        } finally { _loading.value = false }
    }

    /** Needs a connection (membership lives on the server). Returns null on success or an error message. */
    suspend fun setMembership(id: Int, join: Boolean): String? {
        val token = OnlineStore.token ?: return "ابتدا وارد شو."
        return when (val r = Api.call("POST", "/challenges/$id/${if (join) "join" else "leave"}", JSONObject(), token)) {
            is ApiResult.Ok -> { refresh(); null }
            is ApiResult.Fail -> { if (r.code == 401) logout(); message(r.error) }
        }
    }

    fun checkedToday(id: Int): Boolean = OnlineStore.lastCheckDay(id) == LocalDate.now().toEpochDay()

    /** Works offline: uses the phone clock and queues the event. */
    fun checkIn(c: Challenge): CheckInResult {
        if (!c.joined) return CheckInResult.NOT_MEMBER
        if (c.myStatus != "active" || c.status != "active") return CheckInResult.NOT_ACTIVE
        val now = LocalDateTime.now()
        val day = now.toLocalDate().toEpochDay()
        if (day < c.startDay || day > c.endDay) return CheckInResult.NOT_ACTIVE
        if (OnlineStore.lastCheckDay(c.id) == day) return CheckInResult.ALREADY_DONE
        val (from, to) = c.windowMinutes()
        val minute = now.hour * 60 + now.minute
        if (minute < from || minute > to) return CheckInResult.OUTSIDE_WINDOW
        val tz = TimeZone.getDefault()
        val nowMs = System.currentTimeMillis()
        OnlineStore.addPending(
            JSONObject().put("uuid", UUID.randomUUID().toString()).put("challenge_id", c.id).put("type", "checkin")
                .put("ts_ms", nowMs).put("tz_offset_min", tz.getOffset(nowMs) / 60000)
        )
        OnlineStore.setLastCheckDay(c.id, day)
        _pending.value = OnlineStore.pending().size
        scope.launch { sync() }
        return CheckInResult.RECORDED
    }

    /**
     * Last 14 days: timer-recorded study minutes (manual plans never count) and the tests of completed "test" blocks.
     * Sent on every sync while signed in: the ranking and the camp tiers read them.
     */
    private suspend fun studyDays(): JSONArray {
        val repo = (app as HapsApp).repository
        val today = LocalDate.now()
        val from = today.minusDays(13)
        val entries = repo.observeEntries(from, today).first().filter { it.category == ActivityCategory.STUDY }
        val byDay = com.haps.app.domain.StudyProgress.recordedByDay(entries)
        val goals = com.haps.app.guard.DailyGoal.recordedGoals(app)
        val actual = repo.observeStudyNotes().first().filter { it.has("tests") }
        val reported = actual.mapNotNull { it.optLong("activity", -1).takeIf { id -> id > 0 } }.toSet()
        val actualByDay = actual.groupBy { java.time.Instant.ofEpochMilli(it.optLong("end")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay() }
            .mapValues { (_, rows) -> rows.sumOf { it.optInt("tests") } }
        val testsByDay = repo.observeActivitiesRange(from, today).first()
            .filter { it.id !in reported && it.taskType == "test" && it.status == ActivityStatus.COMPLETED }
            .groupBy { it.dateEpochDay }.mapValues { e -> e.value.sumOf { it.quantity ?: 0 } }
        val arr = JSONArray()
        for (i in 13 downTo 0) {
            val d = today.minusDays(i.toLong()).toEpochDay()
            arr.put(JSONObject().put("day", d).put("minutes", byDay[d] ?: 0).put("tests", (testsByDay[d] ?: 0) + (actualByDay[d] ?: 0)).put("goal_days", if (goals[d]?.let { it > 0 && (byDay[d] ?: 0) >= it } == true) 1 else 0))
        }
        return arr
    }

    /** Safe to call any time; re-sending is harmless (events have unique ids, study totals overwrite). */
    suspend fun sync(): Boolean = try {
        syncLocked()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private suspend fun syncLocked(): Boolean = syncLock.withLock {
        val token = OnlineStore.token ?: return false
        val events = OnlineStore.pending().take(200)
        val body = JSONObject().put("events", JSONArray(events)).put("study_days", studyDays())
        when (val r = Api.call("POST", "/sync", body, token)) {
            is ApiResult.Ok -> {
                val results = runCatching { JSONObject(r.body).getJSONObject("results") }.getOrNull()
                val done = events.map { it.optString("uuid") }.filter { results?.has(it) == true }.toSet()
                OnlineStore.removePending(done)
                _pending.value = OnlineStore.pending().size
                _offline.value = false
                true
            }
            is ApiResult.Fail -> { if (r.code == 401) logout() else _offline.value = r.code == 0; false }
        }
    }

    /** Individual ranking for the epoch days [from]..[to]. [metric] is "minutes" or "tests". Needs a connection. */
    suspend fun leaderboard(from: Long, to: Long, metric: String): LeaderResult {
        val token = OnlineStore.token ?: return LeaderResult.Err("ابتدا وارد شو.")
        return when (val r = Api.call("GET", "/leaderboard?from=$from&to=$to&metric=$metric", token = token)) {
            is ApiResult.Ok -> try { LeaderResult.Ok(Leaderboard.parse(r.body)) } catch (_: Exception) { LeaderResult.Err(message("bad_response")) }
            is ApiResult.Fail -> { if (r.code == 401) logout(); LeaderResult.Err(message(r.error)) }
        }
    }

    // ---------------------------------------------------------------- group competition

    private suspend fun <T> authed(method: String, path: String, body: JSONObject? = null, parse: (String) -> T): Res<T> {
        val token = OnlineStore.token ?: return Res.Err("ابتدا وارد شو.")
        return when (val r = Api.call(method, path, body, token)) {
            is ApiResult.Ok -> try { Res.Ok(parse(r.body)) } catch (_: Exception) { Res.Err(message("bad_response")) }
            is ApiResult.Fail -> { if (r.code == 401) logout(); Res.Err(message(r.error)) }
        }
    }

    suspend fun leagueClub(): Res<LeagueClub> = authed("GET", "/club/status") { raw ->
        val data = JSONObject(raw)
        LeagueClub(data.getString("state"), data.optString("name"), data.optBoolean("available"))
    }

    private fun range(from: Long, to: Long, metric: String) = "from=$from&to=$to&metric=$metric"

    /** Top public groups (average per member) and the user's own groups for the epoch days [from]..[to]. */
    suspend fun groupRank(from: Long, to: Long, metric: String): Res<GroupBoard> =
        authed("GET", "/groups/rank?${range(from, to, metric)}") { GroupBoard.parse(it) }

    suspend fun groupDetail(id: Int, from: Long, to: Long, metric: String): Res<GroupDetail> =
        authed("GET", "/groups/$id?${range(from, to, metric)}") { GroupDetail.parse(it) }

    suspend fun groupPresence(id: Int): Res<List<String>> = authed("GET", "/groups/$id/presence") {
        val names = JSONObject(it).getJSONArray("names")
        List(names.length()) { i -> names.getString(i) }
    }
    suspend fun sendPresence(id: Int, active: Boolean): Res<Unit> =
        authed("POST", "/groups/$id/presence", JSONObject().put("active", active)) { }

    suspend fun groupPreview(code: String): Res<GroupPreview> = authed("GET", "/groups/code/$code") { GroupPreview.parse(it) }

    /** Returns the new group's id. */
    suspend fun createGroup(name: String, isPublic: Boolean): Res<Int> =
        authed("POST", "/groups", JSONObject().put("name", name).put("public", isPublic)) { JSONObject(it).getInt("id") }

    /** Returns the joined group's id. */
    suspend fun joinGroupByCode(code: String): Res<Int> =
        authed("POST", "/groups/join", JSONObject().put("code", code)) { JSONObject(it).getInt("id") }

    suspend fun joinPublicGroup(id: Int): Res<Unit> = authed("POST", "/groups/$id/join", JSONObject()) { }
    suspend fun leaveGroup(id: Int): Res<Unit> = authed("POST", "/groups/$id/leave", JSONObject()) { }
    suspend fun deleteGroup(id: Int): Res<Unit> = authed("DELETE", "/groups/$id") { }
    suspend fun removeGroupMember(groupId: Int, userId: Int): Res<Unit> = authed("DELETE", "/groups/$groupId/members/$userId") { }

    /** Owner only. Pass only what changes; [newCode] makes the old invite link stop working. */
    suspend fun updateGroup(id: Int, name: String? = null, isPublic: Boolean? = null, newCode: Boolean = false): Res<Unit> {
        val b = JSONObject()
        name?.let { b.put("name", it) }
        isPublic?.let { b.put("public", it) }
        if (newCode) b.put("new_code", true)
        return authed("PUT", "/groups/$id", b) { }
    }
}
