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
import com.probob.ctrlphone.domain.workout.WorkoutSessionFinalSnapshot
import com.probob.ctrlphone.domain.workout.WorkoutSessionStage

data class ExerciseCompletionSummaryUi(
    val verifiedUnits: Int,
    val pointsEarned: Long,
    val durationSeconds: Int,
    val updatedPointsBalance: Long,
    val updatedUnlockCapacityMinutes: Int,
    val errorMessage: String? = null,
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

    val result = container.workoutRepository.saveCompletedWorkout(snapshot)
    val balance = container.workoutRepository.getBalanceAndCapacity()

    return when (result) {
        is EconomyResult.Success -> ExerciseCompletionSummaryUi(
            verifiedUnits = result.value.session.validReps,
            pointsEarned = result.value.session.pointsEarned,
            durationSeconds = result.value.session.durationSeconds,
            updatedPointsBalance = result.value.updatedBalance.availablePoints,
            updatedUnlockCapacityMinutes = balance.unlockCapacityMinutes,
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
            errorMessage = "Could not save workout points. Please try again.",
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
