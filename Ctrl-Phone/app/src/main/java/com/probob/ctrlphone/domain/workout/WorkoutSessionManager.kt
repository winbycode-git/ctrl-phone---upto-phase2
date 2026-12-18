package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseCatalog
import com.probob.ctrlphone.domain.exercise.ExerciseType
import java.util.UUID

enum class WorkoutSessionStage {
    READY_PREVIEW,
    ACTIVE,
    PAUSED,
    SAVING,
    COMPLETED,
}

data class WorkoutSessionFinalSnapshot(
    val sessionKey: String,
    val exerciseType: ExerciseType,
    val validReps: Int,
    val durationSeconds: Int,
    val startedAtEpochMs: Long,
    val completedAtEpochMs: Long,
)

data class WorkoutSessionState(
    val exerciseType: ExerciseType,
    val stage: WorkoutSessionStage = WorkoutSessionStage.READY_PREVIEW,
    val sessionKey: String = "",
    val startedAtEpochMs: Long = 0L,
    val elapsedSeconds: Int = 0,
    val repPulseCounter: Int = 0,
    val sessionProgressRatio: Float = 0f,
    val detection: ExerciseDetectionState,
) {
    val isAnalysisPaused: Boolean
        get() = stage == WorkoutSessionStage.PAUSED ||
            stage == WorkoutSessionStage.SAVING ||
            stage == WorkoutSessionStage.COMPLETED
}

/**
 * Coordinates workout session lifecycle, timing, idempotency keys, and rep detection
 * across any [ExerciseDetector] implementation.
 */
class WorkoutSessionManager(
    private val detector: ExerciseDetector,
    private val targetReps: Int = ExerciseCatalog.definitionFor(detector.exerciseType).defaultTargetUnits,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val sessionKeyGenerator: (ExerciseType) -> String = { type ->
        "workout_${type.name.lowercase()}_${UUID.randomUUID()}"
    },
) {
    private val lock = Any()

    private var stage: WorkoutSessionStage = WorkoutSessionStage.READY_PREVIEW
    private var sessionKey: String = ""
    private var startedAtEpochMs: Long = 0L
    private var elapsedSeconds: Int = 0
    private var repPulseCounter: Int = 0
    private var submissionClaimed: Boolean = false
    private var latestDetection: ExerciseDetectionState = initialDetectionState()

    fun currentState(): WorkoutSessionState = synchronized(lock) {
        buildStateLocked()
    }

    fun start(): WorkoutSessionState = synchronized(lock) {
        detector.resetSession()
        stage = WorkoutSessionStage.ACTIVE
        sessionKey = sessionKeyGenerator(detector.exerciseType)
        startedAtEpochMs = clock()
        elapsedSeconds = 0
        repPulseCounter = 0
        submissionClaimed = false
        latestDetection = initialDetectionState(
            guidanceMessage = when (detector.exerciseType) {
                ExerciseType.PUSH_UP -> "Position your body in the frame."
                ExerciseType.SQUAT -> "Stand straight to begin."
                ExerciseType.PLANK -> "Get into a horizontal plank position."
                ExerciseType.JUMPING_JACK -> "Stand with arms down and feet together."
            }
        )
        buildStateLocked()
    }

    fun pause(): WorkoutSessionState = synchronized(lock) {
        if (stage == WorkoutSessionStage.ACTIVE) {
            stage = WorkoutSessionStage.PAUSED
        }
        buildStateLocked()
    }

    fun resume(): WorkoutSessionState = synchronized(lock) {
        if (stage == WorkoutSessionStage.PAUSED) {
            stage = WorkoutSessionStage.ACTIVE
        }
        buildStateLocked()
    }

    fun tickSecond(): WorkoutSessionState = synchronized(lock) {
        if (stage == WorkoutSessionStage.ACTIVE) {
            elapsedSeconds += 1
        }
        buildStateLocked()
    }

    fun processFrame(frame: PoseFrame): WorkoutSessionState = synchronized(lock) {
        if (stage == WorkoutSessionStage.PAUSED ||
            stage == WorkoutSessionStage.SAVING ||
            stage == WorkoutSessionStage.COMPLETED
        ) {
            return buildStateLocked()
        }

        val countingActive = stage == WorkoutSessionStage.ACTIVE
        val detection = detector.processFrame(frame, isCountingActive = countingActive)
        latestDetection = detection
        if (countingActive && detection.repJustCompleted) {
            repPulseCounter += 1
        }
        buildStateLocked()
    }

    /**
     * Atomically transitions the session to [WorkoutSessionStage.SAVING] and returns a
     * single-use [WorkoutSessionFinalSnapshot], or null if this session was already finalized.
     */
    fun claimForCompletion(): WorkoutSessionFinalSnapshot? = synchronized(lock) {
        if (submissionClaimed) return null
        if (stage != WorkoutSessionStage.ACTIVE && stage != WorkoutSessionStage.PAUSED) {
            return null
        }
        submissionClaimed = true
        stage = WorkoutSessionStage.SAVING

        val completedAt = clock().coerceAtLeast(startedAtEpochMs)
        val rawDuration = elapsedSeconds.coerceAtLeast(
            ((completedAt - startedAtEpochMs) / 1_000L).toInt().coerceAtLeast(0)
        )
        val computedDuration = if (detector.exerciseType == ExerciseType.PLANK) {
            rawDuration.coerceAtLeast(latestDetection.repCount)
        } else {
            rawDuration
        }
        val key = sessionKey.ifBlank { sessionKeyGenerator(detector.exerciseType) }

        WorkoutSessionFinalSnapshot(
            sessionKey = key,
            exerciseType = detector.exerciseType,
            validReps = latestDetection.repCount,
            durationSeconds = computedDuration,
            startedAtEpochMs = startedAtEpochMs,
            completedAtEpochMs = completedAt,
        )
    }

    fun markCompleted(): WorkoutSessionState = synchronized(lock) {
        stage = WorkoutSessionStage.COMPLETED
        buildStateLocked()
    }

    fun resetToReadyPreview(): WorkoutSessionState = synchronized(lock) {
        detector.resetSession()
        stage = WorkoutSessionStage.READY_PREVIEW
        sessionKey = ""
        startedAtEpochMs = 0L
        elapsedSeconds = 0
        repPulseCounter = 0
        submissionClaimed = false
        latestDetection = initialDetectionState()
        buildStateLocked()
    }

    private fun initialDetectionState(
        guidanceMessage: String = "Position your body in the frame.",
    ): ExerciseDetectionState {
        return ExerciseDetectionState(
            exerciseType = detector.exerciseType,
            phaseLabel = when (detector.exerciseType) {
                ExerciseType.PUSH_UP -> PushUpPhase.WAITING_FOR_POSITION.label
                ExerciseType.SQUAT -> SquatPhase.STANDING.label
                ExerciseType.PLANK -> PlankPhase.WAITING_FOR_POSITION.label
                ExerciseType.JUMPING_JACK -> JumpingJackPhase.WAITING_FOR_POSITION.label
            },
            trackingStatus = PoseTrackingStatus.NO_PERSON,
            repCount = 0,
            pointsEarned = 0L,
            movementProgress = 0f,
            isBodyAligned = true,
            guidanceMessage = guidanceMessage,
            repJustCompleted = false,
            skeleton = null,
        )
    }

    private fun buildStateLocked(): WorkoutSessionState {
        return WorkoutSessionState(
            exerciseType = detector.exerciseType,
            stage = stage,
            sessionKey = sessionKey,
            startedAtEpochMs = startedAtEpochMs,
            elapsedSeconds = elapsedSeconds,
            repPulseCounter = repPulseCounter,
            sessionProgressRatio = PointEconomyCalculator.exerciseProgressRatio(
                validUnits = latestDetection.repCount,
                targetUnits = targetReps,
            ),
            detection = latestDetection,
        )
    }
}
