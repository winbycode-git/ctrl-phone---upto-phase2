package com.probob.ctrlphone.ui.workout

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import com.probob.ctrlphone.domain.workout.WorkoutSessionFinalSnapshot
import com.probob.ctrlphone.domain.workout.WorkoutSessionStage
import com.probob.ctrlphone.domain.workout.WorkoutSessionState

data class ExerciseCompletionSummaryUi(
    val verifiedUnits: Int,
    val pointsEarned: Long,
    val durationSeconds: Int,
    val updatedPointsBalance: Long,
    val updatedUnlockCapacityMinutes: Int,
    val errorMessage: String? = null,
    val capNotice: String? = null,
    val canRetrySave: Boolean = false,
)

internal fun WorkoutSessionStage.toUiLifecycleState(): WorkoutLifecycleState = when (this) {
    WorkoutSessionStage.READY_PREVIEW -> WorkoutLifecycleState.READY_PREVIEW
    WorkoutSessionStage.ACTIVE -> WorkoutLifecycleState.ACTIVE
    WorkoutSessionStage.PAUSED -> WorkoutLifecycleState.PAUSED
    WorkoutSessionStage.SAVING -> WorkoutLifecycleState.SAVING
    WorkoutSessionStage.COMPLETED -> WorkoutLifecycleState.COMPLETED
}

internal fun hasCameraPermission(application: Application): Boolean {
    return ContextCompat.checkSelfPermission(
        application,
        Manifest.permission.CAMERA,
    ) == PackageManager.PERMISSION_GRANTED
}

internal fun buildAppSettingsIntent(application: Application): Intent {
    return Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", application.packageName, null),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

internal suspend fun checkpointWorkoutState(
    container: AppContainer,
    state: WorkoutSessionState,
    status: PendingWorkoutStatus = PendingWorkoutStatus.IN_PROGRESS,
) {
    if (state.sessionKey.isBlank() || state.detection.repCount <= 0 || state.startedAtEpochMs <= 0L) {
        return
    }
    container.workoutRepository.checkpointPendingWorkout(
        sessionKey = state.sessionKey,
        exerciseType = state.exerciseType,
        validReps = state.detection.repCount,
        durationSeconds = state.elapsedSeconds,
        startedAtEpochMs = state.startedAtEpochMs,
        monotonicActiveDurationMs = state.elapsedSeconds.toLong() * 1_000L,
        status = status,
    )
}

internal suspend fun persistAndSummarizeWorkout(
    container: AppContainer,
    snapshot: WorkoutSessionFinalSnapshot,
): ExerciseCompletionSummaryUi {
    if (snapshot.validReps <= 0) {
        val balance = container.workoutRepository.getBalanceAndCapacity()
        return ExerciseCompletionSummaryUi(
            verifiedUnits = 0,
            pointsEarned = 0L,
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
        )
    }

    // Mark snapshot pending before saving so an abrupt kill can recover it safely.
    container.workoutRepository.checkpointPendingWorkout(
        sessionKey = snapshot.sessionKey,
        exerciseType = snapshot.exerciseType,
        validReps = snapshot.validReps,
        durationSeconds = snapshot.durationSeconds,
        startedAtEpochMs = snapshot.startedAtEpochMs,
        monotonicActiveDurationMs = snapshot.monotonicActiveDurationMs ?: (snapshot.durationSeconds.toLong() * 1_000L),
        status = PendingWorkoutStatus.PENDING_SUBMIT,
    )

    val result = container.workoutRepository.saveCompletedWorkout(snapshot)
    val balance = container.workoutRepository.getBalanceAndCapacity()

    return when (result) {
        is EconomyResult.Success -> {
            val summary = result.value
            val capNotice = if (summary.capReached && summary.pointsCapped > 0L) {
                val scopeLabel = summary.capScope ?: "Daily"
                "$scopeLabel cap reached — awarded +${summary.session.pointsEarned} of ${summary.pointsRequested} pts."
            } else {
                null
            }
            ExerciseCompletionSummaryUi(
                verifiedUnits = summary.session.validReps,
                pointsEarned = summary.session.pointsEarned,
                durationSeconds = summary.session.durationSeconds,
                updatedPointsBalance = summary.updatedBalance.availablePoints,
                updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
                capNotice = capNotice,
            )
        }
        is EconomyResult.DailyCapReached -> ExerciseCompletionSummaryUi(
            verifiedUnits = snapshot.validReps,
            pointsEarned = 0L,
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
            capNotice = "${result.scope} cap reached (${result.earnedToday}/${result.cap} pts). Workout saved without extra points.",
        )
        is EconomyResult.DuplicateTransaction -> ExerciseCompletionSummaryUi(
            verifiedUnits = snapshot.validReps,
            pointsEarned = PointEconomyCalculator.pointsForExercise(
                snapshot.exerciseType,
                snapshot.validReps,
            ),
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
        )
        is EconomyResult.IntegrityViolation -> ExerciseCompletionSummaryUi(
            verifiedUnits = snapshot.validReps,
            pointsEarned = 0L,
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
            errorMessage = result.reason,
            canRetrySave = result.retryable,
        )
        is EconomyResult.InvalidInput -> ExerciseCompletionSummaryUi(
            verifiedUnits = snapshot.validReps,
            pointsEarned = 0L,
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
            errorMessage = result.reason,
        )
        is EconomyResult.StorageError -> ExerciseCompletionSummaryUi(
            verifiedUnits = snapshot.validReps,
            pointsEarned = 0L,
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
            errorMessage = "Could not save workout points right now. Your progress is safely stored — tap Retry Save.",
            canRetrySave = true,
        )
        is EconomyResult.ActiveSessionExists,
        is EconomyResult.InsufficientPoints,
        is EconomyResult.InsufficientScreenTime -> ExerciseCompletionSummaryUi(
            verifiedUnits = snapshot.validReps,
            pointsEarned = 0L,
            durationSeconds = snapshot.durationSeconds,
            updatedPointsBalance = balance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
        )
    }
}
