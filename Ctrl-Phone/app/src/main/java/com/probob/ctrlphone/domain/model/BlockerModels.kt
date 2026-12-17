package com.probob.ctrlphone.domain.model

enum class GuardHealth {
    READY_ACCESSIBILITY,
    READY_USAGE_FALLBACK,
    EMERGENCY_PAUSED,
    DISABLED,
    NO_APPS_SELECTED,
    PERMISSIONS_MISSING
}

data class PermissionStatusSnapshot(
    val accessibilityEnabled: Boolean,
    val usageStatsGranted: Boolean,
    val overlayGranted: Boolean,
    val notificationsGranted: Boolean
) {
    val hasAnyDetectionMechanism: Boolean
        get() = accessibilityEnabled || usageStatsGranted

    val canLaunchOverAppsReliably: Boolean
        get() = accessibilityEnabled || overlayGranted
}

sealed interface BlockerDecision {
    data object Allow : BlockerDecision
    data class AllowUnlocked(
        val packageName: String,
        val expiresAtEpochMs: Long,
        val remainingMs: Long
    ) : BlockerDecision

    data class Block(
        val packageName: String,
        val appName: String? = null
    ) : BlockerDecision
}
