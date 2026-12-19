package com.probob.ctrlphone

import com.probob.ctrlphone.domain.commitment.CommitmentCalculator
import com.probob.ctrlphone.domain.commitment.CommitmentDayState
import com.probob.ctrlphone.domain.model.CommitmentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class Phase7CommitmentRulesTest {

    @Test
    fun endDayKeyAndEpochMs_computeInclusive30DayWindowAndHandleDst() {
        assertEquals("2026-06-30", CommitmentCalculator.endDayKeyFor("2026-06-01", 30))
        assertEquals("2026-03-30", CommitmentCalculator.endDayKeyFor("2026-03-01", 30))

        val nyZone = ZoneId.of("America/New_York")
        val endMs = CommitmentCalculator.endEpochMsFor("2026-03-01", 30, nyZone)
        val expectedMs = LocalDate.of(2026, 3, 31).atStartOfDay(nyZone).toInstant().toEpochMilli()
        assertEquals(expectedMs, endMs)
    }

    @Test
    fun isCycleWindowComplete_triggersOnlyAfterEndDay() {
        assertFalse(CommitmentCalculator.isCycleWindowComplete("2026-06-30", "2026-06-29"))
        assertFalse(CommitmentCalculator.isCycleWindowComplete("2026-06-30", "2026-06-30"))
        assertTrue(CommitmentCalculator.isCycleWindowComplete("2026-06-30", "2026-07-01"))
    }

    @Test
    fun computeMissedDays_countsOnlyPastInactiveDaysInsideWindow() {
        val active = setOf("2026-06-01", "2026-06-03", "2026-06-05")
        // Today is June 6 -> past days in window are 1, 2, 3, 4, 5 -> missed are 2 and 4
        assertEquals(
            2,
            CommitmentCalculator.computeMissedDays(
                startDayKey = "2026-06-01",
                endDayKey = "2026-06-30",
                todayDayKey = "2026-06-06",
                activeDayKeys = active,
                targetDays = 30,
            )
        )

        // Same day as start has 0 missed days
        assertEquals(
            0,
            CommitmentCalculator.computeMissedDays(
                startDayKey = "2026-06-01",
                endDayKey = "2026-06-30",
                todayDayKey = "2026-06-01",
                activeDayKeys = emptySet(),
                targetDays = 30,
            )
        )
    }

    @Test
    fun milestones_detectUnnotifiedAndNextUpcomingCorrectly() {
        assertEquals(7, CommitmentCalculator.nextUnnotifiedMilestone(completedDays = 7, lastMilestoneNotified = 0))
        assertNull(CommitmentCalculator.nextUnnotifiedMilestone(completedDays = 7, lastMilestoneNotified = 7))
        assertEquals(14, CommitmentCalculator.nextUnnotifiedMilestone(completedDays = 16, lastMilestoneNotified = 7))
        assertEquals(21, CommitmentCalculator.nextUpcomingMilestone(completedDays = 16))
        assertNull(CommitmentCalculator.nextUpcomingMilestone(completedDays = 30))
    }

    @Test
    fun buildSnapshot_classifiesCompletedMissedTodayAndUpcomingTiles() {
        val snapshot = CommitmentCalculator.buildSnapshot(
            status = CommitmentStatus.ACTIVE,
            cycleNumber = 1,
            startDateEpochMs = 1_750_000_000_000L,
            endDateEpochMs = 1_752_592_000_000L,
            startDayKey = "2026-06-01",
            endDayKey = "2026-06-30",
            zoneId = "UTC",
            targetDays = 30,
            completedDays = 2,
            todayDayKey = "2026-06-04",
            earnedPointsByDay = mapOf("2026-06-01" to 40L, "2026-06-03" to 60L),
            lastActiveDayKey = "2026-06-03",
        )
        assertEquals(30, snapshot.dayCells.size)
        assertEquals(CommitmentDayState.COMPLETED, snapshot.dayCells[0].state)
        assertEquals(CommitmentDayState.MISSED, snapshot.dayCells[1].state)
        assertEquals(CommitmentDayState.COMPLETED, snapshot.dayCells[2].state)
        assertEquals(CommitmentDayState.TODAY_PENDING, snapshot.dayCells[3].state)
        assertEquals(CommitmentDayState.UPCOMING, snapshot.dayCells[4].state)
        assertEquals(1, snapshot.missedDays)
        assertEquals(28, snapshot.daysRemaining)
        assertEquals(4, snapshot.calendarDaysElapsed)
        assertFalse(snapshot.isActiveToday)
        assertTrue(snapshot.dayCells[6].isMilestone)
        assertTrue(snapshot.dayCells[29].isMilestone)
    }
}
