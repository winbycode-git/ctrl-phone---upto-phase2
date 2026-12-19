package com.probob.ctrlphone.data.local.prefs

import com.probob.ctrlphone.domain.model.BlockingMethod

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val pushUpSetupCompleted: Boolean = false,
    val blockingEnabled: Boolean = true,
    val preferredBlockingMethod: BlockingMethod = BlockingMethod.AUTO,
    val emergencyPauseUntilEpochMs: Long? = null,
    val lastEvaluatedDayKey: String? = null,
    // Phase 7: Optional commitment reminder preferences (opt-in)
    val commitmentRemindersEnabled: Boolean = false,
    val commitmentDailyReminderEnabled: Boolean = true,
    val commitmentMilestoneReminderEnabled: Boolean = true,
    val commitmentCompletionReminderEnabled: Boolean = true,
    val commitmentRenewalReminderEnabled: Boolean = true,
    val commitmentReminderHour: Int = 20,
    val commitmentReminderMinute: Int = 0,
) {
    fun isEmergencyPaused(nowMs: Long): Boolean {
        val pauseUntil = emergencyPauseUntilEpochMs ?: return false
        return nowMs in 1 until pauseUntil
    }
}
