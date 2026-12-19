package com.probob.ctrlphone.data.local.db

import androidx.room.TypeConverter
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.domain.model.PendingWorkoutStatus
import com.probob.ctrlphone.domain.model.PointLotStatus
import com.probob.ctrlphone.domain.model.SessionStatus
import com.probob.ctrlphone.domain.model.TransactionType

class ReplockConverters {

    @TypeConverter
    fun fromExerciseType(value: ExerciseType): String = value.name

    @TypeConverter
    fun toExerciseType(value: String): ExerciseType {
        return ExerciseType.entries.firstOrNull { it.name == value } ?: ExerciseType.SQUAT
    }

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType {
        return TransactionType.entries.firstOrNull { it.name == value } ?: TransactionType.SYSTEM_ADJUSTMENT
    }

    @TypeConverter
    fun fromSessionStatus(value: SessionStatus): String = value.name

    @TypeConverter
    fun toSessionStatus(value: String): SessionStatus {
        return SessionStatus.entries.firstOrNull { it.name == value } ?: SessionStatus.EXPIRED
    }

    @TypeConverter
    fun fromCommitmentStatus(value: CommitmentStatus): String = value.name

    @TypeConverter
    fun toCommitmentStatus(value: String): CommitmentStatus {
        return CommitmentStatus.entries.firstOrNull { it.name == value } ?: CommitmentStatus.NOT_STARTED
    }

    @TypeConverter
    fun fromPointLotStatus(value: PointLotStatus): String = value.name

    @TypeConverter
    fun toPointLotStatus(value: String): PointLotStatus {
        return PointLotStatus.entries.firstOrNull { it.name == value } ?: PointLotStatus.ACTIVE
    }

    @TypeConverter
    fun fromPendingWorkoutStatus(value: PendingWorkoutStatus): String = value.name

    @TypeConverter
    fun toPendingWorkoutStatus(value: String): PendingWorkoutStatus {
        return PendingWorkoutStatus.entries.firstOrNull { it.name == value }
            ?: PendingWorkoutStatus.DISCARDED
    }
}
