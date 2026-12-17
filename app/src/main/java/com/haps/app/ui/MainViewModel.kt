package com.haps.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.haps.app.HapsApp
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.DailyGoalEntity
import com.haps.app.data.DayData
import com.haps.app.data.PlanActual
import com.haps.app.data.RangeData
import com.haps.app.data.RecurrenceRuleEntity
import com.haps.app.data.SubjectEntity
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.SubjectDef
import com.haps.app.domain.Subjects
import com.haps.app.domain.CalendarGrid
import com.haps.app.domain.DaySummary
import com.haps.app.reminders.Reminders
import com.haps.app.timer.TimerController
import com.haps.app.timer.TimerSession
import com.haps.app.data.ActivityCategory
import com.haps.app.util.LocalSettings
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ThemeMode { LIGHT, DARK, SYSTEM }

enum class StatsPeriod { DAY, WEEK, MONTH, YEAR }

/** The window the Stats screen shows ([from]..[to]) and the one it is compared with ([prevFrom]..[prevTo]). */
data class StatsWindow(val period: StatsPeriod, val from: LocalDate, val to: LocalDate, val prevFrom: LocalDate, val prevTo: LocalDate) {
    companion object {
        fun of(period: StatsPeriod, anchor: LocalDate): StatsWindow = when (period) {
            // a day is compared with the average of the 7 days before it
            StatsPeriod.DAY -> StatsWindow(period, anchor, anchor, anchor.minusDays(7), anchor.minusDays(1))
            StatsPeriod.WEEK -> {
                val start = anchor.minusDays(com.haps.app.domain.StatsEngine.weekIndex(anchor).toLong())
                StatsWindow(period, start, start.plusDays(6), start.minusDays(7), start.minusDays(1))
            }
            StatsPeriod.MONTH -> {
                val start = PersianDate.monthStart(anchor)
                StatsWindow(period, start, PersianDate.addMonths(start, 1).minusDays(1), PersianDate.addMonths(start, -1), start.minusDays(1))
            }
            StatsPeriod.YEAR -> {
                val start = PersianDate.yearStart(anchor)
                StatsWindow(period, start, PersianDate.addMonths(start, 12).minusDays(1), PersianDate.addMonths(start, -12), start.minusDays(1))
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as HapsApp).repository

    private val share = SharingStarted.WhileSubscribed(5_000)

    /** Current local time, refreshed regularly so "today" rolls over at midnight. */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            emit(LocalDateTime.now().withSecond(0).withNano(0))
            delay(15_000)
        }
    }.distinctUntilChanged().stateIn(viewModelScope, share, LocalDateTime.now().withSecond(0).withNano(0))

    private val today: Flow<LocalDate> = now.map { it.toLocalDate() }.distinctUntilChanged()

    private fun dayState(dates: Flow<LocalDate>): StateFlow<UiState<DayData>> =
        dates.flatMapLatest { d ->
            repo.observeDay(d)
                .map<DayData, UiState<DayData>> { UiState.Success(it) }
                .onStart { emit(UiState.Loading) }
                .catch { emit(UiState.Error(it.message ?: "خطای نامشخص")) }
        }.stateIn(viewModelScope, share, UiState.Loading)

    val todayState = dayState(today)
    /** Tomorrow's plan — Home's "next 6 hours" can run past midnight. */
    val tomorrowState = dayState(today.map { it.plusDays(1) })

    val selectedDate = MutableStateFlow(LocalDate.now())
    val selectedState = dayState(selectedDate)

    val historyDate = MutableStateFlow(LocalDate.now())
    val historyState = dayState(historyDate)

    /** Zoom level of the single planner screen: 0 = day, 1 = month, 2 = year. */
    val level = MutableStateFlow(0)

    val day24Date = MutableStateFlow(LocalDate.now())
    val statsWeek = MutableStateFlow(false)

    init {
        // Recurring activities are generated lazily around whatever the user is looking at.
        viewModelScope.launch { today.collect { repo.materialize(it.minusDays(1), it.plusDays(60)) } }
        viewModelScope.launch { selectedDate.collect { repo.materialize(it.minusDays(35), it.plusDays(35)) } }
        viewModelScope.launch { historyDate.collect { repo.materialize(it.minusDays(35), it.plusDays(35)) } }
        // Month / year views need their whole range materialized.
        viewModelScope.launch {
            combine(selectedDate, level) { d, l -> viewRange(d, l) }.distinctUntilChanged()
                .collect { (a, b) -> repo.materialize(a, b) }
        }
        viewModelScope.launch { day24Date.collect { repo.materialize(it.minusDays(35), it.plusDays(35)) } }

        // Reminders are re-armed whenever upcoming activities or the reminder settings change.
        viewModelScope.launch {
            today.flatMapLatest { t -> repo.observeActivitiesRange(t.minusDays(1), t.plusDays(7)) }
                .collect { Reminders.reschedule(app) }
        }
        viewModelScope.launch {
            combine(LocalSettings.reminderEnabled, LocalSettings.reminderLead) { e, l -> e to l }
                .collect { Reminders.reschedule(app) }
        }
    }

    /** Activities of the whole month / year around the selected day (progress in the month and year grids). */
    val overview: StateFlow<List<ActivityEntity>> =
        combine(selectedDate, level) { d, l -> viewRange(d, l) }.distinctUntilChanged()
            .flatMapLatest { (a, b) -> repo.observeActivitiesRange(a, b) }
            .stateIn(viewModelScope, share, emptyList())

    /** Real time logged for the selected / history day (timer sessions). */
    val selectedEntries: StateFlow<List<TimeEntryEntity>> = selectedDate
        .flatMapLatest { repo.observeEntriesForDay(it) }
        .stateIn(viewModelScope, share, emptyList())

    /** Real time logged today — feeds the study-hours hero on Home. */
    val todayEntries: StateFlow<List<TimeEntryEntity>> = today
        .flatMapLatest { repo.observeEntriesForDay(it) }
        .stateIn(viewModelScope, share, emptyList())

    val historyEntries: StateFlow<List<TimeEntryEntity>> = historyDate
        .flatMapLatest { repo.observeEntriesForDay(it) }
        .stateIn(viewModelScope, share, emptyList())

    /** Epoch days around the selected day that have activities (dots in the calendar). */
    val calendarMarks: StateFlow<Set<Long>> = selectedDate
        .flatMapLatest { d -> repo.observeActivityDays(d.minusDays(45), d.plusDays(45)) }
        .stateIn(viewModelScope, share, emptySet())

    val day24State: StateFlow<UiState<PlanActual>> =
        day24Date.flatMapLatest { d ->
            repo.observePlanActual(d)
                .map<PlanActual, UiState<PlanActual>> { UiState.Success(it) }
                .onStart { emit(UiState.Loading) }
                .catch { emit(UiState.Error(it.message ?: "خطای نامشخص")) }
        }.stateIn(viewModelScope, share, UiState.Loading)

    /** Hour statistics of the history day, or of its Saturday-first week. */
    val stats: StateFlow<UiState<RangeData>> =
        combine(historyDate, statsWeek) { d, week -> d to week }
            .flatMapLatest { (d, week) ->
                val from = if (week) CalendarGrid.weekStart(d) else d
                val to = if (week) from.plusDays(6) else d
                repo.observeRange(from, to)
                    .map<RangeData, UiState<RangeData>> { UiState.Success(it) }
                    .onStart { emit(UiState.Loading) }
                    .catch { emit(UiState.Error(it.message ?: "خطای نامشخص")) }
            }.stateIn(viewModelScope, share, UiState.Loading)

    /** Stats screen: which period and which date inside it. Opens on today. */
    val statsPeriod = MutableStateFlow(StatsPeriod.DAY)
    val statsAnchor = MutableStateFlow(LocalDate.now())
    val statsWindow: StateFlow<StatsWindow> = combine(statsPeriod, statsAnchor) { p, a -> StatsWindow.of(p, a) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, StatsWindow.of(StatsPeriod.DAY, LocalDate.now()))
    /** Activities + entries of the comparison window and the shown window together (prevFrom..to). */
    val statsData: StateFlow<UiState<RangeData>> =
        statsWindow.flatMapLatest { w ->
            flow<UiState<RangeData>> {
                val today = LocalDate.now()
                if (!w.prevFrom.isAfter(today)) repo.materialize(w.prevFrom, if (w.to.isAfter(today)) today else w.to)
                emitAll(repo.observeRange(w.prevFrom, w.to).map { UiState.Success(it) })
            }.onStart { emit(UiState.Loading) }
                .catch { emit(UiState.Error(it.message ?: "خطای نامشخص")) }
        }.stateIn(viewModelScope, share, UiState.Loading)

    /** Report window in days ending today (7 or 30) and the data behind the stats screen. */
    val reportDays = MutableStateFlow(30)
    val report: StateFlow<UiState<RangeData>> =
        combine(today, reportDays) { t, d -> t to d }
            .flatMapLatest { (t, d) ->
                val from = t.minusDays(d - 1L)
                flow<UiState<RangeData>> {
                    repo.materialize(from, t)
                    emitAll(repo.observeRange(from, t).map { UiState.Success(it) })
                }.onStart { emit(UiState.Loading) }
                    .catch { emit(UiState.Error(it.message ?: "خطای نامشخص")) }
            }.stateIn(viewModelScope, share, UiState.Loading)

    val snap: StateFlow<Int> = LocalSettings.snap
    val timer: StateFlow<TimerSession?> = TimerController.session

    val summaries: StateFlow<UiState<List<DaySummary>>> =
        today.flatMapLatest { t ->
            repo.observeSummaries(t.minusDays(89), t)
                .map<List<DaySummary>, UiState<List<DaySummary>>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.message ?: "خطای نامشخص")) }
        }.stateIn(viewModelScope, share, UiState.Loading)

    val themeMode: StateFlow<ThemeMode> = repo.observePreference(PREF_THEME)
        .map { v -> ThemeMode.entries.firstOrNull { it.name == v } ?: ThemeMode.SYSTEM }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun setTheme(mode: ThemeMode) = launch { repo.setPreference(PREF_THEME, mode.name) }

    val palette: StateFlow<com.haps.app.ui.theme.HapsPalette> = repo.observePreference(PREF_PALETTE)
        .map { v -> com.haps.app.ui.theme.HapsPalette.entries.firstOrNull { it.name == v } ?: com.haps.app.ui.theme.HapsPalette.PHOENIX }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.haps.app.ui.theme.HapsPalette.PHOENIX)

    fun setPalette(p: com.haps.app.ui.theme.HapsPalette) = launch { repo.setPreference(PREF_PALETTE, p.name) }

    // Subjects (the user's own دروس)
    val subjects: StateFlow<List<SubjectEntity>> = repo.observeSubjects()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** First-run setup: stores the confirmed list, in the order given. */
    fun setupSubjects(list: List<SubjectDef>, onDone: () -> Unit) = launch {
        repo.replaceSubjects(list.mapIndexed { i, d -> SubjectEntity(d.id, d.name, d.color, i) })
        onDone()
    }

    fun addSubject(name: String) = launch {
        val clean = name.trim()
        if (clean.isEmpty() || subjects.value.any { it.name == clean }) return@launch
        val id = Subjects.newId(System.currentTimeMillis(), subjects.value.map { it.id }.toSet())
        repo.addSubject(id, clean, Subjects.nextColor(subjects.value.map { it.color }))
    }

    fun deleteSubject(id: String) = launch { repo.deleteSubject(id) }

    // ── Sleep guess: last phone use + 15 min → first use after the long gap ──
    data class SleepProposal(val sleepMs: Long, val wakeMs: Long, val ids: List<Long>)

    private val _sleepProposal = MutableStateFlow(parseProposal(LocalSettings.sleepProposal))
    val sleepProposal: StateFlow<SleepProposal?> = _sleepProposal
    val sleepAccess = MutableStateFlow(false)

    private fun parseProposal(s: String): SleepProposal? = runCatching {
        val p = s.split(",")
        SleepProposal(p[0].toLong(), p[1].toLong(), p[2].split(";").filter { it.isNotBlank() }.map { it.toLong() })
    }.getOrNull()

    private fun storeProposal(p: SleepProposal?) {
        LocalSettings.sleepProposal = p?.let { "${it.sleepMs},${it.wakeMs},${it.ids.joinToString(";")}" } ?: ""
        _sleepProposal.value = p
    }

    /** Called when Home is shown. Guesses last night once per day and saves it as done sleep blocks, then asks. */
    fun checkSleep() = launch {
        val app = getApplication<Application>()
        // تا وقتی خوابِ دیشب تأیید نشده، برنامه را بر اساسش عوض نکن
        if (_sleepProposal.value == null) com.haps.app.guard.Sleep.refresh(app)
        sleepAccess.value = com.haps.app.util.SleepDetector.hasAccess(app)
        if (!sleepAccess.value) return@launch
        val zone = java.time.ZoneId.systemDefault()
        val nowMs = System.currentTimeMillis()
        val moments = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.haps.app.util.SleepDetector.usageMoments(app, nowMs - 30 * 3_600_000L, nowMs)
        }
        val w = com.haps.app.domain.SleepGuess.guess(moments, nowMs, zone) ?: return@launch
        val wakeDay = java.time.Instant.ofEpochMilli(w.wakeMs).atZone(zone).toLocalDate().toEpochDay()
        if (LocalSettings.sleepHandledDay >= wakeDay) return@launch
        LocalSettings.sleepHandledDay = wakeDay
        val pieces = com.haps.app.domain.SleepGuess.pieces(w, zone)
        // the user already logged this night's sleep themselves: leave it alone
        val already = pieces.any { (d, s, e) ->
            repo.findOverlaps(LocalDate.ofEpochDay(d), s, e, -1L)
                .any { it.category == ActivityCategory.SLEEP && it.status == ActivityStatus.COMPLETED }
        }
        if (already) return@launch
        storeProposal(SleepProposal(w.sleepMs, w.wakeMs, saveSleep(pieces)))
    }

    private suspend fun saveSleep(pieces: List<Triple<Long, Int, Int>>): List<Long> = pieces.map { (d, s, e) ->
        repo.addActivity(
            ActivityEntity(
                title = "خواب", description = "ثبت خودکار از روی استفادهٔ گوشی", dateEpochDay = d, startMinute = s, endMinute = e,
                category = ActivityCategory.SLEEP, status = ActivityStatus.COMPLETED,
            ),
        )
    }

    /** "درسته": keep the blocks, hide the card. */
    fun confirmSleep() = launch {
        storeProposal(null)
        com.haps.app.guard.Sleep.refresh(getApplication())
    }

    /** New times chosen by the user: the blocks are replaced. */
    fun editSleep(sleepMs: Long, wakeMs: Long) = launch {
        val p = _sleepProposal.value ?: return@launch
        p.ids.forEach { repo.deleteActivity(it) }
        if (wakeMs > sleepMs) saveSleep(com.haps.app.domain.SleepGuess.pieces(
            com.haps.app.domain.SleepWindow(sleepMs, wakeMs), java.time.ZoneId.systemDefault(),
        ))
        storeProposal(null)
        com.haps.app.guard.Sleep.refresh(getApplication())
    }

    /** "اشتباهه، نخوابیده بودم": remove the blocks. */
    fun rejectSleep() = launch {
        _sleepProposal.value?.ids?.forEach { repo.deleteActivity(it) }
        storeProposal(null)
    }

    // Mock exams (stage 4)
    val exams: StateFlow<List<com.haps.app.domain.ExamRecord>> = repo.observeExams()
        .stateIn(viewModelScope, share, emptyList())

    fun saveExam(exam: com.haps.app.data.ExamEntity, scores: List<com.haps.app.data.ExamScoreEntity>, onDone: () -> Unit) = launch {
        repo.saveExam(exam, scores); onDone()
    }

    fun deleteExam(id: Long) = launch { repo.deleteExam(id) }

    // ── Coach: re-analyses everything every minute ──
    private val dismissedCoach = MutableStateFlow(LocalSettings.coachDismissed())

    private val coachData: Flow<RangeData> = today.flatMapLatest { t -> repo.observeRange(t.minusDays(13), t.plusDays(1)) }

    val coach: StateFlow<List<com.haps.app.domain.CoachMessage>> =
        combine(now, coachData, subjects, exams, timer) { n, d, subs, ex, tm -> arrayOf<Any?>(n, d, subs, ex, tm) }
            .combine(dismissedCoach) { arr, dismissed ->
                @Suppress("UNCHECKED_CAST")
                val n = arr[0] as LocalDateTime; val d = arr[1] as RangeData
                val subs = arr[2] as List<SubjectEntity>; val ex = arr[3] as List<com.haps.app.domain.ExamRecord>
                val tm = arr[4] as TimerSession?
                val t = n.toLocalDate().toEpochDay()
                val sleep = d.activities.filter {
                    it.category == ActivityCategory.SLEEP && it.status == ActivityStatus.COMPLETED &&
                        ((it.dateEpochDay == t && it.startMinute < 12 * 60) || (it.dateEpochDay == t - 1 && it.startMinute >= 18 * 60))
                }.sumOf { it.endMinute - it.startMinute }.takeIf { it > 0 }
                runCatching {
                    com.haps.app.domain.Coach.analyze(
                        com.haps.app.domain.CoachInput(
                            now = n, acts = d.activities, entries = d.entries, subjects = subs.map { it.id to it.name }, exams = ex,
                            goalMinutes = com.haps.app.guard.DailyGoal.current(getApplication()), examDay = LocalSettings.examDay.value,
                            timer = tm?.let { com.haps.app.domain.RunningTimer(it.activityId, it.title, it.category, it.startMillis, it.plannedMinutes, System.currentTimeMillis()) },
                            lastSleepMinutes = sleep,
                        ),
                    )
                }.getOrDefault(emptyList()).filter { "${it.key}@$t" !in dismissed }
            }.stateIn(viewModelScope, share, emptyList())

    /** "Not now": hides this observation for the rest of the day. */
    fun dismissCoach(key: String) {
        val k = "$key@${LocalDate.now().toEpochDay()}"
        LocalSettings.addCoachDismissed(k)
        dismissedCoach.value = LocalSettings.coachDismissed()
    }

    /** Runs a coach suggestion. [onTimer] opens the big timer when one was started. */
    fun runCoach(a: com.haps.app.domain.CoachAction, onTimer: () -> Unit) = launch {
        when (a) {
            is com.haps.app.domain.CoachAction.StartBlock -> { startTimer(a.activityId, a.title, ActivityCategory.STUDY, a.minutes.coerceAtLeast(5)); onTimer() }
            is com.haps.app.domain.CoachAction.StopTimer -> stopTimer(false)
            is com.haps.app.domain.CoachAction.OpenStats -> {}
            is com.haps.app.domain.CoachAction.Plan -> {
                val start = a.start.coerceIn(0, 1439)
                val end = (start + a.minutes).coerceAtMost(1440)
                if (end - start < 15) return@launch
                val day = LocalDate.now()
                val blocked = repo.findOverlaps(day, start, end, 0).any { it.status != ActivityStatus.SKIPPED }
                if (blocked) return@launch
                val title = com.haps.app.domain.TaskTitle.auto(a.subjectName, a.taskType, null) { it.fa() }.ifBlank { a.subjectName }
                val id = repo.addActivity(
                    ActivityEntity(title = title, dateEpochDay = day.toEpochDay(), startMinute = start, endMinute = end,
                        category = ActivityCategory.STUDY, subject = a.subjectId, taskType = a.taskType),
                )
                if (a.startNow) { startTimer(id, title, ActivityCategory.STUDY, end - start); onTimer() }
            }
        }
    }


    // Activities
    suspend fun getActivity(id: Long) = repo.getActivity(id)
    suspend fun recommend(spec: com.haps.app.domain.TaskSpec) = repo.recommend(spec)
    suspend fun findOverlaps(date: LocalDate, start: Int, end: Int, excludeId: Long) =
        repo.findOverlaps(date, start, end, excludeId)

    fun saveActivity(activity: ActivityEntity, onDone: () -> Unit) = launch {
        repo.saveActivity(activity); onDone()
    }

    /** "Start studying" with no planned block: makes a block for [subject] starting now and runs the timer on it. */
    fun startFreeStudy(subject: SubjectEntity, nowMinute: Int, onStarted: () -> Unit) = launch {
        val start = nowMinute.coerceIn(0, 1439)
        val end = (start + 60).coerceAtMost(1440)
        val id = repo.addActivity(
            ActivityEntity(
                title = subject.name, dateEpochDay = LocalDate.now().toEpochDay(), startMinute = start, endMinute = end,
                category = ActivityCategory.STUDY, subject = subject.id,
            ),
        )
        startTimer(id, subject.name, ActivityCategory.STUDY, end - start)
        onStarted()
    }

    fun deleteActivity(id: Long, onDone: () -> Unit) = launch { repo.deleteActivity(id); onDone() }
    fun moveActivity(id: Long, startMinute: Int, endMinute: Int) = launch { repo.moveActivity(id, startMinute, endMinute) }

    // Recurring series
    suspend fun getRule(id: Long) = repo.getRule(id)

    fun createSeries(rule: RecurrenceRuleEntity, horizon: LocalDate, onDone: () -> Unit) = launch {
        repo.createRule(rule, horizon); onDone()
    }

    fun saveSeriesEdit(activity: ActivityEntity, rule: RecurrenceRuleEntity, horizon: LocalDate, onDone: () -> Unit) = launch {
        repo.saveSeriesEdit(activity, rule, horizon); onDone()
    }

    fun deleteSeriesFrom(id: Long, onDone: () -> Unit) = launch { repo.deleteSeriesFrom(id); onDone() }

    // Timer
    fun startTimer(activityId: Long?, title: String, category: ActivityCategory, plannedMinutes: Int) =
        TimerController.start(getApplication<Application>(), activityId, title, category, plannedMinutes)

    /** Ends the timer (its real time is logged); [markDone] also completes the linked activity. */
    fun stopTimer(markDone: Boolean = false) {
        val ended = TimerController.stop(getApplication<Application>())
        val id = ended?.activityId
        if (id != null) launch {
            if (markDone) repo.setActivityStatus(id, ActivityStatus.COMPLETED)
            offerReview(id)
        }
    }

    // Spaced review: only offered, never added without a tap
    private val _reviewOffer = MutableStateFlow<ActivityEntity?>(null)
    val reviewOffer: StateFlow<ActivityEntity?> = _reviewOffer

    private suspend fun offerReview(id: Long) {
        val a = repo.getActivity(id) ?: return
        if (a.category == ActivityCategory.STUDY && a.taskType != "review" && a.taskType != "routine") _reviewOffer.value = a
    }

    fun dismissReview() { _reviewOffer.value = null }

    fun acceptReview() = launch {
        val a = _reviewOffer.value ?: return@launch
        _reviewOffer.value = null
        val today = LocalDate.now()
        val last = today.plusDays(40)
        repo.materialize(today, last)
        val acts = repo.observeRange(today, last).first().activities
        val title = com.haps.app.domain.ReviewPlanner.TITLE_PREFIX + a.title
        // همین درس از قبل در صف مرور است
        if (acts.any { it.title == title && it.dateEpochDay > today.toEpochDay() && it.status == ActivityStatus.PENDING }) return@launch
        val byDay = acts.groupBy { it.dateEpochDay }
        com.haps.app.domain.ReviewPlanner.plan(today.toEpochDay(), a.startMinute, a.endMinute - a.startMinute) { d ->
            val list = byDay[d].orEmpty()
            com.haps.app.domain.ReviewPlanner.Day(list.map { it.startMinute to it.endMinute }, list.count { it.taskType == "review" })
        }.forEach {
            repo.addActivity(
                ActivityEntity(
                    title = title, dateEpochDay = it.day, startMinute = it.start, endMinute = it.end,
                    category = ActivityCategory.STUDY, subject = a.subject, taskType = "review",
                ),
            )
        }
    }

    fun deleteEntry(id: Long) = launch { repo.deleteEntry(id) }
    fun setStatus(id: Long, status: ActivityStatus) = launch {
        repo.setActivityStatus(id, status)
        if (status == ActivityStatus.COMPLETED) offerReview(id)
        else if (_reviewOffer.value?.id == id) dismissReview()
    }

    // Goals
    fun saveGoal(goal: DailyGoalEntity) = launch { repo.saveGoal(goal) }
    fun deleteGoal(id: Long) = launch { repo.deleteGoal(id) }
    fun setGoalCompleted(id: Long, completed: Boolean) = launch { repo.setGoalCompleted(id, completed) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun viewRange(d: LocalDate, level: Int): Pair<LocalDate, LocalDate> = when (level) {
        0 -> d to d
        1 -> PersianDate.monthStart(d).let { it to it.plusDays(PersianDate.daysInMonth(d) - 1L) }
        else -> PersianDate.yearStart(d).let { it to PersianDate.addMonths(it, 12).minusDays(1) }
    }

    companion object {
        const val PREF_THEME = "theme_mode"
        const val PREF_PALETTE = "theme_palette"
    }
}
