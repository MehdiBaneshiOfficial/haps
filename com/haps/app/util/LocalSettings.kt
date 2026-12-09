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
    private val _onboardingDone = MutableStateFlow(true)

    /** Timeline snap in minutes (5 or 15). */
    val snap: StateFlow<Int> = _snap
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled
    /** Minutes before an activity starts at which the reminder fires. */
    val reminderLead: StateFlow<Int> = _reminderLead
    val timerSound: StateFlow<Boolean> = _timerSound
    /** Daily study goal in minutes (shown on the Home hero). */
    val studyGoal: StateFlow<Int> = _studyGoal

    /** False only on a fresh install until the intro slides were finished or skipped. */
    val onboardingDone: StateFlow<Boolean> = _onboardingDone

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences("haps_local", Context.MODE_PRIVATE)
        _snap.value = sp.getInt(KEY_SNAP, 15).takeIf { it == 5 || it == 15 } ?: 15
        _reminderEnabled.value = sp.getBoolean(KEY_REMINDER, true)
        _reminderLead.value = sp.getInt(KEY_LEAD, 5).coerceIn(0, 60)
        _timerSound.value = sp.getBoolean(KEY_SOUND, true)
        _studyGoal.value = sp.getInt(KEY_GOAL, 240).coerceIn(30, 900)
        _onboardingDone.value = sp.getBoolean(KEY_ONBOARDED, false)
    }

    fun setSnap(v: Int) { sp.edit().putInt(KEY_SNAP, v).apply(); _snap.value = v }
    fun setReminderEnabled(v: Boolean) { sp.edit().putBoolean(KEY_REMINDER, v).apply(); _reminderEnabled.value = v }
    fun setReminderLead(v: Int) { sp.edit().putInt(KEY_LEAD, v).apply(); _reminderLead.value = v }
    fun setStudyGoal(v: Int) { sp.edit().putInt(KEY_GOAL, v).apply(); _studyGoal.value = v }
    fun setOnboardingDone(v: Boolean) { sp.edit().putBoolean(KEY_ONBOARDED, v).apply(); _onboardingDone.value = v }
    fun setTimerSound(v: Boolean) { sp.edit().putBoolean(KEY_SOUND, v).apply(); _timerSound.value = v }

    /** Epoch millis of the last reminder check, so the same reminder is never posted twice. */
    var lastReminderMillis: Long
        get() = sp.getLong(KEY_LAST_REMINDER, 0L)
        set(v) { sp.edit().putLong(KEY_LAST_REMINDER, v).apply() }

    private const val KEY_SNAP = "snap"
    private const val KEY_REMINDER = "reminder_enabled"
    private const val KEY_LEAD = "reminder_lead"
    private const val KEY_SOUND = "timer_sound"
    private const val KEY_GOAL = "study_goal"
    private const val KEY_ONBOARDED = "onboarding_done"
    private const val KEY_LAST_REMINDER = "last_reminder"
}
