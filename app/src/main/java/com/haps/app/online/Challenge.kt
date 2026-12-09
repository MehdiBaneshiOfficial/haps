package com.haps.app.online

import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import org.json.JSONObject
import java.time.LocalDate

data class Challenge(
    val id: Int, val title: String, val description: String, val type: String, // "checkin" | "study"
    val period: String, val maxMisses: Int, val penalty: String,
    val from: String, val to: String, val minMinutes: Int,
    val startDay: Long, val endDay: Long, val status: String, val members: Int, val myStatus: String?,
) {
    val isCheckin get() = type == "checkin"
    val joined get() = myStatus == "active" || myStatus == "suspended"

    fun windowMinutes(): Pair<Int, Int> = hhmm(from) to hhmm(to)

    fun rule(): String {
        val main = if (isCheckin) "حاضری هر روز بین ${formatMinutes(hhmm(from))} تا ${formatMinutes(hhmm(to))}"
        else {
            val h = minMinutes / 60; val m = minMinutes % 60
            "حداقل " + (if (m == 0) "${h.fa()} ساعت" else if (h == 0) "${m.fa()} دقیقه" else "${h.fa()} ساعت و ${m.fa()} دقیقه") + " مطالعه در روز"
        }
        val pen = when {
            penalty == "none" || maxMisses <= 0 -> ""
            penalty == "remove" -> " · بعد از ${maxMisses.fa()} کوتاهی: حذف از چالش"
            else -> " · بعد از ${maxMisses.fa()} کوتاهی: حذف تا آخر ${if (period == "weekly") "هفته" else "روز"}"
        }
        return main + pen
    }

    fun dates(): String =
        "${PersianDate.dayMonth(LocalDate.ofEpochDay(startDay))} تا ${PersianDate.dayMonth(LocalDate.ofEpochDay(endDay))}"

    companion object {
        private fun hhmm(s: String): Int {
            val p = s.split(":")
            return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
        }
        private fun JSONObject.str(k: String): String = if (isNull(k)) "" else getString(k)

        fun parse(o: JSONObject): Challenge {
            val r = o.optJSONObject("rules") ?: JSONObject()
            return Challenge(
                id = o.getInt("id"), title = o.str("title"), description = o.str("description"), type = o.str("type"),
                period = r.optString("period", "daily"), maxMisses = r.optInt("max_misses", 0), penalty = r.optString("penalty", "none"),
                from = r.optString("from", "00:00"), to = r.optString("to", "00:00"), minMinutes = r.optInt("min_minutes", 0),
                startDay = o.getLong("start_day"), endDay = o.getLong("end_day"), status = o.str("status"),
                members = if (o.isNull("members")) 0 else o.getInt("members"),
                myStatus = if (o.isNull("my_status")) null else o.getString("my_status"),
            )
        }
    }
}
