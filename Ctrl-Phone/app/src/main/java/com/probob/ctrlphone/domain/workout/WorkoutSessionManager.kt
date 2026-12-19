package com.probob.ctrlphone.domain.workout

import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseCatalog
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.security.TimeIntegrityValidator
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
    /** Monotonic active elapsed time (excludes paused intervals, immune to wall-clock edits). */
    val monotonicActiveDurationMs: Long? = null,
    val rejectedDuplicateFrames: Int = 0,
    val rejectedInvalidFrames: Int = 0,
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
    val rejectedDuplicateFrames: Int = 0,
    val rejectedInvalidFrames: Int = 0,
) {
    val isAnalysisPaused: Boolean
        get() = stage == WorkoutSessionStage.PAUSED ||
            stage == WorkoutSessionStage.SAVING ||
            stage == WorkoutSessionStage.COMPLETED
}

/**
 * Coordinates workout session lifecycle, monotonic timing, frame deduplication,
 * unique idempotency keys, and rep detection across any [ExerciseDetector] implementation.
 */
class WorkoutSessionManager(
    private val detector: ExerciseDetector,
    private val targetReps: Int = ExerciseCatalog.definitionFor(detector.exerciseType).defaultTargetUnits,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val sessionKeyGenerator: (ExerciseType) -> String = { type ->
        "workout_${type.name.lowercase()}_${UUID.randomUUID()}"
    },
    private val monotonicClock: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val lock = Any()
    private val frameGate = PoseFrameIntegrityGate()

    private var stage: WorkoutSessionStage = WorkoutSessionStage.READY_PREVIEW
    private var sessionKey: String = ""
    private var startedAtEpochMs: Long = 0L
    private var activeSegmentStartedMonoMs: Long = 0L
    private var accumulatedActiveMonoMs: Long = 0L
    private var elapsedSeconds: Int = 0
    private var repPulseCounter: Int = 0
    private var rejectedDuplicateFrames: Int = 0
    private var rejectedInvalidFrames: Int = 0
    private var submissionClaimed: Boolean = false
    private var pendingRetrySnapshot: WorkoutSessionFinalSnapshot? = null
    private var latestDetection: ExerciseDetectionState = initialDetectionState()

    fun currentState(): WorkoutSessionState = synchronized(lock) {
        buildStateLocked()
    }

    fun start(): WorkoutSessionState = synchronized(lock) {
        detector.resetSession()
        frameGate.reset()
        stage = WorkoutSessionStage.ACTIVE
        sessionKey = sessionKeyGenerator(detector.exerciseType)
        startedAtEpochMs = clock()
        activeSegmentStartedMonoMs = monotonicClock()
        accumulatedActiveMonoMs = 0L
        elapsedSeconds = 0
        repPulseCounter = 0
        rejectedDuplicateFrames = 0
        rejectedInvalidFrames = 0
        submissionClaimed = false
        pendingRetrySnapshot = null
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
            accumulatedActiveMonoMs += currentSegmentElapsedMonoMsLocked()
            activeSegmentStartedMonoMs = 0L
            stage = WorkoutSessionStage.PAUSED
            detector.onSessionPaused()
        }
        buildStateLocked()
    }

    fun resume(): WorkoutSessionState = synchronized(lock) {
        if (stage == WorkoutSessionStage.PAUSED) {
            activeSegmentStartedMonoMs = monotonicClock()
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

        when (frameGate.validate(frame)) {
            FrameValidationStatus.VALID -> Unit
            FrameValidationStatus.DUPLICATE_FRAME_ID,
            FrameValidationStatus.NON_MONOTONIC_TIMESTAMP -> {
                rejectedDuplicateFrames += 1
                return buildStateLocked()
            }
            FrameValidationStatus.INVALID_DIMENSIONS,
            FrameValidationStatus.INVALID_COORDINATES -> {
                rejectedInvalidFrames += 1
                return buildStateLocked()
            }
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
     * Uses monotonic active duration so device clock changes never inflate workout duration.
     */
    fun claimForCompletion(): WorkoutSessionFinalSnapshot? = synchronized(lock) {
        if (submissionClaimed) return null
        if (stage != WorkoutSessionStage.ACTIVE && stage != WorkoutSessionStage.PAUSED) {
            return null
        }
        if (stage == WorkoutSessionStage.ACTIVE) {
            accumulatedActiveMonoMs += currentSegmentElapsedMonoMsLocked()
            activeSegmentStartedMonoMs = 0L
            detector.onSessionPaused()
        }
        submissionClaimed = true
        stage = WorkoutSessionStage.SAVING

        val completedAt = clock()
        val monoDurationMs = accumulatedActiveMonoMs.coerceAtLeast(0L)
        val computedDuration = TimeIntegrityValidator.resolveEffectiveDurationSeconds(
            elapsedTickerSeconds = elapsedSeconds,
            monotonicActiveDurationMs = monoDurationMs,
            validUnits = latestDetection.repCount,
            exerciseType = detector.exerciseType,
        )
        val key = sessionKey.ifBlank { sessionKeyGenerator(detector.exerciseType) }

        val snapshot = WorkoutSessionFinalSnapshot(
            sessionKey = key,
            exerciseType = detector.exerciseType,
            validReps = latestDetection.repCount,
            durationSeconds = computedDuration,
            startedAtEpochMs = startedAtEpochMs,
            completedAtEpochMs = completedAt.coerceAtLeast(startedAtEpochMs),
            monotonicActiveDurationMs = monoDurationMs,
            rejectedDuplicateFrames = rejectedDuplicateFrames,
            rejectedInvalidFrames = rejectedInvalidFrames,
        )
        pendingRetrySnapshot = snapshot
        snapshot
    }

    /**
     * Returns the exact snapshot captured on completion so a failed transient save
     * can be safely retried with the same idempotency key (no lost reps, no duplicates).
     */
    fun getPendingRetrySnapshot(): WorkoutSessionFinalSnapshot? = synchronized(lock) {
        pendingRetrySnapshot
    }

    fun markCompleted(): WorkoutSessionState = synchronized(lock) {
        stage = WorkoutSessionStage.COMPLETED
        pendingRetrySnapshot = null
        buildStateLocked()
    }

    fun resetToReadyPreview(): WorkoutSessionState = synchronized(lock) {
        detector.resetSession()
        frameGate.reset()
        stage = WorkoutSessionStage.READY_PREVIEW
        sessionKey = ""
        startedAtEpochMs = 0L
        activeSegmentStartedMonoMs = 0L
        accumulatedActiveMonoMs = 0L
        elapsedSeconds = 0
        repPulseCounter = 0
        rejectedDuplicateFrames = 0
        rejectedInvalidFrames = 0
        submissionClaimed = false
        pendingRetrySnapshot = null
        latestDetection = initialDetectionState()
        buildStateLocked()
    }

    private fun currentSegmentElapsedMonoMsLocked(): Long {
        if (activeSegmentStartedMonoMs <= 0L) return 0L
        return (monotonicClock() - activeSegmentStartedMonoMs).coerceAtLeast(0L)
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
            rejectedDuplicateFrames = rejectedDuplicateFrames,
            rejectedInvalidFrames = rejectedInvalidFrames,
        )
    }
}
