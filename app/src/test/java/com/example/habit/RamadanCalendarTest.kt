package com.example.habit

import com.example.habit.data.HabitProfile
import com.example.habit.data.RamadanCities
import com.example.habit.data.SmokeEvent
import com.example.habit.domain.BioDay
import com.example.habit.domain.BioDayResolver
import com.example.habit.domain.PhaseMachine
import com.example.habit.domain.RamadanCalendar
import com.example.habit.domain.RamadanPeriod
import com.example.habit.domain.RamadanPromptType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class RamadanCalendarTest {

    private val damascus = RamadanCities.DEFAULT_CITY // 33.5138, 36.2765

    private fun clockAt(date: LocalDate, hour: Int = 21, minute: Int = 0): Clock {
        val instant = date.atTime(hour, minute).toInstant(ZoneOffset.UTC)
        return Clock.fixed(instant, ZoneOffset.UTC)
    }

    private fun closedDay(idSeed: Long, startMs: Long, count: Int): BioDay {
        val events = (0 until count).map { i ->
            SmokeEvent(
                id = idSeed + i,
                atEpochMs = startMs + i * 30 * 60_000L,
                zoneOffsetSec = 0,
                source = HabitSource.APP,
                estimated = false,
                mode = HabitMode.POST_RAMADAN
            )
        }
        return BioDay(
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
    }

    @Test
    fun offlineHijrahDatesAndCitiesCatalogAreCompleteAndSearchable() {
        val cal = RamadanCalendar(clockAt(LocalDate.of(2027, 2, 1)))
        val r1448 = cal.ramadanStartDate(1448)
        // HijrahDate (Umm al-Qura) 1 Ramadan 1448 falls in early Feb 2027 (~Feb 8)
        assertEquals(2027, r1448.year)
        assertEquals(2, r1448.monthValue)
        assertTrue("Expected early Feb 2027 for 1 Ramadan 1448, got $r1448", r1448.dayOfMonth in 6..10)

        assertEquals(12, RamadanCities.SYRIAN_CITIES.size)
        assertEquals(16, RamadanCities.ARAB_CAPITALS.size)
        assertEquals(28, RamadanCities.ALL.size)
        assertTrue(RamadanCities.search("دمشق").any { it.key == "damascus" })
        assertTrue(RamadanCities.search("aleppo").any { it.key == "aleppo" })
        assertTrue(RamadanCities.search("عمان").any { it.key == "amman" })
        assertTrue(RamadanCities.search("القاهره").any { it.key == "cairo" })
    }

    @Test
    fun confirmationRetriesRMinus2ThenRMinus1ThenRMaxThreeAndAutoAdopts() {
        val baseCal = RamadanCalendar(clockAt(LocalDate.of(2027, 2, 1)))
        val rDate = baseCal.ramadanStartDate(1448)
        val rMinus2 = rDate.minusDays(2)
        val rMinus1 = rDate.minusDays(1)

        var profile = HabitProfile(onboardingCompleted = true, phase = HabitPhase.ADAPT)

        // R-2 at 21:00 -> prompt #1
        val cal1 = RamadanCalendar(clockAt(rMinus2, 21, 0))
        assertEquals(RamadanPromptType.RAMADAN_CONFIRM, cal1.evaluatePrompt(profile, rMinus2, 21, 0))
        // Before 21:00 -> NONE
        assertEquals(RamadanPromptType.NONE, cal1.evaluatePrompt(profile, rMinus2, 20, 59))
        profile = cal1.onRamadanConfirmNotYet(profile, rMinus2)
        assertEquals(1, profile.ramadanPromptAttempts)
        assertEquals(HabitRamadanState.NONE, profile.ramadanState)
        // Same day already prompted -> NONE
        assertEquals(RamadanPromptType.NONE, cal1.evaluatePrompt(profile, rMinus2, 22, 0))

        // R-1 at 21:00 -> prompt #2
        val cal2 = RamadanCalendar(clockAt(rMinus1, 21, 0))
        assertEquals(RamadanPromptType.RAMADAN_CONFIRM, cal2.evaluatePrompt(profile, rMinus1, 21, 0))
        profile = cal2.onRamadanConfirmNotYet(profile, rMinus1)
        assertEquals(2, profile.ramadanPromptAttempts)
        assertEquals(HabitRamadanState.NONE, profile.ramadanState)

        // R at 21:00 -> prompt #3; "ليس بعد" exhausts max 3 -> auto-adopts with manual override flag
        val cal3 = RamadanCalendar(clockAt(rDate, 21, 0))
        assertEquals(RamadanPromptType.RAMADAN_CONFIRM, cal3.evaluatePrompt(profile, rDate, 21, 0))
        profile = cal3.onRamadanConfirmNotYet(profile, rDate)
        assertEquals(HabitRamadanState.RAMADAN, profile.ramadanState)
        assertTrue(profile.ramadanConfirmedAuto)
        assertEquals(rDate.toEpochDay(), profile.ramadanStartEpochDay)

        // Manual override clears cleanly
        val cleared = cal3.manualClearRamadanOverlay(profile)
        assertEquals(HabitRamadanState.NONE, cleared.ramadanState)
        assertFalse(cleared.ramadanConfirmedAuto)
    }

    @Test
    fun confirmYesEnablesRamadanNextDayAndOptOutSuppressesEntireHijriYear() {
        val baseCal = RamadanCalendar(clockAt(LocalDate.of(2027, 2, 1)))
        val rDate = baseCal.ramadanStartDate(1448)
        val rMinus2 = rDate.minusDays(2)
        val cal = RamadanCalendar(clockAt(rMinus2, 21, 0))

        val baseProfile = HabitProfile(
            onboardingCompleted = true,
            phase = HabitPhase.ADAPT,
            delayMinByPeriod = "P1:15,P2:10"
        )

        // "نعم" -> RAMADAN starts next day, saves pre-Ramadan snapshot
        val yesProfile = cal.onRamadanConfirmYes(baseProfile, rMinus2, baselineMedianCount = 12)
        assertEquals(HabitRamadanState.RAMADAN, yesProfile.ramadanState)
        assertEquals(rMinus2.plusDays(1).toEpochDay(), yesProfile.ramadanStartEpochDay)
        assertEquals(HabitPhase.ADAPT, yesProfile.preRamadanPhase)
        assertEquals(12, yesProfile.preRamadanBaselineMedian)
        assertEquals("P1:15,P2:10", yesProfile.preRamadanDelayMinByPeriod)
        assertFalse(yesProfile.ramadanMaghribConfirmed)

        // "لا أصوم" -> OPT_OUT_1448, no repeat prompts across R-2, R-1, R, mid-Ramadan
        val optOut = cal.onRamadanOptOut(baseProfile, 1448)
        assertEquals("OPT_OUT_1448", optOut.ramadanState)
        assertEquals(RamadanPromptType.NONE, cal.evaluatePrompt(optOut, rMinus2, 21, 0))
        assertEquals(RamadanPromptType.NONE, cal.evaluatePrompt(optOut, rDate.minusDays(1), 21, 0))
        assertEquals(RamadanPromptType.NONE, cal.evaluatePrompt(optOut, rDate, 21, 0))
        assertEquals(RamadanPromptType.NONE, cal.evaluatePrompt(optOut, rDate.plusDays(5), 21, 0))
    }

    @Test
    fun mirroredEidConfirmationTransitionsToPostRamadan() {
        val baseCal = RamadanCalendar(clockAt(LocalDate.of(2027, 2, 1)))
        val rDate = baseCal.ramadanStartDate(1448)
        val sDate = baseCal.shawwalStartDate(1448)

        var profile = HabitProfile(
            onboardingCompleted = true,
            phase = HabitPhase.ADAPT,
            ramadanState = HabitRamadanState.RAMADAN,
            ramadanHijriYear = 1448,
            ramadanStartEpochDay = rDate.toEpochDay()
        )

        val calS2 = RamadanCalendar(clockAt(sDate.minusDays(2), 21, 0))
        assertEquals(RamadanPromptType.EID_CONFIRM, calS2.evaluatePrompt(profile, sDate.minusDays(2), 21, 0))
        profile = calS2.onEidConfirmNotYet(profile, sDate.minusDays(2))
        assertEquals(1, profile.eidPromptAttempts)

        val calS1 = RamadanCalendar(clockAt(sDate.minusDays(1), 21, 0))
        assertEquals(RamadanPromptType.EID_CONFIRM, calS1.evaluatePrompt(profile, sDate.minusDays(1), 21, 0))
        profile = calS1.onEidConfirmYes(profile, sDate.minusDays(1))
        assertEquals(HabitRamadanState.POST_RAMADAN, profile.ramadanState)
        assertEquals(sDate.minusDays(1).toEpochDay(), profile.postRamadanStartEpochDay)
    }

    @Test
    fun maghribToFajrPeriodsR1R2R3SilentNightsAndDaytimeExclusion() {
        val rDate = LocalDate.of(2027, 2, 8)
        val cal = RamadanCalendar(clockAt(rDate.plusDays(2), 12, 0))
        val window = cal.nightWindowStartingOn(rDate, damascus.lat, damascus.lon)

        assertTrue(window.nextFajrEpochMs > window.maghribEpochMs)

        // R1: 0–2h after Maghrib
        assertEquals(RamadanPeriod.R1, RamadanCalendar.ramadanPeriodFor(window.maghribEpochMs, window.maghribEpochMs, window.nextFajrEpochMs))
        assertEquals(RamadanPeriod.R1, RamadanCalendar.ramadanPeriodFor(window.maghribEpochMs + 119 * 60_000L, window.maghribEpochMs, window.nextFajrEpochMs))
        // R2: 2–5h after Maghrib
        assertEquals(RamadanPeriod.R2, RamadanCalendar.ramadanPeriodFor(window.maghribEpochMs + 2 * 3600_000L, window.maghribEpochMs, window.nextFajrEpochMs))
        // R3: 5h after Maghrib until Fajr
        assertEquals(RamadanPeriod.R3, RamadanCalendar.ramadanPeriodFor(window.maghribEpochMs + 5 * 3600_000L, window.maghribEpochMs, window.nextFajrEpochMs))
        // At/after Fajr -> null (daytime fast)
        assertNull(RamadanCalendar.ramadanPeriodFor(window.nextFajrEpochMs, window.maghribEpochMs, window.nextFajrEpochMs))

        // First 3 nights silent, Night 4+ enables delay offers
        assertFalse(RamadanCalendar.isDelayAllowedInRamadan(1))
        assertFalse(RamadanCalendar.isDelayAllowedInRamadan(3))
        assertTrue(RamadanCalendar.isDelayAllowedInRamadan(4))

        // Daytime event excluded from Ramadan night counts in BioDayResolver.resolveRamadanNights
        val daySun = cal.sunTimesFor(rDate, damascus.lat, damascus.lon)
        val daytimeMs = daySun.fajrEpochMs + 3 * 3600_000L
        assertTrue(cal.isDaytimeFast(daytimeMs, damascus.lat, damascus.lon, ZoneOffset.UTC))

        val events = listOf(
            SmokeEvent(id = 1, atEpochMs = daytimeMs, zoneOffsetSec = 0, source = HabitSource.APP, estimated = false, mode = HabitMode.RAMADAN),
            SmokeEvent(id = 2, atEpochMs = window.maghribEpochMs + 30 * 60_000L, zoneOffsetSec = 0, source = HabitSource.APP, estimated = false, mode = HabitMode.RAMADAN),
            SmokeEvent(id = 3, atEpochMs = window.maghribEpochMs + 3 * 3600_000L, zoneOffsetSec = 0, source = HabitSource.APP, estimated = false, mode = HabitMode.RAMADAN)
        )
        val resolved = BioDayResolver(clockAt(rDate.plusDays(2), 12, 0))
            .resolveRamadanNights(events, damascus.lat, damascus.lon, cal)
        assertEquals(1, resolved.days.size)
        assertEquals(2, resolved.days.first().loggedCount)
    }

    @Test
    fun postRamadanLowerAdoptsNewBaselineAndEqualOrHigherRevertsMinusOneStep() {
        val cal = RamadanCalendar(clockAt(LocalDate.of(2027, 3, 15), 12, 0))
        val baseMs = 1_800_000_000_000L

        val basePostProfile = HabitProfile(
            onboardingCompleted = true,
            phase = HabitPhase.ADAPT,
            ramadanState = HabitRamadanState.POST_RAMADAN,
            preRamadanPhase = HabitPhase.ADAPT,
            preRamadanBaselineMedian = 12,
            paceStyle = HabitPaceStyle.GENTLE_3,
            preRamadanDelayMinByPeriod = "P1:10,P2:6",
            delayMinByPeriod = "P1:10,P2:6"
        )

        // Lower post-Eid median (9 < 12) -> adopts new baseline
        val lowerDays = listOf(
            closedDay(1, baseMs, 8),
            closedDay(20, baseMs + 86_400_000L, 9),
            closedDay(40, baseMs + 2 * 86_400_000L, 10)
        )
        val adopted = cal.evaluatePostRamadanCompletion(basePostProfile, lowerDays)
        assertTrue(adopted.ready)
        assertEquals(true, adopted.adoptedNewBaseline)
        assertEquals(9, adopted.postMedianCount)
        assertEquals(HabitRamadanState.NONE, adopted.updatedProfile.ramadanState)
        assertEquals(HabitPhase.ADAPT, adopted.updatedProfile.phase)

        // Equal or higher median (12 >= 12) -> reverts with -1 step (GENTLE_3 = -3m), floor at 5m
        val equalDays = listOf(
            closedDay(1, baseMs, 12),
            closedDay(20, baseMs + 86_400_000L, 12),
            closedDay(40, baseMs + 2 * 86_400_000L, 14)
        )
        val reverted = cal.evaluatePostRamadanCompletion(basePostProfile, equalDays)
        assertTrue(reverted.ready)
        assertEquals(false, reverted.adoptedNewBaseline)
        assertEquals(HabitRamadanState.NONE, reverted.updatedProfile.ramadanState)
        val newDelays = PhaseMachine.decodeDelayMap(reverted.updatedProfile.delayMinByPeriod)
        assertEquals(7, newDelays[com.example.habit.domain.PacePeriod.P1]) // 10 - 3 = 7
        assertEquals(5, newDelays[com.example.habit.domain.PacePeriod.P2]) // 6 - 3 clamped to 5
    }

    @Test
    fun edgeCasesBaselineRestartAndMidRamadanEntry() {
        val baseCal = RamadanCalendar(clockAt(LocalDate.of(2027, 2, 18), 12, 0))
        val rDate = baseCal.ramadanStartDate(1448)
        val baseMs = 1_800_000_000_000L
        val threeDays = listOf(
            closedDay(1, baseMs, 5),
            closedDay(20, baseMs + 86_400_000L, 6),
            closedDay(40, baseMs + 2 * 86_400_000L, 7)
        )

        // Entered Ramadan while in BASELINE -> after Eid restarts BASELINE cleanly
        val fromBaseline = HabitProfile(
            onboardingCompleted = true,
            phase = HabitPhase.BASELINE,
            ramadanState = HabitRamadanState.POST_RAMADAN,
            preRamadanPhase = HabitPhase.BASELINE,
            phaseEnteredAtEpochMs = baseMs - 5 * 86_400_000L
        )
        val restarted = baseCal.evaluatePostRamadanCompletion(fromBaseline, threeDays)
        assertTrue(restarted.ready)
        assertTrue(restarted.restartedBaseline)
        assertEquals(HabitPhase.BASELINE, restarted.updatedProfile.phase)
        assertEquals(HabitRamadanState.NONE, restarted.updatedProfile.ramadanState)
        assertNull(restarted.updatedProfile.phaseEnteredAtEpochMs)

        // Installed mid-Ramadan -> flagged ramadanMidEntry = true; clears cleanly after Eid
        val midDate = rDate.plusDays(10)
        val midProfile = baseCal.manualSetRamadanActive(
            HabitProfile(onboardingCompleted = true, phase = HabitPhase.ADAPT),
            startDate = midDate
        )
        assertTrue(midProfile.ramadanMidEntry)
        val postMid = baseCal.evaluatePostRamadanCompletion(
            midProfile.copy(ramadanState = HabitRamadanState.POST_RAMADAN),
            threeDays
        )
        assertTrue(postMid.ready)
        assertEquals(HabitRamadanState.NONE, postMid.updatedProfile.ramadanState)
        assertEquals(HabitPhase.ADAPT, postMid.updatedProfile.phase)
        assertFalse(postMid.updatedProfile.ramadanMidEntry)
        assertNotNull(postMid.postMedianCount)
    }

    @Test
    fun postRamadanAdoptionPreservesLowerBaselineMedian() {
        val cal = RamadanCalendar(clockAt(LocalDate.of(2027, 3, 15), 12, 0))
        val baseMs = 1_800_000_000_000L
        val profile = HabitProfile(
            onboardingCompleted = true,
            phase = HabitPhase.ADAPT,
            ramadanState = HabitRamadanState.POST_RAMADAN,
            preRamadanPhase = HabitPhase.ADAPT,
            preRamadanBaselineMedian = 12
        )
        val lowerDays = listOf(
            closedDay(1, baseMs, 8),
            closedDay(20, baseMs + 86_400_000L, 9),
            closedDay(40, baseMs + 2 * 86_400_000L, 10)
        )
        val adopted = cal.evaluatePostRamadanCompletion(profile, lowerDays)
        assertTrue(adopted.ready)
        assertEquals(true, adopted.adoptedNewBaseline)
        assertEquals(9, adopted.postMedianCount)
        assertEquals(adopted.postMedianCount, adopted.updatedProfile.preRamadanBaselineMedian)
    }

    @Test
    fun ramadanThirdPromptShownBeforeAutoAdopt() {
        val baseCal = RamadanCalendar(clockAt(LocalDate.of(2027, 2, 1)))
        val rDate = baseCal.ramadanStartDate(1448)
        val rPlus1 = rDate.plusDays(1)
        val rMinus1 = rDate.minusDays(1)

        var profile = HabitProfile(
            onboardingCompleted = true,
            phase = HabitPhase.ADAPT,
            ramadanPromptAttempts = 2,
            ramadanLastPromptEpochDay = rMinus1.toEpochDay()
        )

        val calR = RamadanCalendar(clockAt(rDate, 21, 0))
        assertEquals(RamadanPromptType.RAMADAN_CONFIRM, calR.evaluatePrompt(profile, rDate, 21, 0))

        profile = calR.recordRamadanPromptShown(profile, rDate)
        assertEquals(RamadanPromptType.NONE, calR.evaluatePrompt(profile, rDate, 22, 0))

        val calRPlus1 = RamadanCalendar(clockAt(rPlus1, 21, 0))
        assertEquals(RamadanPromptType.AUTO_ADOPT_RAMADAN, calRPlus1.evaluatePrompt(profile, rPlus1, 21, 0))
    }
}
