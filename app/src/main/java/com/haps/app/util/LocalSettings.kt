package com.haps.app.util

import android.content.Context
import android.content.SharedPreferences
import com.haps.app.domain.CurriculumScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Small device-local settings that services and receivers must read without the database
 * (timeline snap, reminders, timer sound). Initialized once in HapsApp.onCreate.
 */
object LocalSettings {
    private lateinit var sp: SharedPreferences

    private val _curriculum = MutableStateFlow<CurriculumScope?>(null)
    val curriculum: StateFlow<CurriculumScope?> = _curriculum

    private val _snap = MutableStateFlow(15)
    private val _reminderEnabled = MutableStateFlow(true)
    private val _reminderLead = MutableStateFlow(5)
    private val _timerSound = MutableStateFlow(true)
    private val _studyGoal = MutableStateFlow(240)
    private val _examDay = MutableStateFlow<Long?>(null)

    /** Timeline snap in minutes (5 or 15). */
    val snap: StateFlow<Int> = _snap
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled
    /** Minutes before an activity starts at which the reminder fires. */
    val reminderLead: StateFlow<Int> = _reminderLead
    val timerSound: StateFlow<Boolean> = _timerSound
    /** Daily study goal in minutes (shown on the Home hero). */
    val studyGoal: StateFlow<Int> = _studyGoal
    /** Epoch day of the konkoor, or null when the user has not set it. */
    val examDay: StateFlow<Long?> = _examDay

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences("haps_local", Context.MODE_PRIVATE)
        _curriculum.value = CurriculumScope.fromKey(sp.getString(KEY_CURRICULUM, null))
        _snap.value = sp.getInt(KEY_SNAP, 15).takeIf { it == 5 || it == 15 } ?: 15
        _reminderEnabled.value = sp.getBoolean(KEY_REMINDER, true)
        _reminderLead.value = sp.getInt(KEY_LEAD, 5).coerceIn(0, 60)
        _timerSound.value = sp.getBoolean(KEY_SOUND, true)
        _studyGoal.value = sp.getInt(KEY_GOAL, 240).coerceIn(30, 900)
        _examDay.value = sp.getLong(KEY_EXAM, -1L).takeIf { it >= 0 }
    }

    fun setSnap(v: Int) { sp.edit().putInt(KEY_SNAP, v).apply(); _snap.value = v }
    fun setReminderEnabled(v: Boolean) { sp.edit().putBoolean(KEY_REMINDER, v).apply(); _reminderEnabled.value = v }
    fun setReminderLead(v: Int) { sp.edit().putInt(KEY_LEAD, v).apply(); _reminderLead.value = v }
    fun setStudyGoal(v: Int) { sp.edit().putInt(KEY_GOAL, v).apply(); _studyGoal.value = v; cloudChanged() }
    fun setExamDay(v: Long?) { sp.edit().putLong(KEY_EXAM, v ?: -1L).apply(); _examDay.value = v; cloudChanged() }

    fun setCurriculum(scope: CurriculumScope) {
        saveCurriculum(scope)
        cloudChanged()
    }

    private fun saveCurriculum(scope: CurriculumScope) {
        sp.edit().putString(KEY_CURRICULUM, scope.key).apply()
        _curriculum.value = scope
    }

    private fun cloudChanged() = runCatching { com.haps.app.online.CloudSync.markDirty() }

    /** The settings that belong to the user, not the phone, so they travel with the cloud backup. */
    fun backupValues(): Map<String, String> = buildMap {
        put(KEY_GOAL, _studyGoal.value.toString())
        _examDay.value?.let { put(KEY_EXAM, it.toString()) }
        put(KEY_SUBJECTS, subjectsReady.toString())
        _curriculum.value?.let { put(KEY_CURRICULUM, it.key) }
    }

    fun restoreBackupValues(m: Map<String, String>) {
        m[KEY_GOAL]?.toIntOrNull()?.let { v -> sp.edit().putInt(KEY_GOAL, v).apply(); _studyGoal.value = v.coerceIn(30, 900) }
        val exam = m[KEY_EXAM]?.toLongOrNull()
        sp.edit().putLong(KEY_EXAM, exam ?: -1L).apply(); _examDay.value = exam
        CurriculumScope.fromKey(m[KEY_CURRICULUM])?.let(::saveCurriculum)
        if (m[KEY_SUBJECTS] == "true") { subjectsReady = true; onboardingSeen = true }
    }
    fun setTimerSound(v: Boolean) { sp.edit().putBoolean(KEY_SOUND, v).apply(); _timerSound.value = v }

    /** Epoch millis of the last reminder check, so the same reminder is never posted twice. */
    var lastReminderMillis: Long
        get() = sp.getLong(KEY_LAST_REMINDER, 0L)
        set(v) { sp.edit().putLong(KEY_LAST_REMINDER, v).apply() }

    /** True once the first-run intro has been finished or skipped. */
    var onboardingSeen: Boolean
        get() = sp.getBoolean(KEY_ONBOARDING, false)
        set(v) { sp.edit().putBoolean(KEY_ONBOARDING, v).apply() }

    /** True once the user has picked a track / confirmed their subjects (first run, or the first launch after the update). */
    var subjectsReady: Boolean
        get() = sp.getBoolean(KEY_SUBJECTS, false)
        set(v) { sp.edit().putBoolean(KEY_SUBJECTS, v).apply() }

    /** User said "no" to the sleep-guess permission card. */
    var sleepAskDismissed: Boolean
        get() = sp.getBoolean("sleep_ask_dismissed", false)
        set(v) { sp.edit().putBoolean("sleep_ask_dismissed", v).apply() }

    /** Epoch day (of the wake-up) whose night was already guessed, so each night is handled once. */
    var sleepHandledDay: Long
        get() = sp.getLong("sleep_handled_day", -1L)
        set(v) { sp.edit().putLong("sleep_handled_day", v).apply() }

    /** The guess waiting for the user's OK: "sleepMs,wakeMs,id1;id2". Empty = nothing to ask. */
    var sleepProposal: String
        get() = sp.getString("sleep_proposal", "") ?: ""
        set(v) { sp.edit().putString("sleep_proposal", v).apply() }

    /** Coach observations hidden for the day, as "key@epochDay"; only today's are kept. */
    fun coachDismissed(): Set<String> {
        val today = java.time.LocalDate.now().toEpochDay()
        return (sp.getStringSet("coach_dismissed", emptySet()) ?: emptySet()).filter { it.endsWith("@$today") }.toSet()
    }

    fun addCoachDismissed(k: String) { sp.edit().putStringSet("coach_dismissed", coachDismissed() + k).apply() }

    private const val KEY_CURRICULUM = "school_curriculum"
    private const val KEY_SUBJECTS = "subjects_ready"
    private const val KEY_ONBOARDING = "onboarding_seen"
    private const val KEY_SNAP = "snap"
    private const val KEY_REMINDER = "reminder_enabled"
    private const val KEY_LEAD = "reminder_lead"
    private const val KEY_SOUND = "timer_sound"
    private const val KEY_GOAL = "study_goal"
    private const val KEY_EXAM = "exam_day"
    private const val KEY_LAST_REMINDER = "last_reminder"
}
