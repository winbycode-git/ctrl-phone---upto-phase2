package com.probob.ctrlphone.domain.economy

import com.probob.ctrlphone.domain.security.IntegrityErrorCode

sealed interface EconomyResult<out T> {
    data class Success<T>(val value: T) : EconomyResult<T>
    data class InsufficientPoints(val required: Long, val available: Long) : EconomyResult<Nothing>
    data class InsufficientScreenTime(val requiredMinutes: Int, val availableMinutes: Int) : EconomyResult<Nothing>
    data class DuplicateTransaction(val idempotencyKey: String) : EconomyResult<Nothing>
    data class DailyCapReached(val cap: Long, val earnedToday: Long, val scope: String) : EconomyResult<Nothing>
    data class ActiveSessionExists(val packageName: String, val expiresAtEpochMs: Long) : EconomyResult<Nothing>
    data class IntegrityViolation(
        val reason: String,
        val code: IntegrityErrorCode,
        val retryable: Boolean = false
    ) : EconomyResult<Nothing>
    data class InvalidInput(val reason: String) : EconomyResult<Nothing>
    data class StorageError(val message: String, val cause: Throwable? = null) : EconomyResult<Nothing>
}
