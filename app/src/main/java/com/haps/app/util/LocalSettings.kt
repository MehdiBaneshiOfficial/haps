package com.haps.app.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Small device-local settings that services and receivers must read without the database
 * (timeline snap, reminders, timer sound). Initialized once in HapsApp.onCreate.
 */
object LocalSettings {
    private lateinit var sp: SharedPreferences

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
    fun setStudyGoal(v: Int) { sp.edit().putInt(KEY_GOAL, v).apply(); _studyGoal.value = v }
    fun setExamDay(v: Long?) { sp.edit().putLong(KEY_EXAM, v ?: -1L).apply(); _examDay.value = v }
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
