package com.probob.ctrlphone.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.PendingWorkoutEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.data.repository.AppBlockerRepository
import com.probob.ctrlphone.data.repository.AppSelectionRepository
import com.probob.ctrlphone.data.repository.PointEconomyRepository
import com.probob.ctrlphone.domain.economy.DailyEconomySummary
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.model.GuardHealth
import com.probob.ctrlphone.domain.model.PermissionStatusSnapshot
import com.probob.ctrlphone.service.blocking.AppBlockerEngine
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import com.probob.ctrlphone.service.blocking.PermissionChecker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.UUID

data class HomeUiState(
    val greeting: String = "GOOD DAY",
    val availablePoints: Long = 0L,
    val pointsEarnedToday: Long = 0L,
    val dailyPointCap: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val remainingDailyCapacity: Long = EconomyConfig.DEFAULT_DAILY_POINT_CAP,
    val expiringSoonPoints: Long = 0L,
    val expiredTodayPoints: Long = 0L,
    val nextExpiryEpochMs: Long? = null,
    val pointsPerMinute: Long = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
    val pointExpiryDays: Int = EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
    val dailyProgressRatio: Float = 0f,
    val availableScreenTimeMinutes: Int = 0,
    val totalEarnedScreenTimeMinutes: Int = 0,
    val unlockBalanceMinutes: Int = 0,
    val selectedApps: List<SelectedAppEntity> = emptyList(),
    val activeSessionsByPackage: Map<String, UnlockSessionEntity> = emptyMap(),
    val commitment: CommitmentEntity = CommitmentEntity(),
    val todayProgress: DailyProgressEntity = DailyProgressEntity(dayKey = PointEconomyCalculator.todayDayKey()),
    val recentTransactions: List<PointTransactionEntity> = emptyList(),
    val guardHealth: GuardHealth = GuardHealth.NO_APPS_SELECTED,
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(false, false, false, true),
    val emergencyPauseRemainingMs: Long = 0L,
    val nowMs: Long = System.currentTimeMillis(),
    val statusBannerMessage: String? = null,
    val recoverableWorkout: PendingWorkoutEntity? = null,
    val balanceIntegrityWarning: String? = null
)

private data class EconomySnapshot(
    val balance: PointsBalanceEntity,
    val today: DailyProgressEntity,
    val summary: DailyEconomySummary,
    val activeSessions: List<UnlockSessionEntity>,
    val commitment: CommitmentEntity,
    val transactions: List<PointTransactionEntity>,
    val recoverableWorkout: PendingWorkoutEntity?
)

private data class CombinedHomeInputs(
    val balance: PointsBalanceEntity,
    val today: DailyProgressEntity,
    val summary: DailyEconomySummary,
    val selectedApps: List<SelectedAppEntity>,
    val activeSessions: List<UnlockSessionEntity>,
    val commitment: CommitmentEntity,
    val transactions: List<PointTransactionEntity>,
    val recoverableWorkout: PendingWorkoutEntity?,
    val preferences: UserPreferences
)

class HomeViewModel(
    application: Application,
    private val pointEconomyRepository: PointEconomyRepository,
    private val appSelectionRepository: AppSelectionRepository,
    private val appBlockerRepository: AppBlockerRepository,
    private val appBlockerEngine: AppBlockerEngine,
    private val permissionChecker: PermissionChecker
) : AndroidViewModel(application) {

    private val permissionSnapshotFlow = MutableStateFlow(permissionChecker.getStatusSnapshot())
    private val tickerNowMs = MutableStateFlow(System.currentTimeMillis())
    private val transientMessage = MutableStateFlow<String?>(null)
    private val balanceIntegrityWarning = MutableStateFlow<String?>(null)
    private var lastObservedDayKey: String = PointEconomyCalculator.todayDayKey()

    private val economyProgressFlow = combine(
        pointEconomyRepository.observeBalance(),
        pointEconomyRepository.observeTodayProgress(),
        pointEconomyRepository.observeDailyEconomySummary(),
        pointEconomyRepository.observeRecoverableWorkout()
    ) { balance, today, summary, recoverable ->
        EconomyProgressBundle(balance, today, summary, recoverable)
    }

    private val economyCombinedFlow = combine(
        economyProgressFlow,
        pointEconomyRepository.observeActiveUnlockSessions(),
        pointEconomyRepository.observeCommitment(),
        pointEconomyRepository.observeRecentTransactions(25)
    ) { bundle, activeSessions, commitment, transactions ->
        EconomySnapshot(
            balance = bundle.balance,
            today = bundle.today,
            summary = bundle.summary,
            activeSessions = activeSessions,
            commitment = commitment,
            transactions = transactions,
            recoverableWorkout = bundle.recoverable
        )
    }

    private val coreCombinedFlow = combine(
        economyCombinedFlow,
        appSelectionRepository.observeSelectedApps(),
        appBlockerRepository.preferencesFlow
    ) { economy, selectedApps, preferences ->
        CombinedHomeInputs(
            balance = economy.balance,
            today = economy.today,
            summary = economy.summary,
            selectedApps = selectedApps,
            activeSessions = economy.activeSessions,
            commitment = economy.commitment,
            transactions = economy.transactions,
            recoverableWorkout = economy.recoverableWorkout,
            preferences = preferences
        )
    }

    private val statusFeedbackFlow = combine(
        transientMessage,
        balanceIntegrityWarning
    ) { banner, integrityWarn -> banner to integrityWarn }

    val uiState: StateFlow<HomeUiState> = combine(
        coreCombinedFlow,
        permissionSnapshotFlow,
        tickerNowMs,
        statusFeedbackFlow
    ) { core, permissions, nowMs, (bannerMsg, integrityWarn) ->
        val validSessions = core.activeSessions.filter {
            PointEconomyCalculator.isSessionValidAt(it.startedAtEpochMs, it.expiresAtEpochMs, nowMs)
        }
        val guardHealth = appBlockerEngine.computeGuardHealth(
            preferences = core.preferences,
            selectedCount = core.selectedApps.size,
            permissions = permissions,
            nowMs = nowMs
        )
        val pauseRemaining = core.preferences.emergencyPauseUntilEpochMs
            ?.let { (it - nowMs).coerceAtLeast(0L) }
            ?: 0L

        val availablePoints = core.summary.availablePoints
        val pointsPerMinute = core.summary.pointsPerMinute

        HomeUiState(
            greeting = timeGreeting(),
            availablePoints = availablePoints,
            pointsEarnedToday = core.summary.earnedToday,
            dailyPointCap = core.summary.dailyPointCap,
            remainingDailyCapacity = core.summary.remainingDailyCapacity,
            expiringSoonPoints = core.summary.expiringSoonPoints,
            expiredTodayPoints = core.summary.expiredTodayPoints,
            nextExpiryEpochMs = core.summary.nextExpiryEpochMs,
            pointsPerMinute = pointsPerMinute,
            pointExpiryDays = core.summary.pointExpiryDays,
            dailyProgressRatio = core.summary.dailyProgressRatio,
            availableScreenTimeMinutes = core.balance.availableScreenTimeMinutes,
            totalEarnedScreenTimeMinutes = core.balance.totalEarnedScreenTimeMinutes,
            unlockBalanceMinutes = PointEconomyCalculator.totalUnlockCapacityMinutes(
                availableScreenTimeMinutes = core.balance.availableScreenTimeMinutes,
                availablePoints = availablePoints,
                pointsPerMinute = pointsPerMinute
            ),
            selectedApps = core.selectedApps,
            activeSessionsByPackage = validSessions.associateBy { it.packageName },
            commitment = core.commitment,
            todayProgress = core.today,
            recentTransactions = core.transactions,
            guardHealth = guardHealth,
            permissions = permissions,
            emergencyPauseRemainingMs = pauseRemaining,
            nowMs = nowMs,
            statusBannerMessage = bannerMsg,
            recoverableWorkout = core.recoverableWorkout,
            balanceIntegrityWarning = integrityWarn
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(greeting = timeGreeting())
    )

    init {
        viewModelScope.launch {
            pointEconomyRepository.ensureInitialized()
            while (true) {
                val now = System.currentTimeMillis()
                tickerNowMs.value = now
                val currentDayKey = PointEconomyCalculator.dayKeyForEpochMs(now)
                val current = uiState.value

                val nextExpiry = current.nextExpiryEpochMs
                val needsReconcile = currentDayKey != lastObservedDayKey ||
                    (nextExpiry != null && nextExpiry <= now)
                if (needsReconcile) {
                    lastObservedDayKey = currentDayKey
                    pointEconomyRepository.reconcileNow()
                }

                if (current.activeSessionsByPackage.isNotEmpty() || current.emergencyPauseRemainingMs > 0L) {
                    if (current.activeSessionsByPackage.values.any { it.expiresAtEpochMs <= now }) {
                        pointEconomyRepository.expireStaleSessions()
                    }
                    delay(1_000L)
                } else {
                    delay(5_000L)
                }
            }
        }
    }

    fun refreshState() {
        permissionSnapshotFlow.value = permissionChecker.getStatusSnapshot()
        val now = System.currentTimeMillis()
        tickerNowMs.value = now
        lastObservedDayKey = PointEconomyCalculator.dayKeyForEpochMs(now)
        viewModelScope.launch {
            val expired = pointEconomyRepository.reconcileNow()
            if (expired > 0L) {
                transientMessage.value = "$expired unused pts expired under your expiry rule."
            }
            val audit = pointEconomyRepository.auditBalanceIntegrity()
            balanceIntegrityWarning.value = if (!audit.isConsistent) {
                "Balance discrepancy detected (${audit.recordedBalance} vs ${audit.ledgerBalance} pts ledger). Check recent transactions."
            } else {
                null
            }
            val prefs = appBlockerRepository.getPreferencesSnapshot()
            val pauseUntil = prefs.emergencyPauseUntilEpochMs
            if (pauseUntil != null && pauseUntil <= System.currentTimeMillis()) {
                appBlockerRepository.clearEmergencyPause()
            }
            val selectedCount = appSelectionRepository.getSelectedPackageNames().size
            val shouldRun = appBlockerEngine.shouldRunGuardianService(
                preferences = appBlockerRepository.getPreferencesSnapshot(),
                selectedCount = selectedCount,
                permissions = permissionSnapshotFlow.value,
                nowMs = System.currentTimeMillis()
            )
            BlockingGuardianService.syncServiceState(getApplication(), shouldRun)
        }
    }

    fun startCommitment() {
        viewModelScope.launch {
            pointEconomyRepository.startCommitment()
        }
    }

    fun resumeGuardFromPause() {
        viewModelScope.launch {
            appBlockerRepository.clearEmergencyPause()
            refreshState()
        }
    }

    fun exchangePointsForMinutes(minutes: Int) {
        val currentRate = uiState.value.pointsPerMinute
        viewModelScope.launch {
            val key = "exchange_${UUID.randomUUID()}"
            when (val result = pointEconomyRepository.exchangePointsForScreenTime(minutes, key)) {
                is EconomyResult.Success -> {
                    transientMessage.value = "Exchanged ${minutes * currentRate} pts for $minutes min"
                }
                is EconomyResult.InsufficientPoints -> {
                    transientMessage.value = "Need ${result.required} pts (${result.available} available)"
                }
                is EconomyResult.InvalidInput -> {
                    transientMessage.value = result.reason
                }
                is EconomyResult.DailyCapReached -> {
                    transientMessage.value = "${result.scope} cap reached (${result.earnedToday}/${result.cap} pts)."
                }
                is EconomyResult.IntegrityViolation -> {
                    transientMessage.value = result.reason
                }
                is EconomyResult.DuplicateTransaction,
                is EconomyResult.ActiveSessionExists,
                is EconomyResult.InsufficientScreenTime,
                is EconomyResult.StorageError -> {
                    transientMessage.value = "Unable to complete exchange right now"
                }
            }
        }
    }

    fun clearStatusMessage() {
        transientMessage.value = null
    }

    fun claimRecoverableWorkout(sessionKey: String) {
        viewModelScope.launch {
            when (val result = pointEconomyRepository.claimRecoverableWorkout(sessionKey)) {
                is EconomyResult.Success -> {
                    val saved = result.value
                    transientMessage.value = if (saved.capReached && saved.pointsCapped > 0L) {
                        "Recovered workout: +${saved.session.pointsEarned} of ${saved.pointsRequested} pts (${saved.capScope ?: "Daily"} cap reached)."
                    } else {
                        "Recovered workout saved! +${saved.session.pointsEarned} pts awarded."
                    }
                }
                is EconomyResult.DailyCapReached -> {
                    transientMessage.value = "Recovered workout saved. ${result.scope} cap reached (${result.earnedToday}/${result.cap} pts)."
                }
                is EconomyResult.DuplicateTransaction -> {
                    transientMessage.value = "That workout was already credited."
                }
                is EconomyResult.IntegrityViolation -> {
                    transientMessage.value = result.reason
                }
                is EconomyResult.InvalidInput -> {
                    transientMessage.value = result.reason
                }
                else -> {
                    transientMessage.value = "Could not recover workout right now. Please try again."
                }
            }
        }
    }

    fun dismissRecoverableWorkout(sessionKey: String) {
        viewModelScope.launch {
            pointEconomyRepository.dismissRecoverableWorkout(sessionKey)
        }
    }

    private data class EconomyProgressBundle(
        val balance: PointsBalanceEntity,
        val today: DailyProgressEntity,
        val summary: DailyEconomySummary,
        val recoverable: PendingWorkoutEntity?
    )

    private fun timeGreeting(): String {
        return when (LocalTime.now().hour) {
            in 5..11 -> "GOOD MORNING"
            in 12..16 -> "GOOD AFTERNOON"
            in 17..21 -> "GOOD EVENING"
            else -> "LATE NIGHT FOCUS"
        }
    }
}
