package com.example.habit

import com.example.habit.data.DelayOffer
import com.example.habit.data.HabitProfile
import com.example.habit.data.SmokeEvent
import com.example.habit.domain.BioDay
import com.example.habit.domain.BioDayResult
import com.example.habit.domain.PacePeriod
import com.example.habit.domain.PhaseMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZoneId
import java.util.TimeZone

class PhaseMachineTest {

    private val baseMs = 1_700_000_000_000L
    private val hourMs = 3_600_000L
    private val dayMs = 24 * hourMs
    private val fixedClock = Clock.fixed(Instant.ofEpochMilli(baseMs + 10 * dayMs), ZoneOffset.UTC)
    private val machine = PhaseMachine(fixedClock)

    private fun closedDay(
        idSeed: Long,
        startMs: Long,
        endMs: Long = startMs + 12 * hourMs,
        goodDay: Boolean = true
    ): BioDay {
        val first = SmokeEvent(
            id = idSeed,
            atEpochMs = startMs,
            zoneOffsetSec = 0,
            source = HabitSource.APP,
            estimated = false,
            mode = HabitMode.NORMAL
        )
        val last = SmokeEvent(
            id = idSeed + 1,
            atEpochMs = endMs,
            zoneOffsetSec = 0,
            source = HabitSource.APP,
            estimated = false,
            mode = HabitMode.NORMAL
        )
        return BioDay(
            events = listOf(first, last),
            startEpochMs = startMs,
            endEpochMs = endMs,
            closed = true,
            incomplete = !goodDay,
            isOffDay = false,
            reportedMissed = 0,
            awaitingNote = false,
            goodDay = goodDay,
            ttfcBucket = "5-30"
        )
    }

    private fun bioResult(
        days: List<BioDay>,
        goodDaysCount: Int = days.count { it.goodDay },
        calendarDaysElapsed: Int = days.size
    ): BioDayResult = BioDayResult(
        days = days,
        pendingQuestions = emptyList(),
        excludedIntervals = emptySet(),
        confirmedNights = emptyList(),
        goodDaysCount = goodDaysCount,
        calendarDaysElapsed = calendarDaysElapsed,
        suggestedSleepUpdate = null
    )

    private fun offer(
        period: PacePeriod,
        outcome: String?,
        resolvedAtMs: Long,
        phase: String = HabitPhase.ADAPT,
        delayMin: Int = 5
    ): DelayOffer = DelayOffer(
        urgeAtEpochMs = resolvedAtMs - delayMin * 60_000L,
        delayMin = delayMin,
        period = period.name,
        phase = phase,
        outcome = outcome,
        resolvedAtEpochMs = if (outcome != null) resolvedAtMs else null
    )

    @Test
    fun baselineTransitionsToSyncOnFiveGoodDays() {
        val days = (0 until 5).map { i -> closedDay(i * 10L + 1, baseMs + i * dayMs) }
        val profile = HabitProfile(phase = HabitPhase.BASELINE, onboardingCompleted = true)
        val eval = machine.evaluate(profile, bioResult(days, goodDaysCount = 5, calendarDaysElapsed = 5), emptyList())

        assertTrue(eval.changed)
        assertEquals(HabitPhase.SYNC, eval.updatedProfile.phase)
        assertFalse(eval.updatedProfile.lowConfidence)
        assertFalse(eval.suggestEasierLogging)
    }

    @Test
    fun baselineFallbackOnTenCalendarDaysSetsLowConfidenceOrSuggestsEasierLogging() {
        val profile = HabitProfile(phase = HabitPhase.BASELINE, onboardingCompleted = true)

        // 10 calendar days, 3 good days -> SYNC with lowConfidence = true
        val threeGood = (0 until 3).map { i -> closedDay(i * 10L + 1, baseMs + i * dayMs) }
        val evalFallback = machine.evaluate(profile, bioResult(threeGood, goodDaysCount = 3, calendarDaysElapsed = 10), emptyList())
        assertTrue(evalFallback.changed)
        assertEquals(HabitPhase.SYNC, evalFallback.updatedProfile.phase)
        assertTrue(evalFallback.updatedProfile.lowConfidence)
        assertFalse(evalFallback.suggestEasierLogging)

        // 10 calendar days, 2 good days -> stays BASELINE and suggests easier logging
        val twoGood = (0 until 2).map { i -> closedDay(i * 10L + 1, baseMs + i * dayMs) }
        val evalStay = machine.evaluate(profile, bioResult(twoGood, goodDaysCount = 2, calendarDaysElapsed = 10), emptyList())
        assertFalse(evalStay.changed)
        assertEquals(HabitPhase.BASELINE, evalStay.updatedProfile.phase)
        assertTrue(evalStay.suggestEasierLogging)
    }

    @Test
    fun syncToProbeToAdaptTransitionsAndOptionalQuitGuard() {
        val syncEntered = baseMs + 5 * dayMs
        val syncProfile = HabitProfile(
            phase = HabitPhase.SYNC,
            phaseEnteredAtEpochMs = syncEntered,
            onboardingCompleted = true
        )
        val day6 = closedDay(100, syncEntered, syncEntered + 12 * hourMs)
        val toProbe = machine.evaluate(syncProfile, bioResult(listOf(day6)), emptyList())
        assertTrue(toProbe.changed)
        assertEquals(HabitPhase.PROBE, toProbe.updatedProfile.phase)
        assertEquals(PacePeriod.entries.toSet(), toProbe.activePeriods)
        assertTrue(toProbe.delayMinByPeriod.values.all { it == HabitConfig.PROBE_DELAY_MIN })

        // PROBE needs 3 closed days -> stays PROBE with 2 days
        val probeEntered = baseMs + 6 * dayMs
        val probeProfile = toProbe.updatedProfile.copy(phaseEnteredAtEpochMs = probeEntered)
        val twoDays = (0 until 2).map { i -> closedDay(200L + i * 10, probeEntered + i * dayMs) }
        val stayProbe = machine.evaluate(probeProfile, bioResult(twoDays), emptyList())
        assertEquals(HabitPhase.PROBE, stayProbe.updatedProfile.phase)

        // 3 closed days -> ADAPT with single highest-ranked period
        val threeDays = (0 until 3).map { i -> closedDay(200L + i * 10, probeEntered + i * dayMs) }
        val probeOffers = listOf(
            offer(PacePeriod.P1, HabitOutcome.EARLY, probeEntered + 1 * hourMs, phase = HabitPhase.PROBE),
            offer(PacePeriod.P3, HabitOutcome.SUCCESS, probeEntered + 2 * hourMs, phase = HabitPhase.PROBE)
        )
        val toAdapt = machine.evaluate(probeProfile, bioResult(threeDays), probeOffers)
        assertEquals(HabitPhase.ADAPT, toAdapt.updatedProfile.phase)
        assertEquals(setOf(PacePeriod.P3), toAdapt.activePeriods)

        // ADAPT stays ADAPT when quitDateEpochDay is null
        val adaptProfile = toAdapt.updatedProfile.copy(phaseEnteredAtEpochMs = baseMs + 9 * dayMs)
        val stayAdapt = machine.evaluate(adaptProfile, bioResult(emptyList()), probeOffers)
        assertEquals(HabitPhase.ADAPT, stayAdapt.updatedProfile.phase)

        // ADAPT -> QUIT only when user explicitly sets quitDateEpochDay
        val quitEpochDay = LocalDate.of(2024, 1, 1).toEpochDay()
        val toQuit = machine.evaluate(adaptProfile.copy(quitDateEpochDay = quitEpochDay), bioResult(emptyList()), probeOffers)
        assertEquals(HabitPhase.QUIT, toQuit.updatedProfile.phase)
    }

    @Test
    fun pauseAndRamadanOverlayFreezeTransitions() {
        val days = (0 until 5).map { i -> closedDay(i * 10L + 1, baseMs + i * dayMs) }
        val bio = bioResult(days, goodDaysCount = 5, calendarDaysElapsed = 5)

        val paused = HabitProfile(phase = HabitPhase.BASELINE, paused = true, onboardingCompleted = true)
        val pausedEval = machine.evaluate(paused, bio, emptyList())
        assertFalse(pausedEval.changed)
        assertEquals(HabitPhase.BASELINE, pausedEval.updatedProfile.phase)

        val ramadan = HabitProfile(
            phase = HabitPhase.BASELINE,
            ramadanState = HabitRamadanState.RAMADAN,
            onboardingCompleted = true
        )
        val ramadanEval = machine.evaluate(ramadan, bio, emptyList())
        assertFalse(ramadanEval.changed)
        assertEquals(HabitPhase.BASELINE, ramadanEval.updatedProfile.phase)

        val postRamadan = HabitProfile(
            phase = HabitPhase.BASELINE,
            ramadanState = HabitRamadanState.POST_RAMADAN,
            onboardingCompleted = true
        )
        val postEval = machine.evaluate(postRamadan, bio, emptyList())
        assertFalse(postEval.changed)
        assertEquals(HabitPhase.BASELINE, postEval.updatedProfile.phase)
    }

    @Test
    fun rankPeriodsBreaksTiesUsingCalmPeriod() {
        val t = baseMs
        val tiedOffers = listOf(
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 1_000),
            offer(PacePeriod.P2, HabitOutcome.SUCCESS, t + 2_000),
            offer(PacePeriod.P3, HabitOutcome.SUCCESS, t + 3_000),
            offer(PacePeriod.P4, HabitOutcome.SUCCESS, t + 4_000)
        )
        assertEquals(PacePeriod.P1, PhaseMachine.rankPeriods(tiedOffers, "MORNING").first())
        assertEquals(PacePeriod.P2, PhaseMachine.rankPeriods(tiedOffers, "AFTERNOON").first())
        assertEquals(PacePeriod.P3, PhaseMachine.rankPeriods(tiedOffers, "EVENING").first())
        assertEquals(PacePeriod.P4, PhaseMachine.rankPeriods(tiedOffers, "NIGHT").first())
        assertEquals(PacePeriod.P4, PhaseMachine.rankPeriods(tiedOffers, "الليل").first())
    }

    @Test
    fun expansionThresholdRespectsWaitToleranceAndExpandsEveryTwoClosedDays() {
        assertEquals(0.50, PhaseMachine.expansionThresholdFor(null), 0.0001)
        assertEquals(0.50, PhaseMachine.expansionThresholdFor("MEDIUM"), 0.0001)
        assertEquals(0.60, PhaseMachine.expansionThresholdFor("LOW"), 0.0001)
        assertEquals(0.60, PhaseMachine.expansionThresholdFor("لا أحتمل"), 0.0001)

        val enteredAt = baseMs
        val twoDays = listOf(
            closedDay(1, enteredAt + 1 * hourMs),
            closedDay(20, enteredAt + dayMs + 1 * hourMs)
        )
        // 55% success rate on P1 (11/20): expands with default 0.50, holds with LOW 0.60
        val offers55 = (0 until 20).map { i ->
            val outcome = if (i < 11) HabitOutcome.SUCCESS else HabitOutcome.EARLY
            offer(PacePeriod.P1, outcome, enteredAt + (i + 1) * 60_000L)
        }

        val defaultProfile = HabitProfile(
            phase = HabitPhase.ADAPT,
            phaseEnteredAtEpochMs = enteredAt,
            activePeriods = PhaseMachine.encodeActivePeriods(setOf(PacePeriod.P1)),
            delayMinByPeriod = PhaseMachine.encodeDelayMap(mapOf(PacePeriod.P1 to 5)),
            lastExpandedClosedDayCount = 0,
            lastAdjustedClosedDayStartMs = twoDays.last().startEpochMs,
            waitTolerance = "MEDIUM",
            onboardingCompleted = true
        )
        val expanded = machine.evaluate(defaultProfile, bioResult(twoDays), offers55)
        assertEquals(2, expanded.activePeriods.size)

        val lowTolProfile = defaultProfile.copy(waitTolerance = "لا أحتمل")
        val held = machine.evaluate(lowTolProfile, bioResult(twoDays), offers55)
        assertEquals(1, held.activePeriods.size)
    }

    @Test
    fun adjustDelayUsesLookbackFiveMinThreeAndClampsRange() {
        val t = baseMs

        // Only 2 resolved offers (< 3) -> holds current delay
        val twoOffers = listOf(
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 1_000),
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 2_000)
        )
        assertEquals(10, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, twoOffers, 3))

        // 4/5 = 80% (>= 70%) -> +3 gentle, +5 steady
        val highOffers = listOf(
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 1_000),
            offer(PacePeriod.P1, HabitOutcome.SUCCESS_NOSMOKE, t + 2_000),
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 3_000),
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 4_000),
            offer(PacePeriod.P1, HabitOutcome.EARLY, t + 5_000)
        )
        assertEquals(13, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, highOffers, 3))
        assertEquals(15, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, highOffers, 5))
        // Clamp upper bound 60
        assertEquals(60, PhaseMachine.adjustDelayForPeriod(59, PacePeriod.P1, highOffers, 5))

        // 2/4 = 50% (40..69%) -> hold
        val midOffers = listOf(
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 1_000),
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 2_000),
            offer(PacePeriod.P1, HabitOutcome.EARLY, t + 3_000),
            offer(PacePeriod.P1, HabitOutcome.REFUSED, t + 4_000)
        )
        assertEquals(10, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, midOffers, 3))

        // 1/5 = 20% (< 40%) -> -3 gentle, -5 steady, clamp lower bound 5
        val lowOffers = listOf(
            offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 1_000),
            offer(PacePeriod.P1, HabitOutcome.EARLY, t + 2_000),
            offer(PacePeriod.P1, HabitOutcome.EARLY, t + 3_000),
            offer(PacePeriod.P1, HabitOutcome.REFUSED, t + 4_000),
            offer(PacePeriod.P1, HabitOutcome.EARLY, t + 5_000)
        )
        assertEquals(7, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, lowOffers, 3))
        assertEquals(5, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, lowOffers, 5))
        assertEquals(5, PhaseMachine.adjustDelayForPeriod(6, PacePeriod.P1, lowOffers, 5))

        // Lookback uses only the 5 most recent resolved offers (ignoring 10 older failures)
        val tenOldFailures = (1..10).map { i -> offer(PacePeriod.P1, HabitOutcome.EARLY, t + i * 100L) }
        val fiveNewWins = (1..5).map { i -> offer(PacePeriod.P1, HabitOutcome.SUCCESS, t + 10_000L + i * 100L) }
        assertEquals(13, PhaseMachine.adjustDelayForPeriod(10, PacePeriod.P1, tenOldFailures + fiveNewWins, 3))
    }

    @Test
    fun syncPredictionAccuracyUsesMaxOfTenMinAndQuarterInterval() {
        val pred = baseMs
        // Short 20m interval -> max(10m, 5m) = 10m tolerance
        assertTrue(PhaseMachine.isSyncPredictionAccurate(pred + 10 * 60_000L, pred, 20 * 60_000L))
        assertFalse(PhaseMachine.isSyncPredictionAccurate(pred + 10 * 60_000L + 1L, pred, 20 * 60_000L))

        // Long 80m interval -> max(10m, 20m) = 20m tolerance
        assertTrue(PhaseMachine.isSyncPredictionAccurate(pred - 20 * 60_000L, pred, 80 * 60_000L))
        assertFalse(PhaseMachine.isSyncPredictionAccurate(pred - 20 * 60_000L - 1L, pred, 80 * 60_000L))
    }

    @Test
    fun countClosedDaysAfterUsesStrictGreaterThan() {
        val enteredAt = baseMs + 5 * dayMs
        val boundaryDay = closedDay(idSeed = 100L, startMs = enteredAt - 12 * hourMs, endMs = enteredAt)
        val afterDay = closedDay(idSeed = 110L, startMs = enteredAt - 11 * hourMs, endMs = enteredAt + 1L)

        val syncProfile = HabitProfile(
            phase = HabitPhase.SYNC,
            phaseEnteredAtEpochMs = enteredAt,
            onboardingCompleted = true
        )

        val atBoundary = machine.evaluate(syncProfile, bioResult(listOf(boundaryDay)), emptyList())
        assertEquals(HabitPhase.SYNC, atBoundary.updatedProfile.phase)

        val strictlyAfter = machine.evaluate(syncProfile, bioResult(listOf(afterDay)), emptyList())
        assertEquals(HabitPhase.PROBE, strictlyAfter.updatedProfile.phase)
    }

    @Test
    fun computeDueQuitCheckInUsesLocalTimezone() {
        val prevTz = TimeZone.getDefault()
        try {
            // 2026-01-01 23:30 UTC is already 2026-01-02 02:30 in UTC+3
            TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("UTC+03:00")))
            val quitDate = LocalDate.of(2026, 1, 1) // day 1 check-in due on 2026-01-02
            val nowUtc = LocalDate.of(2026, 1, 1).atTime(23, 30).toInstant(ZoneOffset.UTC)
            val localMachine = PhaseMachine(Clock.fixed(nowUtc, ZoneOffset.UTC))
            val profile = HabitProfile(
                phase = HabitPhase.QUIT,
                quitDateEpochDay = quitDate.toEpochDay(),
                lastQuitCheckInDay = 0,
                onboardingCompleted = true
            )
           val result = localMachine.evaluate(profile, bioResult(emptyList()), emptyList())
           assertEquals(1, result.dueQuitCheckInDay)
        } finally {
            TimeZone.setDefault(prevTz)
        }
    }
}
