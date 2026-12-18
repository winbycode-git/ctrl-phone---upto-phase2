package com.probob.ctrlphone.data.local.prefs

import com.probob.ctrlphone.domain.model.BlockingMethod

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val pushUpSetupCompleted: Boolean = false,
    val blockingEnabled: Boolean = true,
    val preferredBlockingMethod: BlockingMethod = BlockingMethod.AUTO,
    val emergencyPauseUntilEpochMs: Long? = null,
    val lastEvaluatedDayKey: String? = null,
) {
    fun isEmergencyPaused(nowMs: Long): Boolean {
        val pauseUntil = emergencyPauseUntilEpochMs ?: return false
        return nowMs in 1 until pauseUntil
    }
}
