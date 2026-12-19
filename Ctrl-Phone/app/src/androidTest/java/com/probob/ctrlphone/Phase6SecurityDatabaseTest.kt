package com.probob.ctrlphone

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.repository.PointEconomyRepository
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.exercise.WorkoutRewardRequest
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import com.probob.ctrlphone.domain.security.IntegrityErrorCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class Phase6SecurityDatabaseTest {

    private lateinit var context: Context
    private lateinit var database: ReplockDatabase
    private lateinit var repository: PointEconomyRepository
    private var fakeNowMs: Long = 0L
    private val fakeZone: ZoneId = ZoneId.of("UTC")

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        fakeNowMs = ZonedDateTime.of(2026, 7, 1, 12, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
        database = Room.inMemoryDatabaseBuilder(context, ReplockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PointEconomyRepository(
            database = database,
            clock = { fakeNowMs },
            zoneIdProvider = { fakeZone },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun spoofedRewardAmount_isRejectedWithIntegrityViolation() = runBlocking {
        repository.ensureInitialized()
        val spoofed = repository.submitVerifiedWorkoutReward(
            WorkoutRewardRequest(
                idempotencyKey = "spoof_tx_1",
                exerciseType = ExerciseType.PUSH_UP,
                verifiedUnits = 2,
                pointsEarned = 999L, // Canonical is 20L
                completedAtEpochMs = fakeNowMs,
            )
        )
        assertTrue(spoofed is EconomyResult.IntegrityViolation)
        assertEquals(
            IntegrityErrorCode.REWARD_AMOUNT_MISMATCH,
            (spoofed as EconomyResult.IntegrityViolation).code
        )
        assertEquals(0L, repository.getBalanceSnapshot().availablePoints)
    }

    @Test
    fun clockRollback_blocksRewardsAndExpiredUnlockResurrection() = runBlocking {
        repository.ensureInitialized()
        // Earn 50 pts and unlock an app for 5 min
        val earned = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "legit_push_1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs,
            monotonicActiveDurationMs = 20_000L,
        )
        assertTrue(earned is EconomyResult.Success)
        val unlock = repository.unlockAppWithBalance("com.example.app", "Example", 5, "unlock_legit_1")
        assertTrue(unlock is EconomyResult.Success)

        // Advance time 20 minutes past unlock expiry
        val unlockStart = fakeNowMs
        fakeNowMs += 20 * 60_000L
        repository.reconcileNow()
        assertNull(repository.getActiveSessionForPackage("com.example.app"))

        // Maliciously roll device clock back to 1 minute after unlock started
        fakeNowMs = unlockStart + 60_000L
        assertNull(repository.getActiveSessionForPackage("com.example.app"))

        val rollbackReward = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.SQUAT,
            sessionKey = "rollback_squat_1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs,
            monotonicActiveDurationMs = 20_000L,
        )
        assertTrue(rollbackReward is EconomyResult.IntegrityViolation)
        assertEquals(
            IntegrityErrorCode.CLOCK_ROLLBACK_DETECTED,
            (rollbackReward as EconomyResult.IntegrityViolation).code
        )
    }

    @Test
    fun balanceIntegrityAudit_detectsTamperedPointsBalanceRow() = runBlocking {
        repository.ensureInitialized()
        repository.recordCompletedWorkout(
            exerciseType = ExerciseType.SQUAT,
            sessionKey = "audit_squat_1",
            validReps = 6,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs,
            monotonicActiveDurationMs = 20_000L,
        )
        assertTrue(repository.auditBalanceIntegrity().isConsistent)

        // Simulate external balance tampering
        val current = database.pointsBalanceDao().getBalance()!!
        database.pointsBalanceDao().upsert(current.copy(availablePoints = 5000L))
        val report = repository.auditBalanceIntegrity()
        assertFalse(report.isConsistent)
        assertEquals(5000L, report.recordedBalance)
        assertEquals(30L, report.ledgerBalance)
    }

    @Test
    fun interruptedWorkoutRecovery_claimsOnceAndPreventsDuplicates() = runBlocking {
        repository.ensureInitialized()
        repository.checkpointPendingWorkout(
            sessionKey = "recovered_plank_1",
            exerciseType = ExerciseType.PLANK,
            validReps = 25,
            durationSeconds = 25,
            startedAtEpochMs = fakeNowMs - 25_000L,
            monotonicActiveDurationMs = 25_000L,
            status = PendingWorkoutStatus.IN_PROGRESS,
        )

        val pending = repository.observeRecoverableWorkout().first()
        assertEquals("recovered_plank_1", pending?.sessionKey)

        val claim1 = repository.claimRecoverableWorkout("recovered_plank_1")
        assertTrue(claim1 is EconomyResult.Success)
        assertEquals(25L, (claim1 as EconomyResult.Success).value.session.pointsEarned)

        // Claiming a second time must be rejected as duplicate
        val claim2 = repository.claimRecoverableWorkout("recovered_plank_1")
        assertTrue(claim2 is EconomyResult.DuplicateTransaction)
        assertNull(repository.observeRecoverableWorkout().first())
    }

    @Test
    fun migration3To4_createsPendingWorkoutsAndPreservesExistingData() = runBlocking {
        val dbName = "phase6_migration_test.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `selected_apps` (`packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, `addedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`packageName`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `points_balance` (`id` INTEGER NOT NULL, `availablePoints` INTEGER NOT NULL, `availableScreenTimeMinutes` INTEGER NOT NULL, `totalEarnedScreenTimeMinutes` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `point_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idempotencyKey` TEXT NOT NULL, `type` TEXT NOT NULL, `pointsDelta` INTEGER NOT NULL, `minutesDelta` INTEGER NOT NULL, `targetPackageName` TEXT, `description` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_point_transactions_idempotencyKey` ON `point_transactions` (`idempotencyKey`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `unlock_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionKey` TEXT NOT NULL, `packageName` TEXT NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `expiresAtEpochMs` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, `pointsSpent` INTEGER NOT NULL, `status` TEXT NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_unlock_sessions_sessionKey` ON `unlock_sessions` (`sessionKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_unlock_sessions_packageName_status` ON `unlock_sessions` (`packageName`, `status`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `daily_progress` (`dayKey` TEXT NOT NULL, `earnedPoints` INTEGER NOT NULL, `earnedMinutes` INTEGER NOT NULL, `spentPoints` INTEGER NOT NULL, `expiredPoints` INTEGER NOT NULL DEFAULT 0, `unlockedSessionsCount` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dayKey`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `commitment` (`id` INTEGER NOT NULL, `startDateEpochMs` INTEGER, `targetDays` INTEGER NOT NULL, `completedDays` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `lastActiveDayKey` TEXT, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `validReps` INTEGER NOT NULL, `pointsEarned` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `completedAtEpochMs` INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_sessions_sessionKey` ON `workout_sessions` (`sessionKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_completedAtEpochMs` ON `workout_sessions` (`completedAtEpochMs`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `point_lots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceKey` TEXT NOT NULL, `exerciseType` TEXT, `originalPoints` INTEGER NOT NULL, `remainingPoints` INTEGER NOT NULL, `expiredPoints` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `expiresAtEpochMs` INTEGER NOT NULL, `status` TEXT NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_point_lots_sourceKey` ON `point_lots` (`sourceKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_point_lots_status_expiresAtEpochMs` ON `point_lots` (`status`, `expiresAtEpochMs`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `economy_settings` (`id` INTEGER NOT NULL, `dailyPointCap` INTEGER NOT NULL, `squatDailyCap` INTEGER NOT NULL, `pushUpDailyCap` INTEGER NOT NULL, `plankDailyCap` INTEGER NOT NULL, `jumpingJackDailyCap` INTEGER NOT NULL, `pointsPerMinute` INTEGER NOT NULL, `pointExpiryDays` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `daily_exercise_progress` (`dayKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `earnedPoints` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dayKey`, `exerciseType`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `economy_reset_state` (`id` INTEGER NOT NULL, `lastResetDayKey` TEXT NOT NULL, `lastResetZoneId` TEXT NOT NULL, `lastReconciledEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("INSERT INTO `points_balance` VALUES (1, 90, 0, 0, $fakeNowMs)")
        legacyDb.execSQL("INSERT INTO `point_lots` (`sourceKey`, `exerciseType`, `originalPoints`, `remainingPoints`, `expiredPoints`, `createdAtEpochMs`, `expiresAtEpochMs`, `status`) VALUES ('v3_lot', 'SQUAT', 90, 90, 0, $fakeNowMs, ${fakeNowMs + 86_400_000L}, 'ACTIVE')")
        legacyDb.version = 3
        legacyDb.close()

        val db = Room.databaseBuilder(context, ReplockDatabase::class.java, dbName)
            .addMigrations(
                ReplockDatabase.MIGRATION_1_2,
                ReplockDatabase.MIGRATION_2_3,
                ReplockDatabase.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PointEconomyRepository(db, clock = { fakeNowMs }, zoneIdProvider = { fakeZone })
            repo.ensureInitialized()
            assertEquals(90L, repo.getBalanceSnapshot().availablePoints)
            assertTrue(repo.auditBalanceIntegrity().isConsistent)
            repo.checkpointPendingWorkout(
                sessionKey = "after_mig_1",
                exerciseType = ExerciseType.JUMPING_JACK,
                validReps = 10,
                durationSeconds = 12,
                startedAtEpochMs = fakeNowMs - 12_000L,
                monotonicActiveDurationMs = 12_000L,
            )
            assertEquals("after_mig_1", repo.observeRecoverableWorkout().first()?.sessionKey)
        } finally {
            db.close()
            dbFile.delete()
        }
    }
}
