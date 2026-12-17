package com.haps.app.online

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Everything the online part keeps on the phone: session, cached challenges, and the offline queue of check-ins. */
object OnlineStore {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences("haps_online", Context.MODE_PRIVATE)
    }

    var token: String?
        get() = sp.getString("token", null)
        set(v) { sp.edit().apply { if (v == null) remove("token") else putString("token", v) }.apply() }

    var userId: Int
        get() = sp.getInt("user_id", 0)
        set(value) { sp.edit().putInt("user_id", value).apply() }

    var userName: String
        get() = sp.getString("user_name", "") ?: ""
        set(v) { sp.edit().putString("user_name", v).apply() }

    var challengesJson: String
        get() = sp.getString("challenges", "[]") ?: "[]"
        set(v) { sp.edit().putString("challenges", v).apply() }

    /** Last local epoch day a check-in was recorded for this challenge (blocks a second one the same day). */
    fun lastCheckDay(challengeId: Int): Long = sp.getLong("chk_$challengeId", -1L)
    fun setLastCheckDay(challengeId: Int, day: Long) { sp.edit().putLong("chk_$challengeId", day).apply() }

    // ----- offline queue (small, so a JSON array in prefs is enough; no Room migration needed) -----

    @Synchronized fun pending(): List<JSONObject> {
        val arr = runCatching { JSONArray(sp.getString("pending", "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    @Synchronized fun addPending(e: JSONObject) {
        val list = pending() + e
        sp.edit().putString("pending", JSONArray(list.takeLast(500)).toString()).apply()
    }

    @Synchronized fun removePending(uuids: Set<String>) {
        val left = pending().filter { it.optString("uuid") !in uuids }
        sp.edit().putString("pending", JSONArray(left).toString()).apply()
    }

    fun clearSession() {
        val e = sp.edit().remove("token").remove("user_id").remove("user_name").putString("challenges", "[]").putString("pending", "[]")
        // "already checked in today" belongs to the account, not to the phone
        sp.all.keys.filter { it.startsWith("chk_") }.forEach { e.remove(it) }
        e.apply()
    }
}
