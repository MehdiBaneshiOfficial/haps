package com.haps.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.haps.app.HapsApp
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.DailyGoalEntity
import com.haps.app.data.DayData
import com.haps.app.domain.DaySummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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

    val selectedDate = MutableStateFlow(LocalDate.now())
    val selectedState = dayState(selectedDate)

    val historyDate = MutableStateFlow(LocalDate.now())
    val historyState = dayState(historyDate)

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

    // Activities
    suspend fun getActivity(id: Long) = repo.getActivity(id)
    suspend fun findOverlaps(date: LocalDate, start: Int, end: Int, excludeId: Long) =
        repo.findOverlaps(date, start, end, excludeId)

    fun saveActivity(activity: ActivityEntity, onDone: () -> Unit) = launch {
        repo.saveActivity(activity); onDone()
    }

    fun deleteActivity(id: Long, onDone: () -> Unit) = launch { repo.deleteActivity(id); onDone() }
    fun setStatus(id: Long, status: ActivityStatus) = launch { repo.setActivityStatus(id, status) }

    // Goals
    fun saveGoal(goal: DailyGoalEntity) = launch { repo.saveGoal(goal) }
    fun deleteGoal(id: Long) = launch { repo.deleteGoal(id) }
    fun setGoalCompleted(id: Long, completed: Boolean) = launch { repo.setGoalCompleted(id, completed) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        const val PREF_THEME = "theme_mode"
    }
}
