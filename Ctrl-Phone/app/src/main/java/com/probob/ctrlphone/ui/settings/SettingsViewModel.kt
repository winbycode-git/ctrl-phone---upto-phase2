package com.probob.ctrlphone.ui.settings

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.model.BlockingMethod
import com.probob.ctrlphone.domain.model.GuardHealth
import com.probob.ctrlphone.domain.model.PermissionStatusSnapshot
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val selectedAppsCount: Int = 0,
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(false, false, false, true),
    val guardHealth: GuardHealth = GuardHealth.NO_APPS_SELECTED,
    val commitment: CommitmentEntity = CommitmentEntity(),
    val economySettings: EconomySettings = EconomySettings.defaults(),
    val isEmergencyPaused: Boolean = false
)

class SettingsViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val permissionsFlow = MutableStateFlow(container.permissionChecker.getStatusSnapshot())

    val uiState: StateFlow<SettingsUiState> = combine(
        container.appBlockerRepository.preferencesFlow,
        container.appSelectionRepository.observeSelectedApps(),
        permissionsFlow,
        container.pointEconomyRepository.observeCommitment(),
        container.pointEconomyRepository.observeEconomySettings()
    ) { prefs, selectedApps, permissions, commitment, economySettings ->
        val nowMs = System.currentTimeMillis()
        SettingsUiState(
            preferences = prefs,
            selectedAppsCount = selectedApps.size,
            permissions = permissions,
            guardHealth = container.appBlockerEngine.computeGuardHealth(
                preferences = prefs,
                selectedCount = selectedApps.size,
                permissions = permissions,
                nowMs = nowMs
            ),
            commitment = commitment,
            economySettings = economySettings,
            isEmergencyPaused = prefs.isEmergencyPaused(nowMs)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun refreshPermissions() {
        permissionsFlow.value = container.permissionChecker.getStatusSnapshot()
        viewModelScope.launch {
            BlockingGuardianService.syncFromContainer(getApplication(), container)
        }
    }

    fun setBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.appBlockerRepository.setBlockingEnabled(enabled)
            BlockingGuardianService.syncFromContainer(getApplication(), container)
        }
    }

    fun setBlockingMethod(method: BlockingMethod) {
        viewModelScope.launch {
            container.appBlockerRepository.setPreferredBlockingMethod(method)
            BlockingGuardianService.syncFromContainer(getApplication(), container)
        }
    }

    fun activateEmergencyPause() {
        viewModelScope.launch {
            container.appBlockerRepository.activateEmergencyPause(EconomyConfig.EMERGENCY_PAUSE_MINUTES)
            BlockingGuardianService.syncFromContainer(getApplication(), container)
        }
    }

    fun clearEmergencyPause() {
        viewModelScope.launch {
            container.appBlockerRepository.clearEmergencyPause()
            BlockingGuardianService.syncFromContainer(getApplication(), container)
        }
    }

    fun startCommitment() {
        viewModelScope.launch {
            container.pointEconomyRepository.startCommitment()
        }
    }

    fun resetCommitment() {
        viewModelScope.launch {
            container.pointEconomyRepository.resetCommitment()
        }
    }

    fun openAccessibilitySettings(): Intent = container.permissionChecker.createAccessibilitySettingsIntent()
    fun openUsageAccessSettings(): Intent = container.permissionChecker.createUsageAccessSettingsIntent()
    fun openOverlaySettings(): Intent = container.permissionChecker.createOverlaySettingsIntent()
    fun openNotificationSettings(): Intent = container.permissionChecker.createNotificationSettingsIntent()
}
