package com.probob.ctrlphone.ui.commitment

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.data.local.db.entity.CommitmentHistoryEntity
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.domain.commitment.CommitmentCalculator
import com.probob.ctrlphone.domain.commitment.CommitmentSnapshot
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import com.probob.ctrlphone.service.commitment.CommitmentNotificationManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CommitmentUiState(
    val snapshot: CommitmentSnapshot = CommitmentSnapshot(),
    val history: List<CommitmentHistoryEntity> = emptyList(),
    val selectedApps: List<SelectedAppEntity> = emptyList(),
    val economySettings: EconomySettings = EconomySettings.defaults(),
    val preferences: UserPreferences = UserPreferences(),
    val hasNotificationPermission: Boolean = true,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
)

class CommitmentViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {

    private val feedbackFlow = MutableStateFlow<Pair<String?, Boolean>>(null to false)
    private val notifPermFlow = MutableStateFlow(
        CommitmentNotificationManager.hasNotificationPermission(application)
    )

    private val coreDataFlow = combine(
        container.pointEconomyRepository.observeCommitment(),
        container.pointEconomyRepository.observeRecentDays(45),
        container.pointEconomyRepository.observeCommitmentHistory(20),
        container.appSelectionRepository.observeSelectedApps(),
    ) { commitment, recentDays, history, selectedApps ->
        CoreCommitmentData(commitment, recentDays, history, selectedApps)
    }

    private val configFlow = combine(
        container.pointEconomyRepository.observeEconomySettings(),
        container.appBlockerRepository.preferencesFlow,
        notifPermFlow,
        feedbackFlow,
    ) { settings, prefs, hasNotifPerm, feedback ->
        ConfigBundle(settings, prefs, hasNotifPerm, feedback)
    }

    val uiState: StateFlow<CommitmentUiState> = combine(
        coreDataFlow,
        configFlow,
    ) { core, config ->
        val todayKey = PointEconomyCalculator.todayDayKey()
        val earnedByDay = core.recentDays.associateBy({ it.dayKey }, { it.earnedPoints })
        val snapshot = CommitmentCalculator.buildSnapshot(
            status = core.commitment.status,
            cycleNumber = core.commitment.cycleNumber,
            startDateEpochMs = core.commitment.startDateEpochMs,
            endDateEpochMs = core.commitment.endDateEpochMs,
            startDayKey = core.commitment.startDayKey,
            endDayKey = core.commitment.endDayKey,
            zoneId = core.commitment.zoneId,
            targetDays = core.commitment.targetDays,
            completedDays = core.commitment.completedDays,
            todayDayKey = todayKey,
            earnedPointsByDay = earnedByDay,
            lastActiveDayKey = core.commitment.lastActiveDayKey,
        )
        CommitmentUiState(
            snapshot = snapshot,
            history = core.history,
            selectedApps = core.selectedApps,
            economySettings = config.settings,
            preferences = config.prefs,
            hasNotificationPermission = config.hasNotifPerm,
            statusMessage = config.feedback.first,
            statusIsError = config.feedback.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CommitmentUiState(
            hasNotificationPermission = CommitmentNotificationManager.hasNotificationPermission(application)
        ),
    )

    init {
        refresh()
    }

    fun refresh() {
        notifPermFlow.value = CommitmentNotificationManager.hasNotificationPermission(getApplication())
        viewModelScope.launch {
            val synced = container.pointEconomyRepository.syncCommitmentProgress()
            val prefs = container.preferencesDataStore.getSnapshot()
            if (prefs.commitmentRemindersEnabled) {
                CommitmentNotificationManager.scheduleOrCancelDailyReminder(getApplication(), prefs)
                when (synced.status) {
                    CommitmentStatus.ACTIVE -> {
                        val milestone = CommitmentCalculator.nextUnnotifiedMilestone(
                            synced.completedDays,
                            synced.lastMilestoneNotified,
                        )
                        if (milestone != null && prefs.commitmentMilestoneReminderEnabled) {
                            CommitmentNotificationManager.showMilestoneNotification(
                                getApplication(),
                                milestone,
                                synced.targetDays,
                            )
                            container.pointEconomyRepository.markMilestoneNotified(milestone)
                        }
                    }
                    CommitmentStatus.COMPLETED -> {
                        if (prefs.commitmentCompletionReminderEnabled &&
                            synced.lastCompletionNotifiedCycle < synced.cycleNumber
                        ) {
                            CommitmentNotificationManager.showCompletionNotification(
                                getApplication(),
                                synced.completedDays,
                                synced.targetDays,
                            )
                            container.pointEconomyRepository.markCompletionNotified(synced.cycleNumber)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun enrollInCommitment(confirmed: Boolean, onEnrolled: () -> Unit = {}) {
        viewModelScope.launch {
            when (val result = container.pointEconomyRepository.enrollInCommitment(confirmed)) {
                is EconomyResult.Success -> {
                    val prefs = container.preferencesDataStore.getSnapshot()
                    CommitmentNotificationManager.scheduleOrCancelDailyReminder(getApplication(), prefs)
                    feedbackFlow.value = "30-day commitment started! Day 1 begins today." to false
                    onEnrolled()
                }
                is EconomyResult.InvalidInput -> {
                    feedbackFlow.value = result.reason to true
                }
                else -> {
                    feedbackFlow.value = "Could not start commitment. Please try again." to true
                }
            }
        }
    }

    fun renewCommitment(confirmed: Boolean) {
        viewModelScope.launch {
            when (val result = container.pointEconomyRepository.renewCommitment(confirmed)) {
                is EconomyResult.Success -> {
                    val prefs = container.preferencesDataStore.getSnapshot()
                    CommitmentNotificationManager.scheduleOrCancelDailyReminder(getApplication(), prefs)
                    feedbackFlow.value = "Renewed for a fresh 30-day cycle (#${result.value.cycleNumber})." to false
                }
                is EconomyResult.InvalidInput -> {
                    feedbackFlow.value = result.reason to true
                }
                else -> {
                    feedbackFlow.value = "Could not renew commitment right now." to true
                }
            }
        }
    }

    fun declineRenewal() {
        viewModelScope.launch {
            when (container.pointEconomyRepository.declineCommitmentRenewal()) {
                is EconomyResult.Success -> {
                    feedbackFlow.value = "Cycle completed without renewal. You can start again anytime." to false
                }
                else -> {
                    feedbackFlow.value = "Could not update renewal choice." to true
                }
            }
        }
    }

    fun emergencyExit(confirmed: Boolean, disableAppGuard: Boolean) {
        viewModelScope.launch {
            when (val result = container.pointEconomyRepository.emergencyExitCommitment(confirmed)) {
                is EconomyResult.Success -> {
                    if (disableAppGuard) {
                        container.appBlockerRepository.setBlockingEnabled(false)
                        BlockingGuardianService.syncFromContainer(getApplication(), container)
                    }
                    feedbackFlow.value = if (disableAppGuard) {
                        "Exited 30-day commitment and paused App Guard. Earned points remain intact."
                    } else {
                        "Exited 30-day commitment. Earned points and workout history remain intact."
                    } to false
                }
                is EconomyResult.InvalidInput -> {
                    feedbackFlow.value = result.reason to true
                }
                else -> {
                    feedbackFlow.value = "Could not exit commitment right now." to true
                }
            }
        }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesDataStore.setCommitmentRemindersEnabled(enabled)
            val updated = container.preferencesDataStore.getSnapshot()
            CommitmentNotificationManager.scheduleOrCancelDailyReminder(getApplication(), updated)
        }
    }

    fun setDailyReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesDataStore.setCommitmentDailyReminderEnabled(enabled)
        }
    }

    fun setMilestoneReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesDataStore.setCommitmentMilestoneReminderEnabled(enabled)
        }
    }

    fun setCompletionReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesDataStore.setCommitmentCompletionReminderEnabled(enabled)
        }
    }

    fun setRenewalReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesDataStore.setCommitmentRenewalReminderEnabled(enabled)
        }
    }

    fun setReminderHour(hour: Int) {
        viewModelScope.launch {
            container.preferencesDataStore.setCommitmentReminderTime(hour, 0)
            val updated = container.preferencesDataStore.getSnapshot()
            CommitmentNotificationManager.scheduleOrCancelDailyReminder(getApplication(), updated)
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        notifPermFlow.value = granted
        if (granted) {
            setRemindersEnabled(true)
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null to false
    }

    private data class CoreCommitmentData(
        val commitment: com.probob.ctrlphone.data.local.db.entity.CommitmentEntity,
        val recentDays: List<com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity>,
        val history: List<CommitmentHistoryEntity>,
        val selectedApps: List<SelectedAppEntity>,
    )

    private data class ConfigBundle(
        val settings: EconomySettings,
        val prefs: UserPreferences,
        val hasNotifPerm: Boolean,
        val feedback: Pair<String?, Boolean>,
    )
}
