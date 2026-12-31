package com.example.habit

import com.example.habit.data.DayNote
import com.example.habit.data.GapAnswer
import com.example.habit.data.HabitProfile
import com.example.habit.data.SmokeEvent
import com.example.habit.domain.BioDayResolver
import com.example.habit.domain.GapQuestionType
import com.example.habit.domain.PaceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

class BioDayResolverTest {

    private val defaultOffset = ZoneOffset.UTC

    private fun event(
        id: Long,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        offsetSec: Int = 0,
        estimated: Boolean = false
    ): SmokeEvent {
        val offset = ZoneOffset.ofTotalSeconds(offsetSec)
        val epochMs = LocalDateTime.of(year, month, day, hour, minute)
            .toInstant(offset)
            .toEpochMilli()
        return SmokeEvent(
            id = id,
            atEpochMs = epochMs,
            zoneOffsetSec = offsetSec,
            source = HabitSource.APP,
            estimated = estimated,
            mode = HabitMode.NORMAL
        )
    }

    private fun fixedResolver(year: Int, month: Int, day: Int, hour: Int = 12): BioDayResolver {
        val instant = LocalDateTime.of(year, month, day, hour, 0).toInstant(defaultOffset)
        return BioDayResolver(Clock.fixed(instant, defaultOffset))
    }

    private val windowMidnightTo8 = HabitProfile(
        sleepStartMin = 0,
        sleepEndMin = 8 * 60,
        offDaysBitmask = 0,
        offDaySleepMode = HabitOffDaySleepMode.SAME,
        onboardingCompleted = true
    )

    @Test
    fun t1_sleepBoundaryDetectedAcrossMidnightWindow() {
        val resolver = fixedResolver(2026, 1, 6)
        val events = listOf(
            event(1, 2026, 1, 5, 22, 0),
            event(2, 2026, 1, 6, 0, 30),
            event(3, 2026, 1, 6, 1, 30),
            event(4, 2026, 1, 6, 9, 0)
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(2, result.days.size)
        assertEquals(listOf(1L, 2L, 3L), result.days[0].events.map { it.id })
        assertTrue(result.days[0].closed)
        assertEquals(listOf(4L), result.days[1].events.map { it.id })
        assertFalse(result.days[1].closed)
        assertEquals(1, result.confirmedNights.size)
        assertEquals(3L, result.confirmedNights[0].sleepAt.id)
        assertEquals(4L, result.confirmedNights[0].wakeAt.id)
        assertTrue(result.pendingQuestions.isEmpty())
    }

    @Test
    fun t2_daytimeLongGapEmitsDidYouSleepAndNoAnswerExcludesInterval() {
        val resolver = fixedResolver(2026, 1, 5, 20)
        val events = listOf(
            event(1, 2026, 1, 5, 9, 0),
            event(2, 2026, 1, 5, 17, 0)
        )

        val unanswered = resolver.resolve(events, windowMidnightTo8)
        assertEquals(1, unanswered.days.size)
        assertEquals(1, unanswered.pendingQuestions.size)
        assertEquals(GapQuestionType.DID_YOU_SLEEP, unanswered.pendingQuestions[0].type)
        assertTrue((1L to 2L) in unanswered.excludedIntervals)

        val answeredNo = resolver.resolve(
            events = events,
            profile = windowMidnightTo8,
            gapAnswers = listOf(GapAnswer(prevEventId = 1L, nextEventId = 2L, slept = false))
        )
        assertEquals(1, answeredNo.days.size)
        assertTrue(answeredNo.pendingQuestions.isEmpty())
        assertTrue((1L to 2L) in answeredNo.excludedIntervals)

        val answeredYes = resolver.resolve(
            events = events,
            profile = windowMidnightTo8,
            gapAnswers = listOf(GapAnswer(prevEventId = 1L, nextEventId = 2L, slept = true))
        )
        assertEquals(2, answeredYes.days.size)
        assertTrue(answeredYes.pendingQuestions.isEmpty())
        assertEquals(1, answeredYes.confirmedNights.size)
    }

    @Test
    fun t3_shortBusyAwakeGapStaysInSameDayWithoutQuestion() {
        val resolver = fixedResolver(2026, 1, 5, 20)
        val events = listOf(
            event(1, 2026, 1, 5, 14, 0),
            event(2, 2026, 1, 5, 18, 30) // 4.5h < 6h threshold
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(1, result.days.size)
        assertTrue(result.pendingQuestions.isEmpty())
        assertTrue(result.excludedIntervals.isEmpty())
    }

    @Test
    fun t4_nightAwakeningMergesIntoPreviousDay() {
        val resolver = fixedResolver(2026, 1, 6, 12)
        val events = listOf(
            event(1, 2026, 1, 5, 8, 0),
            event(2, 2026, 1, 5, 12, 0),
            event(3, 2026, 1, 5, 16, 0),
            event(4, 2026, 1, 5, 20, 0),
            event(5, 2026, 1, 5, 23, 0),
            event(6, 2026, 1, 6, 3, 30), // night awakening
            event(7, 2026, 1, 6, 8, 30)  // real morning wake
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(2, result.days.size)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), result.days[0].events.map { it.id })
        assertEquals(listOf(7L), result.days[1].events.map { it.id })
        assertEquals(1, result.confirmedNights.size)
        assertEquals(5L, result.confirmedNights[0].sleepAt.id)
        assertEquals(7L, result.confirmedNights[0].wakeAt.id)
    }

    @Test
    fun t5_threeHourLateNightGapStaysInSameDay() {
        val resolver = fixedResolver(2026, 1, 6, 8)
        val events = listOf(
            event(1, 2026, 1, 6, 3, 0),
            event(2, 2026, 1, 6, 6, 0)
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(1, result.days.size)
        assertTrue(result.pendingQuestions.isEmpty())
    }

    @Test
    fun t6_eventsEveryThreeHoursOverThirtyHoursMarksIncompleteAndSplits() {
        val resolver = fixedResolver(2026, 1, 7, 12)
        val start = LocalDateTime.of(2026, 1, 5, 8, 0).toInstant(defaultOffset).toEpochMilli()
        val events = (0..11).map { idx ->
            SmokeEvent(
                id = (idx + 1).toLong(),
                atEpochMs = start + idx * 3 * 3600_000L, // 0,3,6,...,33h
                zoneOffsetSec = 0,
                source = HabitSource.APP,
                estimated = false,
                mode = HabitMode.NORMAL
            )
        }
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(2, result.days.size)
        assertTrue(result.days[0].incomplete)
        assertTrue(result.days[0].closed)
        assertFalse(result.days[0].goodDay)
        // Event #11 is at +30h (not >30h); event #12 is at +33h (>30h) -> starts new day
        assertEquals(11, result.days[0].events.size)
        assertEquals(listOf(12L), result.days[1].events.map { it.id })
    }

    @Test
    fun t7_gapOver24HoursEmitsForgottenLogQuestion() {
        val resolver = fixedResolver(2026, 1, 7, 12)
        val events = listOf(
            event(1, 2026, 1, 5, 22, 0),
            event(2, 2026, 1, 7, 10, 0) // 36h later
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(2, result.days.size)
        assertTrue(result.days[0].closed)
        assertEquals(1, result.pendingQuestions.size)
        assertEquals(GapQuestionType.FORGOTTEN_LOG, result.pendingQuestions[0].type)
        assertEquals(1L, result.pendingQuestions[0].prevEventId)
        assertEquals(2L, result.pendingQuestions[0].nextEventId)
        assertTrue(result.confirmedNights.isEmpty())
        assertTrue((1L to 2L) in result.excludedIntervals)
    }

    @Test
    fun t8_twoTapsTwentySecondsApartStaySingleDay() {
        val resolver = fixedResolver(2026, 1, 5, 12)
        val base = LocalDateTime.of(2026, 1, 5, 10, 0).toInstant(defaultOffset).toEpochMilli()
        val events = listOf(
            SmokeEvent(1, base, 0, HabitSource.APP, false, HabitMode.NORMAL),
            SmokeEvent(2, base + 20_000L, 0, HabitSource.TILE, false, HabitMode.NORMAL)
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(1, result.days.size)
        assertTrue(result.pendingQuestions.isEmpty())
    }

    @Test
    fun t9_crossMidnightShortGapStaysInSameDay() {
        val resolver = fixedResolver(2026, 1, 6, 1)
        val events = listOf(
            event(1, 2026, 1, 5, 23, 50),
            event(2, 2026, 1, 6, 0, 20)
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(1, result.days.size)
        assertTrue(result.pendingQuestions.isEmpty())
    }

    @Test
    fun t10_timezoneOffsetChangeDoesNotCorruptGapDuration() {
        val resolver = fixedResolver(2026, 1, 5, 20)
        // Event 1 at 10:00 UTC+3 (= 07:00 UTC)
        val e1 = event(1, 2026, 1, 5, 10, 0, offsetSec = 3 * 3600)
        // Event 2 at 10:00 UTC+0 (= 10:00 UTC) -> actual epoch gap is only 3 hours!
        val e2 = event(2, 2026, 1, 5, 10, 0, offsetSec = 0)
        assertEquals(3 * 3600_000L, e2.atEpochMs - e1.atEpochMs)

        val result = resolver.resolve(listOf(e1, e2), windowMidnightTo8)
        assertEquals(1, result.days.size)
        assertTrue(result.pendingQuestions.isEmpty())
    }

    @Test
    fun t11_nightShiftDaytimeSleepWindowDetectsBoundary() {
        val nightShiftProfile = HabitProfile(
            sleepStartMin = 8 * 60,
            sleepEndMin = 16 * 60,
            scheduleType = HabitScheduleType.NIGHT,
            offDaysBitmask = 0,
            offDaySleepMode = HabitOffDaySleepMode.SAME,
            onboardingCompleted = true
        )
        val resolver = fixedResolver(2026, 1, 5, 20)
        val events = listOf(
            event(1, 2026, 1, 5, 2, 0),
            event(2, 2026, 1, 5, 5, 0),
            event(3, 2026, 1, 5, 7, 30),
            event(4, 2026, 1, 5, 16, 30) // slept across 08:00-16:00 daytime window
        )
        val result = resolver.resolve(events, nightShiftProfile)
        assertEquals(2, result.days.size)
        assertEquals(1, result.confirmedNights.size)
        assertEquals(3L, result.confirmedNights[0].sleepAt.id)
        assertEquals(4L, result.confirmedNights[0].wakeAt.id)
        assertTrue(result.pendingQuestions.isEmpty())
    }

    @Test
    fun t12_offDayExtendedSleepWindowPreventsFalseDaytimeQuestion() {
        val offDaysMask = (1 shl (DayOfWeek.FRIDAY.value - 1)) or
            (1 shl (DayOfWeek.SATURDAY.value - 1))
        val profile = HabitProfile(
            sleepStartMin = 23 * 60 + 30, // workday 23:30-07:30
            sleepEndMin = 7 * 60 + 30,
            offDaysBitmask = offDaysMask,
            offDaySleepMode = HabitOffDaySleepMode.LATER_2H, // Friday 01:30-09:30
            onboardingCompleted = true
        )
        val resolver = fixedResolver(2026, 1, 2, 15) // Friday 2026-01-02
        val events = listOf(
            event(1, 2026, 1, 2, 2, 0),
            event(2, 2026, 1, 2, 10, 30)
        )
        val result = resolver.resolve(events, profile)
        assertEquals(2, result.days.size)
        assertTrue(result.pendingQuestions.isEmpty())
        assertEquals(1, result.confirmedNights.size)
        assertTrue(result.confirmedNights[0].isOffDay)

        // Also verify CUSTOM extended window (03:00-12:00 on Friday)
        val customProfile = profile.copy(
            offDaySleepMode = HabitOffDaySleepMode.CUSTOM,
            offDaySleepStartMin = 3 * 60,
            offDaySleepEndMin = 12 * 60
        )
        val customEvents = listOf(
            event(1, 2026, 1, 2, 3, 15),
            event(2, 2026, 1, 2, 11, 45)
        )
        val customResult = resolver.resolve(customEvents, customProfile)
        assertEquals(2, customResult.days.size)
        assertTrue(customResult.pendingQuestions.isEmpty())
        assertEquals(1, customResult.confirmedNights.size)
    }

    @Test
    fun sleepWindowAutoUpdateTracksWorkdaysAndOffDaysSeparatelyAfterThreeNights() {
        val offDaysMask = 1 shl (DayOfWeek.FRIDAY.value - 1)
        val profile = HabitProfile(
            sleepStartMin = 23 * 60,
            sleepEndMin = 7 * 60,
            offDaysBitmask = offDaysMask,
            offDaySleepMode = HabitOffDaySleepMode.SAME,
            onboardingCompleted = true
        )
        val resolver = fixedResolver(2026, 1, 8, 12)
        // 3 workday nights sleeping around 00:00 -> 08:00 (shifted +60m from 23:00 -> 07:00)
        val events = listOf(
            event(1, 2026, 1, 4, 23, 55), // Sun night (workday)
            event(2, 2026, 1, 5, 8, 0),
            event(3, 2026, 1, 5, 23, 58), // Mon night (workday)
            event(4, 2026, 1, 6, 8, 5),
            event(5, 2026, 1, 6, 23, 50), // Tue night (workday)
            event(6, 2026, 1, 7, 8, 10)
        )
        val result = resolver.resolve(events, profile)
        assertEquals(3, result.confirmedNights.size)
        assertNotNull(result.suggestedSleepUpdate)
        assertEquals(23 * 60 + 55, result.suggestedSleepUpdate?.workdayStartMin)
        assertEquals(8 * 60 + 5, result.suggestedSleepUpdate?.workdayEndMin)
        assertNull(result.suggestedSleepUpdate?.offDayStartMin)
    }

    @Test
    fun goodDayCountRespectsMissedTolerance() {
        val resolver = fixedResolver(2026, 1, 6, 12)
        val events = listOf(
            event(1, 2026, 1, 5, 9, 0),
            event(2, 2026, 1, 5, 11, 0),
            event(3, 2026, 1, 5, 13, 0),
            event(4, 2026, 1, 6, 9, 0)
        )
        // 3 events -> max allowed missed = max(2, floor(0.6)) = 2
        val good = resolver.resolve(events, windowMidnightTo8, dayNotes = listOf(DayNote(1L, "1-2")))
        assertEquals(1, good.goodDaysCount)

        val notGood = resolver.resolve(events, windowMidnightTo8, dayNotes = listOf(DayNote(1L, "3-5")))
        assertEquals(0, notGood.goodDaysCount)
    }

    @Test
    fun t13_biphasicShortNightSleepClosesDayCleanly() {
        val profile = HabitProfile(
            sleepStartMin = 23 * 60 + 30,
            sleepEndMin = 7 * 60 + 30,
            offDaysBitmask = 0,
            offDaySleepMode = HabitOffDaySleepMode.SAME,
            onboardingCompleted = true
        )
        val resolver = fixedResolver(2026, 1, 6, 18)
        val events = listOf(
            event(1, 2026, 1, 5, 10, 0),
            event(2, 2026, 1, 5, 14, 0),
            event(3, 2026, 1, 5, 18, 0),
            event(4, 2026, 1, 5, 22, 0),
            event(5, 2026, 1, 6, 1, 0),  // 3h night sleep overlapping 23:30-07:30 by >= 2h
            event(6, 2026, 1, 6, 4, 0),
            event(7, 2026, 1, 6, 12, 0),
            event(8, 2026, 1, 6, 15, 0)  // 3h afternoon nap outside sleep window stays in same day
        )
        val result = resolver.resolve(events, profile)
        assertEquals(2, result.days.size)
        assertTrue(result.days[0].closed)
        assertFalse(result.days[0].incomplete)
        assertTrue(result.days[0].goodDay)
        assertEquals(listOf(6L, 7L, 8L), result.days[1].events.map { it.id })
    }

    @Test
    fun t14_fiveHourDaytimeGapExcludedFromPaceMedian() {
        val resolver = fixedResolver(2026, 1, 5, 20)
        val events = listOf(
            event(1, 2026, 1, 5, 8, 0),
            event(2, 2026, 1, 5, 8, 30),
            event(3, 2026, 1, 5, 13, 30), // 5h daytime forgotten-phone gap outside sleep window
            event(4, 2026, 1, 5, 14, 0),
            event(5, 2026, 1, 5, 14, 30)
        )
        val result = resolver.resolve(events, windowMidnightTo8)
        assertEquals(1, result.days.size)
        assertTrue((2L to 3L) in result.excludedIntervals)

        val stats = PaceEngine.computePeriodStats(
            days = result.days,
            excludedIntervals = result.excludedIntervals,
            sleepStartMin = windowMidnightTo8.sleepStartMin,
            sleepEndMin = windowMidnightTo8.sleepEndMin
        )
        assertEquals(30 * 60_000L, stats.longestNaturalGapMs)
    }
}
