package com.probob.ctrlphone.ui.workout

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseCatalog
import com.probob.ctrlphone.domain.exercise.ExerciseDefinition
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class WorkoutSelectionUiState(
    val availablePoints: Long = 0L,
    val unlockCapacityMinutes: Int = 0,
    val availableExercises: List<ExerciseDefinition> = ExerciseCatalog.availableExercises(),
    val upcomingExercises: List<ExerciseDefinition> = ExerciseCatalog.upcomingExercises(),
)

class WorkoutSelectionViewModel(
    application: Application,
    container: AppContainer,
) : AndroidViewModel(application) {

    val uiState: StateFlow<WorkoutSelectionUiState> = container.workoutRepository
        .observeBalance()
        .map { balance ->
            WorkoutSelectionUiState(
                availablePoints = balance.availablePoints,
                unlockCapacityMinutes = PointEconomyCalculator.totalUnlockCapacityMinutes(
                    availableScreenTimeMinutes = balance.availableScreenTimeMinutes,
                    availablePoints = balance.availablePoints,
                ),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = WorkoutSelectionUiState(),
        )
}
