package com.probob.ctrlphone.data.repository

import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.data.local.prefs.UserPreferencesDataStore
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.model.BlockingMethod
import kotlinx.coroutines.flow.Flow

class AppBlockerRepository(
    private val preferencesDataStore: UserPreferencesDataStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    val preferencesFlow: Flow<UserPreferences> = preferencesDataStore.preferencesFlow

    suspend fun getPreferencesSnapshot(): UserPreferences = preferencesDataStore.getSnapshot()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        preferencesDataStore.setOnboardingCompleted(completed)
    }

    suspend fun setBlockingEnabled(enabled: Boolean) {
        preferencesDataStore.setBlockingEnabled(enabled)
    }

    suspend fun setPreferredBlockingMethod(method: BlockingMethod) {
        preferencesDataStore.setPreferredBlockingMethod(method)
    }

    suspend fun activateEmergencyPause(minutes: Int = EconomyConfig.EMERGENCY_PAUSE_MINUTES) {
        val safeMinutes = minutes.coerceIn(1, 60)
        val pauseUntil = clock() + safeMinutes * 60_000L
        preferencesDataStore.setEmergencyPauseUntil(pauseUntil)
    }

    suspend fun clearEmergencyPause() {
        preferencesDataStore.setEmergencyPauseUntil(null)
    }
}
