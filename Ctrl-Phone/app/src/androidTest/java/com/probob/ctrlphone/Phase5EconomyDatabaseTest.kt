package com.probob.ctrlphone

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.repository.PointEconomyRepository
import com.probob.ctrlphone.domain.economy.EconomyResult
import com.probob.ctrlphone.domain.economy.EconomySettings
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.model.PointLotStatus
import com.probob.ctrlphone.domain.model.TransactionType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class Phase5EconomyDatabaseTest {

    private lateinit var context: Context
    private lateinit var database: ReplockDatabase
    private lateinit var repository: PointEconomyRepository
    private var fakeNowMs: Long = 0L
    private var fakeZone: ZoneId = ZoneId.of("UTC")

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        fakeZone = ZoneId.of("UTC")
        fakeNowMs = ZonedDateTime.of(2026, 6, 10, 12, 0, 0, 0, fakeZone).toInstant().toEpochMilli()

        database = Room.inMemoryDatabaseBuilder(context, ReplockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PointEconomyRepository(
            database = database,
            clock = { fakeNowMs },
            zoneIdProvider = { fakeZone }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun dailyCap_awardsPartialCreditMidwayAndSavesZeroPointWorkoutAfterCap() = runBlocking {
        repository.ensureInitialized()
        val updatedSettings = repository.updateEconomySettings(
            EconomySettings.defaults().copy(dailyPointCap = 100L)
        )
        assertTrue(updatedSettings is EconomyResult.Success)

        // 7 push-ups = 70 pts
        val first = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "cap_push_1",
            validReps = 7,
            durationSeconds = 35,
            startedAtEpochMs = fakeNowMs - 35_000L,
            completedAtEpochMs = fakeNowMs
        )
        assertTrue(first is EconomyResult.Success)
        assertEquals(70L, (first as EconomyResult.Success).value.session.pointsEarned)

        // 5 push-ups = 50 requested, only 30 allowed
        val second = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "cap_push_2",
            validReps = 5,
            durationSeconds = 30,
            startedAtEpochMs = fakeNowMs - 30_000L,
            completedAtEpochMs = fakeNowMs
        )
        assertTrue(second is EconomyResult.Success)
        val secondSummary = (second as EconomyResult.Success).value
        assertEquals(30L, secondSummary.session.pointsEarned)
        assertEquals(20L, secondSummary.pointsCapped)
        assertTrue(secondSummary.capReached)
        assertEquals(0L, secondSummary.remainingDailyCapacity)

        // Further workout returns DailyCapReached but preserves workout history
        val third = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.SQUAT,
            sessionKey = "cap_squat_3",
            validReps = 6,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs
        )
        assertTrue(third is EconomyResult.DailyCapReached)
        assertEquals(100L, repository.getBalanceSnapshot().availablePoints)
        assertEquals(3, repository.observeRecentWorkouts(10).first().size)
    }

    @Test
    fun midnightReset_resetsAllowanceWithoutDeletingHistory() = runBlocking {
        repository.ensureInitialized()
        repository.updateEconomySettings(EconomySettings.defaults().copy(dailyPointCap = 50L))

        val day1 = repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "day1_w1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs
        )
        assertTrue(day1 is EconomyResult.Success)

        // Advance past midnight into next day
        fakeNowMs = ZonedDateTime.of(2026, 6, 11, 0, 5, 0, 0, fakeZone).toInstant().toEpochMilli()
        repository.reconcileNow()

        val summaryDay2 = repository.getDailyEconomySummarySnapshot()
        assertEquals("2026-06-11", summaryDay2.dayKey)
        assertEquals(0L, summaryDay2.earnedToday)
        assertEquals(50L, summaryDay2.remainingDailyCapacity)
        assertEquals(50L, summaryDay2.availablePoints)

        // History from day 1 is preserved
        assertEquals(1, repository.observeRecentWorkouts(10).first().size)
        val day1Row = database.dailyProgressDao().getDay("2026-06-10")
        assertEquals(50L, day1Row?.earnedPoints)
    }

    @Test
    fun expiryAndFifoConsumption_blocksExpiredSpendAndLogsExpirationTransaction() = runBlocking {
        repository.ensureInitialized()
        repository.updateEconomySettings(EconomySettings.defaults().copy(pointExpiryDays = 2, pointsPerMinute = 10L))

        // Day 1: earn 50 pts (expires at start of June 12)
        repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "lot_day1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs
        )

        // Day 2: earn 50 pts (expires at start of June 13)
        fakeNowMs = ZonedDateTime.of(2026, 6, 11, 10, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
        repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "lot_day2",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs
        )

        // Spend 30 pts (3 min) — must deduct from lot_day1 first (FIFO)
        val exchange = repository.exchangePointsForScreenTime(3, "fifo_spend_1")
        assertTrue(exchange is EconomyResult.Success)
        val lot1AfterSpend = database.pointLotDao().findBySourceKey("lot_day1")
        val lot2AfterSpend = database.pointLotDao().findBySourceKey("lot_day2")
        assertEquals(20L, lot1AfterSpend?.remainingPoints)
        assertEquals(50L, lot2AfterSpend?.remainingPoints)

        // Move to June 12 00:01 — lot_day1's remaining 20 pts expire!
        fakeNowMs = ZonedDateTime.of(2026, 6, 12, 0, 1, 0, 0, fakeZone).toInstant().toEpochMilli()
        val expiredCount = repository.reconcileNow()
        assertEquals(20L, expiredCount)
        assertEquals(50L, repository.getBalanceSnapshot().availablePoints)
        assertEquals(PointLotStatus.EXPIRED, database.pointLotDao().findBySourceKey("lot_day1")?.status)

        val txs = repository.observeRecentTransactions(20).first()
        assertTrue(txs.any { it.type == TransactionType.EXPIRE_POINTS && it.pointsDelta == -20L })

        // Move past June 13 00:01 — remaining 50 pts expire too; redemption must be rejected
        fakeNowMs = ZonedDateTime.of(2026, 6, 13, 0, 1, 0, 0, fakeZone).toInstant().toEpochMilli()
        val blockedSpend = repository.exchangePointsForScreenTime(1, "spend_after_expiry")
        assertTrue(blockedSpend is EconomyResult.InsufficientPoints)
        assertEquals(0L, repository.getBalanceSnapshot().availablePoints)
    }

    @Test
    fun timezoneShift_neverDoubleResetsOrExtendsExistingLotExpiry() = runBlocking {
        fakeZone = ZoneId.of("Asia/Tokyo")
        fakeNowMs = ZonedDateTime.of(2026, 6, 10, 23, 0, 0, 0, fakeZone).toInstant().toEpochMilli()
        repository.ensureInitialized()
        repository.updateEconomySettings(EconomySettings.defaults().copy(pointExpiryDays = 2))

        repository.recordCompletedWorkout(
            exerciseType = ExerciseType.PUSH_UP,
            sessionKey = "tz_lot_1",
            validReps = 5,
            durationSeconds = 20,
            startedAtEpochMs = fakeNowMs - 20_000L,
            completedAtEpochMs = fakeNowMs
        )
        val initialLotExpiry = database.pointLotDao().findBySourceKey("tz_lot_1")!!.expiresAtEpochMs

        // Travel westward so local date shifts backward from June 10 to June 10 morning
        fakeZone = ZoneId.of("America/Los_Angeles")
        repository.reconcileNow()
        val afterWestShift = database.economyResetStateDao().getState()
        assertEquals("2026-06-10", afterWestShift?.lastResetDayKey)
        assertEquals("America/Los_Angeles", afterWestShift?.lastResetZoneId)
        assertEquals(initialLotExpiry, database.pointLotDao().findBySourceKey("tz_lot_1")!!.expiresAtEpochMs)
    }

    @Test
    fun concurrentWorkoutsAndExchanges_enforceCapAndPreventNegativeBalance() = runBlocking {
        repository.ensureInitialized()
        repository.updateEconomySettings(EconomySettings.defaults().copy(dailyPointCap = 100L, pointsPerMinute = 10L))

        val earnResults = coroutineScope {
            (1..6).map { index ->
                async {
                    repository.recordCompletedWorkout(
                        exerciseType = ExerciseType.PUSH_UP,
                        sessionKey = "race_earn_$index",
                        validReps = 4, // 40 pts each -> 240 requested across 6 calls
                        durationSeconds = 15,
                        startedAtEpochMs = fakeNowMs - 15_000L,
                        completedAtEpochMs = fakeNowMs
                    )
                }
            }.awaitAll()
        }

        val totalAwarded = earnResults
            .filterIsInstance<EconomyResult.Success<PointEconomyRepository.CompletedWorkoutSummary>>()
            .sumOf { it.value.session.pointsEarned }
        assertEquals(100L, totalAwarded)
        assertEquals(100L, repository.getBalanceSnapshot().availablePoints)

        // Race 4 exchanges of 4 minutes (40 pts each = 160 pts attempted against 100 pts)
        val spendResults = coroutineScope {
            (1..4).map { index ->
                async {
                    repository.exchangePointsForScreenTime(4, "race_spend_$index")
                }
            }.awaitAll()
        }
        val successfulSpends = spendResults.count { it is EconomyResult.Success }
        assertEquals(2, successfulSpends)
        assertEquals(20L, repository.getBalanceSnapshot().availablePoints)
    }

    @Test
    fun appRestartPersistence_andMigration2To3_preserveBalanceAndHistory() = runBlocking {
        val dbName = "phase5_migration_test.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // Create a realistic v2 SQLite database manually
        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `selected_apps` (`packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, `addedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`packageName`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `points_balance` (`id` INTEGER NOT NULL, `availablePoints` INTEGER NOT NULL, `availableScreenTimeMinutes` INTEGER NOT NULL, `totalEarnedScreenTimeMinutes` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `point_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idempotencyKey` TEXT NOT NULL, `type` TEXT NOT NULL, `pointsDelta` INTEGER NOT NULL, `minutesDelta` INTEGER NOT NULL, `targetPackageName` TEXT, `description` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_point_transactions_idempotencyKey` ON `point_transactions` (`idempotencyKey`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `unlock_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionKey` TEXT NOT NULL, `packageName` TEXT NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `expiresAtEpochMs` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, `pointsSpent` INTEGER NOT NULL, `status` TEXT NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_unlock_sessions_sessionKey` ON `unlock_sessions` (`sessionKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_unlock_sessions_packageName_status` ON `unlock_sessions` (`packageName`, `status`)")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `daily_progress` (`dayKey` TEXT NOT NULL, `earnedPoints` INTEGER NOT NULL, `earnedMinutes` INTEGER NOT NULL, `spentPoints` INTEGER NOT NULL, `unlockedSessionsCount` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dayKey`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `commitment` (`id` INTEGER NOT NULL, `startDateEpochMs` INTEGER, `targetDays` INTEGER NOT NULL, `completedDays` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `lastActiveDayKey` TEXT, `status` TEXT NOT NULL, PRIMARY KEY(`id`))")
        legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `validReps` INTEGER NOT NULL, `pointsEarned` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `completedAtEpochMs` INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_sessions_sessionKey` ON `workout_sessions` (`sessionKey`)")
        legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_completedAtEpochMs` ON `workout_sessions` (`completedAtEpochMs`)")

        legacyDb.execSQL("INSERT INTO `points_balance` VALUES (1, 120, 2, 5, $fakeNowMs)")
        legacyDb.execSQL("INSERT INTO `workout_sessions` (`sessionKey`, `exerciseType`, `validReps`, `pointsEarned`, `durationSeconds`, `startedAtEpochMs`, `completedAtEpochMs`) VALUES ('legacy_w1', 'SQUAT', 10, 50, 45, ${fakeNowMs - 45_000L}, $fakeNowMs)")
        legacyDb.version = 2
        legacyDb.close()

        // Open with Room v3 + MIGRATION_2_3
        val migratedDb = Room.databaseBuilder(context, ReplockDatabase::class.java, dbName)
            .addMigrations(ReplockDatabase.MIGRATION_1_2, ReplockDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val migratedRepo = PointEconomyRepository(migratedDb, clock = { fakeNowMs }, zoneIdProvider = { fakeZone })
            migratedRepo.ensureInitialized()
            assertEquals(120L, migratedRepo.getBalanceSnapshot().availablePoints)
            assertEquals(120L, migratedDb.pointLotDao().findBySourceKey("migration_legacy_balance")?.remainingPoints)
            assertEquals(1, migratedRepo.observeRecentWorkouts(10).first().size)
        } finally {
            migratedDb.close()
        }

        // Reopen DB to simulate app restart and confirm settings + balance persisted
        val reopenedDb = Room.databaseBuilder(context, ReplockDatabase::class.java, dbName)
            .addMigrations(ReplockDatabase.MIGRATION_1_2, ReplockDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val reopenedRepo = PointEconomyRepository(reopenedDb, clock = { fakeNowMs }, zoneIdProvider = { fakeZone })
            assertEquals(120L, reopenedRepo.getBalanceSnapshot().availablePoints)
            assertEquals(1, reopenedRepo.observeRecentWorkouts(10).first().size)
        } finally {
            reopenedDb.close()
            dbFile.delete()
        }
    }
}
