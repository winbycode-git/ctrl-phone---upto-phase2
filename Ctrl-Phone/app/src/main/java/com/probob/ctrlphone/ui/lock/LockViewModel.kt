package com.probob.ctrlphone.ui.lock

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class LockUiState(
    val targetPackageName: String = "",
    val targetAppName: String = "",
    val availablePoints: Long = 0L,
    val availableScreenTimeMinutes: Int = 0,
    val unlockCapacityMinutes: Int = 0,
    val pointsPerMinute: Long = EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
    val selectedDurationMinutes: Int = EconomyConfig.UNLOCK_PRESET_MINUTES.first(),
    val isUnlocking: Boolean = false,
    val feedbackMessage: String? = null
) {
    val canUnlockSelectedDuration: Boolean
        get() = targetPackageName.isNotBlank() &&
            unlockCapacityMinutes >= selectedDurationMinutes &&
            !isUnlocking
}

class LockViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val targetPackageFlow = MutableStateFlow("")
    private val targetAppNameFlow = MutableStateFlow("")
    private val selectedMinutesFlow = MutableStateFlow(EconomyConfig.UNLOCK_PRESET_MINUTES.first())
    private val isUnlockingFlow = MutableStateFlow(false)
    private val feedbackFlow = MutableStateFlow<String?>(null)

    private val targetInfoFlow = combine(
        targetPackageFlow,
        targetAppNameFlow,
        selectedMinutesFlow
    ) { pkg, appName, duration ->
        Triple(pkg, appName, duration)
    }

    private val economyFlow = combine(
        container.pointEconomyRepository.observeBalance(),
        container.pointEconomyRepository.observeDailyEconomySummary()
    ) { balance, summary ->
        balance to summary
    }

    val uiState: StateFlow<LockUiState> = combine(
        targetInfoFlow,
        economyFlow,
        isUnlockingFlow,
        feedbackFlow
    ) { targetInfo, (balance, summary), unlocking, feedback ->
        val (pkg, appName, duration) = targetInfo
        val capacity = PointEconomyCalculator.totalUnlockCapacityMinutes(
            availableScreenTimeMinutes = balance.availableScreenTimeMinutes,
            availablePoints = summary.availablePoints,
            pointsPerMinute = summary.pointsPerMinute
        )

        LockUiState(
            targetPackageName = pkg,
            targetAppName = appName.ifBlank { pkg },
            availablePoints = summary.availablePoints,
            availableScreenTimeMinutes = balance.availableScreenTimeMinutes,
            unlockCapacityMinutes = capacity,
            pointsPerMinute = summary.pointsPerMinute,
            selectedDurationMinutes = duration,
            isUnlocking = unlocking,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LockUiState()
    )

    init {
        viewModelScope.launch {
            container.pointEconomyRepository.reconcileNow()
        }
    }

    fun setTargetApp(packageName: String, appName: String) {
        val resolvedName = appName.ifBlank {
            if (packageName.isNotBlank()) container.appSelectionRepository.resolveAppLabel(packageName) else "Restricted App"
        }
        targetPackageFlow.value = packageName
        targetAppNameFlow.value = resolvedName
        feedbackFlow.value = null
        viewModelScope.launch {
            container.pointEconomyRepository.reconcileNow()
        }
    }

    fun selectDuration(minutes: Int) {
        if (minutes in EconomyConfig.MIN_EXCHANGE_MINUTES..EconomyConfig.MAX_SINGLE_UNLOCK_MINUTES) {
            selectedMinutesFlow.value = minutes
            feedbackFlow.value = null
        }
    }

    suspend fun shouldStayLocked(packageName: String): Boolean {
        if (packageName.isBlank()) return true
        val prefs = container.appBlockerRepository.getPreferencesSnapshot()
        val nowMs = System.currentTimeMillis()
        if (!prefs.blockingEnabled || prefs.isEmergencyPaused(nowMs)) return false
        val selected = container.appSelectionRepository.getSelectedPackageNames()
        if (packageName !in selected) return false
        val session = container.pointEconomyRepository.getActiveSessionForPackage(packageName)
        return session == null
    }

    fun unlockWithEarnedBalance(onUnlocked: (String) -> Unit) {
        val current = uiState.value
        if (current.targetPackageName.isBlank() || current.isUnlocking) return

        viewModelScope.launch {
            isUnlockingFlow.value = true
            val idempotencyKey = "unlock_${current.targetPackageName}_${UUID.randomUUID()}"
            val result = container.pointEconomyRepository.unlockAppWithBalance(
                packageName = current.targetPackageName,
                appLabel = current.targetAppName,
                minutes = current.selectedDurationMinutes,
                idempotencyKey = idempotencyKey
            )
            isUnlockingFlow.value = false

            when (result) {
                is EconomyResult.Success -> {
                    BlockingGuardianService.syncFromContainer(getApplication(), container)
                    onUnlocked(current.targetPackageName)
                }
                is EconomyResult.ActiveSessionExists -> {
                    BlockingGuardianService.syncFromContainer(getApplication(), container)
                    onUnlocked(current.targetPackageName)
                }
                is EconomyResult.InsufficientScreenTime -> {
                    feedbackFlow.value = "Need ${result.requiredMinutes}m earned time (${result.availableMinutes}m available). Move first."
                }
                is EconomyResult.InsufficientPoints -> {
                    feedbackFlow.value = "Need ${result.required} points (${result.available} available)."
                }
                is EconomyResult.DailyCapReached -> {
                    feedbackFlow.value = "${result.scope} cap reached (${result.earnedToday}/${result.cap} pts)."
                }
                is EconomyResult.IntegrityViolation -> {
                    feedbackFlow.value = result.reason
                }
                is EconomyResult.DuplicateTransaction -> {
                    feedbackFlow.value = "Unlock request already processed."
                }
                is EconomyResult.InvalidInput -> {
                    feedbackFlow.value = result.reason
                }
                is EconomyResult.StorageError -> {
                    feedbackFlow.value = "Database error while creating unlock session."
                }
            }
        }
    }

    fun activateEmergencyPause(onComplete: () -> Unit) {
        viewModelScope.launch {
            container.appBlockerRepository.activateEmergencyPause(EconomyConfig.EMERGENCY_PAUSE_MINUTES)
            BlockingGuardianService.syncFromContainer(getApplication(), container)
            onComplete()
        }
    }

    fun disableGuard(onComplete: () -> Unit) {
        viewModelScope.launch {
            container.appBlockerRepository.setBlockingEnabled(false)
            BlockingGuardianService.syncFromContainer(getApplication(), container)
            onComplete()
        }
    }
}
