package com.probob.ctrlphone.data.security

import android.os.SystemClock
import com.probob.ctrlphone.domain.security.ClockSource
import java.time.ZoneId

/**
 * Production Android [ClockSource] backed by `SystemClock.elapsedRealtime()` for
 * monotonic duration & frame measurements and `System.currentTimeMillis()` for UTC calendar records.
 */
object AndroidClockSource : ClockSource {
    override fun currentEpochMs(): Long = System.currentTimeMillis()
    override fun monotonicElapsedMs(): Long = SystemClock.elapsedRealtime()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}
