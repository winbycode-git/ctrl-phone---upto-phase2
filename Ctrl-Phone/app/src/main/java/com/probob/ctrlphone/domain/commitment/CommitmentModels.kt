package com.probob.ctrlphone.domain.commitment

import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.model.CommitmentStatus
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class CommitmentDayState {
    COMPLETED,
    TODAY_PENDING,
    MISSED,
    UPCOMING,
}

enum class CommitmentOutcome(val label: String) {
    COMPLETED("Completed"),
    DECLINED_RENEWAL("Completed (Not Renewed)"),
    RENEWED("Completed & Renewed"),
    EMERGENCY_EXIT("Emergency Exit"),
}

data class CommitmentDayCell(
    val dayNumber: Int,
    val dayKey: String,
    val state: CommitmentDayState,
    val earnedPoints: Long = 0L,
    val isMilestone: Boolean = false,
)

data class CommitmentSnapshot(
    val status: CommitmentStatus = CommitmentStatus.NOT_STARTED,
    val cycleNumber: Int = 0,
    val startDateEpochMs: Long? = null,
    val endDateEpochMs: Long? = null,
    val startDayKey: String? = null,
    val endDayKey: String? = null,
    val zoneId: String = "",
    val targetDays: Int = EconomyConfig.COMMITMENT_TARGET_DAYS,
    val completedDays: Int = 0,
    val daysRemaining: Int = EconomyConfig.COMMITMENT_TARGET_DAYS,
    val calendarDaysElapsed: Int = 0,
    val calendarDaysRemaining: Int = EconomyConfig.COMMITMENT_TARGET_DAYS,
    val missedDays: Int = 0,
    val isActiveToday: Boolean = false,
    val isCycleWindowEnded: Boolean = false,
    val progressRatio: Float = 0f,
    val nextMilestoneDay: Int? = CommitmentCalculator.MILESTONE_DAYS.first(),
    val dayCells: List<CommitmentDayCell> = emptyList(),
)

/**
 * Pure, deterministic date & progress calculations for the 30-day commitment cycle.
 * Uses local calendar dates anchored to the enrollment timezone so DST and timezone shifts
 * never shorten or corrupt an active 30-day cycle.
 */
object CommitmentCalculator {

    val MILESTONE_DAYS: List<Int> = listOf(7, 14, 21, 30)

    const val RENEWAL_DECISION_RENEWED = "RENEWED"
    const val RENEWAL_DECISION_DECLINED = "DECLINED"
    const val RENEWAL_DECISION_EXITED = "EXITED"

    fun endDayKeyFor(startDayKey: String, targetDays: Int = EconomyConfig.COMMITMENT_TARGET_DAYS): String {
        val safeTarget = targetDays.coerceAtLeast(1)
        val startDate = LocalDate.parse(startDayKey)
        return startDate.plusDays((safeTarget - 1).toLong()).toString()
    }

    fun endEpochMsFor(
        startDayKey: String,
        targetDays: Int = EconomyConfig.COMMITMENT_TARGET_DAYS,
        zoneId: ZoneId,
    ): Long {
        val safeTarget = targetDays.coerceAtLeast(1)
        val startDate = LocalDate.parse(startDayKey)
        return startDate.plusDays(safeTarget.toLong())
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun isCycleWindowComplete(
        endDayKey: String?,
        todayDayKey: String,
    ): Boolean {
        if (endDayKey.isNullOrBlank()) return false
        val endDate = runCatching { LocalDate.parse(endDayKey) }.getOrNull() ?: return false
        val today = runCatching { LocalDate.parse(todayDayKey) }.getOrNull() ?: return false
        return today.isAfter(endDate)
    }

    fun computeMissedDays(
        startDayKey: String?,
        endDayKey: String?,
        todayDayKey: String,
        activeDayKeys: Set<String>,
        targetDays: Int = EconomyConfig.COMMITMENT_TARGET_DAYS,
    ): Int {
        if (startDayKey.isNullOrBlank()) return 0
        val start = runCatching { LocalDate.parse(startDayKey) }.getOrNull() ?: return 0
        val today = runCatching { LocalDate.parse(todayDayKey) }.getOrNull() ?: return 0
        val end = endDayKey?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: start.plusDays((targetDays.coerceAtLeast(1) - 1).toLong())

        if (!today.isAfter(start)) return 0
        val lastPastDay = if (today.isAfter(end)) end else today.minusDays(1)
        if (lastPastDay.isBefore(start)) return 0

        var missed = 0
        var cursor = start
        while (!cursor.isAfter(lastPastDay)) {
            if (cursor.toString() !in activeDayKeys) {
                missed += 1
            }
            cursor = cursor.plusDays(1)
        }
        return missed
    }

    fun nextUnnotifiedMilestone(completedDays: Int, lastMilestoneNotified: Int): Int? {
        return MILESTONE_DAYS
            .filter { it <= completedDays && it > lastMilestoneNotified }
            .maxOrNull()
    }

    fun nextUpcomingMilestone(completedDays: Int, targetDays: Int = EconomyConfig.COMMITMENT_TARGET_DAYS): Int? {
        return MILESTONE_DAYS.firstOrNull { it > completedDays && it <= targetDays }
    }

    fun buildSnapshot(
        status: CommitmentStatus,
        cycleNumber: Int,
        startDateEpochMs: Long?,
        endDateEpochMs: Long?,
        startDayKey: String?,
        endDayKey: String?,
        zoneId: String,
        targetDays: Int,
        completedDays: Int,
        todayDayKey: String,
        earnedPointsByDay: Map<String, Long>,
        lastActiveDayKey: String?,
    ): CommitmentSnapshot {
        val safeTarget = targetDays.coerceAtLeast(1)
        val today = runCatching { LocalDate.parse(todayDayKey) }.getOrNull() ?: LocalDate.now()
        val resolvedStartKey = startDayKey ?: todayDayKey
        val startDate = runCatching { LocalDate.parse(resolvedStartKey) }.getOrNull() ?: today
        val resolvedEndKey = endDayKey ?: endDayKeyFor(resolvedStartKey, safeTarget)
        val endDate = runCatching { LocalDate.parse(resolvedEndKey) }.getOrNull()
            ?: startDate.plusDays((safeTarget - 1).toLong())

        val activeDays = earnedPointsByDay
            .filterValues { it > 0L }
            .keys
            .toMutableSet()
        if (!lastActiveDayKey.isNullOrBlank()) {
            activeDays.add(lastActiveDayKey)
        }

        val hasRealSchedule = !startDayKey.isNullOrBlank() &&
            (status == CommitmentStatus.ACTIVE || status == CommitmentStatus.COMPLETED || status == CommitmentStatus.PAUSED || status == CommitmentStatus.EXITED)

        val cells = (0 until safeTarget).map { index ->
            val date = startDate.plusDays(index.toLong())
            val key = date.toString()
            val earned = earnedPointsByDay[key] ?: 0L
            val isCompletedDay = hasRealSchedule && (earned > 0L || key == lastActiveDayKey)
            val state = when {
                !hasRealSchedule -> CommitmentDayState.UPCOMING
                isCompletedDay -> CommitmentDayState.COMPLETED
                date.isBefore(today) && (status == CommitmentStatus.ACTIVE || status == CommitmentStatus.COMPLETED || status == CommitmentStatus.PAUSED) ->
                    CommitmentDayState.MISSED
                date.isEqual(today) -> CommitmentDayState.TODAY_PENDING
                else -> CommitmentDayState.UPCOMING
            }
            CommitmentDayCell(
                dayNumber = index + 1,
                dayKey = key,
                state = state,
                earnedPoints = earned,
                isMilestone = (index + 1) in MILESTONE_DAYS,
            )
        }

        val elapsedCalendar = if (!hasRealSchedule) {
            0
        } else {
            val raw = ChronoUnit.DAYS.between(startDate, today).toInt() + 1
            raw.coerceIn(0, safeTarget)
        }

        val remainingCalendar = if (!hasRealSchedule) {
            safeTarget
        } else if (today.isAfter(endDate)) {
            0
        } else {
            (ChronoUnit.DAYS.between(today, endDate).toInt() + 1).coerceIn(0, safeTarget)
        }

        val safeCompleted = completedDays.coerceIn(0, safeTarget)
        val computedMissed = if (hasRealSchedule && (status == CommitmentStatus.ACTIVE || status == CommitmentStatus.COMPLETED || status == CommitmentStatus.PAUSED)) {
            computeMissedDays(resolvedStartKey, resolvedEndKey, todayDayKey, activeDays, safeTarget)
        } else {
            0
        }

        val isActiveToday = hasRealSchedule && ((earnedPointsByDay[todayDayKey] ?: 0L) > 0L || lastActiveDayKey == todayDayKey)

        return CommitmentSnapshot(
            status = status,
            cycleNumber = cycleNumber,
            startDateEpochMs = startDateEpochMs,
            endDateEpochMs = endDateEpochMs,
            startDayKey = if (hasRealSchedule) resolvedStartKey else null,
            endDayKey = if (hasRealSchedule) resolvedEndKey else null,
            zoneId = zoneId,
            targetDays = safeTarget,
            completedDays = safeCompleted,
            daysRemaining = (safeTarget - safeCompleted).coerceAtLeast(0),
            calendarDaysElapsed = elapsedCalendar,
            calendarDaysRemaining = remainingCalendar,
            missedDays = computedMissed,
            isActiveToday = isActiveToday,
            isCycleWindowEnded = hasRealSchedule && isCycleWindowComplete(resolvedEndKey, todayDayKey),
            progressRatio = (safeCompleted.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f),
            nextMilestoneDay = nextUpcomingMilestone(safeCompleted, safeTarget),
            dayCells = cells,
        )
    }
}
