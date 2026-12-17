package com.probob.ctrlphone.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.data.repository.AppBlockerRepository
import com.probob.ctrlphone.data.repository.AppSelectionRepository
import com.probob.ctrlphone.data.repository.PointEconomyRepository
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
    val statusBannerMessage: String? = null
)

private data class EconomySnapshot(
    val balance: PointsBalanceEntity,
    val today: DailyProgressEntity,
    val activeSessions: List<UnlockSessionEntity>,
    val commitment: CommitmentEntity,
    val transactions: List<PointTransactionEntity>
)

private data class CombinedHomeInputs(
    val balance: PointsBalanceEntity,
    val today: DailyProgressEntity,
    val selectedApps: List<SelectedAppEntity>,
    val activeSessions: List<UnlockSessionEntity>,
    val commitment: CommitmentEntity,
    val transactions: List<PointTransactionEntity>,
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

    private val economyCombinedFlow = combine(
        pointEconomyRepository.observeBalance(),
        pointEconomyRepository.observeTodayProgress(),
        pointEconomyRepository.observeActiveUnlockSessions(),
        pointEconomyRepository.observeCommitment(),
        pointEconomyRepository.observeRecentTransactions(25)
    ) { balance, today, activeSessions, commitment, transactions ->
        EconomySnapshot(
            balance = balance,
            today = today,
            activeSessions = activeSessions,
            commitment = commitment,
            transactions = transactions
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
            selectedApps = selectedApps,
            activeSessions = economy.activeSessions,
            commitment = economy.commitment,
            transactions = economy.transactions,
            preferences = preferences
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        coreCombinedFlow,
        permissionSnapshotFlow,
        tickerNowMs,
        transientMessage
    ) { core, permissions, nowMs, bannerMsg ->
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

        HomeUiState(
            greeting = timeGreeting(),
            availablePoints = core.balance.availablePoints,
            pointsEarnedToday = core.today.earnedPoints,
            dailyProgressRatio = PointEconomyCalculator.calculateDailyProgress(core.today.earnedPoints),
            availableScreenTimeMinutes = core.balance.availableScreenTimeMinutes,
            totalEarnedScreenTimeMinutes = core.balance.totalEarnedScreenTimeMinutes,
            unlockBalanceMinutes = PointEconomyCalculator.totalUnlockCapacityMinutes(
                availableScreenTimeMinutes = core.balance.availableScreenTimeMinutes,
                availablePoints = core.balance.availablePoints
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
            statusBannerMessage = bannerMsg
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
                val current = uiState.value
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
        tickerNowMs.value = System.currentTimeMillis()
        viewModelScope.launch {
            pointEconomyRepository.expireStaleSessions()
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
        viewModelScope.launch {
            val key = "exchange_${UUID.randomUUID()}"
            when (val result = pointEconomyRepository.exchangePointsForScreenTime(minutes, key)) {
                is EconomyResult.Success -> {
                    transientMessage.value = "Exchanged ${minutes * EconomyConfig.POINTS_PER_MINUTE} pts for $minutes min"
                }
                is EconomyResult.InsufficientPoints -> {
                    transientMessage.value = "Need ${result.required} pts (${result.available} available)"
                }
                is EconomyResult.InvalidInput -> {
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

    private fun timeGreeting(): String {
        return when (LocalTime.now().hour) {
            in 5..11 -> "GOOD MORNING"
            in 12..16 -> "GOOD AFTERNOON"
            in 17..21 -> "GOOD EVENING"
            else -> "LATE NIGHT FOCUS"
        }
    }
}
