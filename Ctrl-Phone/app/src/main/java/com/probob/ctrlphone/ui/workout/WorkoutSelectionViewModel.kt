package com.probob.ctrlphone.ui.workout

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseCatalog
import com.probob.ctrlphone.domain.exercise.ExerciseDefinition
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WorkoutSelectionUiState(
    val availablePoints: Long = 0L,
    val unlockCapacityMinutes: Int = 0,
    val pointsPerMinute: Long = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
    val dailyPointCap: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val earnedToday: Long = 0L,
    val remainingDailyCapacity: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val availableExercises: List<ExerciseDefinition> = ExerciseCatalog.availableExercises(),
    val upcomingExercises: List<ExerciseDefinition> = ExerciseCatalog.upcomingExercises(),
)

class WorkoutSelectionViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    val uiState: StateFlow<WorkoutSelectionUiState> = combine(
        container.workoutRepository.observeBalance(),
        container.workoutRepository.observeDailyEconomySummary()
    ) { balance, summary ->
        WorkoutSelectionUiState(
            availablePoints = summary.availablePoints,
            unlockCapacityMinutes = PointEconomyCalculator.totalUnlockCapacityMinutes(
                availableScreenTimeMinutes = balance.availableScreenTimeMinutes,
                availablePoints = summary.availablePoints,
                pointsPerMinute = summary.pointsPerMinute,
            ),
            pointsPerMinute = summary.pointsPerMinute,
            dailyPointCap = summary.dailyPointCap,
            earnedToday = summary.earnedToday,
            remainingDailyCapacity = summary.remainingDailyCapacity,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WorkoutSelectionUiState(),
    )

    init {
        viewModelScope.launch {
            container.workoutRepository.reconcileNow()
        }
    }
}
