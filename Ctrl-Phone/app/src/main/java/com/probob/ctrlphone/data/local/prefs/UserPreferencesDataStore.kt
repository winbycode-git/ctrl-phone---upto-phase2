package com.probob.ctrlphone.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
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

        val COMMITMENT_REMINDERS_ENABLED = booleanPreferencesKey("commitment_reminders_enabled")
        val COMMITMENT_DAILY_REMINDER = booleanPreferencesKey("commitment_daily_reminder")
        val COMMITMENT_MILESTONE_REMINDER = booleanPreferencesKey("commitment_milestone_reminder")
        val COMMITMENT_COMPLETION_REMINDER = booleanPreferencesKey("commitment_completion_reminder")
        val COMMITMENT_RENEWAL_REMINDER = booleanPreferencesKey("commitment_renewal_reminder")
        val COMMITMENT_REMINDER_HOUR = intPreferencesKey("commitment_reminder_hour")
        val COMMITMENT_REMINDER_MINUTE = intPreferencesKey("commitment_reminder_minute")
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

    suspend fun setCommitmentRemindersEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.COMMITMENT_REMINDERS_ENABLED] = enabled }
    }

    suspend fun setCommitmentDailyReminderEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.COMMITMENT_DAILY_REMINDER] = enabled }
    }

    suspend fun setCommitmentMilestoneReminderEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.COMMITMENT_MILESTONE_REMINDER] = enabled }
    }

    suspend fun setCommitmentCompletionReminderEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.COMMITMENT_COMPLETION_REMINDER] = enabled }
    }

    suspend fun setCommitmentRenewalReminderEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.COMMITMENT_RENEWAL_REMINDER] = enabled }
    }

    suspend fun setCommitmentReminderTime(hour: Int, minute: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.COMMITMENT_REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.COMMITMENT_REMINDER_MINUTE] = minute.coerceIn(0, 59)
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
            lastEvaluatedDayKey = prefs[Keys.LAST_EVALUATED_DAY],
            commitmentRemindersEnabled = prefs[Keys.COMMITMENT_REMINDERS_ENABLED] ?: false,
            commitmentDailyReminderEnabled = prefs[Keys.COMMITMENT_DAILY_REMINDER] ?: true,
            commitmentMilestoneReminderEnabled = prefs[Keys.COMMITMENT_MILESTONE_REMINDER] ?: true,
            commitmentCompletionReminderEnabled = prefs[Keys.COMMITMENT_COMPLETION_REMINDER] ?: true,
            commitmentRenewalReminderEnabled = prefs[Keys.COMMITMENT_RENEWAL_REMINDER] ?: true,
            commitmentReminderHour = (prefs[Keys.COMMITMENT_REMINDER_HOUR] ?: 20).coerceIn(0, 23),
            commitmentReminderMinute = (prefs[Keys.COMMITMENT_REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
        )
    }
}
