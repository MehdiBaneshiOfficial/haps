package com.haps.app.data

import android.content.Context
import com.haps.app.domain.AdaptiveReview
import com.haps.app.domain.CoachExperience
import com.haps.app.domain.CoachFeedback
import com.haps.app.domain.CoachTone
import com.haps.app.domain.RecallGrade
import com.haps.app.domain.RecallState
import com.haps.app.domain.TopicMastery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class CoachTopic(
    val name: String,
    val answers: Int = 0,
    val mastery: Double? = null,
    val recall: RecallState? = null,
)

data class CoachMemoryState(
    val tone: CoachTone = CoachTone.DEFAULT,
    val experiences: List<CoachExperience> = emptyList(),
    val topics: List<CoachTopic> = emptyList(),
)

/** Local, bounded records. Reopening a card doesn't create another observation. */
class CoachMemory(context: Context) {
    private val prefs = context.getSharedPreferences("coach_memory_v1", Context.MODE_PRIVATE)
    private val stored = MutableStateFlow(read())
    val state = stored.asStateFlow()

    fun record(key: String, day: Long, period: Int, feedback: CoachFeedback? = null, activityId: Long? = null) {
        val old = stored.value
        val existing = old.experiences.firstOrNull { it.day == day && it.key == key }
        if (existing != null && (feedback == null || (existing.feedback == feedback && existing.activityId == activityId))) return
        val event = existing?.copy(feedback = feedback, activityId = activityId) ?: CoachExperience(day, key, period, feedback, activityId)
        save(old.copy(experiences = (old.experiences.filter {
            it.day >= day - 56 && (it.day != day || it.key != key)
        } + event).takeLast(512)))
    }

    fun resolve(activityId: Long, completed: Boolean?) {
        val old = stored.value
        val updated = old.experiences.map {
            if (it.activityId == activityId) it.copy(completed = completed) else it
        }
        if (old.experiences != updated) save(old.copy(experiences = updated))
    }

    fun setTone(tone: CoachTone) = save(stored.value.copy(tone = tone))

    fun answer(name: String, correct: Boolean) = updateTopic(name) {
        it.copy(answers = it.answers + 1, mastery = TopicMastery.update(it.mastery, correct))
    }

    fun rate(name: String, grade: RecallGrade, day: Long) = updateTopic(name) {
        if (it.recall != null && it.recall.day >= day) it
        else it.copy(recall = AdaptiveReview.rate(it.recall, grade, day))
    }

    fun clear() {
        prefs.edit().remove("snapshot").apply()
        stored.value = CoachMemoryState()
    }

    private fun updateTopic(raw: String, transform: (CoachTopic) -> CoachTopic) {
        val name = raw.trim().replace(Regex("\\s+"), " ").take(80)
        if (name.isBlank()) return
        val old = stored.value
        val existing = old.topics.firstOrNull { it.name == name }
        if (existing == null && old.topics.size >= 100) return
        val updated = transform(existing ?: CoachTopic(name))
        if (updated != existing) save(old.copy(topics = if (existing == null) old.topics + updated else
            old.topics.map { if (it.name == name) updated else it }))
    }

    private fun save(value: CoachMemoryState) {
        val events = JSONArray()
        value.experiences.forEach {
            events.put(JSONObject().put("day", it.day).put("key", it.key).put("period", it.period)
                .put("feedback", it.feedback?.name).put("activityId", it.activityId).put("completed", it.completed))
        }
        val topics = JSONArray()
        value.topics.forEach {
            val recall = it.recall?.let { r ->
                JSONObject().put("day", r.day).put("difficulty", r.difficulty)
                    .put("stability", r.stability).put("due", r.due)
            }
            topics.put(JSONObject().put("name", it.name).put("answers", it.answers)
                .put("mastery", it.mastery).put("recall", recall))
        }
        prefs.edit().putString("snapshot", JSONObject().put("tone", value.tone.name)
            .put("events", events).put("topics", topics).toString()).apply()
        stored.value = value
    }

    private fun read(): CoachMemoryState = runCatching {
        val json = JSONObject(prefs.getString("snapshot", "{}") ?: "{}")
        val tone = CoachTone.entries.firstOrNull { it.name == json.optString("tone") } ?: CoachTone.DEFAULT
        val events = json.optJSONArray("events")
        val topics = json.optJSONArray("topics")
        CoachMemoryState(
            tone = tone,
            experiences = List(events?.length() ?: 0) { i ->
                val item = requireNotNull(events).getJSONObject(i)
                CoachExperience(item.getLong("day"), item.getString("key"), item.getInt("period"),
                    CoachFeedback.entries.firstOrNull { it.name == item.optString("feedback") },
                    item.optLong("activityId", -1).takeIf { it > 0 },
                    if (item.isNull("completed")) null else item.getBoolean("completed"))
            },
            topics = List(topics?.length() ?: 0) { i ->
                val item = requireNotNull(topics).getJSONObject(i)
                val r = item.optJSONObject("recall")
                CoachTopic(item.getString("name"), item.getInt("answers"),
                    item.optDouble("mastery").takeIf { it.isFinite() },
                    r?.let { RecallState(it.getLong("day"), it.getDouble("difficulty"), it.getDouble("stability"), it.getLong("due")) })
            },
        )
    }.getOrDefault(CoachMemoryState())
}
