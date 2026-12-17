package com.probob.ctrlphone.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.probob.ctrlphone.data.local.db.dao.CommitmentDao
import com.probob.ctrlphone.data.local.db.dao.DailyProgressDao
import com.probob.ctrlphone.data.local.db.dao.PointTransactionDao
import com.probob.ctrlphone.data.local.db.dao.PointsBalanceDao
import com.probob.ctrlphone.data.local.db.dao.SelectedAppDao
import com.probob.ctrlphone.data.local.db.dao.UnlockSessionDao
import com.probob.ctrlphone.data.local.db.dao.WorkoutSessionDao
import com.probob.ctrlphone.data.local.db.entity.CommitmentEntity
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.data.local.db.entity.PointsBalanceEntity
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity

@Database(
    entities = [
        SelectedAppEntity::class,
        PointsBalanceEntity::class,
        PointTransactionEntity::class,
        UnlockSessionEntity::class,
        DailyProgressEntity::class,
        CommitmentEntity::class,
        WorkoutSessionEntity::class
    ],
    version = 2,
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
    abstract fun workoutSessionDao(): WorkoutSessionDao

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

        @Volatile
        private var instance: ReplockDatabase? = null

        fun getInstance(context: Context): ReplockDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReplockDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
