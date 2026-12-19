package com.haps.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.haps.app.HapsApp
import com.haps.app.data.CoachMemory
import com.haps.app.domain.AdaptiveCoach
import com.haps.app.domain.BlockCompletionModel
import com.haps.app.domain.StudyBlockFeatures
import com.haps.app.domain.StudyOutcome
import com.haps.app.domain.StudyBlockPreference
import com.haps.app.domain.StudyRoutineFilter
import com.haps.app.domain.CoachFeedback
import com.haps.app.domain.StudyProgress
import com.haps.app.domain.RecoveryMove
import com.haps.app.domain.RecoveryPlan
import com.haps.app.domain.RecoveryPlanner
import com.haps.app.domain.UserProfile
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
import com.haps.app.domain.CurriculumBank
import com.haps.app.domain.CurriculumSelection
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class CoachWeekly(
    val recent: Int,
    val older: Int,
    val slowing: Boolean,
    val completion: Double?,
    val tomorrow: Pair<String, Double>?,
    val preferredRescueMinutes: Int,
)
data class RescueSuggestion(val id: Long, val title: String, val minutes: Int)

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
    val coachMemory = CoachMemory(app)
    private val timerApp = app as HapsApp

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
    val todayBlockMinutes = today.flatMapLatest { repo.observeBlockMinutes(it) }
        .stateIn(viewModelScope, share, emptyMap())
    val recoveryRequested = MutableStateFlow(false)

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
    val statsPeriod = MutableStateFlow(StatsPeriod.WEEK)
    val statsAnchor = MutableStateFlow(LocalDate.now())
    val statsWindow: StateFlow<StatsWindow> = combine(statsPeriod, statsAnchor) { p, a -> StatsWindow.of(p, a) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, StatsWindow.of(StatsPeriod.DAY, LocalDate.now()))
    /** Activities + entries of the comparison window and the shown window together (prevFrom..to). */
    val statsBlockMinutes = statsWindow.flatMapLatest { repo.observeBlockMinutes(it.from, it.to) }
        .stateIn(viewModelScope, share, emptyMap())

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

    private val coachData: Flow<RangeData> = today.flatMapLatest { t -> repo.observeRange(t.minusDays(14), t.plusDays(1)) }

    private data class CoachSnapshot(
        val now: LocalDateTime,
        val range: RangeData,
        val subjects: List<SubjectEntity>,
        val exams: List<com.haps.app.domain.ExamRecord>,
        val timer: TimerSession?,
    )

    val coach: StateFlow<List<com.haps.app.domain.CoachMessage>> =
        combine(now, coachData, subjects, exams, timer, ::CoachSnapshot)
            .combine(combine(dismissedCoach, coachMemory.state, ::Pair)) { (n, d, subs, ex, tm), (dismissed, memory) ->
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
                }.getOrDefault(emptyList()).filter { "${it.key}@$t" !in dismissed }.let {
                    AdaptiveCoach.order(it, memory.experiences, t, n.hour / 6)
                }
            }.stateIn(viewModelScope, share, emptyList())

    val coachWeekly = combine(today, coachData) { date, data ->
        val end = date.toEpochDay()
        val daily = StudyProgress.recordedByDay(data.entries)
        fun past(start: Long) = (start until start + 7).map { daily[it] ?: 0 }
        val recent = past(end - 7)
        val older = past(end - 14)
        val finished = data.activities.filter {
            it.category == ActivityCategory.STUDY && it.dateEpochDay in (end - 7) until end &&
                it.status in listOf(ActivityStatus.COMPLETED, ActivityStatus.SKIPPED)
        }
        fun block(a: ActivityEntity) = StudyBlockFeatures(a.startMinute, a.endMinute - a.startMinute, a.subject)
        val example = data.activities.filter { it.dateEpochDay == end + 1 &&
            it.category == ActivityCategory.STUDY && it.status == ActivityStatus.PENDING }.minByOrNull { it.startMinute }
        val outcomes = finished.map { StudyOutcome(block(it), it.status == ActivityStatus.COMPLETED) }
        val prediction = example?.let { a ->
            BlockCompletionModel.estimate(outcomes, block(a))?.let { a.title to it }
        }
        val belowRoutine = StudyRoutineFilter.belowRoutine(older, recent) ?: 0.0
        CoachWeekly(recent.sum(), older.sum(), belowRoutine >= 0.65 && AdaptiveCoach.slowing(older, recent),
            AdaptiveCoach.completion(finished.count { it.status == ActivityStatus.COMPLETED }, finished.size),
            prediction, StudyBlockPreference.rescueMinutes(outcomes))
    }.stateIn(viewModelScope, share, null)

    fun scheduleSessionReview(name: String, grade: com.haps.app.domain.RecallGrade) = launch {
        coachMemory.rate(name, grade, LocalDate.now().toEpochDay())
        coachMemory.state.value.topics.firstOrNull { it.name == name }?.let { scheduleCoachReview(it) }
    }

    suspend fun scheduleCoachReview(topic: com.haps.app.data.CoachTopic): LocalDate? {
        val recall = topic.recall ?: return null
        val from = LocalDate.now()
        val due = maxOf(from.toEpochDay(), recall.due)
        val last = LocalDate.ofEpochDay(due + 6)
        val dueDate = LocalDate.ofEpochDay(due)
        repo.materialize(dueDate, last)
        val pending = repo.observeRange(from, last).first().activities.firstOrNull {
            it.taskType == "review" && it.title == com.haps.app.domain.ReviewPlanner.TITLE_PREFIX + topic.name &&
                it.status == ActivityStatus.PENDING
        }
        if (pending != null) return pending.date
        val acts = repo.observeRange(dueDate, last).first().activities
            .filter { it.status != ActivityStatus.SKIPPED }
        val planner = com.haps.app.domain.ReviewPlanner
        val title = planner.TITLE_PREFIX + topic.name
        val byDay = acts.groupBy { it.dateEpochDay }
        val clock = LocalDateTime.now()
        val earliest = if (dueDate == clock.toLocalDate()) clock.hour * 60 + clock.minute + 1 else 0
        val slot = planner.next(due, earliest) {
            val blocks = byDay[it].orEmpty()
            com.haps.app.domain.ReviewPlanner.Day(blocks.map { a -> a.startMinute to a.endMinute },
                blocks.count { a -> a.taskType == "review" })
        } ?: return null
        repo.addActivity(ActivityEntity(title = title, dateEpochDay = slot.day, startMinute = slot.start,
            endMinute = slot.end, category = ActivityCategory.STUDY, taskType = "review"))
        return LocalDate.ofEpochDay(slot.day)
    }

    fun recordCoach(key: String, feedback: CoachFeedback? = null, activityId: Long? = null) {
        val n = LocalDateTime.now()
        coachMemory.record(key, n.toLocalDate().toEpochDay(), n.hour / 6, feedback, activityId)
    }

    private val recoveryMutex = Mutex()
    private val recoveryUndo = MutableStateFlow<List<RecoveryMove>>(emptyList())
    val canUndoRecovery = recoveryUndo.map { it.isNotEmpty() }.stateIn(viewModelScope, share, false)

    suspend fun previewRecovery(): RecoveryPlan {
        val date = LocalDate.now()
        val tomorrow = date.plusDays(1)
        repo.materialize(date, tomorrow)
        val data = repo.observeRange(date.minusDays(UserProfile.WINDOW.toLong()), tomorrow).first()
        val now = LocalDateTime.now()
        if (now.toLocalDate() != date) return RecoveryPlan(emptyList(), emptyList())
        val day = date.toEpochDay()
        TimerController.flushPending(timerApp)
        val due = data.activities.filter { it.dateEpochDay == day && RecoveryPlanner.canMove(it) }
        val logged = due.associate { it.id to repo.minutesForActivity(it.id) }
        return RecoveryPlanner.plan(data.activities, day, now.hour * 60 + now.minute,
            UserProfile.build(data.activities, data.entries, day), LocalSettings.examDay.value, timer.value?.activityId, logged)
    }

    fun applyRecovery(moves: List<RecoveryMove>, onResult: (Boolean) -> Unit) = launch {
        val applied = recoveryMutex.withLock {
            if (!saveRecovery(moves, undo = false)) false else {
                recoveryUndo.value = moves.toList()
                true
            }
        }
        onResult(applied)
    }

    fun undoRecovery(onResult: (Boolean) -> Unit) = launch {
        val restored = recoveryMutex.withLock {
            val moves = recoveryUndo.value
            if (!saveRecovery(moves, undo = true)) false else {
                recoveryUndo.value = emptyList()
                true
            }
        }
        onResult(restored)
    }

    private suspend fun saveRecovery(moves: List<RecoveryMove>, undo: Boolean): Boolean = try {
        if (!undo) {
            val date = LocalDate.now()
            repo.materialize(date, date.plusDays(1))
        }
        repo.applyRecovery(moves, undo) { timer.value?.activityId }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    suspend fun rescueSuggestion(): RescueSuggestion? {
        if (TimerController.session.value != null) return null
        val n = LocalDateTime.now()
        val acts = repo.observeRange(n.toLocalDate(), n.toLocalDate()).first().activities
        val minute = n.hour * 60 + n.minute
        val busy = acts.filter { it.status != ActivityStatus.SKIPPED && it.endMinute > minute }
        val end = minOf(22 * 60, busy.minOfOrNull { it.startMinute } ?: 22 * 60)
        val free = (end - minute).coerceAtMost(coachWeekly.value?.preferredRescueMinutes ?: 20)
        if (free < 10) return null
        val task = acts.filter {
            it.category == ActivityCategory.STUDY && it.status == ActivityStatus.PENDING && it.endMinute <= minute
        }.minByOrNull { it.startMinute } ?: return null
        return RescueSuggestion(task.id, task.title, minOf(free, (task.endMinute - task.startMinute).coerceAtLeast(10)))
    }

    fun startRescue(expected: RescueSuggestion, onTimer: () -> Unit, onUnavailable: () -> Unit) = launch {
        val current = rescueSuggestion()
        if (current == null || current.id != expected.id || current.minutes < expected.minutes) {
            onUnavailable()
            return@launch
        }
        if (TimerController.startActivity(timerApp, current.id, expected.minutes)) onTimer() else onUnavailable()
    }

    /** "Not now": hides this observation for the rest of the day. */
    fun dismissCoach(key: String) {
        val k = "$key@${LocalDate.now().toEpochDay()}"
        LocalSettings.addCoachDismissed(k)
        dismissedCoach.value = LocalSettings.coachDismissed()
    }

    /** Runs a coach suggestion. [onTimer] opens the big timer when one was started. */
    fun runCoach(key: String, a: com.haps.app.domain.CoachAction, onTimer: () -> Unit) = launch {
        when (a) {
            is com.haps.app.domain.CoachAction.StartBlock -> {
                if (timer.value != null || repo.getActivity(a.activityId)?.status != ActivityStatus.PENDING) return@launch
                if (!TimerController.startActivity(timerApp, a.activityId, a.minutes.coerceAtLeast(5))) return@launch
                recordCoach(key, CoachFeedback.APPLIED, a.activityId)
                onTimer()
            }
            is com.haps.app.domain.CoachAction.StopTimer -> {
                stopTimer(false)
                recordCoach(key, CoachFeedback.APPLIED)
            }
            is com.haps.app.domain.CoachAction.OpenStats -> {}
            is com.haps.app.domain.CoachAction.Plan -> {
                if (a.startNow && timer.value != null) return@launch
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
                recordCoach(key, CoachFeedback.APPLIED, id)
                if (a.startNow && TimerController.startActivity(timerApp, id)) onTimer()
            }
        }
    }


    // Activities
    suspend fun getActivity(id: Long) = repo.getActivity(id)
    fun observeMinutesForActivity(id: Long) = repo.observeMinutesForActivity(id)
    suspend fun recommend(spec: com.haps.app.domain.TaskSpec) = repo.recommend(spec)
    suspend fun findOverlaps(date: LocalDate, start: Int, end: Int, excludeId: Long) =
        repo.findOverlaps(date, start, end, excludeId)

    private fun curriculumSubject(encoded: String?, subject: String?): SubjectDef? {
        val scope = CurriculumSelection.decode(encoded).scope ?: return null
        return CurriculumBank.load(getApplication<Application>()).book(scope, subject)?.subject(0)
    }

    fun saveActivity(activity: ActivityEntity, onDone: () -> Unit) = launch {
        val book = curriculumSubject(activity.curriculum, activity.subject)
        val previous = activity.id.takeIf { it > 0 }?.let { repo.getActivity(it) }
        val finishing = previous?.status != ActivityStatus.COMPLETED && activity.status == ActivityStatus.COMPLETED
        if (finishing && previous != null && timer.value?.activityId == activity.id) {
            repo.saveActivity(activity.copy(status = ActivityStatus.PENDING), book)
            stopTimer(markDone = true)
        } else {
            repo.saveActivity(activity, book)
            if (finishing && previous != null) {
                coachMemory.resolve(activity.id, completed = true)
                offerReview(activity.id)
            }
        }
        onDone()
    }

    fun startFreeStudy(subject: SubjectEntity?, onStarted: () -> Unit) = launch {
        if (subject != null) repo.ensureSubject(SubjectDef(subject.id, subject.name, subject.color))
        if (TimerController.start(timerApp, null, subject?.name ?: "مطالعهٔ آزاد", ActivityCategory.STUDY, 60, subject?.id)) {
            onStarted()
        }
    }

    fun startBlock(id: Long, onStarted: () -> Unit = {}) = launch {
        if (TimerController.startActivity(timerApp, id)) onStarted()
    }

    fun deleteActivity(id: Long, onDone: () -> Unit) = launch { repo.deleteActivity(id); onDone() }
    fun moveActivity(id: Long, startMinute: Int, endMinute: Int) = launch { repo.moveActivity(id, startMinute, endMinute) }

    // Recurring series
    suspend fun getRule(id: Long) = repo.getRule(id)

    fun createSeries(rule: RecurrenceRuleEntity, horizon: LocalDate, onDone: () -> Unit) = launch {
        repo.createRule(rule, horizon, curriculumSubject(rule.curriculum, rule.subject))
        onDone()
    }

    fun saveSeriesEdit(activity: ActivityEntity, rule: RecurrenceRuleEntity, horizon: LocalDate, onDone: () -> Unit) = launch {
        repo.saveSeriesEdit(activity, rule, horizon, curriculumSubject(activity.curriculum, activity.subject))
        onDone()
    }

    fun deleteSeriesFrom(id: Long, onDone: () -> Unit) = launch { repo.deleteSeriesFrom(id); onDone() }

    // Timer
    val studyResults = repo.observeStudyNotes().stateIn(viewModelScope, share, emptyList())
    fun saveStudyResult(start: Long, row: org.json.JSONObject) = launch {
        repo.setPreference("study.result.$start", row.toString())
    }

    val finishedStudy = MutableStateFlow<com.haps.app.timer.TimerSession?>(null)
    var finishedAt = 0L
        private set

    fun stopTimer(markDone: Boolean = false) {
        val ended = TimerController.stop(timerApp, complete = markDone) ?: return
        if (ended.category == ActivityCategory.STUDY) {
            finishedAt = System.currentTimeMillis()
            finishedStudy.value = ended
        }
    }

    // Spaced review: only offered, never added without a tap
    private val _reviewOffer = MutableStateFlow<ActivityEntity?>(null)
    val reviewOffer: StateFlow<ActivityEntity?> = _reviewOffer

    init {
        viewModelScope.launch {
            TimerController.completions.collect { activity ->
                coachMemory.resolve(activity.id, completed = true)
                offerReview(activity.id)
            }
        }
    }

    private suspend fun offerReview(id: Long) {
        val a = repo.getActivity(id) ?: return
        if (a.status == ActivityStatus.COMPLETED && a.category == ActivityCategory.STUDY && a.taskType != "review" && a.taskType != "routine") _reviewOffer.value = a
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
        if (repo.getActivity(id)?.status == status) return@launch
        if (timer.value?.activityId == id) {
            if (status == ActivityStatus.COMPLETED) {
                stopTimer(markDone = true)
                return@launch
            }
            if (status == ActivityStatus.SKIPPED) stopTimer()
        }
        repo.setActivityStatus(id, status)
        coachMemory.resolve(id, when (status) {
            ActivityStatus.COMPLETED -> true
            ActivityStatus.SKIPPED -> false
            ActivityStatus.PENDING -> null
        })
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
