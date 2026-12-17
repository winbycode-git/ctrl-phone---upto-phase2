package com.probob.ctrlphone.ui.workout

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.workout.NormalizedPoseSkeleton
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.SquatPhase
import com.probob.ctrlphone.domain.workout.SquatRepStateMachine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class WorkoutLifecycleState {
    READY_PREVIEW,
    ACTIVE,
    PAUSED,
    SAVING,
    COMPLETED
}

data class CompletedWorkoutSummaryUi(
    val totalSquats: Int,
    val pointsEarned: Long,
    val durationSeconds: Int,
    val updatedPointsBalance: Long,
    val updatedUnlockCapacityMinutes: Int,
    val errorMessage: String? = null
)

data class SquatWorkoutUiState(
    val hasCameraPermission: Boolean = false,
    val permissionRequestedOnce: Boolean = false,
    val lifecycleState: WorkoutLifecycleState = WorkoutLifecycleState.READY_PREVIEW,
    val useFrontCamera: Boolean = true,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val elapsedSeconds: Int = 0,
    val sessionProgressRatio: Float = 0f,
    val phase: SquatPhase = SquatPhase.STANDING,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val depthProgress: Float = 0f,
    val guidanceMessage: String = "Position yourself in the frame.",
    val repPulseCounter: Int = 0,
    val skeleton: NormalizedPoseSkeleton? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val cameraError: String? = null,
    val completedSummary: CompletedWorkoutSummaryUi? = null
) {
    val isAnalysisPaused: Boolean
        get() = lifecycleState == WorkoutLifecycleState.PAUSED ||
            lifecycleState == WorkoutLifecycleState.SAVING ||
            lifecycleState == WorkoutLifecycleState.COMPLETED
}

class SquatWorkoutViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val detectorLock = Any()
    private val stateMachine = SquatRepStateMachine()

    private val _uiState = MutableStateFlow(
        SquatWorkoutUiState(hasCameraPermission = checkCameraPermission())
    )
    val uiState: StateFlow<SquatWorkoutUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var workoutSessionKey: String = ""
    private var workoutStartedAtMs: Long = 0L

    fun refreshCameraPermission() {
        val granted = checkCameraPermission()
        _uiState.update { current ->
            current.copy(
                hasCameraPermission = granted,
                cameraError = if (granted) null else current.cameraError
            )
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = granted,
                permissionRequestedOnce = true,
                cameraError = if (granted) null else it.cameraError
            )
        }
    }

    fun toggleCameraFacing() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera, skeleton = null) }
    }

    fun onCameraError(message: String) {
        _uiState.update { it.copy(cameraError = message) }
    }

    fun startWorkout() {
        synchronized(detectorLock) {
            stateMachine.resetSession()
        }
        workoutSessionKey = "workout_squat_${UUID.randomUUID()}"
        workoutStartedAtMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                lifecycleState = WorkoutLifecycleState.ACTIVE,
                repCount = 0,
                pointsEarned = 0L,
                elapsedSeconds = 0,
                sessionProgressRatio = 0f,
                phase = SquatPhase.STANDING,
                depthProgress = 0f,
                guidanceMessage = "Stand straight to begin.",
                completedSummary = null
            )
        }
        startDurationTicker()
    }

    fun pauseWorkout() {
        if (_uiState.value.lifecycleState != WorkoutLifecycleState.ACTIVE) return
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                lifecycleState = WorkoutLifecycleState.PAUSED,
                guidanceMessage = "Workout paused. Tap Resume when ready."
            )
        }
    }

    fun resumeWorkout() {
        if (_uiState.value.lifecycleState != WorkoutLifecycleState.PAUSED) return
        _uiState.update {
            it.copy(
                lifecycleState = WorkoutLifecycleState.ACTIVE,
                guidanceMessage = "Stand straight to continue."
            )
        }
        startDurationTicker()
    }

    fun onPoseFrame(frame: PoseFrame) {
        val currentLifecycle = _uiState.value.lifecycleState
        if (currentLifecycle == WorkoutLifecycleState.PAUSED ||
            currentLifecycle == WorkoutLifecycleState.SAVING ||
            currentLifecycle == WorkoutLifecycleState.COMPLETED
        ) {
            return
        }

        val isCountingActive = currentLifecycle == WorkoutLifecycleState.ACTIVE
        val snapshot = synchronized(detectorLock) {
            stateMachine.processFrame(frame = frame, isCountingActive = isCountingActive)
        }

        _uiState.update { current ->
            if (current.lifecycleState == WorkoutLifecycleState.SAVING ||
                current.lifecycleState == WorkoutLifecycleState.COMPLETED
            ) {
                return@update current
            }
            val nextPulse = if (snapshot.repJustCompleted) {
                current.repPulseCounter + 1
            } else {
                current.repPulseCounter
            }
            current.copy(
                repCount = snapshot.repCount,
                pointsEarned = snapshot.pointsEarned,
                sessionProgressRatio = PointEconomyCalculator.squatProgressRatio(snapshot.repCount),
                phase = snapshot.phase,
                trackingStatus = snapshot.trackingStatus,
                depthProgress = snapshot.depthProgress,
                guidanceMessage = snapshot.guidanceMessage,
                repPulseCounter = nextPulse,
                skeleton = snapshot.skeleton,
                frameWidth = frame.imageWidth,
                frameHeight = frame.imageHeight
            )
        }
    }

    fun endWorkout() {
        val current = _uiState.value
        if (current.lifecycleState == WorkoutLifecycleState.SAVING ||
            current.lifecycleState == WorkoutLifecycleState.COMPLETED
        ) {
            return
        }

        timerJob?.cancel()
        val reps = current.repCount
        val durationSec = current.elapsedSeconds

        if (reps <= 0) {
            viewModelScope.launch {
                val balance = container.pointEconomyRepository.getBalanceSnapshot()
                val capacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
                    availableScreenTimeMinutes = balance.availableScreenTimeMinutes,
                    availablePoints = balance.availablePoints
                )
                _uiState.update {
                    it.copy(
                        lifecycleState = WorkoutLifecycleState.COMPLETED,
                        completedSummary = CompletedWorkoutSummaryUi(
                            totalSquats = 0,
                            pointsEarned = 0L,
                            durationSeconds = durationSec,
                            updatedPointsBalance = balance.availablePoints,
                            updatedUnlockCapacityMinutes = capacity
                        )
                    )
                }
            }
            return
        }

        val sessionKey = workoutSessionKey.ifBlank { "workout_squat_${UUID.randomUUID()}" }
        val startedAt = workoutStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        val completedAt = System.currentTimeMillis().coerceAtLeast(startedAt)

        _uiState.update { it.copy(lifecycleState = WorkoutLifecycleState.SAVING) }

        viewModelScope.launch {
            val result = container.pointEconomyRepository.recordCompletedSquatWorkout(
                sessionKey = sessionKey,
                validReps = reps,
                durationSeconds = durationSec,
                startedAtEpochMs = startedAt,
                completedAtEpochMs = completedAt
            )

            val balanceSnapshot = container.pointEconomyRepository.getBalanceSnapshot()
            val capacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
                availableScreenTimeMinutes = balanceSnapshot.availableScreenTimeMinutes,
                availablePoints = balanceSnapshot.availablePoints
            )

            val summary = when (result) {
                is EconomyResult.Success -> CompletedWorkoutSummaryUi(
                    totalSquats = result.value.session.validReps,
                    pointsEarned = result.value.session.pointsEarned,
                    durationSeconds = result.value.session.durationSeconds,
                    updatedPointsBalance = result.value.updatedBalance.availablePoints,
                    updatedUnlockCapacityMinutes = capacity
                )
                is EconomyResult.DuplicateTransaction -> CompletedWorkoutSummaryUi(
                    totalSquats = reps,
                    pointsEarned = PointEconomyCalculator.pointsForSquats(reps),
                    durationSeconds = durationSec,
                    updatedPointsBalance = balanceSnapshot.availablePoints,
                    updatedUnlockCapacityMinutes = capacity
                )
                is EconomyResult.InvalidInput -> CompletedWorkoutSummaryUi(
                    totalSquats = reps,
                    pointsEarned = 0L,
                    durationSeconds = durationSec,
                    updatedPointsBalance = balanceSnapshot.availablePoints,
                    updatedUnlockCapacityMinutes = capacity,
                    errorMessage = result.reason
                )
                is EconomyResult.StorageError -> CompletedWorkoutSummaryUi(
                    totalSquats = reps,
                    pointsEarned = 0L,
                    durationSeconds = durationSec,
                    updatedPointsBalance = balanceSnapshot.availablePoints,
                    updatedUnlockCapacityMinutes = capacity,
                    errorMessage = "Could not save workout points. Please try again."
                )
                is EconomyResult.ActiveSessionExists,
                is EconomyResult.InsufficientPoints,
                is EconomyResult.InsufficientScreenTime -> CompletedWorkoutSummaryUi(
                    totalSquats = reps,
                    pointsEarned = 0L,
                    durationSeconds = durationSec,
                    updatedPointsBalance = balanceSnapshot.availablePoints,
                    updatedUnlockCapacityMinutes = capacity
                )
            }

            _uiState.update {
                it.copy(
                    lifecycleState = WorkoutLifecycleState.COMPLETED,
                    completedSummary = summary
                )
            }
        }
    }

    fun resetToReadyPreview() {
        timerJob?.cancel()
        synchronized(detectorLock) {
            stateMachine.resetSession()
        }
        _uiState.update {
            it.copy(
                lifecycleState = WorkoutLifecycleState.READY_PREVIEW,
                repCount = 0,
                pointsEarned = 0L,
                elapsedSeconds = 0,
                sessionProgressRatio = 0f,
                phase = SquatPhase.STANDING,
                depthProgress = 0f,
                guidanceMessage = "Position yourself in the frame.",
                completedSummary = null
            )
        }
    }

    fun createAppSettingsIntent(): Intent {
        val app = getApplication<Application>()
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", app.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun startDurationTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.lifecycleState == WorkoutLifecycleState.ACTIVE) {
                delay(1_000L)
                if (_uiState.value.lifecycleState == WorkoutLifecycleState.ACTIVE) {
                    _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                }
            }
        }
    }

    private fun checkCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }
}
