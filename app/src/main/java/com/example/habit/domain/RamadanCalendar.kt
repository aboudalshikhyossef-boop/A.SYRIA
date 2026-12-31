package com.example.habit.domain

import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.example.habit.HabitConfig
import com.example.habit.HabitPhase
import com.example.habit.HabitRamadanState
import com.example.habit.data.HabitProfile
import com.example.prayer.PrayerCalculation
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.max

enum class RamadanPeriod {
    R1, // 0–2h after Maghrib
    R2, // 2–5h after Maghrib
    R3  // 5h after Maghrib until Fajr
}

enum class RamadanPromptType {
    NONE,
    RAMADAN_CONFIRM,
    EID_CONFIRM,
    AUTO_ADOPT_RAMADAN,
    AUTO_ADOPT_EID
}

data class RamadanSunTimes(
    val date: LocalDate,
    val fajrEpochMs: Long,
    val maghribEpochMs: Long
)

data class RamadanNightWindow(
    val nightDate: LocalDate,
    val maghribEpochMs: Long,
    val nextFajrEpochMs: Long
)

data class PostRamadanResult(
    val ready: Boolean,
    val updatedProfile: HabitProfile,
    val adoptedNewBaseline: Boolean? = null,
    val restartedBaseline: Boolean = false,
    val postMedianCount: Int? = null,
    val preMedianCount: Int? = null
)

/**
 * Pure Kotlin offline Ramadan & Eid calendar and state logic (ZERO Android imports).
 * Reuses built-in Umm al-Qura `java.time.chrono.HijrahDate` and the app's existing
 * `PrayerTimes` + `PrayerCalculation.parameters()`.
 */
class RamadanCalendar(
    private val clock: Clock = Clock.systemDefaultZone()
) {

    fun todayLocal(zoneId: ZoneId = clock.zone): LocalDate {
        return Instant.now(clock).atZone(zoneId).toLocalDate()
    }

    fun activeHijriYear(date: LocalDate = todayLocal()): Int {
        return HijrahDate.from(date).get(ChronoField.YEAR)
    }

    fun hijriMonth(date: LocalDate): Int {
        return HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR)
    }

    fun ramadanStartDate(hijriYear: Int): LocalDate {
        return LocalDate.from(HijrahDate.of(hijriYear, 9, 1))
    }

    fun shawwalStartDate(hijriYear: Int): LocalDate {
        return LocalDate.from(HijrahDate.of(hijriYear, 10, 1))
    }

    fun confirmationDates(anchorDate: LocalDate): List<LocalDate> {
        return listOf(
            anchorDate.minusDays(2),
            anchorDate.minusDays(1),
            anchorDate
        )
    }

    fun sunTimesFor(
        date: LocalDate,
        lat: Double,
        lon: Double
    ): RamadanSunTimes {
        val coordinates = Coordinates(lat, lon)
        val components = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        val params = PrayerCalculation.parameters()
        val pt = PrayerTimes(coordinates, components, params)
        val fajrMs = (pt.fajr.time / 60_000L) * 60_000L
        val maghribMs = (pt.maghrib.time / 60_000L) * 60_000L
        return RamadanSunTimes(
            date = date,
            fajrEpochMs = fajrMs,
            maghribEpochMs = maghribMs
        )
    }

    fun nightWindowStartingOn(
        date: LocalDate,
        lat: Double,
        lon: Double
    ): RamadanNightWindow {
        val evening = sunTimesFor(date, lat, lon)
        val nextMorning = sunTimesFor(date.plusDays(1), lat, lon)
        return RamadanNightWindow(
            nightDate = date,
            maghribEpochMs = evening.maghribEpochMs,
            nextFajrEpochMs = nextMorning.fajrEpochMs
        )
    }

    /**
     * Returns true when [epochMs] falls during the daytime fast (between Fajr and Maghrib).
     */
    fun isDaytimeFast(
        epochMs: Long,
        lat: Double,
        lon: Double,
        zoneId: ZoneId = clock.zone
    ): Boolean {
        val date = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
        val sun = sunTimesFor(date, lat, lon)
        return epochMs in sun.fajrEpochMs until sun.maghribEpochMs
    }

    fun evaluatePrompt(
        profile: HabitProfile,
        today: LocalDate = todayLocal(),
        nowHour: Int = Instant.now(clock).atZone(clock.zone).hour,
        nowMinute: Int = Instant.now(clock).atZone(clock.zone).minute
    ): RamadanPromptType {
        if (profile.paused || !profile.onboardingCompleted) return RamadanPromptType.NONE

        val afterConfirmTime = nowHour > HabitConfig.RAMADAN_CONFIRM_HOUR_LOCAL ||
            (nowHour == HabitConfig.RAMADAN_CONFIRM_HOUR_LOCAL && nowMinute >= HabitConfig.RAMADAN_CONFIRM_MINUTE_LOCAL)
        if (!afterConfirmTime) return RamadanPromptType.NONE

        val hijriYear = activeHijriYear(today)
        val todayEpoch = today.toEpochDay()

        // Opted out for this entire Hijri year -> never prompt again
        if (HabitRamadanState.isOptedOutForYear(profile.ramadanState, hijriYear)) {
            return RamadanPromptType.NONE
        }

        // Entering Ramadan confirmation flow (R-2, R-1, R)
        if (profile.ramadanState == HabitRamadanState.NONE ||
            (profile.ramadanState.startsWith(HabitRamadanState.OPT_OUT_PREFIX) &&
                !HabitRamadanState.isOptedOutForYear(profile.ramadanState, hijriYear))
        ) {
            val rDate = ramadanStartDate(hijriYear)
            val window = confirmationDates(rDate)
            val attempts = if (profile.ramadanHijriYear == hijriYear) profile.ramadanPromptAttempts else 0
            if (today in window) {
                if (profile.ramadanHijriYear == hijriYear && profile.ramadanLastPromptEpochDay == todayEpoch) {
                    return RamadanPromptType.NONE
                }
                if (attempts >= HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS) {
                    return RamadanPromptType.AUTO_ADOPT_RAMADAN
                }
                return RamadanPromptType.RAMADAN_CONFIRM
            }
            // Past R (or max attempts after window) without confirmation and not opted out
            if (attempts >= HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS ||
                (today.isAfter(rDate) && hijriMonth(today) == 9)
            ) {
                return RamadanPromptType.AUTO_ADOPT_RAMADAN
            }
            return RamadanPromptType.NONE
        }

        // Eid confirmation flow (S-2, S-1, S) while in RAMADAN
        if (profile.ramadanState == HabitRamadanState.RAMADAN) {
            val ramadanYear = profile.ramadanHijriYear ?: hijriYear
            val shawwalDate = shawwalStartDate(ramadanYear)
            val window = confirmationDates(shawwalDate)
            if (profile.eidPromptAttempts >= HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS) {
                return RamadanPromptType.AUTO_ADOPT_EID
            }
            if (today in window) {
                if (profile.eidLastPromptEpochDay == todayEpoch) {
                    return RamadanPromptType.NONE
                }
                return RamadanPromptType.EID_CONFIRM
            }
            if (today.isAfter(shawwalDate)) {
                return RamadanPromptType.AUTO_ADOPT_EID
            }
        }

        return RamadanPromptType.NONE
    }

    fun recordRamadanPromptShown(
        profile: HabitProfile,
        today: LocalDate = todayLocal()
    ): HabitProfile {
        val hijriYear = activeHijriYear(today)
        val prevAttempts = if (profile.ramadanHijriYear == hijriYear) profile.ramadanPromptAttempts else 0
        return profile.copy(
            ramadanHijriYear = hijriYear,
            ramadanPromptAttempts = (prevAttempts + 1).coerceAtMost(HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS),
            ramadanLastPromptEpochDay = today.toEpochDay()
        )
    }

    fun recordEidPromptShown(
        profile: HabitProfile,
        today: LocalDate = todayLocal()
    ): HabitProfile {
        return profile.copy(
            eidPromptAttempts = (profile.eidPromptAttempts + 1).coerceAtMost(HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS),
            eidLastPromptEpochDay = today.toEpochDay()
        )
    }

    fun onRamadanConfirmYes(
        profile: HabitProfile,
        today: LocalDate = todayLocal(),
        baselineMedianCount: Int? = null
    ): HabitProfile {
        val hijriYear = activeHijriYear(today)
        val startDate = today.plusDays(1)
        val midEntry = isMidRamadanEntry(startDate, hijriYear)
        return profile.copy(
            ramadanState = HabitRamadanState.RAMADAN,
            ramadanHijriYear = hijriYear,
            ramadanStartEpochDay = startDate.toEpochDay(),
            ramadanConfirmedAuto = false,
            ramadanPromptAttempts = 0,
            ramadanLastPromptEpochDay = today.toEpochDay(),
            eidPromptAttempts = 0,
            eidLastPromptEpochDay = null,
            ramadanMaghribConfirmed = false,
            preRamadanPhase = profile.phase,
            preRamadanBaselineMedian = baselineMedianCount ?: profile.preRamadanBaselineMedian,
            preRamadanDelayMinByPeriod = profile.delayMinByPeriod,
            postRamadanStartEpochDay = null,
            ramadanMidEntry = midEntry
        )
    }

    fun onRamadanConfirmNotYet(
        profile: HabitProfile,
        today: LocalDate = todayLocal(),
        baselineMedianCount: Int? = null
    ): HabitProfile {
        val hijriYear = activeHijriYear(today)
        val rDate = ramadanStartDate(hijriYear)
        val priorAttempts = if (profile.ramadanHijriYear == hijriYear) profile.ramadanPromptAttempts else 0
        val alreadyCountedToday = profile.ramadanHijriYear == hijriYear &&
            profile.ramadanLastPromptEpochDay == today.toEpochDay()
        val attempts = if (alreadyCountedToday) priorAttempts else priorAttempts + 1

        return if (attempts >= HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS && !today.isBefore(rDate)) {
            autoAdoptRamadan(profile, rDate, hijriYear, baselineMedianCount)
        } else {
            profile.copy(
                ramadanHijriYear = hijriYear,
                ramadanPromptAttempts = attempts.coerceAtMost(HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS),
                ramadanLastPromptEpochDay = today.toEpochDay()
            )
        }
    }

    fun autoAdoptRamadan(
        profile: HabitProfile,
        calculatedStartDate: LocalDate = ramadanStartDate(activeHijriYear()),
        hijriYear: Int = activeHijriYear(calculatedStartDate),
        baselineMedianCount: Int? = null
    ): HabitProfile {
        val today = todayLocal()
        val effectiveStart = if (today.isAfter(calculatedStartDate)) today else calculatedStartDate
        return profile.copy(
            ramadanState = HabitRamadanState.RAMADAN,
            ramadanHijriYear = hijriYear,
            ramadanStartEpochDay = effectiveStart.toEpochDay(),
            ramadanConfirmedAuto = true,
            ramadanMaghribConfirmed = false,
            eidPromptAttempts = 0,
            eidLastPromptEpochDay = null,
            preRamadanPhase = profile.phase,
            preRamadanBaselineMedian = baselineMedianCount ?: profile.preRamadanBaselineMedian,
            preRamadanDelayMinByPeriod = profile.delayMinByPeriod,
            postRamadanStartEpochDay = null,
            ramadanMidEntry = isMidRamadanEntry(effectiveStart, hijriYear)
        )
    }

    fun onRamadanOptOut(
        profile: HabitProfile,
        hijriYear: Int = activeHijriYear()
    ): HabitProfile {
        return profile.copy(
            ramadanState = HabitRamadanState.optOutForYear(hijriYear),
            ramadanHijriYear = hijriYear,
            ramadanPromptAttempts = 0,
            ramadanConfirmedAuto = false
        )
    }

    fun onEidConfirmYes(
        profile: HabitProfile,
        today: LocalDate = todayLocal()
    ): HabitProfile {
        return profile.copy(
            ramadanState = HabitRamadanState.POST_RAMADAN,
            postRamadanStartEpochDay = today.toEpochDay(),
            ramadanConfirmedAuto = false,
            eidPromptAttempts = 0,
            eidLastPromptEpochDay = today.toEpochDay()
        )
    }

    fun onEidConfirmNotYet(
        profile: HabitProfile,
        today: LocalDate = todayLocal()
    ): HabitProfile {
        val ramadanYear = profile.ramadanHijriYear ?: activeHijriYear(today)
        val shawwalDate = shawwalStartDate(ramadanYear)
        val alreadyCountedToday = profile.eidLastPromptEpochDay == today.toEpochDay()
        val attempts = if (alreadyCountedToday) profile.eidPromptAttempts else profile.eidPromptAttempts + 1

        return if (attempts >= HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS && !today.isBefore(shawwalDate)) {
            autoAdoptEid(profile, shawwalDate)
        } else {
            profile.copy(
                eidPromptAttempts = attempts.coerceAtMost(HabitConfig.RAMADAN_CONFIRM_MAX_ATTEMPTS),
                eidLastPromptEpochDay = today.toEpochDay()
            )
        }
    }

    fun autoAdoptEid(
        profile: HabitProfile,
        eidDate: LocalDate = shawwalStartDate(profile.ramadanHijriYear ?: activeHijriYear())
    ): HabitProfile {
        return profile.copy(
            ramadanState = HabitRamadanState.POST_RAMADAN,
            postRamadanStartEpochDay = eidDate.toEpochDay(),
            ramadanConfirmedAuto = true,
            eidPromptAttempts = 0
        )
    }

    fun evaluatePostRamadanCompletion(
        profile: HabitProfile,
        postRamadanClosedDays: List<BioDay>
    ): PostRamadanResult {
        if (profile.ramadanState != HabitRamadanState.POST_RAMADAN) {
            return PostRamadanResult(ready = false, updatedProfile = profile)
        }
        if (postRamadanClosedDays.size < HabitConfig.POST_RAMADAN_DAYS) {
            return PostRamadanResult(ready = false, updatedProfile = profile)
        }

        val lastThree = postRamadanClosedDays.takeLast(HabitConfig.POST_RAMADAN_DAYS)
        val postMedian = PaceEngine.median(lastThree.map { it.loggedCount.toLong() })?.toInt() ?: 0
        val prePhase = profile.preRamadanPhase ?: profile.phase
        val preMedian = profile.preRamadanBaselineMedian

        // Edge case: entered Ramadan while in BASELINE -> preserve historical data, restart BASELINE cleanly
        if (prePhase == HabitPhase.BASELINE) {
            return PostRamadanResult(
                ready = true,
                updatedProfile = profile.copy(
                    phase = HabitPhase.BASELINE,
                    ramadanState = HabitRamadanState.NONE,
                    phaseEnteredAtEpochMs = null,
                    lowConfidence = false,
                    ramadanStartEpochDay = null,
                    postRamadanStartEpochDay = null,
                    preRamadanPhase = null,
                    preRamadanBaselineMedian = null,
                    preRamadanDelayMinByPeriod = null,
                    ramadanMidEntry = false
                ),
                adoptedNewBaseline = false,
                restartedBaseline = true,
                postMedianCount = postMedian,
                preMedianCount = preMedian
            )
        }

        // Edge case: installed/activated mid-Ramadan -> return cleanly to saved normal phase
        if (profile.ramadanMidEntry || preMedian == null) {
            return PostRamadanResult(
                ready = true,
                updatedProfile = profile.copy(
                    phase = prePhase,
                    ramadanState = HabitRamadanState.NONE,
                    ramadanStartEpochDay = null,
                    postRamadanStartEpochDay = null,
                    preRamadanPhase = null,
                    preRamadanBaselineMedian = null,
                    preRamadanDelayMinByPeriod = null,
                    ramadanMidEntry = false
                ),
                adoptedNewBaseline = false,
                postMedianCount = postMedian,
                preMedianCount = preMedian
            )
        }

        return if (postMedian < preMedian) {
            // Lower than pre-Ramadan -> adopt post-Eid data as new baseline
            PostRamadanResult(
                ready = true,
                updatedProfile = profile.copy(
                    phase = prePhase,
                    ramadanState = HabitRamadanState.NONE,
                    preRamadanBaselineMedian = postMedian,
                    ramadanStartEpochDay = null,
                    postRamadanStartEpochDay = null,
                    preRamadanPhase = null,
                    preRamadanDelayMinByPeriod = null,
                    ramadanMidEntry = false
                ),
                adoptedNewBaseline = true,
                postMedianCount = postMedian,
                preMedianCount = preMedian
            )
        } else {
            // Equal or higher -> revert to pre-Ramadan baseline with delay minus 1 step (floor 5m)
            val step = PhaseMachine.stepSizeFor(profile.paceStyle)
            val preDelays = PhaseMachine.decodeDelayMap(profile.preRamadanDelayMinByPeriod)
                .ifEmpty { PhaseMachine.decodeDelayMap(profile.delayMinByPeriod) }
            val lowered = preDelays.mapValues { (_, delayMin) ->
                (delayMin - step).coerceAtLeast(HabitConfig.MIN_DELAY_MIN)
            }
            val encodedDelays = if (lowered.isEmpty()) {
                profile.delayMinByPeriod
            } else {
                PhaseMachine.encodeDelayMap(lowered)
            }
            PostRamadanResult(
                ready = true,
                updatedProfile = profile.copy(
                    phase = prePhase,
                    ramadanState = HabitRamadanState.NONE,
                    delayMinByPeriod = encodedDelays,
                    ramadanStartEpochDay = null,
                    postRamadanStartEpochDay = null,
                    preRamadanPhase = null,
                    preRamadanBaselineMedian = null,
                    preRamadanDelayMinByPeriod = null,
                    ramadanMidEntry = false
                ),
                adoptedNewBaseline = false,
                postMedianCount = postMedian,
                preMedianCount = preMedian
            )
        }
    }

    fun manualSetRamadanActive(
        profile: HabitProfile,
        startDate: LocalDate = todayLocal(),
        baselineMedianCount: Int? = null
    ): HabitProfile {
        val hijriYear = activeHijriYear(startDate)
        return profile.copy(
            ramadanState = HabitRamadanState.RAMADAN,
            ramadanHijriYear = hijriYear,
            ramadanStartEpochDay = startDate.toEpochDay(),
            ramadanConfirmedAuto = false,
            ramadanMaghribConfirmed = false,
            eidPromptAttempts = 0,
            eidLastPromptEpochDay = null,
            preRamadanPhase = profile.preRamadanPhase ?: profile.phase,
            preRamadanBaselineMedian = baselineMedianCount ?: profile.preRamadanBaselineMedian,
            preRamadanDelayMinByPeriod = profile.preRamadanDelayMinByPeriod ?: profile.delayMinByPeriod,
            postRamadanStartEpochDay = null,
            ramadanMidEntry = isMidRamadanEntry(startDate, hijriYear)
        )
    }

    fun manualSetPostRamadan(
        profile: HabitProfile,
        startDate: LocalDate = todayLocal()
    ): HabitProfile {
        return profile.copy(
            ramadanState = HabitRamadanState.POST_RAMADAN,
            postRamadanStartEpochDay = startDate.toEpochDay(),
            ramadanConfirmedAuto = false,
            eidPromptAttempts = 0
        )
    }

    fun manualClearRamadanOverlay(profile: HabitProfile): HabitProfile {
        return profile.copy(
            ramadanState = HabitRamadanState.NONE,
            ramadanStartEpochDay = null,
            postRamadanStartEpochDay = null,
            ramadanConfirmedAuto = false,
            ramadanPromptAttempts = 0,
            ramadanLastPromptEpochDay = null,
            eidPromptAttempts = 0,
            eidLastPromptEpochDay = null,
            ramadanMaghribConfirmed = false,
            ramadanMidEntry = false
        )
    }

    private fun isMidRamadanEntry(startDate: LocalDate, hijriYear: Int): Boolean {
        val calculatedStart = ramadanStartDate(hijriYear)
        return startDate.isAfter(calculatedStart.plusDays(2)) && hijriMonth(startDate) == 9
    }

    companion object {
        /**
         * Splits the Ramadan night (Maghrib -> Fajr) into 3 periods:
         * - `R1`: 0–2h after Maghrib
         * - `R2`: 2–5h after Maghrib
         * - `R3`: 5h after Maghrib until Fajr
         * Returns `null` if [epochMs] is outside the night window (daytime fast).
         */
        fun ramadanPeriodFor(
            epochMs: Long,
            maghribEpochMs: Long,
            nextFajrEpochMs: Long
        ): RamadanPeriod? {
            if (epochMs < maghribEpochMs || epochMs >= nextFajrEpochMs) return null
            val elapsedMs = epochMs - maghribEpochMs
            return when {
                elapsedMs < HabitConfig.RAMADAN_R1_END_MS -> RamadanPeriod.R1
                elapsedMs < HabitConfig.RAMADAN_R2_END_MS -> RamadanPeriod.R2
                else -> RamadanPeriod.R3
            }
        }

        /**
         * 1-based Ramadan night number. Returns 0 if [currentDate] is before the start date.
         */
        fun ramadanNightIndex(currentDate: LocalDate, ramadanStartEpochDay: Long?): Int {
            if (ramadanStartEpochDay == null) return 1
            return max(0, (currentDate.toEpochDay() - ramadanStartEpochDay).toInt() + 1)
        }

        /**
         * First 3 Ramadan nights are silent measurement only; Night 4+ enables delay offers for R1..R3.
         */
        fun isDelayAllowedInRamadan(nightIndex: Int): Boolean {
            return nightIndex > HabitConfig.RAMADAN_SILENT_NIGHTS
        }

        fun formatEpochTimeHHmm(epochMs: Long, zoneId: ZoneId): String {
            val ldt = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalTime()
            return String.format(java.util.Locale.US, "%02d:%02d", ldt.hour, ldt.minute)
        }
    }
}
