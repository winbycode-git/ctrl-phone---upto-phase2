package com.probob.ctrlphone.service.blocking

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build

/**
 * Battery-conscious fallback detector used only while the screen is interactive
 * and AccessibilityService is not enabled.
 */
class UsageStatsForegroundDetector(context: Context) {

    private val usageStatsManager =
        context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    fun detectCurrentForegroundPackage(nowMs: Long = System.currentTimeMillis()): String? {
        val manager = usageStatsManager ?: return null
        if (nowMs <= 0L) return null

        val lookbackWindowMs = 60_000L
        val events = runCatching {
            manager.queryEvents((nowMs - lookbackWindowMs).coerceAtLeast(0L), nowMs)
        }.getOrNull() ?: return null

        val event = UsageEvents.Event()
        var latestPackage: String? = null
        var latestTimestamp = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isForegroundResume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isForegroundResume && event.timeStamp >= latestTimestamp) {
                latestTimestamp = event.timeStamp
                latestPackage = event.packageName
            }
        }
        return latestPackage
    }
}
