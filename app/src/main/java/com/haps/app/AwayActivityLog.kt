package com.haps.app

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.haps.app.data.ActivityCategory
import com.haps.app.domain.SessionSplitter
import com.haps.app.guard.Study
import com.haps.app.timer.TimerController
import com.haps.app.util.LocalSettings
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal class AwayActivityLog(private val app: HapsApp) : DefaultLifecycleObserver {
    data class Gap(val start: Long, val end: Long)
    data class Label(val title: String, val category: ActivityCategory)
    data class Prompt(val gap: Gap, val saving: Boolean = false, val saveFailed: Boolean = false)

    private val prefs = app.getSharedPreferences("away_activity", Context.MODE_PRIVATE)
    private val currentPrompt = MutableStateFlow<Prompt?>(null)
    val prompt = currentPrompt.asStateFlow()
    private val currentLabels = MutableStateFlow(loadLabels())
    val labels = currentLabels.asStateFlow()

    override fun onStop(owner: LifecycleOwner) {
        if (LocalSettings.onboardingSeen && LocalSettings.subjectsReady) {
            prefs.edit().putLong("left_at", System.currentTimeMillis()).apply()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        val leftAt = prefs.getLong("left_at", 0L)
        val returnedAt = System.currentTimeMillis()
        prefs.edit().remove("left_at").apply()
        if (returnedAt - leftAt !in MIN_GAP..MAX_GAP || leftAt <= 0L) return
        if (currentPrompt.value?.saving == true) return

        // Use the untracked part of the gap around any timer that ran in the background.
        val start = maxOf(leftAt, TimerController.lastStoppedAt, Study.recordedThrough(app, returnedAt))
        val end = minOf(returnedAt, TimerController.session.value?.startMillis ?: returnedAt)
        if (end - start >= MIN_GAP) currentPrompt.value = Prompt(Gap(start, end))
    }

    fun dismiss() {
        if (currentPrompt.value?.saving != true) currentPrompt.value = null
    }

    fun addLabel(title: String) {
        val name = title.trim()
        if (name.isBlank() || labels.value.any { it.title == name }) return
        setLabels(labels.value + Label(name, ActivityCategory.OTHER))
    }

    fun removeLabel(label: Label) = setLabels(labels.value - label)

    fun save(label: Label) {
        val pending = currentPrompt.value ?: return
        if (pending.saving) return
        currentPrompt.value = pending.copy(saving = true, saveFailed = false)
        val (start, end) = pending.gap
        app.appScope.launch(Dispatchers.Main.immediate) {
            try {
                val slices = SessionSplitter.recorded(Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), ZoneId.systemDefault())
                app.repository.saveTimerResult("away:$start:$end", null, label.title, label.category, null, slices, false)
                currentPrompt.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                currentPrompt.value = pending.copy(saveFailed = true)
            }
        }
    }

    private fun setLabels(labels: List<Label>) {
        val json = JSONArray()
        labels.forEach { json.put(JSONObject().put("title", it.title).put("category", it.category.name)) }
        prefs.edit().putString("labels", json.toString()).apply()
        currentLabels.value = labels
    }

    private fun loadLabels(): List<Label> {
        val raw = prefs.getString("labels", null)
        if (raw != null) {
            return runCatching {
                val json = JSONArray(raw)
                List(json.length()) { index ->
                    val item = json.getJSONObject(index)
                    Label(item.getString("title"), ActivityCategory.valueOf(item.getString("category")))
                }
            }.getOrElse { defaultLabels }
        }
        return defaultLabels
    }

    private companion object {
        const val MIN_GAP = 5 * 60_000L
        const val MAX_GAP = 6 * 60 * 60_000L
        val defaultLabels = listOf(
            Label("غذا", ActivityCategory.PERSONAL),
            Label("حمام/سرویس", ActivityCategory.PERSONAL),
            Label("استراحت", ActivityCategory.REST),
            Label("سایر", ActivityCategory.OTHER),
        )
    }
}
