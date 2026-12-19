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
import com.probob.ctrlphone.domain.model.CommitmentStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class Phase7CommitmentDatabaseTest {

    private lateinit var context: Context
    private lateinit var database: ReplockDatabase
    private lateinit var repository: PointEconomyRepository
    private var fakeNowMs: Long = 0L
    private var fakeZone: ZoneId = ZoneId.of("UTC")

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        fakeZone = ZoneId.of("UTC")
        fakeNowMs = ZonedDateTime.of(2026, 6, 1, 10, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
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
    fun enrollment_requiresConfirmationAndWorkoutsDoNotAutoEnroll() = runBlocking {
        repository.ensureInitialized()

        val rejected = repository.enrollInCommitment(confirmed = false)
        assertTrue(rejected is EconomyResult.InvalidInput)

        // Earning points before enrolling must NOT auto-start the commitment
        val earn = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "pre_enroll_1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs,
            monotonicActiveDurationMs = 20_000L,
        )
        assertTrue(earn is EconomyResult.Success)
        assertEquals(CommitmentStatus.NOT_STARTED, repository.observeCommitment().first().status)

        val enrolled = repository.enrollInCommitment(confirmed = true)
        assertTrue(enrolled is EconomyResult.Success)
        val state = (enrolled as EconomyResult.Success).value
        assertEquals(CommitmentStatus.ACTIVE, state.status)
        assertEquals(1, state.cycleNumber)
        assertEquals("2026-06-01", state.startDayKey)
        assertEquals("2026-06-30", state.endDayKey)
    }

    @Test
    fun missedDaysCompletionNoAutoRenewAndRenewalHistory_workAtomically() = runBlocking {
        repository.ensureInitialized()
        repository.enrollInCommitment(confirmed = true)

        // Complete Day 1
        repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "c1_day1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs,
            monotonicActiveDurationMs = 20_000L,
        )
        assertEquals(1, repository.observeCommitment().first().completedDays)

        // Jump to Day 4 (missed Days 2 & 3)
        fakeNowMs = ZonedDateTime.of(2026, 6, 4, 12, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
        val synced = repository.syncCommitmentProgress()
        assertEquals(2, synced.missedDays)
        assertEquals(CommitmentStatus.ACTIVE, synced.status)

        // Jump past June 30 -> completes WITHOUT auto-renewal
        fakeNowMs = ZonedDateTime.of(2026, 7, 1, 9, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
        val ended = repository.syncCommitmentProgress()
        assertEquals(CommitmentStatus.COMPLETED, ended.status)
        assertEquals(1, ended.cycleNumber)

        // Explicitly renew for Cycle #2 -> archives Cycle #1 in history
        val renewed = repository.renewCommitment(confirmed = true)
        assertTrue(renewed is EconomyResult.Success)
        assertEquals(2, (renewed as EconomyResult.Success).value.cycleNumber)
        assertEquals(CommitmentStatus.ACTIVE, renewed.value.status)

        val history = repository.observeCommitmentHistory().first()
        assertEquals(1, history.size)
        assertEquals(1, history[0].cycleNumber)
        assertEquals(1, history[0].completedDays)
    }

    @Test
    fun declineRenewalAndEmergencyExit_preservePointsAndHistory() = runBlocking {
        repository.ensureInitialized()
        repository.enrollInCommitment(confirmed = true)
        repository.recordCompletedWorkout(
            exerciseType = ExerciseType.SQUAT,
            sessionKey = "exit_squat_1",
            validReps = 6,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs,
            monotonicActiveDurationMs = 20_000L,
        )

        val exited = repository.emergencyExitCommitment(confirmed = true)
        assertTrue(exited is EconomyResult.Success)
        assertEquals(CommitmentStatus.EXITED, (exited as EconomyResult.Success).value.status)
        assertEquals(30L, repository.getBalanceSnapshot().availablePoints)
        assertEquals(1, repository.observeCommitmentHistory().first().size)

        // Re-enroll, finish, and decline renewal
        repository.enrollInCommitment(confirmed = true)
        fakeNowMs = ZonedDateTime.of(2026, 7, 2, 10, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
        repository.syncCommitmentProgress()
        val declined = repository.declineCommitmentRenewal()
        assertTrue(declined is EconomyResult.Success)
        assertEquals(CommitmentStatus.NOT_STARTED, (declined as EconomyResult.Success).value.status)
        assertNull(declined.value.startDayKey)
        assertEquals(2, repository.observeCommitmentHistory().first().size)
    }

    @Test
    fun migration4To5_preservesExistingActiveCommitmentAndCreatesHistoryTable() = runBlocking {
        val dbName = "phase7_migration_test.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `selected_apps` (`packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, `addedAtEpochMs` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, PRIMARY KEY(`packageName`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `points_balance` (`id` INTEGER NOT NULL, `availablePoints` INTEGER NOT NULL, `availableScreenTimeMinutes` INTEGER NOT NULL, `totalEarnedScreenTimeMinutes` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `point_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idempotencyKey` TEXT NOT NULL, `type` TEXT NOT NULL, `pointsDelta` INTEGER NOT NULL, `minutesDelta` INTEGER NOT NULL, `targetPackageName` TEXT, `description` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_point_transactions_idempotencyKey` ON `point_transactions` (`idempotencyKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_point_transactions_createdAtEpochMs` ON `point_transactions` (`createdAtEpochMs`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `unlock_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionKey` TEXT NOT NULL, `packageName` TEXT NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `expiresAtEpochMs` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, `pointsSpent` INTEGER NOT NULL, `status` TEXT NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_unlock_sessions_sessionKey` ON `unlock_sessions` (`sessionKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_unlock_sessions_packageName_status` ON `unlock_sessions` (`packageName`, `status`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `daily_progress` (`dayKey` TEXT NOT NULL, `earnedPoints` INTEGER NOT NULL, `earnedMinutes` INTEGER NOT NULL, `spentPoints` INTEGER NOT NULL, `expiredPoints` INTEGER NOT NULL, `unlockedSessionsCount` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dayKey`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `commitment_state` (`id` INTEGER NOT NULL, `startDateEpochMs` INTEGER, `targetDays` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `completedDays` INTEGER NOT NULL, `lastActiveDayKey` TEXT, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `validReps` INTEGER NOT NULL, `pointsEarned` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `completedAtEpochMs` INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_sessions_sessionKey` ON `workout_sessions` (`sessionKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_completedAtEpochMs` ON `workout_sessions` (`completedAtEpochMs`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `point_lots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceKey` TEXT NOT NULL, `exerciseType` TEXT, `originalPoints` INTEGER NOT NULL, `remainingPoints` INTEGER NOT NULL, `expiredPoints` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `expiresAtEpochMs` INTEGER NOT NULL, `status` TEXT NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_point_lots_sourceKey` ON `point_lots` (`sourceKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_point_lots_status_expiresAtEpochMs` ON `point_lots` (`status`, `expiresAtEpochMs`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `economy_settings` (`id` INTEGER NOT NULL, `dailyPointCap` INTEGER NOT NULL, `squatDailyCap` INTEGER NOT NULL, `pushUpDailyCap` INTEGER NOT NULL, `plankDailyCap` INTEGER NOT NULL, `jumpingJackDailyCap` INTEGER NOT NULL, `pointsPerMinute` INTEGER NOT NULL, `pointExpiryDays` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `daily_exercise_progress` (`dayKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `earnedPoints` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dayKey`, `exerciseType`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `economy_reset_state` (`id` INTEGER NOT NULL, `lastResetDayKey` TEXT NOT NULL, `lastResetZoneId` TEXT NOT NULL, `lastReconciledEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `pending_workouts` (`sessionKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `validReps` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `lastUpdatedAtEpochMs` INTEGER NOT NULL, `monotonicActiveDurationMs` INTEGER NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`sessionKey`))")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_workouts_status_lastUpdatedAtEpochMs` ON `pending_workouts` (`status`, `lastUpdatedAtEpochMs`)")
        legacyDb.execSQL("INSERT INTO `commitment_state` VALUES (1, $fakeNowMs, 30, 5, 5, '2026-06-05', 'ACTIVE')")
        legacyDb.version = 4
        legacyDb.close()

        val db = Room.databaseBuilder(context, ReplockDatabase::class.java, dbName)
            .addMigrations(
                ReplockDatabase.MIGRATION_1_2,
                ReplockDatabase.MIGRATION_2_3,
                ReplockDatabase.MIGRATION_3_4,
                ReplockDatabase.MIGRATION_4_5,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val migrated = db.commitmentDao().getCommitment()!!
            assertEquals(CommitmentStatus.ACTIVE, migrated.status)
            assertEquals(5, migrated.completedDays)
            assertEquals(1, migrated.cycleNumber)
            assertEquals(0, db.commitmentHistoryDao().observeHistory().first().size)
        } finally {
            db.close()
            dbFile.delete()
        }
    }
}
