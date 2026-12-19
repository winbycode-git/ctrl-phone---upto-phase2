package com.probob.ctrlphone.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.probob.ctrlphone.data.local.db.dao.CommitmentDao
import com.probob.ctrlphone.data.local.db.dao.CommitmentHistoryDao
import com.probob.ctrlphone.data.local.db.dao.DailyExerciseProgressDao
import com.probob.ctrlphone.data.local.db.dao.DailyProgressDao
import com.probob.ctrlphone.data.local.db.dao.EconomyResetStateDao
import com.probob.ctrlphone.data.local.db.dao.EconomySettingsDao
import com.probob.ctrlphone.data.local.db.dao.PendingWorkoutDao
import com.probob.ctrlphone.data.local.db.dao.PointLotDao
import com.probob.ctrlphone.data.local.db.dao.PointTransactionDao
import com.probob.ctrlphone.data.local.db.dao.PointsBalanceDao
import com.probob.ctrlphone.data.local.db.dao.SelectedAppDao
import com.probob.ctrlphone.data.local.db.dao.UnlockSessionDao
import com.probob.ctrlphone.data.local.db.dao.WorkoutSessionDao
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.db.entity.CommitmentHistoryEntity
import com.probob.ctrlphone.data.local.db.entity.DailyExerciseProgressEntity
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.EconomyResetStateEntity
import com.probob.ctrlphone.data.local.db.entity.EconomySettingsEntity
import com.probob.ctrlphone.data.local.db.entity.PendingWorkoutEntity
import com.probob.ctrlphone.data.local.db.entity.PointLotEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.commitment.CommitmentCalculator
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.model.PointLotStatus
import java.time.ZoneId

@Database(
    entities = [
        SelectedAppEntity::class,
        PointsBalanceEntity::class,
        PointTransactionEntity::class,
        UnlockSessionEntity::class,
        DailyProgressEntity::class,
        CommitmentEntity::class,
        WorkoutSessionEntity::class,
        PointLotEntity::class,
        EconomySettingsEntity::class,
        DailyExerciseProgressEntity::class,
        EconomyResetStateEntity::class,
        PendingWorkoutEntity::class,
        CommitmentHistoryEntity::class,
    ],
    version = 5,
    exportSchema = false
)
@TypeConverters(ReplockConverters::class)
abstract class ReplockDatabase : RoomDatabase() {

    abstract fun selectedAppDao(): SelectedAppDao
    abstract fun pointsBalanceDao(): PointsBalanceDao
    abstract fun pointTransactionDao(): PointTransactionDao
    abstract fun unlockSessionDao(): UnlockSessionDao
    abstract fun dailyProgressDao(): DailyProgressDao
    abstract fun commitmentDao(): CommitmentDao
    abstract fun commitmentHistoryDao(): CommitmentHistoryDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun pointLotDao(): PointLotDao
    abstract fun economySettingsDao(): EconomySettingsDao
    abstract fun dailyExerciseProgressDao(): DailyExerciseProgressDao
    abstract fun economyResetStateDao(): EconomyResetStateDao
    abstract fun pendingWorkoutDao(): PendingWorkoutDao

    companion object {
        private const val DATABASE_NAME = "replock.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionKey` TEXT NOT NULL,
                        `exerciseType` TEXT NOT NULL,
                        `validReps` INTEGER NOT NULL,
                        `pointsEarned` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `completedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_sessions_sessionKey` ON `workout_sessions` (`sessionKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workout_sessions_completedAtEpochMs` ON `workout_sessions` (`completedAtEpochMs`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `daily_progress` ADD COLUMN `expiredPoints` INTEGER NOT NULL DEFAULT 0"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `point_lots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceKey` TEXT NOT NULL,
                        `exerciseType` TEXT,
                        `originalPoints` INTEGER NOT NULL,
                        `remainingPoints` INTEGER NOT NULL,
                        `expiredPoints` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `expiresAtEpochMs` INTEGER NOT NULL,
                        `status` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_point_lots_sourceKey` ON `point_lots` (`sourceKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_point_lots_status_expiresAtEpochMs` ON `point_lots` (`status`, `expiresAtEpochMs`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `economy_settings` (
                        `id` INTEGER NOT NULL,
                        `dailyPointCap` INTEGER NOT NULL,
                        `squatDailyCap` INTEGER NOT NULL,
                        `pushUpDailyCap` INTEGER NOT NULL,
                        `plankDailyCap` INTEGER NOT NULL,
                        `jumpingJackDailyCap` INTEGER NOT NULL,
                        `pointsPerMinute` INTEGER NOT NULL,
                        `pointExpiryDays` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_exercise_progress` (
                        `dayKey` TEXT NOT NULL,
                        `exerciseType` TEXT NOT NULL,
                        `earnedPoints` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`dayKey`, `exerciseType`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `economy_reset_state` (
                        `id` INTEGER NOT NULL,
                        `lastResetDayKey` TEXT NOT NULL,
                        `lastResetZoneId` TEXT NOT NULL,
                        `lastReconciledEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                val nowMs = System.currentTimeMillis()
                val zoneId = ZoneId.systemDefault()
                val todayKey = PointEconomyCalculator.dayKeyForEpochMs(nowMs, zoneId)
                val expiryMs = PointEconomyCalculator.calculateExpiryEpochMs(
                    createdAtMs = nowMs,
                    expiryDays = EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
                    zoneId = zoneId
                )

                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `economy_settings` (
                        `id`, `dailyPointCap`, `squatDailyCap`, `pushUpDailyCap`,
                        `plankDailyCap`, `jumpingJackDailyCap`, `pointsPerMinute`,
                        `pointExpiryDays`, `updatedAtEpochMs`
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(
                        1,
                        EconomyConfig.DEFAULT_DAILY_POINT_CAP,
                        EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
                        EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
                        EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
                        EconomyConfig.DEFAULT_EXERCISE_DAILY_CAP,
                        EconomyConfig.DEFAULT_POINTS_PER_MINUTE,
                        EconomyConfig.DEFAULT_POINT_EXPIRY_DAYS,
                        nowMs
                    )
                )

                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `economy_reset_state` (
                        `id`, `lastResetDayKey`, `lastResetZoneId`, `lastReconciledEpochMs`
                    ) VALUES (?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(1, todayKey, zoneId.id, nowMs)
                )

                // Backfill any pre-Phase-5 positive balance into a single legacy point lot
                // so existing points remain spendable and participate in FIFO expiry cleanly.
                db.query("SELECT `availablePoints` FROM `points_balance` WHERE `id` = 1").use { cursor ->
                    if (cursor.moveToFirst()) {
                        val existingBalance = cursor.getLong(0)
                        if (existingBalance > 0L) {
                            db.execSQL(
                                """
                                INSERT OR IGNORE INTO `point_lots` (
                                    `sourceKey`, `exerciseType`, `originalPoints`, `remainingPoints`,
                                    `expiredPoints`, `createdAtEpochMs`, `expiresAtEpochMs`, `status`
                                ) VALUES (?, NULL, ?, ?, 0, ?, ?, ?)
                                """.trimIndent(),
                                arrayOf<Any>(
                                    "migration_legacy_balance",
                                    existingBalance,
                                    existingBalance,
                                    nowMs,
                                    expiryMs,
                                    PointLotStatus.ACTIVE.name
                                )
                            )
                        }
                    }
                }
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_workouts` (
                        `sessionKey` TEXT NOT NULL,
                        `exerciseType` TEXT NOT NULL,
                        `validReps` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `lastUpdatedAtEpochMs` INTEGER NOT NULL,
                        `monotonicActiveDurationMs` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        PRIMARY KEY(`sessionKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pending_workouts_status_lastUpdatedAtEpochMs` ON `pending_workouts` (`status`, `lastUpdatedAtEpochMs`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `endDateEpochMs` INTEGER")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `startDayKey` TEXT")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `endDayKey` TEXT")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `zoneId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `cycleNumber` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `missedDays` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `renewalDecision` TEXT")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `completedAtEpochMs` INTEGER")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `exitedAtEpochMs` INTEGER")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `lastMilestoneNotified` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `commitment_state` ADD COLUMN `lastCompletionNotifiedCycle` INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `commitment_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cycleNumber` INTEGER NOT NULL,
                        `startDayKey` TEXT NOT NULL,
                        `endDayKey` TEXT NOT NULL,
                        `targetDays` INTEGER NOT NULL,
                        `completedDays` INTEGER NOT NULL,
                        `missedDays` INTEGER NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `endedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_commitment_history_endedAtEpochMs` ON `commitment_history` (`endedAtEpochMs`)"
                )

                // Backfill schedule keys for any pre-Phase-7 active commitment row.
                val defaultZone = ZoneId.systemDefault()
                db.query("SELECT `startDateEpochMs`, `targetDays`, `status` FROM `commitment_state` WHERE `id` = 1")
                    .use { cursor ->
                        if (cursor.moveToFirst() && !cursor.isNull(0)) {
                            val startMs = cursor.getLong(0)
                            val targetDays = cursor.getInt(1).coerceAtLeast(1)
                            val status = cursor.getString(2)
                            if (startMs > 0L && status != "NOT_STARTED") {
                                val startKey = PointEconomyCalculator.dayKeyForEpochMs(startMs, defaultZone)
                                val endKey = CommitmentCalculator.endDayKeyFor(startKey, targetDays)
                                val endMs = CommitmentCalculator.endEpochMsFor(startKey, targetDays, defaultZone)
                                db.execSQL(
                                    """
                                    UPDATE `commitment_state`
                                    SET `startDayKey` = ?, `endDayKey` = ?, `endDateEpochMs` = ?,
                                        `zoneId` = ?, `cycleNumber` = 1
                                    WHERE `id` = 1
                                    """.trimIndent(),
                                    arrayOf<Any>(startKey, endKey, endMs, defaultZone.id)
                                )
                            }
                        }
                    }
            }
        }

        @Volatile
        private var instance: ReplockDatabase? = null

        fun getInstance(context: Context): ReplockDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReplockDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
