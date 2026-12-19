package com.haps.app.online

import org.json.JSONObject

/** One row of the ranking. [value] is minutes or a test count, depending on the metric asked for. */
data class LeaderEntry(val rank: Int, val name: String, val value: Int, val me: Boolean,
    val activity: String = "off", val todayMinutes: Int = 0)

/** [myRank] is null when the user has nothing in the window; it is set even when they are outside the top list. */
data class Leaderboard(val entries: List<LeaderEntry>, val myRank: Int?, val myValue: Int, val total: Int) {
    companion object {
        fun parse(json: String): Leaderboard {
            val o = JSONObject(json)
            val arr = o.getJSONArray("entries")
            val list = (0 until arr.length()).map {
                val e = arr.getJSONObject(it)
                LeaderEntry(e.getInt("rank"), e.optString("name", ""), e.getInt("value"), e.optBoolean("me", false),
                    e.optString("activity", "off"), e.optInt("today_minutes"))
            }
            val me = o.optJSONObject("me")
            return Leaderboard(list, me?.getInt("rank"), me?.getInt("value") ?: 0, o.optInt("total", list.size))
        }
    }
}

sealed interface LeaderResult {
    data class Ok(val data: Leaderboard) : LeaderResult
    data class Err(val message: String) : LeaderResult
}

data class LeagueClub(val state: String, val name: String, val available: Boolean)
