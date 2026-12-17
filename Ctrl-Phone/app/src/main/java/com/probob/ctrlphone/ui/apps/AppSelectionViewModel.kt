package com.probob.ctrlphone.ui.apps

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.domain.model.InstalledAppInfo
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AppSelectionUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val filteredApps: List<InstalledAppInfo> = emptyList(),
    val totalInstalledCount: Int = 0,
    val selectedCount: Int = 0,
    val showSavedPill: Boolean = false
)

class AppSelectionViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val writeMutex = Mutex()
    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isLoadingFlow = MutableStateFlow(true)
    private val searchQueryFlow = MutableStateFlow("")
    private val savedIndicatorFlow = MutableStateFlow(false)

    val uiState: StateFlow<AppSelectionUiState> = combine(
        installedAppsFlow,
        isLoadingFlow,
        searchQueryFlow,
        savedIndicatorFlow
    ) { apps, loading, query, saved ->
        val normalizedQuery = query.trim().lowercase()
        val filtered = if (normalizedQuery.isEmpty()) {
            apps
        } else {
            apps.filter {
                it.appName.lowercase().contains(normalizedQuery) ||
                    it.packageName.lowercase().contains(normalizedQuery)
            }
        }
        AppSelectionUiState(
            isLoading = loading,
            searchQuery = query,
            filteredApps = filtered,
            totalInstalledCount = apps.size,
            selectedCount = apps.count { it.isSelected },
            showSavedPill = saved
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSelectionUiState()
    )

    init {
        loadApps()
    }

    fun loadApps() {
        viewModelScope.launch {
            isLoadingFlow.value = true
            val loaded = container.appSelectionRepository.loadSelectableInstalledApps()
            installedAppsFlow.value = loaded
            isLoadingFlow.value = false
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleApp(packageName: String) {
        val updated = installedAppsFlow.value.map { app ->
            if (app.packageName == packageName) app.copy(isSelected = !app.isSelected) else app
        }
        installedAppsFlow.value = updated
        persistSelection(updated)
    }

    fun clearAllSelections() {
        val updated = installedAppsFlow.value.map { it.copy(isSelected = false) }
        installedAppsFlow.value = updated
        persistSelection(updated)
    }

    private fun persistSelection(apps: List<InstalledAppInfo>) {
        viewModelScope.launch {
            writeMutex.withLock {
                val selected = apps.filter { it.isSelected }
                container.appSelectionRepository.saveSelection(selected)
                BlockingGuardianService.syncFromContainer(getApplication(), container)
                savedIndicatorFlow.value = true
            }
        }
    }
}
