package com.probob.ctrlphone.data.repository

import androidx.room.withTransaction
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.db.entity.DailyExerciseProgressEntity
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.EconomyResetStateEntity
import com.probob.ctrlphone.data.local.db.entity.EconomySettingsEntity
import com.probob.ctrlphone.data.local.db.entity.PendingWorkoutEntity
import com.probob.ctrlphone.data.local.db.entity.PointLotEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.economy.DailyEconomySummary
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.exercise.WorkoutRewardGateway
import com.probob.ctrlphone.domain.exercise.WorkoutRewardRequest
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import com.probob.ctrlphone.domain.model.PointLotStatus
import com.probob.ctrlphone.domain.model.SessionStatus
import com.probob.ctrlphone.domain.model.TransactionType
import com.probob.ctrlphone.domain.security.BalanceIntegrityReport
import com.probob.ctrlphone.domain.security.IntegrityErrorCode
import com.probob.ctrlphone.domain.security.RewardSecurityValidator
import com.probob.ctrlphone.domain.security.RewardValidationResult
import com.probob.ctrlphone.domain.security.TimeIntegrityValidator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class PointEconomyRepository(
    private val database: ReplockDatabase,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) : WorkoutRewardGateway {

    private val balanceDao = database.pointsBalanceDao()
    private val transactionDao = database.pointTransactionDao()
    private val sessionDao = database.unlockSessionDao()
    private val dailyProgressDao = database.dailyProgressDao()
    private val commitmentDao = database.commitmentDao()
    private val workoutSessionDao = database.workoutSessionDao()
    private val pointLotDao = database.pointLotDao()
    private val economySettingsDao = database.economySettingsDao()
    private val dailyExerciseProgressDao = database.dailyExerciseProgressDao()
    private val resetStateDao = database.economyResetStateDao()
    private val pendingWorkoutDao = database.pendingWorkoutDao()

    private val activeDayKeyFlow = MutableStateFlow(currentDayKey())
    private val reconcileNowMsFlow = MutableStateFlow(clock())

    data class CompletedWorkoutSummary(
        val session: WorkoutSessionEntity,
        val updatedBalance: PointsBalanceEntity,
        val pointsRequested: Long = session.pointsEarned,
        val pointsCapped: Long = 0L,
        val capReached: Boolean = false,
        val capScope: String? = null,
        val remainingDailyCapacity: Long = 0L,
        val pointsPerMinute: Long = EconomyConfig.POINTS_PER_MINUTE
    )

    private fun currentDayKey(): String {
        return PointEconomyCalculator.dayKeyForEpochMs(clock(), zoneIdProvider())
    }

    private fun refreshDayClockFlows(nowMs: Long, zoneId: ZoneId) {
        val dayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)
        if (activeDayKeyFlow.value != dayKey) {
            activeDayKeyFlow.value = dayKey
        }
        reconcileNowMsFlow.value = nowMs
    }

    fun observeRecentWorkouts(limit: Int = 20): Flow<List<WorkoutSessionEntity>> {
        return workoutSessionDao.observeRecentWorkouts(limit)
            .catch { emit(emptyList()) }
    }

    fun observeBalance(): Flow<PointsBalanceEntity> {
        return balanceDao.observeBalance()
            .map { it ?: PointsBalanceEntity() }
            .catch { emit(PointsBalanceEntity()) }
    }

    fun observeEconomySettings(): Flow<EconomySettings> {
        return economySettingsDao.observeSettings()
            .map { it?.toDomain() ?: EconomySettings.defaults() }
            .catch { emit(EconomySettings.defaults()) }
    }

    fun observeTodayProgress(): Flow<DailyProgressEntity> {
        return activeDayKeyFlow.flatMapLatest { dayKey ->
            dailyProgressDao.observeDay(dayKey)
                .map { it ?: DailyProgressEntity(dayKey = dayKey) }
                .catch { emit(DailyProgressEntity(dayKey = dayKey)) }
        }
    }

    fun observeTodayExerciseProgress(): Flow<Map<ExerciseType, Long>> {
        return activeDayKeyFlow.flatMapLatest { dayKey ->
            dailyExerciseProgressDao.observeForDay(dayKey)
                .map { rows -> rows.associate { it.exerciseType to it.earnedPoints } }
                .catch { emit(emptyMap()) }
        }
    }

    fun observeDailyEconomySummary(): Flow<DailyEconomySummary> {
        val lotsAndClock = combine(
            pointLotDao.observeActiveLots().catch { emit(emptyList()) },
            reconcileNowMsFlow
        ) { lots, nowMs -> lots to nowMs }

        return combine(
            observeTodayProgress(),
            observeEconomySettings(),
            observeTodayExerciseProgress(),
            lotsAndClock
        ) { today, settings, exerciseEarned, (activeLots, nowMs) ->
            val effectiveNow = maxOf(nowMs, clock())
            val spendableLots = activeLots.filter {
                it.status == PointLotStatus.ACTIVE &&
                    it.remainingPoints > 0L &&
                    it.expiresAtEpochMs > effectiveNow
            }
            val available = spendableLots.sumOf { it.remainingPoints }
            val expiringSoon = spendableLots
                .filter { PointEconomyCalculator.isExpiringSoon(it.expiresAtEpochMs, effectiveNow) }
                .sumOf { it.remainingPoints }
            val nextExpiry = spendableLots
                .map { it.expiresAtEpochMs }
                .filter { it < EconomyConfig.NEVER_EXPIRE_EPOCH_MS }
                .minOrNull()
            val remaining = PointEconomyCalculator.remainingCapacity(
                cap = settings.dailyPointCap,
                earnedToday = today.earnedPoints
            )
            DailyEconomySummary(
                dayKey = today.dayKey,
                earnedToday = today.earnedPoints,
                dailyPointCap = settings.dailyPointCap,
                remainingDailyCapacity = remaining,
                availablePoints = available,
                expiringSoonPoints = expiringSoon,
                expiredTodayPoints = today.expiredPoints,
                nextExpiryEpochMs = nextExpiry,
                dailyProgressRatio = PointEconomyCalculator.calculateDailyProgress(
                    dailyEarnedPoints = today.earnedPoints,
                    dailyGoal = settings.dailyPointCap
                ),
                pointsPerMinute = settings.pointsPerMinute,
                pointExpiryDays = settings.pointExpiryDays,
                exerciseEarnedToday = exerciseEarned
            )
        }.catch {
            emit(DailyEconomySummary(dayKey = currentDayKey()))
        }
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

    suspend fun getEconomySettingsSnapshot(): EconomySettings {
        return runCatching {
            economySettingsDao.getSettings()?.toDomain() ?: EconomySettings.defaults()
        }.getOrDefault(EconomySettings.defaults())
    }

    suspend fun updateEconomySettings(settings: EconomySettings): EconomyResult<EconomySettings> {
        val validationError = PointEconomyCalculator.validateSettings(settings)
        if (validationError != null) {
            return EconomyResult.InvalidInput(validationError)
        }
        val nowMs = clock()
        if (nowMs <= 0L) {
            return EconomyResult.InvalidInput("Invalid system clock timestamp")
        }
        val zoneId = zoneIdProvider()
        return try {
            database.withTransaction {
                val entity = EconomySettingsEntity.fromDomain(settings, updatedAtEpochMs = nowMs)
                economySettingsDao.upsert(entity)
                reconcileEconomyLocked(nowMs, zoneId)
                refreshDayClockFlows(nowMs, zoneId)
                EconomyResult.Success(entity.toDomain())
            }
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to save economy settings", t)
        }
    }

    suspend fun ensureInitialized() {
        reconcileNow()
    }

    /**
     * Runs daily rollover, timezone-safe reset state persistence, unlock-session expiration,
     * and overdue point-lot expiration atomically inside a single Room transaction.
     *
     * @return Total points expired during this reconciliation pass.
     */
    suspend fun reconcileNow(): Long {
        val nowMs = clock()
        if (nowMs <= 0L) return 0L
        val zoneId = zoneIdProvider()
        return runCatching {
            val expired = database.withTransaction {
                reconcileEconomyLocked(nowMs, zoneId)
            }
            refreshDayClockFlows(nowMs, zoneId)
            expired
        }.getOrDefault(0L)
    }

    suspend fun getBalanceSnapshot(): PointsBalanceEntity {
        val nowMs = clock()
        val zoneId = zoneIdProvider()
        return runCatching {
            val snapshot = database.withTransaction {
                reconcileEconomyLocked(nowMs, zoneId)
                getOrCreateBalanceLocked(nowMs)
            }
            refreshDayClockFlows(nowMs, zoneId)
            snapshot
        }.getOrDefault(PointsBalanceEntity())
    }

    suspend fun getDailyEconomySummarySnapshot(): DailyEconomySummary {
        val nowMs = clock()
        val zoneId = zoneIdProvider()
        return runCatching {
            val summary = database.withTransaction {
                reconcileEconomyLocked(nowMs, zoneId)
                val todayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)
                val today = dailyProgressDao.getDay(todayKey) ?: DailyProgressEntity(dayKey = todayKey)
                val settings = getOrCreateSettingsLocked(nowMs).toDomain()
                val activeLots = pointLotDao.getSpendableLotsFifo(nowMs)
                val available = activeLots.sumOf { it.remainingPoints }
                val expiringSoon = activeLots
                    .filter { PointEconomyCalculator.isExpiringSoon(it.expiresAtEpochMs, nowMs) }
                    .sumOf { it.remainingPoints }
                val nextExpiry = activeLots
                    .map { it.expiresAtEpochMs }
                    .filter { it < EconomyConfig.NEVER_EXPIRE_EPOCH_MS }
                    .minOrNull()
                val exerciseEarned = ExerciseType.entries.associateWith { type ->
                    dailyExerciseProgressDao.getForDayAndExercise(todayKey, type)?.earnedPoints ?: 0L
                }
                DailyEconomySummary(
                    dayKey = todayKey,
                    earnedToday = today.earnedPoints,
                    dailyPointCap = settings.dailyPointCap,
                    remainingDailyCapacity = PointEconomyCalculator.remainingCapacity(
                        cap = settings.dailyPointCap,
                        earnedToday = today.earnedPoints
                    ),
                    availablePoints = available,
                    expiringSoonPoints = expiringSoon,
                    expiredTodayPoints = today.expiredPoints,
                    nextExpiryEpochMs = nextExpiry,
                    dailyProgressRatio = PointEconomyCalculator.calculateDailyProgress(
                        dailyEarnedPoints = today.earnedPoints,
                        dailyGoal = settings.dailyPointCap
                    ),
                    pointsPerMinute = settings.pointsPerMinute,
                    pointExpiryDays = settings.pointExpiryDays,
                    exerciseEarnedToday = exerciseEarned
                )
            }
            refreshDayClockFlows(nowMs, zoneId)
            summary
        }.getOrDefault(DailyEconomySummary(dayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)))
    }

    suspend fun getActiveSessionForPackage(packageName: String): UnlockSessionEntity? {
        if (packageName.isBlank()) return null
        val nowMs = clock()
        if (nowMs <= 0L) return null
        return runCatching {
            val lastTrusted = resetStateDao.getState()?.lastReconciledEpochMs ?: 0L
            if (TimeIntegrityValidator.isSuspiciousClockRollback(lastTrusted, nowMs)) {
                return@runCatching null
            }
            sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
            val candidate = sessionDao.getActiveSessionForPackage(packageName, nowMs, SessionStatus.ACTIVE)
                ?: return@runCatching null
            if (TimeIntegrityValidator.isUnlockSessionValid(
                    startedAtMs = candidate.startedAtEpochMs,
                    expiresAtMs = candidate.expiresAtEpochMs,
                    nowEpochMs = nowMs,
                    lastTrustedEpochMs = lastTrusted
                )
            ) {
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
            val lastTrusted = resetStateDao.getState()?.lastReconciledEpochMs ?: 0L
            if (TimeIntegrityValidator.isSuspiciousClockRollback(lastTrusted, nowMs)) {
                return@runCatching emptyList()
            }
            sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)
            sessionDao.getActiveSessionsSync(SessionStatus.ACTIVE).filter {
                TimeIntegrityValidator.isUnlockSessionValid(
                    startedAtMs = it.startedAtEpochMs,
                    expiresAtMs = it.expiresAtEpochMs,
                    nowEpochMs = nowMs,
                    lastTrustedEpochMs = lastTrusted
                )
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
     * Atomically exchanges earned non-expired points (consumed FIFO by earliest expiry)
     * into available screen-time minutes using the configured exchange rate.
     */
    suspend fun exchangePointsForScreenTime(
        minutes: Int,
        idempotencyKey: String
    ): EconomyResult<PointsBalanceEntity> {
        if (!RewardSecurityValidator.isValidIdempotencyKey(idempotencyKey)) {
            return EconomyResult.IntegrityViolation(
                reason = "Transaction ID is invalid.",
                code = IntegrityErrorCode.INVALID_SESSION_ID,
                retryable = false
            )
        }
        if (minutes !in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            return EconomyResult.InvalidInput(
                "Duration must be between ${EconomyConfig.MIN_EXCHANGE_MINUTES} and ${EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES} minutes"
            )
        }
        val nowMs = clock()
        if (nowMs <= 0L) {
            return EconomyResult.IntegrityViolation(
                reason = "Device clock returned an invalid timestamp.",
                code = IntegrityErrorCode.INVALID_TIMESTAMP,
                retryable = true
            )
        }
        val zoneId = zoneIdProvider()

        return try {
            val result = database.withTransaction {
                val lastTrusted = resetStateDao.getState()?.lastReconciledEpochMs ?: 0L
                if (TimeIntegrityValidator.isSuspiciousClockRollback(lastTrusted, nowMs)) {
                    return@withTransaction EconomyResult.IntegrityViolation(
                        reason = "Your device clock appears to have moved backward. Enable automatic time before exchanging points.",
                        code = IntegrityErrorCode.CLOCK_ROLLBACK_DETECTED,
                        retryable = true
                    )
                }
                reconcileEconomyLocked(nowMs, zoneId)

                if (transactionDao.findByIdempotencyKey(idempotencyKey) != null) {
                    return@withTransaction EconomyResult.DuplicateTransaction(idempotencyKey)
                }

                val current = getOrCreateBalanceLocked(nowMs)
                val settings = getOrCreateSettingsLocked(nowMs).toDomain()
                val cost = PointEconomyCalculator.pointsRequiredForMinutes(
                    minutes = minutes,
                    pointsPerMinute = settings.pointsPerMinute
                )
                val spendablePoints = pointLotDao.sumActiveNonExpiredPoints(nowMs)
                if (spendablePoints < cost || current.availablePoints < cost) {
                    return@withTransaction EconomyResult.InsufficientPoints(
                        required = cost,
                        available = minOf(spendablePoints, current.availablePoints).coerceAtLeast(0L)
                    )
                }

                if (!consumePointsFifoLocked(cost, nowMs)) {
                    val remaining = pointLotDao.sumActiveNonExpiredPoints(nowMs)
                    return@withTransaction EconomyResult.InsufficientPoints(
                        required = cost,
                        available = remaining
                    )
                }

                val newAvailablePoints = pointLotDao.sumActiveNonExpiredPoints(nowMs).coerceAtLeast(0L)
                val updated = current.copy(
                    availablePoints = newAvailablePoints,
                    availableScreenTimeMinutes = current.availableScreenTimeMinutes + minutes,
                    totalEarnedScreenTimeMinutes = current.totalEarnedScreenTimeMinutes + minutes,
                    updatedAtEpochMs = nowMs
                )
                balanceDao.upsert(updated)

                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)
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
            refreshDayClockFlows(nowMs, zoneId)
            result
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to exchange points for screen time", t)
        }
    }

    /**
     * Atomically unlocks a restricted app for [minutes] by consuming available screen-time balance
     * first and exchanging remaining required non-expired points FIFO at the configured rate.
     */
    suspend fun unlockAppWithBalance(
        packageName: String,
        appLabel: String,
        minutes: Int,
        idempotencyKey: String
    ): EconomyResult<UnlockSessionEntity> {
        if (packageName.isBlank()) {
            return EconomyResult.InvalidInput("Package name is required")
        }
        if (!RewardSecurityValidator.isValidIdempotencyKey(idempotencyKey)) {
            return EconomyResult.IntegrityViolation(
                reason = "Unlock session ID is invalid.",
                code = IntegrityErrorCode.INVALID_SESSION_ID,
                retryable = false
            )
        }
        if (minutes !in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            return EconomyResult.InvalidInput(
                "Unlock duration must be between ${EconomyConfig.MIN_EXCHANGE_MINUTES} and ${EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES} minutes"
            )
        }
        val nowMs = clock()
        if (nowMs <= 0L) {
            return EconomyResult.IntegrityViolation(
                reason = "Device clock returned an invalid timestamp.",
                code = IntegrityErrorCode.INVALID_TIMESTAMP,
                retryable = true
            )
        }
        val zoneId = zoneIdProvider()

        return try {
            val result = database.withTransaction {
                val lastTrusted = resetStateDao.getState()?.lastReconciledEpochMs ?: 0L
                if (TimeIntegrityValidator.isSuspiciousClockRollback(lastTrusted, nowMs)) {
                    return@withTransaction EconomyResult.IntegrityViolation(
                        reason = "Your device clock appears to have moved backward. Enable automatic time before unlocking apps.",
                        code = IntegrityErrorCode.CLOCK_ROLLBACK_DETECTED,
                        retryable = true
                    )
                }
                reconcileEconomyLocked(nowMs, zoneId)

                if (transactionDao.findByIdempotencyKey(idempotencyKey) != null) {
                    return@withTransaction EconomyResult.DuplicateTransaction(idempotencyKey)
                }

                val activeExisting = sessionDao.getActiveSessionForPackage(
                    packageName = packageName,
                    nowMs = nowMs,
                    activeStatus = SessionStatus.ACTIVE
                )
                if (activeExisting != null &&
                    PointEconomyCalculator.isSessionValidAt(
                        activeExisting.startedAtEpochMs,
                        activeExisting.expiresAtEpochMs,
                        nowMs
                    )
                ) {
                    return@withTransaction EconomyResult.ActiveSessionExists(
                        packageName = packageName,
                        expiresAtEpochMs = activeExisting.expiresAtEpochMs
                    )
                }

                val current = getOrCreateBalanceLocked(nowMs)
                val settings = getOrCreateSettingsLocked(nowMs).toDomain()
                val spendablePoints = pointLotDao.sumActiveNonExpiredPoints(nowMs)
                val effectiveBalance = minOf(spendablePoints, current.availablePoints).coerceAtLeast(0L)

                val minutesFromWallet = minOf(current.availableScreenTimeMinutes, minutes)
                val remainingMinutes = minutes - minutesFromWallet
                val pointsNeeded = if (remainingMinutes > 0) {
                    PointEconomyCalculator.pointsRequiredForMinutes(
                        minutes = remainingMinutes,
                        pointsPerMinute = settings.pointsPerMinute
                    )
                } else {
                    0L
                }

                if (pointsNeeded > effectiveBalance) {
                    val totalCapacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
                        availableScreenTimeMinutes = current.availableScreenTimeMinutes,
                        availablePoints = effectiveBalance,
                        pointsPerMinute = settings.pointsPerMinute
                    )
                    return@withTransaction EconomyResult.InsufficientScreenTime(
                        requiredMinutes = minutes,
                        availableMinutes = totalCapacity
                    )
                }

                if (pointsNeeded > 0L && !consumePointsFifoLocked(pointsNeeded, nowMs)) {
                    val refreshedPoints = pointLotDao.sumActiveNonExpiredPoints(nowMs)
                    val refreshedCapacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
                        availableScreenTimeMinutes = current.availableScreenTimeMinutes,
                        availablePoints = refreshedPoints,
                        pointsPerMinute = settings.pointsPerMinute
                    )
                    return@withTransaction EconomyResult.InsufficientScreenTime(
                        requiredMinutes = minutes,
                        availableMinutes = refreshedCapacity
                    )
                }

                val newAvailablePoints = pointLotDao.sumActiveNonExpiredPoints(nowMs).coerceAtLeast(0L)
                balanceDao.upsert(
                    current.copy(
                        availablePoints = newAvailablePoints,
                        availableScreenTimeMinutes = (current.availableScreenTimeMinutes - minutesFromWallet).coerceAtLeast(0),
                        updatedAtEpochMs = nowMs
                    )
                )

                val expiresAtMs = nowMs + minutes * 60_000L
                val safeLabel = appLabel.ifBlank { packageName }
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

                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)
                val today = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                dailyProgressDao.upsert(
                    today.copy(
                        spentPoints = today.spentPoints + pointsNeeded,
                        unlockedSessionsCount = today.unlockedSessionsCount + 1,
                        updatedAtEpochMs = nowMs
                    )
                )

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
            refreshDayClockFlows(nowMs, zoneId)
            result
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to create unlock session", t)
        }
    }

    /**
     * Persists a completed squat workout using the centralized Phase 5 economy rules.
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
     * Persists any completed camera-verified workout atomically, enforcing global and per-exercise
     * daily earning caps with partial credit when a workout reaches a cap midway.
     * Always preserves the workout history record even when the daily cap prevents earning points.
     */
    suspend fun recordCompletedWorkout(
        exerciseType: ExerciseType,
        sessionKey: String,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        completedAtEpochMs: Long,
        monotonicActiveDurationMs: Long? = null,
        isRecoveredSession: Boolean = false,
    ): EconomyResult<CompletedWorkoutSummary> {
        val nowMs = clock()
        val zoneId = zoneIdProvider()

        return try {
            val result = database.withTransaction {
                val lastTrusted = resetStateDao.getState()?.lastReconciledEpochMs ?: 0L
                val validation = RewardSecurityValidator.validateCompletedWorkout(
                    sessionKey = sessionKey,
                    exerciseType = exerciseType,
                    validUnits = validReps,
                    durationSeconds = durationSeconds,
                    startedAtEpochMs = startedAtEpochMs,
                    completedAtEpochMs = completedAtEpochMs,
                    nowEpochMs = nowMs,
                    monotonicActiveDurationMs = monotonicActiveDurationMs,
                    lastTrustedEpochMs = lastTrusted,
                    isRecoveredSession = isRecoveredSession,
                )
                if (validation is RewardValidationResult.Rejected) {
                    return@withTransaction EconomyResult.IntegrityViolation(
                        reason = validation.userMessage,
                        code = validation.code,
                        retryable = validation.retryable
                    )
                }
                val validated = (validation as RewardValidationResult.Valid).reward

                reconcileEconomyLocked(nowMs, zoneId)

                if (workoutSessionDao.findBySessionKey(validated.sessionKey) != null ||
                    transactionDao.findByIdempotencyKey(validated.sessionKey) != null
                ) {
                    pendingWorkoutDao.updateStatus(validated.sessionKey, PendingWorkoutStatus.COMPLETED, nowMs)
                    return@withTransaction EconomyResult.DuplicateTransaction(validated.sessionKey)
                }

                val requestedPoints = validated.canonicalPoints
                val settings = getOrCreateSettingsLocked(nowMs).toDomain()
                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(completedAtEpochMs, zoneId)
                val dayProgress = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                val exerciseProgress = dailyExerciseProgressDao.getForDayAndExercise(dayKey, exerciseType)
                    ?: DailyExerciseProgressEntity(dayKey = dayKey, exerciseType = exerciseType)

                val outcome = PointEconomyCalculator.calculateAwardWithinCaps(
                    rawPoints = requestedPoints,
                    dailyPointCap = settings.dailyPointCap,
                    totalEarnedToday = dayProgress.earnedPoints,
                    exerciseDailyCap = settings.dailyCapFor(exerciseType),
                    exerciseEarnedToday = exerciseProgress.earnedPoints,
                    exerciseDisplayName = exerciseType.displayName
                )

                val workoutEntity = WorkoutSessionEntity(
                    sessionKey = validated.sessionKey,
                    exerciseType = exerciseType,
                    validReps = validated.validUnits,
                    pointsEarned = outcome.pointsAwarded,
                    durationSeconds = validated.durationSeconds,
                    startedAtEpochMs = startedAtEpochMs,
                    completedAtEpochMs = completedAtEpochMs,
                )
                val insertedId = workoutSessionDao.insert(workoutEntity)
                pendingWorkoutDao.updateStatus(validated.sessionKey, PendingWorkoutStatus.COMPLETED, nowMs)

                if (outcome.pointsAwarded <= 0L) {
                    val capValue = if (outcome.capScope == exerciseType.displayName) {
                        settings.dailyCapFor(exerciseType)
                    } else {
                        settings.dailyPointCap
                    }
                    val earnedValue = if (outcome.capScope == exerciseType.displayName) {
                        exerciseProgress.earnedPoints
                    } else {
                        dayProgress.earnedPoints
                    }
                    return@withTransaction EconomyResult.DailyCapReached(
                        cap = capValue,
                        earnedToday = earnedValue,
                        scope = outcome.capScope ?: "Daily"
                    )
                }

                val expiresAtMs = PointEconomyCalculator.calculateExpiryEpochMs(
                    createdAtMs = completedAtEpochMs,
                    expiryDays = settings.pointExpiryDays,
                    zoneId = zoneId
                )
                pointLotDao.insert(
                    PointLotEntity(
                        sourceKey = sessionKey,
                        exerciseType = exerciseType,
                        originalPoints = outcome.pointsAwarded,
                        remainingPoints = outcome.pointsAwarded,
                        expiredPoints = 0L,
                        createdAtEpochMs = completedAtEpochMs,
                        expiresAtEpochMs = expiresAtMs,
                        status = PointLotStatus.ACTIVE
                    )
                )

                val currentBalance = getOrCreateBalanceLocked(nowMs)
                val updatedPointsTotal = pointLotDao.sumActiveNonExpiredPoints(nowMs).coerceAtLeast(0L)
                val updatedBalance = currentBalance.copy(
                    availablePoints = updatedPointsTotal,
                    updatedAtEpochMs = nowMs,
                )
                balanceDao.upsert(updatedBalance)

                dailyProgressDao.upsert(
                    dayProgress.copy(
                        earnedPoints = dayProgress.earnedPoints + outcome.pointsAwarded,
                        updatedAtEpochMs = nowMs,
                    )
                )

                dailyExerciseProgressDao.upsert(
                    exerciseProgress.copy(
                        earnedPoints = exerciseProgress.earnedPoints + outcome.pointsAwarded,
                        updatedAtEpochMs = nowMs
                    )
                )

                advanceCommitmentDayLocked(dayKey, nowMs)

                val description = if (outcome.capReached && outcome.pointsCapped > 0L) {
                    "${exerciseType.displayName}: $validReps ${exerciseType.unitLabel} (capped from $requestedPoints pts)"
                } else {
                    "${exerciseType.displayName}: $validReps ${exerciseType.unitLabel}"
                }

                transactionDao.insert(
                    PointTransactionEntity(
                        idempotencyKey = sessionKey,
                        type = TransactionType.EARN_WORKOUT,
                        pointsDelta = outcome.pointsAwarded,
                        minutesDelta = 0,
                        description = description,
                        createdAtEpochMs = completedAtEpochMs,
                    )
                )

                EconomyResult.Success(
                    CompletedWorkoutSummary(
                        session = workoutEntity.copy(id = insertedId),
                        updatedBalance = updatedBalance,
                        pointsRequested = outcome.pointsRequested,
                        pointsCapped = outcome.pointsCapped,
                        capReached = outcome.capReached,
                        capScope = outcome.capScope,
                        remainingDailyCapacity = outcome.remainingDailyCapacity,
                        pointsPerMinute = settings.pointsPerMinute
                    )
                )
            }
            refreshDayClockFlows(nowMs, zoneId)
            result
        } catch (t: Throwable) {
            EconomyResult.StorageError("Failed to record ${exerciseType.displayName.lowercase()} workout", t)
        }
    }

    /**
     * Future-ready verified workout credit endpoint enforcing daily caps, lot expiry,
     * and idempotency.
     */
    override suspend fun submitVerifiedWorkoutReward(request: WorkoutRewardRequest): EconomyResult<Long> {
        val nowMs = clock()
        val zoneId = zoneIdProvider()

        return try {
            val result = database.withTransaction {
                val lastTrusted = resetStateDao.getState()?.lastReconciledEpochMs ?: 0L
                val approxDurationSec = ((request.completedAtEpochMs - (request.completedAtEpochMs - 60_000L)) / 1_000L)
                    .toInt()
                    .coerceAtLeast(1)
                val validation = RewardSecurityValidator.validateCompletedWorkout(
                    sessionKey = request.idempotencyKey,
                    exerciseType = request.exerciseType,
                    validUnits = request.verifiedUnits,
                    durationSeconds = maxOf(approxDurationSec, request.verifiedUnits),
                    startedAtEpochMs = request.completedAtEpochMs,
                    completedAtEpochMs = request.completedAtEpochMs,
                    nowEpochMs = nowMs,
                    lastTrustedEpochMs = lastTrusted,
                    claimedPoints = request.pointsEarned,
                )
                if (validation is RewardValidationResult.Rejected) {
                    return@withTransaction EconomyResult.IntegrityViolation(
                        reason = validation.userMessage,
                        code = validation.code,
                        retryable = validation.retryable
                    )
                }
                val validated = (validation as RewardValidationResult.Valid).reward

                reconcileEconomyLocked(nowMs, zoneId)

                if (transactionDao.findByIdempotencyKey(validated.sessionKey) != null) {
                    return@withTransaction EconomyResult.DuplicateTransaction(validated.sessionKey)
                }

                val settings = getOrCreateSettingsLocked(nowMs).toDomain()
                val dayKey = PointEconomyCalculator.dayKeyForEpochMs(request.completedAtEpochMs, zoneId)
                val dayProgress = dailyProgressDao.getDay(dayKey) ?: DailyProgressEntity(dayKey = dayKey)
                val exerciseProgress = dailyExerciseProgressDao.getForDayAndExercise(dayKey, request.exerciseType)
                    ?: DailyExerciseProgressEntity(dayKey = dayKey, exerciseType = request.exerciseType)

                val outcome = PointEconomyCalculator.calculateAwardWithinCaps(
                    rawPoints = validated.canonicalPoints,
                    dailyPointCap = settings.dailyPointCap,
                    totalEarnedToday = dayProgress.earnedPoints,
                    exerciseDailyCap = settings.dailyCapFor(request.exerciseType),
                    exerciseEarnedToday = exerciseProgress.earnedPoints,
                    exerciseDisplayName = request.exerciseType.displayName
                )

                if (outcome.pointsAwarded <= 0L) {
                    val capValue = if (outcome.capScope == request.exerciseType.displayName) {
                        settings.dailyCapFor(request.exerciseType)
                    } else {
                        settings.dailyPointCap
                    }
                    val earnedValue = if (outcome.capScope == request.exerciseType.displayName) {
                        exerciseProgress.earnedPoints
                    } else {
                        dayProgress.earnedPoints
                    }
                    return@withTransaction EconomyResult.DailyCapReached(
                        cap = capValue,
                        earnedToday = earnedValue,
                        scope = outcome.capScope ?: "Daily"
                    )
                }

                val expiresAtMs = PointEconomyCalculator.calculateExpiryEpochMs(
                    createdAtMs = request.completedAtEpochMs,
                    expiryDays = settings.pointExpiryDays,
                    zoneId = zoneId
                )
                pointLotDao.insert(
                    PointLotEntity(
                        sourceKey = request.idempotencyKey,
                        exerciseType = request.exerciseType,
                        originalPoints = outcome.pointsAwarded,
                        remainingPoints = outcome.pointsAwarded,
                        expiredPoints = 0L,
                        createdAtEpochMs = request.completedAtEpochMs,
                        expiresAtEpochMs = expiresAtMs,
                        status = PointLotStatus.ACTIVE
                    )
                )

                val current = getOrCreateBalanceLocked(nowMs)
                val newPoints = pointLotDao.sumActiveNonExpiredPoints(nowMs).coerceAtLeast(0L)
                balanceDao.upsert(
                    current.copy(
                        availablePoints = newPoints,
                        updatedAtEpochMs = nowMs
                    )
                )

                dailyProgressDao.upsert(
                    dayProgress.copy(
                        earnedPoints = dayProgress.earnedPoints + outcome.pointsAwarded,
                        updatedAtEpochMs = nowMs
                    )
                )

                dailyExerciseProgressDao.upsert(
                    exerciseProgress.copy(
                        earnedPoints = exerciseProgress.earnedPoints + outcome.pointsAwarded,
                        updatedAtEpochMs = nowMs
                    )
                )

                advanceCommitmentDayLocked(dayKey, nowMs)

                val description = if (outcome.capReached && outcome.pointsCapped > 0L) {
                    "${request.exerciseType.displayName}: ${request.verifiedUnits} ${request.exerciseType.unitLabel} (capped from ${request.pointsEarned} pts)"
                } else {
                    "${request.exerciseType.displayName}: ${request.verifiedUnits} ${request.exerciseType.unitLabel}"
                }

                transactionDao.insert(
                    PointTransactionEntity(
                        idempotencyKey = request.idempotencyKey,
                        type = TransactionType.EARN_WORKOUT,
                        pointsDelta = outcome.pointsAwarded,
                        minutesDelta = 0,
                        description = description,
                        createdAtEpochMs = request.completedAtEpochMs
                    )
                )

                EconomyResult.Success(newPoints)
            }
            refreshDayClockFlows(nowMs, zoneId)
            result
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

    /**
     * Audits stored `points_balance.availablePoints` against the authoritative sum of
     * active non-expired point lots to detect inconsistent or tampered balances.
     */
    suspend fun auditBalanceIntegrity(): BalanceIntegrityReport {
        val nowMs = clock()
        val zoneId = zoneIdProvider()
        return runCatching {
            database.withTransaction {
                reconcileEconomyLocked(nowMs, zoneId)
                val recorded = getOrCreateBalanceLocked(nowMs).availablePoints
                val ledger = pointLotDao.sumActiveNonExpiredPoints(nowMs).coerceAtLeast(0L)
                RewardSecurityValidator.auditBalance(
                    recordedBalance = recorded,
                    ledgerLotsBalance = ledger,
                    checkedAtEpochMs = nowMs
                )
            }
        }.getOrElse {
            BalanceIntegrityReport(
                isConsistent = false,
                recordedBalance = 0L,
                ledgerBalance = 0L,
                discrepancy = 0L,
                checkedAtEpochMs = nowMs
            )
        }
    }

    fun observeRecoverableWorkout(): Flow<PendingWorkoutEntity?> {
        return pendingWorkoutDao.observeLatestRecoverable()
            .catch { emit(null) }
    }

    suspend fun checkpointPendingWorkout(
        sessionKey: String,
        exerciseType: ExerciseType,
        validReps: Int,
        durationSeconds: Int,
        startedAtEpochMs: Long,
        monotonicActiveDurationMs: Long,
        status: PendingWorkoutStatus = PendingWorkoutStatus.IN_PROGRESS,
    ) {
        if (!RewardSecurityValidator.isValidIdempotencyKey(sessionKey) || startedAtEpochMs <= 0L) {
            return
        }
        val nowMs = clock().coerceAtLeast(startedAtEpochMs)
        runCatching {
            pendingWorkoutDao.upsert(
                PendingWorkoutEntity(
                    sessionKey = sessionKey,
                    exerciseType = exerciseType,
                    validReps = validReps.coerceAtLeast(0),
                    durationSeconds = durationSeconds.coerceAtLeast(0),
                    startedAtEpochMs = startedAtEpochMs,
                    lastUpdatedAtEpochMs = nowMs,
                    monotonicActiveDurationMs = monotonicActiveDurationMs.coerceAtLeast(0L),
                    status = status,
                )
            )
        }
    }

    suspend fun claimRecoverableWorkout(sessionKey: String): EconomyResult<CompletedWorkoutSummary> {
        val pending = runCatching { pendingWorkoutDao.findBySessionKey(sessionKey) }.getOrNull()
            ?: return EconomyResult.InvalidInput("No recoverable workout found for this session.")
        if (pending.status == PendingWorkoutStatus.COMPLETED) {
            return EconomyResult.DuplicateTransaction(sessionKey)
        }
        if (pending.validReps <= 0) {
            dismissRecoverableWorkout(sessionKey)
            return EconomyResult.InvalidInput("Interrupted workout had no verified repetitions to recover.")
        }
        val completedAt = maxOf(pending.lastUpdatedAtEpochMs, pending.startedAtEpochMs)
        val safeDuration = maxOf(
            pending.durationSeconds,
            if (pending.exerciseType == ExerciseType.PLANK) pending.validReps else 0
        )
        return recordCompletedWorkout(
            exerciseType = pending.exerciseType,
            sessionKey = pending.sessionKey,
            validReps = pending.validReps,
            durationSeconds = safeDuration,
            startedAtEpochMs = pending.startedAtEpochMs,
            completedAtEpochMs = completedAt,
            monotonicActiveDurationMs = pending.monotonicActiveDurationMs.takeIf { it > 0L },
            isRecoveredSession = true,
        )
    }

    suspend fun dismissRecoverableWorkout(sessionKey: String) {
        if (sessionKey.isBlank()) return
        val nowMs = clock()
        runCatching {
            pendingWorkoutDao.updateStatus(sessionKey, PendingWorkoutStatus.DISCARDED, nowMs)
        }
    }

    /**
     * Core Phase 5 invariant enforcement executed inside every economy transaction:
     * 1. Seeds singleton tables (`points_balance`, `commitment`, `economy_settings`).
     * 2. Advances daily reset state safely across midnight/timezone changes without deleting history.
     * 3. Expires overdue unlock sessions.
     * 4. Expires overdue point lots and logs a single ledger transaction while keeping balance >= 0.
     */
    private suspend fun reconcileEconomyLocked(nowMs: Long, zoneId: ZoneId): Long {
        val balance = getOrCreateBalanceLocked(nowMs)
        commitmentDao.insertIgnore(CommitmentEntity())
        getOrCreateSettingsLocked(nowMs)

        val currentDayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)
        val resetState = resetStateDao.getState()
        if (resetState == null) {
            resetStateDao.upsert(
                EconomyResetStateEntity(
                    id = 1,
                    lastResetDayKey = currentDayKey,
                    lastResetZoneId = zoneId.id,
                    lastReconciledEpochMs = nowMs
                )
            )
        } else if (PointEconomyCalculator.isLaterCalendarDay(resetState.lastResetDayKey, currentDayKey)) {
            resetStateDao.upsert(
                EconomyResetStateEntity(
                    id = 1,
                    lastResetDayKey = currentDayKey,
                    lastResetZoneId = zoneId.id,
                    lastReconciledEpochMs = maxOf(resetState.lastReconciledEpochMs, nowMs)
                )
            )
        } else if (resetState.lastResetZoneId != zoneId.id || nowMs > resetState.lastReconciledEpochMs) {
            // Preserve lastResetDayKey on clock-backward / timezone-westward shifts to avoid double resets.
            resetStateDao.upsert(
                resetState.copy(
                    lastResetZoneId = zoneId.id,
                    lastReconciledEpochMs = maxOf(resetState.lastReconciledEpochMs, nowMs)
                )
            )
        }

        val today = dailyProgressDao.getDay(currentDayKey)
        if (today == null) {
            dailyProgressDao.upsert(DailyProgressEntity(dayKey = currentDayKey, updatedAtEpochMs = nowMs))
        }

        sessionDao.expireStaleSessions(nowMs, SessionStatus.ACTIVE, SessionStatus.EXPIRED)

        val overdueLots = pointLotDao.getOverdueLots(nowMs)
        if (overdueLots.isEmpty()) {
            return 0L
        }

        var expiredSum = 0L
        val updatedLots = overdueLots.map { lot ->
            expiredSum += lot.remainingPoints
            lot.copy(
                expiredPoints = lot.expiredPoints + lot.remainingPoints,
                remainingPoints = 0L,
                status = PointLotStatus.EXPIRED
            )
        }
        pointLotDao.updateAll(updatedLots)

        val activeRemaining = pointLotDao.sumActiveNonExpiredPoints(nowMs).coerceAtLeast(0L)
        balanceDao.upsert(
            balance.copy(
                availablePoints = activeRemaining,
                updatedAtEpochMs = nowMs
            )
        )

        val todayRow = dailyProgressDao.getDay(currentDayKey) ?: DailyProgressEntity(dayKey = currentDayKey)
        dailyProgressDao.upsert(
            todayRow.copy(
                expiredPoints = todayRow.expiredPoints + expiredSum,
                updatedAtEpochMs = nowMs
            )
        )

        val expiryTxKey = "expire_${nowMs}_${overdueLots.first().id}_${overdueLots.size}_$expiredSum"
        if (transactionDao.findByIdempotencyKey(expiryTxKey) == null) {
            transactionDao.insert(
                PointTransactionEntity(
                    idempotencyKey = expiryTxKey,
                    type = TransactionType.EXPIRE_POINTS,
                    pointsDelta = -expiredSum,
                    minutesDelta = 0,
                    description = "Expired $expiredSum unused pts (${overdueLots.size} batch${if (overdueLots.size == 1) "" else "es"})",
                    createdAtEpochMs = nowMs
                )
            )
        }

        return expiredSum
    }

    private suspend fun consumePointsFifoLocked(pointsToSpend: Long, nowMs: Long): Boolean {
        if (pointsToSpend <= 0L) return true
        val spendableLots = pointLotDao.getSpendableLotsFifo(nowMs)
        val totalAvailable = spendableLots.sumOf { it.remainingPoints }
        if (totalAvailable < pointsToSpend) {
            return false
        }

        var remaining = pointsToSpend
        val modified = mutableListOf<PointLotEntity>()
        for (lot in spendableLots) {
            if (remaining <= 0L) break
            val deducted = minOf(lot.remainingPoints, remaining)
            val newRemaining = lot.remainingPoints - deducted
            val newStatus = if (newRemaining == 0L) PointLotStatus.CONSUMED else PointLotStatus.ACTIVE
            modified.add(lot.copy(remainingPoints = newRemaining, status = newStatus))
            remaining -= deducted
        }
        pointLotDao.updateAll(modified)
        return remaining == 0L
    }

    private suspend fun getOrCreateBalanceLocked(nowMs: Long): PointsBalanceEntity {
        val existing = balanceDao.getBalance()
        if (existing != null) return existing
        val fresh = PointsBalanceEntity(updatedAtEpochMs = nowMs)
        balanceDao.insertIgnore(fresh)
        return balanceDao.getBalance() ?: fresh
    }

    private suspend fun getOrCreateSettingsLocked(nowMs: Long): EconomySettingsEntity {
        val existing = economySettingsDao.getSettings()
        if (existing != null) return existing
        val fresh = EconomySettingsEntity(id = 1, updatedAtEpochMs = nowMs)
        economySettingsDao.insertIgnore(fresh)
        return economySettingsDao.getSettings() ?: fresh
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
