package com.probob.ctrlphone.data.repository

import androidx.room.withTransaction
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.exercise.WorkoutRewardGateway
import com.probob.ctrlphone.domain.exercise.WorkoutRewardRequest
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.domain.model.SessionStatus
import com.probob.ctrlphone.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class PointEconomyRepository(
    private val database: ReplockDatabase,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : WorkoutRewardGateway {

    private val balanceDao = database.pointsBalanceDao()
    private val transactionDao = database.pointTransactionDao()
    private val sessionDao = database.unlockSessionDao()
    private val dailyProgressDao = database.dailyProgressDao()
    private val commitmentDao = database.commitmentDao()
    private val workoutSessionDao = database.workoutSessionDao()

    data class CompletedWorkoutSummary(
        val session: WorkoutSessionEntity,
        val updatedBalance: PointsBalanceEntity
    )

    fun observeRecentWorkouts(limit: Int = 20): Flow<List<WorkoutSessionEntity>> {
        return workoutSessionDao.observeRecentWorkouts(limit)
            .catch { emit(emptyList()) }
    }

    fun observeBalance(): Flow<PointsBalanceEntity> {
        return balanceDao.observeBalance()
            .map { it ?: PointsBalanceEntity() }
            .catch { emit(PointsBalanceEntity()) }
    }

    fun observeTodayProgress(): Flow<DailyProgressEntity> {
        val todayKey = PointEconomyCalculator.todayDayKey()
        return dailyProgressDao.observeDay(todayKey)
            .map { it ?: DailyProgressEntity(dayKey = todayKey) }
            .catch { emit(DailyProgressEntity(dayKey = todayKey)) }
    }

    fun observeRecentTransactions(limit: Int = 50): Flow<List<PointTransactionEntity>> {
        return transactionDao.observeRecentTransactions(limit)
            .catch { emit(emptyList()) }
    }

    fun observeActiveUnlockSessions(): Flow<List<UnlockSessionEntity>> {
        return sessionDao.observeActiveSessions(SessionStatus.ACTIVE)
            .catch { emit(emptyList()) }
    }

    fun observeCommitment(): Flow<CommitmentEntity> {
        return commitmentDao.observeCommitment()
            .map { it ?: CommitmentEntity() }
            .catch { emit(CommitmentEntity()) }
    }

    suspend fun ensureInitialized() {
        val nowMs = clock()
        runCatching {
            database.withTransaction {
                balanceDao.insertIgnore(PointsBalanceEntity(updatedAtEpochMs = nowMs))
                commitmentDao.insertIgnore(CommitmentEntity())
                val todayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs)
                if (dailyProgressDao.getDay(todayKey) == null) {
                    dailyProgressDao.upsert(DailyProgressEntity(dayKey = todayKey, updatedAtEpochMs = nowMs))
                }
                sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
            }
        }
    }

    suspend fun getBalanceSnapshot(): PointsBalanceEntity {
        return runCatching {
            balanceDao.getBalance() ?: PointsBalanceEntity()
        }.getOrDefault(PointsBalanceEntity())
    }

    suspend fun getActiveSessionForPackage(packageName: String): UnlockSessionEntity? {
        if (packageName.isBlank()) return null
        val nowMs = clock()
        if (nowMs <= 0L) return null
        return runCatching {
            sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
            val candidate = sessionDao.getActiveSessionForPackage(packageName, nowMs, SessionStatus.ACTIVE)
                ?: return@runCatching null
            if (PointEconomyCalculator.isSessionValidAt(candidate.startedAtEpochMs, candidate.expiresAtEpochMs, nowMs)) {
                candidate
            } else {
                sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
                null
            }
        }.getOrNull()
    }

    suspend fun getActiveSessionsSync(): List<UnlockSessionEntity> {
        val nowMs = clock()
        return runCatching {
            sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
            sessionDao.getActiveSessionsSync(SessionStatus.ACTIVE).filter {
                PointEconomyCalculator.isSessionValidAt(it.startedAtEpochMs, it.expiresAtEpochMs, nowMs)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun expireStaleSessions(): Int {
        val nowMs = clock()
        if (nowMs <= 0L) return 0
        return runCatching {
            sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
        }.getOrDefault(0)
    }

    suspend fun revokeAllActiveSessions(): Int {
        return runCatching {
            sessionDao.revokeAllActiveSessions(SessionStatus.ACTIVE, SessionStatus.REVOKED)
        }.getOrDefault(0)
    }

    /**
     * Atomically exchanges earned points into available screen-time minutes.
     */
    suspend fun exchangePointsForScreenTime(
        minutes: Int,
        idempotencyKey: String
    ): EconomyResult<PointsBalanceEntity> {
        if (idempotencyKey.isBlank()) {
            return EconomyResult.InvalidInput("Transaction key cannot be blank")
        }
        if (minutes !in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            return EconomyResult.InvalidInput(
                "Duration must be between ${EconomyConfig.MIN_EXCHANGE_MINUTES} and ${EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES} minutes"
            )
        }
        val nowMs = clock()
        if (nowMs <= 0L) {
            return EconomyResult.InvalidInput("Invalid system clock timestamp")
        }

        return try {
            database.withTransaction {
                if (transactionDao.findByIdempotencyKey(idempotencyKey) != null) {
                    return@withTransaction EconomyResult.DuplicateTransaction(idempotencyKey)
                }

                val current = getOrCreateBalanceLocked(nowMs)
                val cost = PointEconomyCalculator.pointsRequiredForMinutes(minutes)
                if (current.availablePoints < cost) {
                    return@withTransaction EconomyResult.InsufficientPoints(
                        required = cost,
                        available = current.availablePoints
                    )
                }

                val updated = current.copy(
                    availablePoints = current.availablePoints - cost,
                    availableScreenTimeMinutes = current.availableScreenTimeMinutes + minutes,
                    totalEarnedScreenTimeMinutes = current.totalEarnedScreenTimeMinutes + minutes,
                    updatedAtEpochMs = nowMs
                )
                balanceDao.upsert(updated)

                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs)
                val today = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                dailyProgressDao.upsert(
                    today.copy(
                        earnedMinutes = today.earnedMinutes + minutes,
                        spentPoints = today.spentPoints + cost,
                        updatedAtEpochMs = nowMs
                    )
                )

                transactionDao.insert(
                    PointTransactionEntity(
                        idempotencyKey = idempotencyKey,
                        type = TransactionType.EXCHANGE_POINTS_TO_TIME,
                        pointsDelta = -cost,
                        minutesDelta = minutes,
                        description = "Exchanged $cost pts for $minutes min screen time",
                        createdAtEpochMs = nowMs
                    )
                )

                EconomyResult.Success(updated)
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to exchange points for screen time", t)
        }
    }

    /**
     * Atomically unlocks a restricted app for [minutes] by consuming available screen-time balance
     * first and exchanging remaining required points at the centralized rate if needed.
     */
    suspend fun unlockAppWithBalance(
        packageName: String,
        appLabel: String,
        minutes: Int,
        idempotencyKey: String
    ): EconomyResult<UnlockSessionEntity> {
        if (packageName.isBlank() || idempotencyKey.isBlank()) {
            return EconomyResult.InvalidInput("Package name and session key are required")
        }
        if (minutes !in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            return EconomyResult.InvalidInput(
                "Unlock duration must be between ${EconomyConfig.MIN_EXCHANGE_MINUTES} and ${EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES} minutes"
            )
        }
        val nowMs = clock()
        if (nowMs <= 0L) {
            return EconomyResult.InvalidInput("Invalid system clock timestamp")
        }

        return try {
            database.withTransaction {
                sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)

                if (transactionDao.findByIdempotencyKey(idempotencyKey) != null ||
                    sessionDao.findBySessionKey(idempotencyKey) != null
                ) {
                    return@withTransaction EconomyResult.DuplicateTransaction(idempotencyKey)
                }

                val existingSession = sessionDao.getActiveSessionForPackage(packageName, nowMs, SessionStatus.ACTIVE)
                if (existingSession != null) {
                    return@withTransaction EconomyResult.ActiveSessionExists(
                        packageName = packageName,
                        expiresAtEpochMs = existingSession.expiresAtEpochMs
                    )
                }

                val balance = getOrCreateBalanceLocked(nowMs)
                val walletMinutes = balance.availableScreenTimeMinutes.coerceAtLeast(0)
                val minutesFromWallet = minOf(walletMinutes, minutes)
                val remainingMinutesNeeded = minutes - minutesFromWallet
                val pointsNeeded = if (remainingMinutesNeeded > 0) {
                    PointEconomyCalculator.pointsRequiredForMinutes(remainingMinutesNeeded)
                } else {
                    0L
                }

                if (balance.availablePoints < pointsNeeded) {
                    val totalAvailableMin = PointEconomyCalculator.totalUnlockCapacityMinutes(
                        availableScreenTimeMinutes = walletMinutes,
                        availablePoints = balance.availablePoints
                    )
                    return@withTransaction EconomyResult.InsufficientScreenTime(
                        requiredMinutes = minutes,
                        availableMinutes = totalAvailableMin
                    )
                }

                val updatedBalance = balance.copy(
                    availablePoints = balance.availablePoints - pointsNeeded,
                    availableScreenTimeMinutes = walletMinutes - minutesFromWallet,
                    totalEarnedScreenTimeMinutes = balance.totalEarnedScreenTimeMinutes + remainingMinutesNeeded,
                    updatedAtEpochMs = nowMs
                )
                balanceDao.upsert(updatedBalance)

                val expiresAtMs = nowMs + minutes * 60_000L
                val newSession = UnlockSessionEntity(
                    sessionKey = idempotencyKey,
                    packageName = packageName,
                    startedAtEpochMs = nowMs,
                    expiresAtEpochMs = expiresAtMs,
                    durationMinutes = minutes,
                    pointsSpent = pointsNeeded,
                    status = SessionStatus.ACTIVE
                )
                val insertedId = sessionDao.insert(newSession)

                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs)
                val today = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                dailyProgressDao.upsert(
                    today.copy(
                        earnedMinutes = today.earnedMinutes + remainingMinutesNeeded,
                        spentPoints = today.spentPoints + pointsNeeded,
                        unlockedSessionsCount = today.unlockedSessionsCount + 1,
                        updatedAtEpochMs = nowMs
                    )
                )

                val safeLabel = appLabel.ifBlank { packageName }
                transactionDao.insert(
                    PointTransactionEntity(
                        idempotencyKey = idempotencyKey,
                        type = TransactionType.SPEND_UNLOCK,
                        pointsDelta = -pointsNeeded,
                        minutesDelta = -minutesFromWallet,
                        targetPackageName = packageName,
                        description = "Unlocked $safeLabel for $minutes min",
                        createdAtEpochMs = nowMs
                    )
                )

                EconomyResult.Success(newSession.copy(id = insertedId))
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to create unlock session", t)
        }
    }

    /**
     * Persists a completed squat workout and atomically credits verified points using
     * the centralized EconomyConfig conversion rate. Prevents duplicate submissions via [sessionKey].
     */
    suspend fun recordCompletedSquatWorkout(
        sessionKey: String,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        completedAtEpochMs: Long,
    ): EconomyResult<CompletedWorkoutSummary> {
        return recordCompletedWorkout(
            exerciseType = ExerciseType.SQUAT,
            sessionKey = sessionKey,
            validReps = validReps,
            durationSeconds = durationSeconds,
            startedAtEpochMs = startedAtEpochMs,
            completedAtEpochMs = completedAtEpochMs,
        )
    }

    /**
     * Persists any completed camera-verified workout and atomically credits points using
     * the centralized EconomyConfig conversion rate. Prevents duplicate submissions via [sessionKey].
     */
    suspend fun recordCompletedWorkout(
        exerciseType: ExerciseType,
        sessionKey: String,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        completedAtEpochMs: Long,
    ): EconomyResult<CompletedWorkoutSummary> {
        if (sessionKey.isBlank() || validReps <= 0 || durationSeconds < 0) {
            return EconomyResult.InvalidInput("Completed workout must contain valid positive repetitions")
        }
        val nowMs = clock()
        if (startedAtEpochMs <= 0L ||
            completedAtEpochMs < startedAtEpochMs ||
            !PointEconomyCalculator.isValidTimestamp(completedAtEpochMs, nowMs)
        ) {
            return EconomyResult.InvalidInput("Workout session timestamps failed validation")
        }

        val pointsEarned = PointEconomyCalculator.pointsForExercise(exerciseType, validReps)
        if (pointsEarned <= 0L) {
            return EconomyResult.InvalidInput("Computed ${exerciseType.displayName.lowercase()} points must be positive")
        }

        return try {
            database.withTransaction {
                if (workoutSessionDao.findBySessionKey(sessionKey) != null ||
                    transactionDao.findByIdempotencyKey(sessionKey) != null
                ) {
                    return@withTransaction EconomyResult.DuplicateTransaction(sessionKey)
                }

                val current = getOrCreateBalanceLocked(nowMs)
                val updatedBalance = current.copy(
                    availablePoints = current.availablePoints + pointsEarned,
                    updatedAtEpochMs = nowMs,
                )
                balanceDao.upsert(updatedBalance)

                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(completedAtEpochMs)
                val today = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                dailyProgressDao.upsert(
                    today.copy(
                        earnedPoints = today.earnedPoints + pointsEarned,
                        updatedAtEpochMs = nowMs,
                    )
                )

                advanceCommitmentDayLocked(dayKey, nowMs)

                val entity = WorkoutSessionEntity(
                    sessionKey = sessionKey,
                    exerciseType = exerciseType,
                    validReps = validReps,
                    pointsEarned = pointsEarned,
                    durationSeconds = durationSeconds,
                    startedAtEpochMs = startedAtEpochMs,
                    completedAtEpochMs = completedAtEpochMs,
                )
                val insertedId = workoutSessionDao.insert(entity)

                transactionDao.insert(
                    PointTransactionEntity(
                        idempotencyKey = sessionKey,
                        type = TransactionType.EARN_WORKOUT,
                        pointsDelta = pointsEarned,
                        minutesDelta = 0,
                        description = "${exerciseType.displayName}: $validReps ${exerciseType.unitLabel}",
                        createdAtEpochMs = completedAtEpochMs,
                    )
                )

                EconomyResult.Success(
                    CompletedWorkoutSummary(
                        session = entity.copy(id = insertedId),
                        updatedBalance = updatedBalance,
                    )
                )
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError(
                "Failed to save completed ${exerciseType.displayName.lowercase()} workout",
                t,
            )
        }
    }

    /**
     * Phase 2+ integration contract: credits verified exercise points atomically.
     */
    override suspend fun submitVerifiedWorkoutReward(
        request: WorkoutRewardRequest
    ): EconomyResult<Long> {
        if (request.idempotencyKey.isBlank() || request.verifiedUnits <= 0 || request.pointsEarned <= 0L) {
            return EconomyResult.InvalidInput("Workout reward request must contain positive units and points")
        }
        val nowMs = clock()
        if (!PointEconomyCalculator.isValidTimestamp(request.completedAtEpochMs, nowMs)) {
            return EconomyResult.InvalidInput("Workout timestamp failed validation")
        }

        return try {
            database.withTransaction {
                if (transactionDao.findByIdempotencyKey(request.idempotencyKey) != null) {
                    return@withTransaction EconomyResult.DuplicateTransaction(request.idempotencyKey)
                }

                val current = getOrCreateBalanceLocked(nowMs)
                val newPoints = current.availablePoints + request.pointsEarned
                balanceDao.upsert(
                    current.copy(
                        availablePoints = newPoints,
                        updatedAtEpochMs = nowMs
                    )
                )

                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(request.completedAtEpochMs)
                val today = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                dailyProgressDao.upsert(
                    today.copy(
                        earnedPoints = today.earnedPoints + request.pointsEarned,
                        updatedAtEpochMs = nowMs
                    )
                )

                advanceCommitmentDayLocked(dayKey, nowMs)

                transactionDao.insert(
                    PointTransactionEntity(
                        idempotencyKey = request.idempotencyKey,
                        type = TransactionType.EARN_WORKOUT,
                        pointsDelta = request.pointsEarned,
                        minutesDelta = 0,
                        description = "${request.exerciseType.displayName}: ${request.verifiedUnits} ${request.exerciseType.unitLabel}",
                        createdAtEpochMs = request.completedAtEpochMs
                    )
                )

                EconomyResult.Success(newPoints)
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to record workout reward", t)
        }
    }

    suspend fun startCommitment(): EconomyResult<CommitmentEntity> {
        val nowMs = clock()
        if (nowMs <= 0L) return EconomyResult.InvalidInput("Invalid timestamp")
        return try {
            database.withTransaction {
                val existing = commitmentDao.getCommitment() ?: CommitmentEntity()
                val updated = if (existing.status == CommitmentStatus.NOT_STARTED) {
                    existing.copy(
                        startDateEpochMs = nowMs,
                        targetDays = EconomyConfig.COMMITMENT_TARGET_DAYS,
                        status = CommitmentStatus.ACTIVE
                    )
                } else if (existing.status == CommitmentStatus.PAUSED) {
                    existing.copy(status = CommitmentStatus.ACTIVE)
                } else {
                    existing
                }
                commitmentDao.upsert(updated)
                EconomyResult.Success(updated)
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to start commitment", t)
        }
    }

    suspend fun resetCommitment(): EconomyResult<CommitmentEntity> {
        return try {
            database.withTransaction {
                val fresh = CommitmentEntity()
                commitmentDao.upsert(fresh)
                EconomyResult.Success(fresh)
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to reset commitment", t)
        }
    }

    private suspend fun getOrCreateBalanceLocked(nowMs: Long): PointsBalanceEntity {
        val existing = balanceDao.getBalance()
        if (existing != null) return existing
        val fresh = PointsBalanceEntity(updatedAtEpochMs = nowMs)
        balanceDao.insertIgnore(fresh)
        return balanceDao.getBalance() ?: fresh
    }

    private suspend fun advanceCommitmentDayLocked(dayKey: String, nowMs: Long) {
        val current = commitmentDao.getCommitment() ?: CommitmentEntity()
        if (current.status == CommitmentStatus.COMPLETED) return
        if (current.lastActiveDayKey == dayKey) return

        val nextCompleted = (current.completedDays + 1).coerceAtMost(current.targetDays)
        val nextStreak = current.currentStreakDays + 1
        val nextStatus = if (nextCompleted >= current.targetDays) {
            CommitmentStatus.COMPLETED
        } else {
            CommitmentStatus.ACTIVE
        }

        commitmentDao.upsert(
            current.copy(
                startDateEpochMs = current.startDateEpochMs ?: nowMs,
                completedDays = nextCompleted,
                currentStreakDays = nextStreak,
                lastActiveDayKey = dayKey,
                status = nextStatus
            )
        )
    }
}
