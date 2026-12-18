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
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.workout.NormalizedPoseSkeleton
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.PushUpPhase
import com.probob.ctrlphone.domain.workout.PushUpRepStateMachine
import com.probob.ctrlphone.domain.workout.WorkoutSessionManager
import com.probob.ctrlphone.domain.workout.WorkoutSessionStage
import com.probob.ctrlphone.domain.workout.WorkoutSessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class CompletedPushUpSummaryUi(
    val totalPushUps: Int,
    val pointsEarned: Long,
    val durationSeconds: Int,
    val updatedPointsBalance: Long,
    val updatedUnlockCapacityMinutes: Int,
    val errorMessage: String? = null,
)

data class PushUpWorkoutUiState(
    val hasCameraPermission: Boolean = false,
    val permissionRequestedOnce: Boolean = false,
    val isSetupStateLoaded: Boolean = false,
    val showSetupGuide: Boolean = false,
    val lifecycleState: WorkoutLifecycleState = WorkoutLifecycleState.READY_PREVIEW,
    val useFrontCamera: Boolean = true,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val elapsedSeconds: Int = 0,
    val sessionProgressRatio: Float = 0f,
    val phase: PushUpPhase = PushUpPhase.WAITING_FOR_POSITION,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val isBodyAligned: Boolean = false,
    val depthProgress: Float = 0f,
    val guidanceMessage: String = "Position your body in the frame.",
    val repPulseCounter: Int = 0,
    val skeleton: NormalizedPoseSkeleton? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val cameraError: String? = null,
    val completedSummary: CompletedPushUpSummaryUi? = null,
) {
    val isAnalysisPaused: Boolean
        get() = showSetupGuide ||
            lifecycleState == WorkoutLifecycleState.PAUSED ||
            lifecycleState == WorkoutLifecycleState.SAVING ||
            lifecycleState == WorkoutLifecycleState.COMPLETED
}

class PushUpWorkoutViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    private val sessionManager = WorkoutSessionManager(
        detector = PushUpRepStateMachine(),
    )

    private val _uiState = MutableStateFlow(
        PushUpWorkoutUiState(hasCameraPermission = checkCameraPermission())
    )
    val uiState: StateFlow<PushUpWorkoutUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = runCatching { container.preferencesDataStore.getSnapshot() }.getOrNull()
            val setupCompleted = prefs?.pushUpSetupCompleted ?: false
            _uiState.update {
                it.copy(
                    isSetupStateLoaded = true,
                    showSetupGuide = !setupCompleted,
                )
            }
        }
    }

    fun acknowledgeSetupGuide() {
        _uiState.update { it.copy(showSetupGuide = false, isSetupStateLoaded = true) }
        viewModelScope.launch {
            runCatching { container.preferencesDataStore.setPushUpSetupCompleted(true) }
        }
    }

    fun openSetupGuide() {
        if (_uiState.value.lifecycleState == WorkoutLifecycleState.ACTIVE) {
            pauseWorkout()
        }
        _uiState.update { it.copy(showSetupGuide = true) }
    }

    fun refreshCameraPermission() {
        val granted = checkCameraPermission()
        _uiState.update { current ->
            current.copy(
                hasCameraPermission = granted,
                cameraError = if (granted) null else current.cameraError,
            )
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = granted,
                permissionRequestedOnce = true,
                cameraError = if (granted) null else it.cameraError,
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
        val sessionState = sessionManager.start()
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                completedSummary = null,
            )
        }
        startDurationTicker()
    }

    fun pauseWorkout() {
        if (_uiState.value.lifecycleState != WorkoutLifecycleState.ACTIVE) return
        timerJob?.cancel()
        val sessionState = sessionManager.pause()
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                guidanceMessage = "Workout paused.",
            )
        }
    }

    fun resumeWorkout() {
        if (_uiState.value.lifecycleState != WorkoutLifecycleState.PAUSED) return
        val sessionState = sessionManager.resume()
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                guidanceMessage = "Get back into plank position.",
            )
        }
        startDurationTicker()
    }

    fun onPoseFrame(frame: PoseFrame) {
        if (_uiState.value.showSetupGuide) return
        val sessionState = sessionManager.processFrame(frame)
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                frameWidth = frame.imageWidth,
                frameHeight = frame.imageHeight,
            )
        }
    }

    fun endWorkout() {
        timerJob?.cancel()
        val snapshot = sessionManager.claimForCompletion() ?: return

        if (snapshot.validReps <= 0) {
            _uiState.update { it.copy(lifecycleState = WorkoutLifecycleState.SAVING) }
            viewModelScope.launch {
                val balance = container.workoutRepository.getBalanceAndCapacity()
                val completedState = sessionManager.markCompleted()
                _uiState.update { current ->
                    current.fromSessionState(completedState).copy(
                        completedSummary = CompletedPushUpSummaryUi(
                            totalPushUps = 0,
                            pointsEarned = 0L,
                            durationSeconds = snapshot.durationSeconds,
                            updatedPointsBalance = balance.availablePoints,
                            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                        )
                    )
                }
            }
            return
        }

        _uiState.update { it.copy(lifecycleState = WorkoutLifecycleState.SAVING) }

        viewModelScope.launch {
            val result = container.workoutRepository.saveCompletedWorkout(snapshot)
            val balance = container.workoutRepository.getBalanceAndCapacity()

            val summary = when (result) {
                is EconomyResult.Success -> CompletedPushUpSummaryUi(
                    totalPushUps = result.value.session.validReps,
                    pointsEarned = result.value.session.pointsEarned,
                    durationSeconds = result.value.session.durationSeconds,
                    updatedPointsBalance = result.value.updatedBalance.availablePoints,
                    updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                )
                is EconomyResult.DuplicateTransaction -> CompletedPushUpSummaryUi(
                    totalPushUps = snapshot.validReps,
                    pointsEarned = PointEconomyCalculator.pointsForPushUps(snapshot.validReps),
                    durationSeconds = snapshot.durationSeconds,
                    updatedPointsBalance = balance.availablePoints,
                    updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                )
                is EconomyResult.InvalidInput -> CompletedPushUpSummaryUi(
                    totalPushUps = snapshot.validReps,
                    pointsEarned = 0L,
                    durationSeconds = snapshot.durationSeconds,
                    updatedPointsBalance = balance.availablePoints,
                    updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                    errorMessage = result.reason,
                )
                is EconomyResult.StorageError -> CompletedPushUpSummaryUi(
                    totalPushUps = snapshot.validReps,
                    pointsEarned = 0L,
                    durationSeconds = snapshot.durationSeconds,
                    updatedPointsBalance = balance.availablePoints,
                    updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                    errorMessage = "Could not save workout points. Please try again.",
                )
                is EconomyResult.ActiveSessionExists,
                is EconomyResult.InsufficientPoints,
                is EconomyResult.InsufficientScreenTime -> CompletedPushUpSummaryUi(
                    totalPushUps = snapshot.validReps,
                    pointsEarned = 0L,
                    durationSeconds = snapshot.durationSeconds,
                    updatedPointsBalance = balance.availablePoints,
                    updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                )
            }

            val completedState = sessionManager.markCompleted()
            _uiState.update { current ->
                current.fromSessionState(completedState).copy(
                    completedSummary = summary,
                )
            }
        }
    }

    fun resetToReadyPreview() {
        timerJob?.cancel()
        val sessionState = sessionManager.resetToReadyPreview()
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                completedSummary = null,
            )
        }
    }

    fun createAppSettingsIntent(): Intent {
        val app = getApplication<Application>()
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", app.packageName, null),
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
                    val sessionState = sessionManager.tickSecond()
                    _uiState.update { current ->
                        current.copy(elapsedSeconds = sessionState.elapsedSeconds)
                    }
                }
            }
        }
    }

    private fun PushUpWorkoutUiState.fromSessionState(session: WorkoutSessionState): PushUpWorkoutUiState {
        val detection = session.detection
        val resolvedPhase = PushUpPhase.entries.firstOrNull { it.label == detection.phaseLabel }
            ?: PushUpPhase.WAITING_FOR_POSITION
        return copy(
            lifecycleState = session.stage.toUiLifecycleState(),
            repCount = detection.repCount,
            pointsEarned = detection.pointsEarned,
            elapsedSeconds = session.elapsedSeconds,
            sessionProgressRatio = session.sessionProgressRatio,
            phase = resolvedPhase,
            trackingStatus = detection.trackingStatus,
            isBodyAligned = detection.isBodyAligned,
            depthProgress = detection.movementProgress,
            guidanceMessage = detection.guidanceMessage,
            repPulseCounter = session.repPulseCounter,
            skeleton = detection.skeleton,
        )
    }

    private fun WorkoutSessionStage.toUiLifecycleState(): WorkoutLifecycleState = when (this) {
        WorkoutSessionStage.READY_PREVIEW -> WorkoutLifecycleState.READY_PREVIEW
        WorkoutSessionStage.ACTIVE -> WorkoutLifecycleState.ACTIVE
        WorkoutSessionStage.PAUSED -> WorkoutLifecycleState.PAUSED
        WorkoutSessionStage.SAVING -> WorkoutLifecycleState.SAVING
        WorkoutSessionStage.COMPLETED -> WorkoutLifecycleState.COMPLETED
    }

    private fun checkCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCleared() {
        timerJob?.cancel()
    }
}
