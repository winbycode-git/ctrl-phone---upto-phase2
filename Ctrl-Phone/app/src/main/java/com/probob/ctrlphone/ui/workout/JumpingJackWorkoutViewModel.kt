package com.probob.ctrlphone.ui.workout

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.data.security.AndroidClockSource
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import com.probob.ctrlphone.domain.workout.JumpingJackPhase
import com.probob.ctrlphone.domain.workout.JumpingJackRepStateMachine
import com.probob.ctrlphone.domain.workout.NormalizedPoseSkeleton
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.WorkoutSessionFinalSnapshot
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
import kotlin.time.Duration.Companion.seconds

data class JumpingJackWorkoutUiState(
    val hasCameraPermission: Boolean = false,
    val permissionRequestedOnce: Boolean = false,
    val lifecycleState: WorkoutLifecycleState = WorkoutLifecycleState.READY_PREVIEW,
    val useFrontCamera: Boolean = true,
    val repCount: Int = 0,
    val pointsEarned: Long = 0L,
    val elapsedSeconds: Int = 0,
    val sessionProgressRatio: Float = 0f,
    val phase: JumpingJackPhase = JumpingJackPhase.WAITING_FOR_POSITION,
    val trackingStatus: PoseTrackingStatus = PoseTrackingStatus.NO_PERSON,
    val extensionProgress: Float = 0f,
    val guidanceMessage: String = "Position your body in the frame.",
    val repPulseCounter: Int = 0,
    val skeleton: NormalizedPoseSkeleton? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val cameraError: String? = null,
    val completedSummary: ExerciseCompletionSummaryUi? = null,
) {
    val isAnalysisPaused: Boolean
        get() = lifecycleState == WorkoutLifecycleState.PAUSED ||
            lifecycleState == WorkoutLifecycleState.SAVING ||
            lifecycleState == WorkoutLifecycleState.COMPLETED
}

class JumpingJackWorkoutViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    private val sessionManager = WorkoutSessionManager(
        detector = JumpingJackRepStateMachine(),
        clock = AndroidClockSource::currentEpochMs,
        monotonicClock = AndroidClockSource::monotonicElapsedMs,
    )

    private val _uiState = MutableStateFlow(
        JumpingJackWorkoutUiState(hasCameraPermission = hasCameraPermission(application))
    )
    val uiState: StateFlow<JumpingJackWorkoutUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var lastRetrySnapshot: WorkoutSessionFinalSnapshot? = null

    fun refreshCameraPermission() {
        val granted = hasCameraPermission(getApplication())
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
        lastRetrySnapshot = null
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
        viewModelScope.launch {
            checkpointWorkoutState(container, sessionState, PendingWorkoutStatus.IN_PROGRESS)
        }
    }

    fun resumeWorkout() {
        if (_uiState.value.lifecycleState != WorkoutLifecycleState.PAUSED) return
        val sessionState = sessionManager.resume()
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                guidanceMessage = "Stand with arms down and feet together.",
            )
        }
        startDurationTicker()
    }

    fun onPoseFrame(frame: PoseFrame) {
        val prevReps = _uiState.value.repCount
        val sessionState = sessionManager.processFrame(frame)
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                frameWidth = frame.imageWidth,
                frameHeight = frame.imageHeight,
            )
        }
        if (sessionState.detection.repCount > prevReps && sessionState.stage == WorkoutSessionStage.ACTIVE) {
            viewModelScope.launch {
                checkpointWorkoutState(container, sessionState, PendingWorkoutStatus.IN_PROGRESS)
            }
        }
    }

    fun endWorkout() {
        timerJob?.cancel()
        val snapshot = sessionManager.claimForCompletion() ?: return
        lastRetrySnapshot = snapshot
        submitSnapshot(snapshot)
    }

    fun retrySaveWorkout() {
        val snapshot = lastRetrySnapshot ?: sessionManager.getPendingRetrySnapshot() ?: return
        submitSnapshot(snapshot)
    }

    private fun submitSnapshot(snapshot: WorkoutSessionFinalSnapshot) {
        _uiState.update { it.copy(lifecycleState = WorkoutLifecycleState.SAVING) }
        viewModelScope.launch {
            val summary = persistAndSummarizeWorkout(container, snapshot)
            if (!summary.canRetrySave) {
                lastRetrySnapshot = null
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
        lastRetrySnapshot = null
        val sessionState = sessionManager.resetToReadyPreview()
        _uiState.update { current ->
            current.fromSessionState(sessionState).copy(
                completedSummary = null,
            )
        }
    }

    fun createAppSettingsIntent(): Intent = buildAppSettingsIntent(getApplication())

    private fun startDurationTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.lifecycleState == WorkoutLifecycleState.ACTIVE) {
                delay(1.seconds)
                if (_uiState.value.lifecycleState == WorkoutLifecycleState.ACTIVE) {
                    val sessionState = sessionManager.tickSecond()
                    _uiState.update { current ->
                        current.copy(elapsedSeconds = sessionState.elapsedSeconds)
                    }
                }
            }
        }
    }

    private fun JumpingJackWorkoutUiState.fromSessionState(
        session: WorkoutSessionState,
    ): JumpingJackWorkoutUiState {
        val detection = session.detection
        val resolvedPhase = JumpingJackPhase.entries.firstOrNull { it.label == detection.phaseLabel }
            ?: JumpingJackPhase.WAITING_FOR_POSITION
        return copy(
            lifecycleState = session.stage.toUiLifecycleState(),
            repCount = detection.repCount,
            pointsEarned = detection.pointsEarned,
            elapsedSeconds = session.elapsedSeconds,
            sessionProgressRatio = session.sessionProgressRatio,
            phase = resolvedPhase,
            trackingStatus = detection.trackingStatus,
            extensionProgress = detection.movementProgress,
            guidanceMessage = detection.guidanceMessage,
            repPulseCounter = session.repPulseCounter,
            skeleton = detection.skeleton,
        )
    }

    override fun onCleared() {
        timerJob?.cancel()
    }
}
