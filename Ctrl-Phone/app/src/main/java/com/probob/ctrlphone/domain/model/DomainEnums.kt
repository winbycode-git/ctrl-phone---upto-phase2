package com.probob.ctrlphone.domain.model

enum class BlockingMethod(val displayName: String, val subtitle: String) {
    AUTO(
        displayName = "Auto (Recommended)",
        subtitle = "Uses Accessibility when active, falls back to Usage Access"
    ),
    ACCESSIBILITY(
        displayName = "Accessibility Guard",
        subtitle = "Event-driven instant detection with zero continuous polling"
    ),
    USAGE_STATS(
        displayName = "Usage Access Fallback",
        subtitle = "Interactive-screen polling fallback when Accessibility is off"
    )
}

enum class TransactionType {
    EARN_WORKOUT,
    EXCHANGE_POINTS_TO_TIME,
    SPEND_UNLOCK,
    EXPIRE_POINTS,
    SYSTEM_ADJUSTMENT
}

enum class PointLotStatus {
    ACTIVE,
    CONSUMED,
    EXPIRED
}

enum class PendingWorkoutStatus {
    IN_PROGRESS,
    PENDING_SUBMIT,
    COMPLETED,
    DISCARDED
}

enum class SessionStatus {
    ACTIVE,
    EXPIRED,
    REVOKED
}

enum class CommitmentStatus(val label: String) {
    NOT_STARTED("Not Started"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    PAUSED("Paused"),
    EXITED("Exited")
}

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val isSelected: Boolean = false
)
