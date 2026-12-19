package com.probob.ctrlphone.ui.analytics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.analytics.AnalyticsDashboardSnapshot
import com.probob.ctrlphone.domain.analytics.HistoryDateFilter
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class WorkoutHistoryUiState(
    val selectedExercise: ExerciseType? = null,
    val selectedDateFilter: HistoryDateFilter = HistoryDateFilter.ALL_TIME,
    val workouts: List<WorkoutSessionEntity> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(
    application: Application,
    container: AppContainer,
) : AndroidViewModel(application) {

    private val analyticsRepository = container.analyticsRepository

    val dashboardState: StateFlow<AnalyticsDashboardSnapshot> = analyticsRepository
        .observeDashboard()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AnalyticsDashboardSnapshot(),
        )

    private val exerciseFilterFlow = MutableStateFlow<ExerciseType?>(null)
    private val dateFilterFlow = MutableStateFlow(HistoryDateFilter.ALL_TIME)

    val historyState: StateFlow<WorkoutHistoryUiState> = combine(
        exerciseFilterFlow,
        dateFilterFlow,
    ) { exercise, dateFilter ->
        exercise to dateFilter
    }.flatMapLatest { (exercise, dateFilter) ->
        analyticsRepository.observeFilteredWorkouts(
            exerciseType = exercise,
            dateFilter = dateFilter,
            limit = 100,
        ).map { workouts ->
            WorkoutHistoryUiState(
                selectedExercise = exercise,
                selectedDateFilter = dateFilter,
                workouts = workouts,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WorkoutHistoryUiState(),
    )

    fun selectExerciseFilter(exercise: ExerciseType?) {
        exerciseFilterFlow.value = exercise
    }

    fun selectDateFilter(filter: HistoryDateFilter) {
        dateFilterFlow.value = filter
    }
}
