package com.haps.app.online

import org.json.JSONArray
import org.json.JSONObject

/** Result of a call that returns data; [message] is already Persian. */
sealed interface Res<out T> {
    data class Ok<T>(val data: T) : Res<T>
    data class Err(val message: String) : Res<Nothing>
}

/** A public group in the group ranking. [value] = average per member (minutes or tests). */
data class GroupRankEntry(val id: Int, val rank: Int, val name: String, val value: Int, val total: Int, val members: Int, val mine: Boolean)

/** One of the user's own groups with its numbers for the chosen period. [rank] is null for private or too-small groups. */
data class MyGroup(val id: Int, val name: String, val isPublic: Boolean, val value: Int, val total: Int, val members: Int, val owner: Boolean, val rank: Int?)

data class GroupBoard(val entries: List<GroupRankEntry>, val mine: List<MyGroup>, val total: Int) {
    companion object {
        fun parse(json: String): GroupBoard {
            val o = JSONObject(json)
            val e = o.getJSONArray("entries")
            val m = o.getJSONArray("mine")
            return GroupBoard(
                (0 until e.length()).map { i ->
                    e.getJSONObject(i).let { GroupRankEntry(it.getInt("id"), it.getInt("rank"), it.optString("name"), it.getInt("value"), it.optInt("total"), it.optInt("members"), it.optBoolean("mine")) }
                },
                (0 until m.length()).map { i ->
                    m.getJSONObject(i).let {
                        MyGroup(it.getInt("id"), it.optString("name"), it.optBoolean("public", true), it.getInt("value"), it.optInt("total"), it.optInt("members"),
                            it.optBoolean("owner"), if (it.isNull("rank")) null else it.getInt("rank"))
                    }
                },
                o.optInt("total", 0),
            )
        }
    }
}

data class GroupMemberEntry(val id: Int, val rank: Int, val name: String, val value: Int, val me: Boolean, val owner: Boolean,
    val activity: String = "off", val todayMinutes: Int = 0)

data class GroupDetail(
    val id: Int, val name: String, val isPublic: Boolean, val member: Boolean, val owner: Boolean,
    val members: Int, val maxMembers: Int, val total: Int, val average: Int,
    val entries: List<GroupMemberEntry>, val code: String?, val inviteUrl: String?,
) {
    companion object {
        fun parse(json: String): GroupDetail {
            val o = JSONObject(json)
            val a = o.getJSONArray("entries")
            return GroupDetail(
                o.getInt("id"), o.optString("name"), o.optBoolean("public", true), o.optBoolean("member"), o.optBoolean("owner"),
                o.optInt("members"), o.optInt("max_members", 50), o.optInt("total"), o.optInt("average"),
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { GroupMemberEntry(it.getInt("id"), it.getInt("rank"), it.optString("name"), it.getInt("value"), it.optBoolean("me"), it.optBoolean("owner"),
                        it.optString("activity", "off"), it.optInt("today_minutes")) }
                },
                o.optString("code").ifEmpty { null }, o.optString("invite_url").ifEmpty { null },
            )
        }
    }
}

/** What an invite link shows before the user decides to join. */
data class GroupPreview(val id: Int, val name: String, val isPublic: Boolean, val members: Int, val full: Boolean, val member: Boolean) {
    companion object {
        fun parse(json: String): GroupPreview = JSONObject(json).let {
            GroupPreview(it.getInt("id"), it.optString("name"), it.optBoolean("public", true), it.optInt("members"), it.optBoolean("full"), it.optBoolean("member"))
        }
    }
}
