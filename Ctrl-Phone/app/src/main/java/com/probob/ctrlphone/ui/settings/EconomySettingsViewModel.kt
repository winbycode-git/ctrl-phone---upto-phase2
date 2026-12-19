package com.probob.ctrlphone.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EconomySettingsUiState(
    val draft: EconomySettings = EconomySettings.defaults(),
    val saved: EconomySettings = EconomySettings.defaults(),
    val earnedToday: Long = 0L,
    val expiringSoonPoints: Long = 0L,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false
) {
    val hasChanges: Boolean
        get() = draft.dailyPointCap != saved.dailyPointCap ||
            draft.squatDailyCap != saved.squatDailyCap ||
            draft.pushUpDailyCap != saved.pushUpDailyCap ||
            draft.plankDailyCap != saved.plankDailyCap ||
            draft.jumpingJackDailyCap != saved.jumpingJackDailyCap ||
            draft.pointsPerMinute != saved.pointsPerMinute ||
            draft.pointExpiryDays != saved.pointExpiryDays
}

class EconomySettingsViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(EconomySettingsUiState())
    val uiState: StateFlow<EconomySettingsUiState> = _uiState.asStateFlow()

    init {
        loadCurrentSettings()
    }

    fun loadCurrentSettings() {
        viewModelScope.launch {
            val summary = container.pointEconomyRepository.getDailyEconomySummarySnapshot()
            val settings = container.pointEconomyRepository.getEconomySettingsSnapshot()
            _uiState.update {
                it.copy(
                    draft = settings,
                    saved = settings,
                    earnedToday = summary.earnedToday,
                    expiringSoonPoints = summary.expiringSoonPoints,
                    isLoading = false,
                    validationError = PointEconomyCalculator.validateSettings(settings)
                )
            }
        }
    }

    fun setDailyPointCap(cap: Long) {
        updateDraft {
            val clamped = cap.coerceIn(
                EconomyConfig.MIN_DAILY_POINT_CAP,
                EconomyConfig.MAX_DAILY_POINT_CAP
            )
            // Keep per-exercise caps valid when lowering the global daily cap.
            copy(
                dailyPointCap = clamped,
                squatDailyCap = squatDailyCap.coerceAtMost(clamped),
                pushUpDailyCap = pushUpDailyCap.coerceAtMost(clamped),
                plankDailyCap = plankDailyCap.coerceAtMost(clamped),
                jumpingJackDailyCap = jumpingJackDailyCap.coerceAtMost(clamped)
            )
        }
    }

    fun adjustDailyPointCap(delta: Long) {
        setDailyPointCap(_uiState.value.draft.dailyPointCap + delta)
    }

    fun setExerciseDailyCap(exerciseType: ExerciseType, cap: Long) {
        updateDraft {
            val maxAllowed = minOf(EconomyConfig.MAX_EXERCISE_DAILY_CAP, dailyPointCap)
            val clamped = cap.coerceIn(0L, maxAllowed)
            withExerciseCap(exerciseType, clamped)
        }
    }

    fun adjustExerciseDailyCap(exerciseType: ExerciseType, delta: Long) {
        val current = _uiState.value.draft.dailyCapFor(exerciseType)
        setExerciseDailyCap(exerciseType, (current + delta).coerceAtLeast(0L))
    }

    fun setPointsPerMinute(rate: Long) {
        updateDraft {
            copy(
                pointsPerMinute = rate.coerceIn(
                    EconomyConfig.MIN_POINTS_PER_MINUTE,
                    EconomyConfig.MAX_POINTS_PER_MINUTE
                )
            )
        }
    }

    fun adjustPointsPerMinute(delta: Long) {
        setPointsPerMinute(_uiState.value.draft.pointsPerMinute + delta)
    }

    fun setPointExpiryDays(days: Int) {
        updateDraft {
            copy(
                pointExpiryDays = days.coerceIn(
                    EconomyConfig.MIN_POINT_EXPIRY_DAYS,
                    EconomyConfig.MAX_POINT_EXPIRY_DAYS
                )
            )
        }
    }

    fun resetDraftToDefaults() {
        updateDraft { EconomySettings.defaults() }
        _uiState.update {
            it.copy(
                feedbackMessage = "Default rules loaded. Tap Save Changes to apply.",
                feedbackIsError = false
            )
        }
    }

    fun saveSettings() {
        val current = _uiState.value
        if (current.isSaving) return
        val error = PointEconomyCalculator.validateSettings(current.draft)
        if (error != null) {
            _uiState.update {
                it.copy(
                    validationError = error,
                    feedbackMessage = error,
                    feedbackIsError = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null) }
            when (val result = container.pointEconomyRepository.updateEconomySettings(current.draft)) {
                is EconomyResult.Success -> {
                    val summary = container.pointEconomyRepository.getDailyEconomySummarySnapshot()
                    _uiState.update {
                        it.copy(
                            draft = result.value,
                            saved = result.value,
                            earnedToday = summary.earnedToday,
                            expiringSoonPoints = summary.expiringSoonPoints,
                            isSaving = false,
                            validationError = null,
                            feedbackMessage = "Economy rules saved and applied immediately.",
                            feedbackIsError = false
                        )
                    }
                }
                is EconomyResult.InvalidInput -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            validationError = result.reason,
                            feedbackMessage = result.reason,
                            feedbackIsError = true
                        )
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = "Could not save economy rules. Please try again.",
                            feedbackIsError = true
                        )
                    }
                }
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    private inline fun updateDraft(transform: EconomySettings.() -> EconomySettings) {
        _uiState.update { current ->
            val next = current.draft.transform()
            current.copy(
                draft = next,
                validationError = PointEconomyCalculator.validateSettings(next),
                feedbackMessage = null
            )
        }
    }
}
