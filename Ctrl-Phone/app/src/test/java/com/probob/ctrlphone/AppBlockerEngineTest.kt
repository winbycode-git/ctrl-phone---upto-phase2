package com.probob.ctrlphone

import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.prefs.UserPreferences
import com.probob.ctrlphone.domain.model.BlockerDecision
import com.probob.ctrlphone.domain.model.BlockingMethod
import com.probob.ctrlphone.domain.model.GuardHealth
import com.probob.ctrlphone.domain.model.PermissionStatusSnapshot
import com.probob.ctrlphone.domain.model.SessionStatus
import com.probob.ctrlphone.service.blocking.AppBlockerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBlockerEngineTest {

    private val selfPkg = "com.probob.ctrlphone"
    private val targetPkg = "com.instagram.android"
    private val engine = AppBlockerEngine(selfPackageName = selfPkg)
    private val now = 1_700_000_000_000L

    @Test
    fun selfPackage_isNeverBlocked() {
        val decision = engine.evaluateForegroundPackage(
            packageName = selfPkg,
            preferences = UserPreferences(blockingEnabled = true),
            selectedPackages = setOf(selfPkg, targetPkg),
            activeSession = null,
            nowMs = now
        )
        assertEquals(BlockerDecision.Allow, decision)
    }

    @Test
    fun selectedAppWithoutSession_isBlocked() {
        val decision = engine.evaluateForegroundPackage(
            packageName = targetPkg,
            preferences = UserPreferences(blockingEnabled = true),
            selectedPackages = setOf(targetPkg),
            activeSession = null,
            nowMs = now
        )
        assertEquals(BlockerDecision.Block(targetPkg), decision)
    }

    @Test
    fun selectedAppWithValidUnlockSession_isAllowedWithRemainingTime() {
        val session = UnlockSessionEntity(
            id = 1L,
            sessionKey = "unlock_1",
            packageName = targetPkg,
            startedAtEpochMs = now - 60_000L,
            expiresAtEpochMs = now + 240_000L,
            durationMinutes = 5,
            pointsSpent = 50L,
            status = SessionStatus.ACTIVE
        )

        val decision = engine.evaluateForegroundPackage(
            packageName = targetPkg,
            preferences = UserPreferences(blockingEnabled = true),
            selectedPackages = setOf(targetPkg),
            activeSession = session,
            nowMs = now
        )

        assertTrue(decision is BlockerDecision.AllowUnlocked)
        val unlocked = decision as BlockerDecision.AllowUnlocked
        assertEquals(240_000L, unlocked.remainingMs)
    }

    @Test
    fun selectedAppWithExpiredUnlockSession_automaticallyRelocks() {
        val expiredSession = UnlockSessionEntity(
            id = 1L,
            sessionKey = "unlock_expired",
            packageName = targetPkg,
            startedAtEpochMs = now - 300_000L,
            expiresAtEpochMs = now - 1L,
            durationMinutes = 5,
            pointsSpent = 50L,
            status = SessionStatus.ACTIVE
        )

        val decision = engine.evaluateForegroundPackage(
            packageName = targetPkg,
            preferences = UserPreferences(blockingEnabled = true),
            selectedPackages = setOf(targetPkg),
            activeSession = expiredSession,
            nowMs = now
        )

        assertEquals(BlockerDecision.Block(targetPkg), decision)
    }

    @Test
    fun emergencyPause_temporarilyAllowsSelectedApps_thenResumes() {
        val pausedPrefs = UserPreferences(
            blockingEnabled = true,
            emergencyPauseUntilEpochMs = now + 60_000L
        )
        assertEquals(
            BlockerDecision.Allow,
            engine.evaluateForegroundPackage(targetPkg, pausedPrefs, setOf(targetPkg), null, now)
        )

        assertEquals(
            BlockerDecision.Block(targetPkg),
            engine.evaluateForegroundPackage(targetPkg, pausedPrefs, setOf(targetPkg), null, now + 60_001L)
        )
    }

    @Test
    fun computeGuardHealth_handlesFallbackAndMissingPermissions() {
        val autoPrefs = UserPreferences(
            blockingEnabled = true,
            preferredBlockingMethod = BlockingMethod.AUTO
        )

        assertEquals(
            GuardHealth.READY_ACCESSIBILITY,
            engine.computeGuardHealth(
                autoPrefs,
                selectedCount = 2,
                permissions = PermissionStatusSnapshot(
                    accessibilityEnabled = true,
                    usageStatsGranted = false,
                    overlayGranted = false,
                    notificationsGranted = true
                ),
                nowMs = now
            )
        )

        assertEquals(
            GuardHealth.READY_USAGE_FALLBACK,
            engine.computeGuardHealth(
                autoPrefs,
                selectedCount = 2,
                permissions = PermissionStatusSnapshot(
                    accessibilityEnabled = false,
                    usageStatsGranted = true,
                    overlayGranted = false,
                    notificationsGranted = true
                ),
                nowMs = now
            )
        )

        assertEquals(
            GuardHealth.PERMISSIONS_MISSING,
            engine.computeGuardHealth(
                autoPrefs,
                selectedCount = 2,
                permissions = PermissionStatusSnapshot(
                    accessibilityEnabled = false,
                    usageStatsGranted = false,
                    overlayGranted = false,
                    notificationsGranted = true
                ),
                nowMs = now
            )
        )

        assertFalse(
            engine.shouldRunGuardianService(
                autoPrefs,
                selectedCount = 2,
                permissions = PermissionStatusSnapshot(false, false, false, true),
                nowMs = now
            )
        )
    }
}
