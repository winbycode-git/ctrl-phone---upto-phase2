package com.probob.ctrlphone.domain.economy

sealed interface EconomyResult<out T> {
    data class Success<T>(val value: T) : EconomyResult<T>
    data class InsufficientPoints(val required: Long, val available: Long) : EconomyResult<Nothing>
    data class InsufficientScreenTime(val requiredMinutes: Int, val availableMinutes: Int) : EconomyResult<Nothing>
    data class DuplicateTransaction(val idempotencyKey: String) : EconomyResult<Nothing>
    data class ActiveSessionExists(val packageName: String, val expiresAtEpochMs: Long) : EconomyResult<Nothing>
    data class InvalidInput(val reason: String) : EconomyResult<Nothing>
    data class StorageError(val message: String, val cause: Throwable? = null) : EconomyResult<Nothing>
}
