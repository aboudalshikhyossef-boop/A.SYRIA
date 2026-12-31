package com.example.habit

import com.example.habit.data.BlockedPeriod
import com.example.habit.data.DayNote
import com.example.habit.data.HabitProfile
import com.example.habit.data.SmokeEvent
import com.example.habit.domain.BioDay
import com.example.habit.domain.BioDayResult
import com.example.habit.domain.PaceEngine
import com.example.habit.domain.PacePeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneOffset

class PaceEngineTest {

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, min: Int): Long {
        return LocalDateTime.of(year, month, day, hour, min)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
    }

    private fun smoke(id: Long, atMs: Long, estimated: Boolean = false): SmokeEvent = SmokeEvent(
        id = id,
        atEpochMs = atMs,
        zoneOffsetSec = 0,
        source = HabitSource.APP,
        estimated = estimated,
        mode = HabitMode.NORMAL
    )

    @Test
    fun medianResistsOutliersUnlikeMean() {
        val base = epoch(2026, 1, 5, 9, 0)
        // Intervals: 30m, 30m, 35m, 35m, 40m, 40m, 300m (outlier!)
        // Mean would be ~73m, median must be 35m.
        val intervalsMin = listOf(30L, 30L, 35L, 35L, 40L, 40L, 300L)
        var t = base
        var nextId = 1L
        val events = mutableListOf(smoke(nextId++, t))
        intervalsMin.forEach { min ->
            t += min * 60_000L
            events += smoke(nextId++, t)
        }

        val day = BioDay(
            events = events,
            startEpochMs = events.first().atEpochMs,
            endEpochMs = events.last().atEpochMs,
            closed = true,
            incomplete = false,
            isOffDay = false,
            reportedMissed = 0,
            awaitingNote = false,
            goodDay = true,
            ttfcBucket = "5-30"
        )
        val result = BioDayResult(
            days = listOf(day),
            pendingQuestions = emptyList(),
            excludedIntervals = emptySet(),
            confirmedNights = emptyList(),
            goodDaysCount = 1,
            calendarDaysElapsed = 1,
            suggestedSleepUpdate = null
        )

        val stats = PaceEngine.compute(result)
        assertEquals(35, stats.overallMedianMin)
        assertEquals(300 * 60_000L, stats.longestNaturalGapMs)
    }

    @Test
    fun periodWithFewerThanSixSamplesFallsBackToOverallMedian() {
        val base = epoch(2026, 1, 5, 9, 0)
        // 6 short intervals of 20m inside P1 (0-4h), plus 2 long intervals of 120m inside P2 (4-8h)
        val events = mutableListOf<SmokeEvent>()
        var t = base
        var id = 1L
        events += smoke(id++, t)
        repeat(6) {
            t += 20 * 60_000L
            events += smoke(id++, t)
        }
        // Jump into P2 (>4h from estimated wake 08:42 -> 12:42+)
        t = epoch(2026, 1, 5, 13, 0)
        events += smoke(id++, t) // P1 -> P2 gap (not 120m, attribute to P1 -> makes 7 in P1)
        t += 120 * 60_000L
        events += smoke(id++, t) // P2 sample 1 (120m)
        t += 120 * 60_000L
        events += smoke(id++, t) // P2 sample 2 (120m)

        val day = BioDay(
            events = events,
            startEpochMs = events.first().atEpochMs,
            endEpochMs = events.last().atEpochMs,
            closed = true,
            incomplete = false,
            isOffDay = false,
            reportedMissed = 0,
            awaitingNote = false,
            goodDay = true,
            ttfcBucket = "5-30"
        )
        val result = BioDayResult(
            days = listOf(day),
            pendingQuestions = emptyList(),
            excludedIntervals = emptySet(),
            confirmedNights = emptyList(),
            goodDaysCount = 1,
            calendarDaysElapsed = 1,
            suggestedSleepUpdate = null
        )

        val stats = PaceEngine.compute(result)
        assertTrue((stats.periodSampleCounts[PacePeriod.P1] ?: 0) >= HabitConfig.MIN_SAMPLES_FOR_PERIOD_MEDIAN)
        assertEquals(2, stats.periodSampleCounts[PacePeriod.P2])
        // P2 has < 6 samples -> falls back to overallMedianMs
        assertEquals(stats.overallMedianMs, stats.periodMediansMs[PacePeriod.P2])
    }

    @Test
    fun excludesEstimatedBlockedAndExcludedIntervals() {
        val base = epoch(2026, 1, 5, 9, 0)
        val e1 = smoke(1, base)
        val e2 = smoke(2, base + 30 * 60_000L) // valid 30m
        val e3 = smoke(3, base + 150 * 60_000L, estimated = true) // excluded (estimated)
        val e4 = smoke(4, base + 190 * 60_000L) // excluded (prev is estimated)
        val e5 = smoke(5, base + 290 * 60_000L) // excluded (overlaps blocked period)
        val e6 = smoke(6, base + 490 * 60_000L) // excluded (in excludedIntervals)

        val blocked = listOf(
            BlockedPeriod(
                id = 1,
                startEpochMs = base + 210 * 60_000L,
                endEpochMs = base + 260 * 60_000L
            )
        )
        val day = BioDay(
            events = listOf(e1, e2, e3, e4, e5, e6),
            startEpochMs = e1.atEpochMs,
            endEpochMs = e6.atEpochMs,
            closed = true,
            incomplete = false,
            isOffDay = false,
            reportedMissed = 0,
            awaitingNote = false,
            goodDay = true,
            ttfcBucket = null
        )
        val result = BioDayResult(
            days = listOf(day),
            pendingQuestions = emptyList(),
            excludedIntervals = setOf(5L to 6L),
            confirmedNights = emptyList(),
            goodDaysCount = 1,
            calendarDaysElapsed = 1,
            suggestedSleepUpdate = null
        )

        val stats = PaceEngine.compute(result, blockedPeriods = blocked)
        assertEquals(1, stats.overallSampleCount)
        assertEquals(30, stats.overallMedianMin)
        assertEquals(30 * 60_000L, stats.longestNaturalGapMs)
    }

    @Test
    fun splitsWorkdayAndOffDayMediansAndChecksSleepWindow() {
        val workBase = epoch(2026, 1, 5, 9, 0) // Monday
        val workEvents = listOf(
            smoke(1, workBase),
            smoke(2, workBase + 30 * 60_000L),
            smoke(3, workBase + 60 * 60_000L)
        )
        val offBase = epoch(2026, 1, 2, 11, 0) // Friday
        val offEvents = listOf(
            smoke(4, offBase),
            smoke(5, offBase + 60 * 60_000L),
            smoke(6, offBase + 120 * 60_000L)
        )

        val workDay = BioDay(
            events = workEvents,
            startEpochMs = workEvents.first().atEpochMs,
            endEpochMs = workEvents.last().atEpochMs,
            closed = true,
            incomplete = false,
            isOffDay = false,
            reportedMissed = 0,
            awaitingNote = false,
            goodDay = true,
            ttfcBucket = "5-30"
        )
        val offDay = BioDay(
            events = offEvents,
            startEpochMs = offEvents.first().atEpochMs,
            endEpochMs = offEvents.last().atEpochMs,
            closed = true,
            incomplete = false,
            isOffDay = true,
            reportedMissed = 0,
            awaitingNote = false,
            goodDay = true,
            ttfcBucket = "5-30"
        )
        val stats = PaceEngine.compute(
            BioDayResult(
                days = listOf(offDay, workDay),
                pendingQuestions = emptyList(),
                excludedIntervals = emptySet(),
                confirmedNights = emptyList(),
                goodDaysCount = 2,
                calendarDaysElapsed = 4,
                suggestedSleepUpdate = null
            )
        )
        assertEquals(30, stats.workdayMedianMin)
        assertEquals(60, stats.offDayMedianMin)
        assertNotNull(stats.nextPredictedUrgeEpochMs)
        // P1 has only 4 samples (< 6), so fallback overall median of [30, 30, 60, 60] is 45m
        assertEquals(workBase + 105 * 60_000L, stats.nextPredictedUrgeEpochMs)

        // isInsideSleepWindow check (workday 23:30-07:30, Friday LATER_2H -> 01:30-09:30)
        val profile = HabitProfile(
            sleepStartMin = 23 * 60 + 30,
            sleepEndMin = 7 * 60 + 30,
            offDaysBitmask = 1 shl (DayOfWeek.FRIDAY.value - 1),
            offDaySleepMode = HabitOffDaySleepMode.LATER_2H,
            onboardingCompleted = true
        )
        assertTrue(PaceEngine.isInsideSleepWindow(epoch(2026, 1, 5, 23, 45), profile, 0))
        assertTrue(PaceEngine.isInsideSleepWindow(epoch(2026, 1, 6, 3, 0), profile, 0))
        assertFalse(PaceEngine.isInsideSleepWindow(epoch(2026, 1, 5, 14, 0), profile, 0))
        // Friday 09:00 is inside LATER_2H off-day sleep window (01:30-09:30)
        assertTrue(PaceEngine.isInsideSleepWindow(epoch(2026, 1, 2, 9, 0), profile, 0))
        assertFalse(PaceEngine.isInsideSleepWindow(epoch(2026, 1, 2, 10, 0), profile, 0))
    }
}
