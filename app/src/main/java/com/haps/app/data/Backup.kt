package com.haps.app.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Everything the user made, plus the few device settings that belong to the user (exam day, study goal). */
data class BackupSnapshot(
    val subjects: List<SubjectEntity>,
    val activities: List<ActivityEntity>,
    val rules: List<RecurrenceRuleEntity>,
    val entries: List<TimeEntryEntity>,
    val goals: List<DailyGoalEntity>,
    val exams: List<ExamEntity>,
    val scores: List<ExamScoreEntity>,
    val prefs: List<UserPreferenceEntity>,
    val settings: Map<String, String> = emptyMap(),
)

/**
 * Snapshot <-> gzip+base64 JSON. Field names are spelled out (not reflection) so a renamed Kotlin property
 * can never silently break old backups. Unknown fields are ignored and optional ones default; an unreadable row rejects the whole backup. Version 1.
 */
object BackupCodec {
    const val VERSION = 1

    fun encode(s: BackupSnapshot): String {
        val o = JSONObject().put("v", VERSION)
            .put("subjects", arr(s.subjects) { JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("order", it.sortOrder) })
            .put("activities", arr(s.activities) {
                JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("day", it.dateEpochDay)
                    .put("s", it.startMinute).put("e", it.endMinute).put("cat", it.category.name).put("st", it.status.name)
                    .putOpt("rule", it.ruleId).put("ovr", it.ruleOverride).putOpt("subj", it.subject).putOpt("type", it.taskType).putOpt("q", it.quantity).putOpt("studyTarget", it.studyTargetMinutes).putOpt("curriculum", it.curriculum)
            })
            .put("rules", arr(s.rules) {
                JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("s", it.startMinute).put("e", it.endMinute)
                    .put("cat", it.category.name).put("mask", it.weekdayMask).put("from", it.fromEpochDay).putOpt("until", it.untilEpochDay)
                    .put("skip", it.skipDays).putOpt("subj", it.subject).putOpt("type", it.taskType).putOpt("q", it.quantity).putOpt("curriculum", it.curriculum)
            })
            .put("entries", arr(s.entries) {
                JSONObject().put("id", it.id).putOpt("act", it.activityId).put("title", it.title).put("cat", it.category.name)
                    .put("day", it.dateEpochDay).put("s", it.startMinute).put("e", it.endMinute).putOpt("subj", it.subject).putOpt("ms", it.recordedMillis)
            })
            .put("goals", arr(s.goals) { JSONObject().put("id", it.id).put("title", it.title).put("day", it.dateEpochDay).put("done", it.isCompleted) })
            .put("exams", arr(s.exams) { JSONObject().put("id", it.id).put("title", it.title).put("day", it.dateEpochDay).putOpt("taraz", it.taraz).put("note", it.note) })
            .put("scores", arr(s.scores) { JSONObject().put("id", it.id).put("exam", it.examId).put("subj", it.subjectId).put("p", it.percent).put("note", it.note) })
            .put("prefs", arr(s.prefs) { JSONObject().put("k", it.prefKey).put("v", it.prefValue) })
            .put("settings", JSONObject(s.settings))
        val bytes = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(o.toString().toByteArray(Charsets.UTF_8)) } }.toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun decode(data: String): BackupSnapshot {
        val json = GZIPInputStream(ByteArrayInputStream(Base64.decode(data, Base64.DEFAULT))).use { it.readBytes() }.toString(Charsets.UTF_8)
        val o = JSONObject(json)
        require(o.optInt("v") in 1..VERSION) { "backup_version" }
        fun cat(x: JSONObject) = runCatching { ActivityCategory.valueOf(x.optString("cat")) }.getOrDefault(ActivityCategory.OTHER)
        fun lng(x: JSONObject, k: String): Long? = if (x.has(k) && !x.isNull(k)) x.getLong(k) else null
        fun int(x: JSONObject, k: String): Int? = if (x.has(k) && !x.isNull(k)) x.getInt(k) else null
        fun str(x: JSONObject, k: String): String? = if (x.has(k) && !x.isNull(k)) x.getString(k) else null
        val settings = o.optJSONObject("settings")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } }.orEmpty()
        return BackupSnapshot(
            subjects = list(o, "subjects") { SubjectEntity(it.getString("id"), it.getString("name"), it.getInt("color"), it.optInt("order")) },
            activities = list(o, "activities") {
                ActivityEntity(
                    id = it.getLong("id"), title = it.optString("title"), description = it.optString("desc"), dateEpochDay = it.getLong("day"),
                    startMinute = it.getInt("s"), endMinute = it.getInt("e"), category = cat(it),
                    status = runCatching { ActivityStatus.valueOf(it.optString("st")) }.getOrDefault(ActivityStatus.PENDING),
                    ruleId = lng(it, "rule"), ruleOverride = it.optBoolean("ovr"), subject = str(it, "subj"), taskType = str(it, "type"), quantity = int(it, "q"), studyTargetMinutes = int(it, "studyTarget"), curriculum = str(it, "curriculum"),
                )
            },
            rules = list(o, "rules") {
                RecurrenceRuleEntity(
                    id = it.getLong("id"), title = it.optString("title"), description = it.optString("desc"), startMinute = it.getInt("s"),
                    endMinute = it.getInt("e"), category = cat(it), weekdayMask = it.getInt("mask"), fromEpochDay = it.getLong("from"),
                    untilEpochDay = lng(it, "until"), skipDays = it.optString("skip"), subject = str(it, "subj"), taskType = str(it, "type"), quantity = int(it, "q"), curriculum = str(it, "curriculum"),
                )
            },
            entries = list(o, "entries") {
                TimeEntryEntity(it.getLong("id"), lng(it, "act"), it.optString("title"), cat(it), it.getLong("day"), it.getInt("s"), it.getInt("e"), str(it, "subj"), lng(it, "ms"))
            },
            goals = list(o, "goals") { DailyGoalEntity(it.getLong("id"), it.optString("title"), it.getLong("day"), it.optBoolean("done")) },
            exams = list(o, "exams") { ExamEntity(it.getLong("id"), it.optString("title"), it.getLong("day"), int(it, "taraz"), it.optString("note")) },
            scores = list(o, "scores") { ExamScoreEntity(it.getLong("id"), it.getLong("exam"), it.getString("subj"), it.getInt("p"), it.optString("note")) },
            prefs = list(o, "prefs") { UserPreferenceEntity(it.getString("k"), it.getString("v")) },
            settings = settings,
        )
    }

    private inline fun <T> arr(l: List<T>, f: (T) -> JSONObject) = JSONArray().also { a -> l.forEach { a.put(f(it)) } }
    private inline fun <T> list(o: JSONObject, k: String, f: (JSONObject) -> T): List<T> {
        val a = o.optJSONArray(k) ?: return emptyList()
        // Strict: one unreadable row means a damaged backup; failing here keeps the local data intact.
        return (0 until a.length()).map { f(a.getJSONObject(it)) }
    }
}
