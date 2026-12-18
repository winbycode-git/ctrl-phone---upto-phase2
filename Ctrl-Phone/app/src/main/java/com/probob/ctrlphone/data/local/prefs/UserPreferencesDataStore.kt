package com.probob.ctrlphone.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.probob.ctrlphone.domain.model.BlockingMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.replockPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "replock_user_preferences"
)

class UserPreferencesDataStore(context: Context) {

    private val dataStore = context.applicationContext.replockPreferencesDataStore

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PUSH_UP_SETUP_COMPLETED = booleanPreferencesKey("push_up_setup_completed")
        val BLOCKING_ENABLED = booleanPreferencesKey("blocking_enabled")
        val BLOCKING_METHOD = stringPreferencesKey("preferred_blocking_method")
        val EMERGENCY_PAUSE_UNTIL = longPreferencesKey("emergency_pause_until_epoch_ms")
        val LAST_EVALUATED_DAY = stringPreferencesKey("last_evaluated_day_key")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> mapPreferences(prefs) }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setPushUpSetupCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.PUSH_UP_SETUP_COMPLETED] = completed
        }
    }

    suspend fun setBlockingEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BLOCKING_ENABLED] = enabled
            if (!enabled) {
                prefs.remove(Keys.EMERGENCY_PAUSE_UNTIL)
            }
        }
    }

    suspend fun setPreferredBlockingMethod(method: BlockingMethod) {
        dataStore.edit { prefs ->
            prefs[Keys.BLOCKING_METHOD] = method.name
        }
    }

    suspend fun setEmergencyPauseUntil(epochMs: Long?) {
        dataStore.edit { prefs ->
            if (epochMs == null || epochMs <= 0L) {
                prefs.remove(Keys.EMERGENCY_PAUSE_UNTIL)
            } else {
                prefs[Keys.EMERGENCY_PAUSE_UNTIL] = epochMs
            }
        }
    }

    suspend fun setLastEvaluatedDayKey(dayKey: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_EVALUATED_DAY] = dayKey
        }
    }

    private fun mapPreferences(prefs: Preferences): UserPreferences {
        val methodName = prefs[Keys.BLOCKING_METHOD]
        val method = BlockingMethod.entries.firstOrNull { it.name == methodName } ?: BlockingMethod.AUTO
        val pauseUntil = prefs[Keys.EMERGENCY_PAUSE_UNTIL]?.takeIf { it > 0L }
        return UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            pushUpSetupCompleted = prefs[Keys.PUSH_UP_SETUP_COMPLETED] ?: false,
            blockingEnabled = prefs[Keys.BLOCKING_ENABLED] ?: true,
            preferredBlockingMethod = method,
            emergencyPauseUntilEpochMs = pauseUntil,
            lastEvaluatedDayKey = prefs[Keys.LAST_EVALUATED_DAY]
        )
    }
}
