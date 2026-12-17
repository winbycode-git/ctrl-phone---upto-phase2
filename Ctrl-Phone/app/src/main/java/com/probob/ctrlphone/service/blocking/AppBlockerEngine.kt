package com.probob.ctrlphone.service.blocking

import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.model.BlockerDecision
import com.probob.ctrlphone.domain.model.BlockingMethod
import com.probob.ctrlphone.domain.model.GuardHealth
import com.probob.ctrlphone.domain.model.PermissionStatusSnapshot

/**
 * Pure policy engine determining whether a foreground package must be blocked,
 * allowed temporarily under an active UnlockSession, or exempt.
 */
class AppBlockerEngine(
    private val selfPackageName: String
) {
    fun evaluateForegroundPackage(
        packageName: String?,
        preferences: UserPreferences,
        selectedPackages: Set<String>,
        activeSession: UnlockSessionEntity?,
        nowMs: Long
    ): BlockerDecision {
        if (packageName.isNullOrBlank()) return BlockerDecision.Allow
        if (packageName == selfPackageName) return BlockerDecision.Allow
        if (packageName in SYSTEM_EXEMPT_PACKAGES) return BlockerDecision.Allow
        if (!preferences.blockingEnabled) return BlockerDecision.Allow
        if (preferences.isEmergencyPaused(nowMs)) return BlockerDecision.Allow
        if (packageName !in selectedPackages) return BlockerDecision.Allow

        if (activeSession != null &&
            activeSession.packageName == packageName &&
            PointEconomyCalculator.isSessionValidAt(
                startedAtMs = activeSession.startedAtEpochMs,
                expiresAtMs = activeSession.expiresAtEpochMs,
                nowMs = nowMs
            )
        ) {
            return BlockerDecision.AllowUnlocked(
                packageName = packageName,
                expiresAtEpochMs = activeSession.expiresAtEpochMs,
                remainingMs = (activeSession.expiresAtEpochMs - nowMs).coerceAtLeast(0L)
            )
        }

        return BlockerDecision.Block(packageName = packageName)
    }

    fun computeGuardHealth(
        preferences: UserPreferences,
        selectedCount: Int,
        permissions: PermissionStatusSnapshot,
        nowMs: Long
    ): GuardHealth {
        if (!preferences.blockingEnabled) return GuardHealth.DISABLED
        if (preferences.isEmergencyPaused(nowMs)) return GuardHealth.EMERGENCY_PAUSED
        if (selectedCount <= 0) return GuardHealth.NO_APPS_SELECTED

        return when (preferences.preferredBlockingMethod) {
            BlockingMethod.ACCESSIBILITY -> {
                if (permissions.accessibilityEnabled) GuardHealth.READY_ACCESSIBILITY
                else GuardHealth.PERMISSIONS_MISSING
            }
            BlockingMethod.USAGE_STATS -> {
                if (permissions.usageStatsGranted) GuardHealth.READY_USAGE_FALLBACK
                else GuardHealth.PERMISSIONS_MISSING
            }
            BlockingMethod.AUTO -> {
                when {
                    permissions.accessibilityEnabled -> GuardHealth.READY_ACCESSIBILITY
                    permissions.usageStatsGranted -> GuardHealth.READY_USAGE_FALLBACK
                    else -> GuardHealth.PERMISSIONS_MISSING
                }
            }
        }
    }

    fun shouldRunGuardianService(
        preferences: UserPreferences,
        selectedCount: Int,
        permissions: PermissionStatusSnapshot,
        nowMs: Long
    ): Boolean {
        val health = computeGuardHealth(preferences, selectedCount, permissions, nowMs)
        return health == GuardHealth.READY_ACCESSIBILITY || health == GuardHealth.READY_USAGE_FALLBACK
    }

    companion object {
        private val SYSTEM_EXEMPT_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.settings",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller"
        )
    }
}
