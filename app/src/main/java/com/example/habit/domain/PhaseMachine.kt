package com.example.habit.domain

import com.example.habit.HabitConfig
import com.example.habit.HabitPaceStyle
import com.example.habit.HabitPhase
import com.example.habit.HabitRamadanState
import com.example.habit.data.DelayOffer
import com.example.habit.data.HabitProfile
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.max

data class PhaseEvaluation(
    val updatedProfile: HabitProfile,
    val changed: Boolean,
    val suggestEasierLogging: Boolean,
    val rankedPeriods: List<PacePeriod>,
    val activePeriods: Set<PacePeriod>,
    val delayMinByPeriod: Map<PacePeriod, Int>,
    val probeMissingPeriods: List<PacePeriod>,
    val dueQuitCheckInDay: Int?
)

/**
 * Pure Kotlin state machine for Phase 3 (`BASELINE` -> `SYNC` -> `PROBE` -> `ADAPT` -> optional `QUIT`).
 * ZERO Android imports. Preserves Phase 4 overlay hooks (`RAMADAN` / `POST_RAMADAN`) by skipping
 * transitions whenever `ramadanState != NONE` or `paused == true`.
 */
class PhaseMachine(
    private val clock: Clock = Clock.systemUTC()
) {

    fun evaluate(
        profile: HabitProfile,
        bioResult: BioDayResult,
        offers: List<DelayOffer>
    ): PhaseEvaluation {
        val currentActive = decodeActivePeriods(profile.activePeriods)
        val currentDelays = decodeDelayMap(profile.delayMinByPeriod)
        val rankedDefault = rankPeriods(offers, profile.calmPeriod)
        val quitCheckInDay = computeDueQuitCheckIn(profile)

        // Overlay & pause guard (OPT_OUT_<year> stays in normal mode and is NOT frozen)
        if (profile.paused || HabitRamadanState.isOverlayActive(profile.ramadanState)) {
            return PhaseEvaluation(
                updatedProfile = profile,
                changed = false,
                suggestEasierLogging = false,
                rankedPeriods = rankedDefault,
                activePeriods = currentActive,
                delayMinByPeriod = currentDelays,
                probeMissingPeriods = computeProbeMissingPeriods(offers),
                dueQuitCheckInDay = quitCheckInDay
            )
        }

        val nowMs = Instant.now(clock).toEpochMilli()
        val closedDays = bioResult.days.filter { it.closed }
        var next = profile
        var suggestEasierLogging = false

        when (next.phase) {
            HabitPhase.BASELINE -> {
                val goodDays = bioResult.goodDaysCount
                val calendarDays = bioResult.calendarDaysElapsed
                when {
                    goodDays >= HabitConfig.BASELINE_REQUIRED_GOOD_DAYS -> {
                        next = next.copy(
                            phase = HabitPhase.SYNC,
                            phaseEnteredAtEpochMs = nowMs,
                            lowConfidence = false
                        )
                    }
                    calendarDays >= HabitConfig.BASELINE_FALLBACK_CALENDAR_DAYS &&
                        goodDays >= HabitConfig.BASELINE_FALLBACK_MIN_GOOD_DAYS -> {
                        next = next.copy(
                            phase = HabitPhase.SYNC,
                            phaseEnteredAtEpochMs = nowMs,
                            lowConfidence = true
                        )
                    }
                    calendarDays >= HabitConfig.BASELINE_FALLBACK_CALENDAR_DAYS &&
                        goodDays < HabitConfig.BASELINE_FALLBACK_MIN_GOOD_DAYS -> {
                        suggestEasierLogging = true
                    }
                }
            }

            HabitPhase.SYNC -> {
                val enteredAt = next.phaseEnteredAtEpochMs ?: nowMs
                val closedSinceEnter = countClosedDaysAfter(closedDays, enteredAt)
                if (closedSinceEnter >= HabitConfig.SYNC_DURATION_DAYS) {
                    val allPeriods = PacePeriod.entries.toSet()
                    val probeDelays = PacePeriod.entries.associateWith { HabitConfig.PROBE_DELAY_MIN }
                    next = next.copy(
                        phase = HabitPhase.PROBE,
                        phaseEnteredAtEpochMs = nowMs,
                        activePeriods = encodeActivePeriods(allPeriods),
                        delayMinByPeriod = encodeDelayMap(probeDelays),
                        lastExpandedClosedDayCount = 0
                    )
                }
            }

            HabitPhase.PROBE -> {
                val enteredAt = next.phaseEnteredAtEpochMs ?: nowMs
                val closedSinceEnter = countClosedDaysAfter(closedDays, enteredAt)
                if (closedSinceEnter >= HabitConfig.PROBE_DURATION_DAYS) {
                    val ranked = rankPeriods(offers, next.calmPeriod)
                    val firstActive = setOf(ranked.first())
                    val initialDelays = PacePeriod.entries.associateWith { HabitConfig.PROBE_DELAY_MIN }
                    next = next.copy(
                        phase = HabitPhase.ADAPT,
                        phaseEnteredAtEpochMs = nowMs,
                        activePeriods = encodeActivePeriods(firstActive),
                        delayMinByPeriod = encodeDelayMap(initialDelays),
                        lastExpandedClosedDayCount = 0,
                        lastAdjustedClosedDayStartMs = closedDays.lastOrNull()?.startEpochMs
                    )
                }
            }

            HabitPhase.ADAPT -> {
                // Optional transition to QUIT ONLY when user explicitly sets quitDateEpochDay
                if (next.quitDateEpochDay != null) {
                    next = next.copy(
                        phase = HabitPhase.QUIT,
                        phaseEnteredAtEpochMs = nowMs
                    )
                } else {
                    val enteredAt = next.phaseEnteredAtEpochMs ?: 0L
                    val closedSinceAdapt = countClosedDaysAfter(closedDays, enteredAt)
                    val ranked = rankPeriods(offers, next.calmPeriod)
                    var active = decodeActivePeriods(next.activePeriods).toMutableSet()
                    if (active.isEmpty()) {
                        active += ranked.first()
                    }
                    var delays = decodeDelayMap(next.delayMinByPeriod).toMutableMap()

                    // Daily delay adjustment (at most once per closed day)
                    val latestClosed = closedDays.lastOrNull()
                    if (latestClosed != null &&
                        latestClosed.startEpochMs != next.lastAdjustedClosedDayStartMs
                    ) {
                        val step = stepSizeFor(next.paceStyle)
                        for (period in active) {
                            val currentDelay = delays[period] ?: HabitConfig.MIN_DELAY_MIN
                            val adjusted = adjustDelayForPeriod(
                                currentDelayMin = currentDelay,
                                period = period,
                                offers = offers,
                                stepMin = step
                            )
                            delays[period] = adjusted
                        }
                        next = next.copy(
                            lastAdjustedClosedDayStartMs = latestClosed.startEpochMs,
                            delayMinByPeriod = encodeDelayMap(delays)
                        )
                    }

                    // Expand to next highest-ranked inactive period every 2 closed days
                    val daysSinceLastExpand = closedSinceAdapt - next.lastExpandedClosedDayCount
                    if (daysSinceLastExpand >= HabitConfig.ADAPT_EXPAND_EVERY_DAYS &&
                        active.size < PacePeriod.entries.size
                    ) {
                        val activeOffers = offers.filter { offer ->
                            val p = parsePeriod(offer.period)
                            p != null && p in active && offer.outcome != null
                        }
                        val overallRate = DelayOfferEngine.successRate(activeOffers)
                        val threshold = expansionThresholdFor(next.waitTolerance)
                        if (overallRate != null && overallRate >= threshold) {
                            val nextPeriod = ranked.firstOrNull { it !in active }
                            if (nextPeriod != null) {
                                active += nextPeriod
                                if (!delays.containsKey(nextPeriod)) {
                                    delays[nextPeriod] = HabitConfig.MIN_DELAY_MIN
                                }
                                next = next.copy(
                                    activePeriods = encodeActivePeriods(active),
                                    delayMinByPeriod = encodeDelayMap(delays),
                                    lastExpandedClosedDayCount = closedSinceAdapt
                                )
                            }
                        } else {
                            // Keep waiting another cycle before re-checking expansion
                            next = next.copy(lastExpandedClosedDayCount = closedSinceAdapt)
                        }
                    }
                }
            }

            HabitPhase.QUIT -> {
                // QUIT stays active; slips never reset phase or progress
            }
        }

        val finalActive = decodeActivePeriods(next.activePeriods)
        val finalDelays = decodeDelayMap(next.delayMinByPeriod)
        return PhaseEvaluation(
            updatedProfile = next,
            changed = next != profile,
            suggestEasierLogging = suggestEasierLogging,
            rankedPeriods = rankPeriods(offers, next.calmPeriod),
            activePeriods = finalActive,
            delayMinByPeriod = finalDelays,
            probeMissingPeriods = computeProbeMissingPeriods(offers),
            dueQuitCheckInDay = computeDueQuitCheckIn(next)
        )
    }

    private fun countClosedDaysAfter(closedDays: List<BioDay>, enteredAtEpochMs: Long): Int {
        return closedDays.count { it.endEpochMs > enteredAtEpochMs }
    }

    private fun computeDueQuitCheckIn(profile: HabitProfile): Int? {
        if (profile.phase != HabitPhase.QUIT) return null
        val quitDay = profile.quitDateEpochDay ?: return null
        val today = Instant.now(clock).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val elapsedDays = (today - quitDay).toInt()
        if (elapsedDays < 1) return null
        val lastSent = profile.lastQuitCheckInDay ?: 0
        return HabitConfig.QUIT_CHECKIN_DAYS
            .filter { it in (lastSent + 1)..elapsedDays }
            .maxOrNull()
    }

    companion object {

        fun stepSizeFor(paceStyle: String): Int = when (paceStyle) {
            HabitPaceStyle.STEADY_5 -> HabitConfig.DELAY_STEP_STEADY_MIN
            else -> HabitConfig.DELAY_STEP_GENTLE_MIN
        }

        fun expansionThresholdFor(waitTolerance: String?): Double {
            val normalized = waitTolerance?.trim()?.uppercase().orEmpty()
            return if (normalized == "LOW" || waitTolerance?.trim() == "لا أحتمل") {
                HabitConfig.ADAPT_EXPAND_RATE_LOW_TOLERANCE
            } else {
                HabitConfig.ADAPT_EXPAND_RATE_DEFAULT
            }
        }

        fun adjustDelayForPeriod(
            currentDelayMin: Int,
            period: PacePeriod,
            offers: List<DelayOffer>,
            stepMin: Int
        ): Int {
            val recentResolved = offers
                .filter { it.period == period.name && it.outcome != null }
                .sortedByDescending { it.resolvedAtEpochMs ?: it.urgeAtEpochMs }
                .take(HabitConfig.STEP_LOOKBACK_OFFERS)

            if (recentResolved.size < HabitConfig.STEP_MIN_SAMPLES) {
                return currentDelayMin.coerceIn(HabitConfig.MIN_DELAY_MIN, HabitConfig.MAX_DELAY_MIN)
            }

            val rate = DelayOfferEngine.successRate(recentResolved) ?: return currentDelayMin
            val next = when {
                rate >= HabitConfig.STEP_UP_THRESHOLD -> currentDelayMin + stepMin
                rate < HabitConfig.STEP_HOLD_MIN_THRESHOLD -> currentDelayMin - stepMin
                else -> currentDelayMin
            }
            return next.coerceIn(HabitConfig.MIN_DELAY_MIN, HabitConfig.MAX_DELAY_MIN)
        }

        fun rankPeriods(offers: List<DelayOffer>, calmPeriod: String?): List<PacePeriod> {
            val preferred = mapCalmPeriod(calmPeriod)
            return PacePeriod.entries.sortedWith(
                compareByDescending<PacePeriod> { period ->
                    val resolved = offers.filter { it.period == period.name && it.outcome != null }
                    DelayOfferEngine.successRate(resolved) ?: -1.0
                }.thenByDescending { period ->
                    if (period == preferred) 1 else 0
                }.thenBy { it.ordinal }
            )
        }

        fun mapCalmPeriod(calmPeriod: String?): PacePeriod? {
            return when (calmPeriod?.trim()?.uppercase()) {
                "MORNING", "P1", "الصباح" -> PacePeriod.P1
                "AFTERNOON", "NOON", "P2", "الظهر", "العصر" -> PacePeriod.P2
                "EVENING", "P3", "المساء" -> PacePeriod.P3
                "NIGHT", "P4", "الليل" -> PacePeriod.P4
                else -> null
            }
        }

        fun computeProbeMissingPeriods(offers: List<DelayOffer>): List<PacePeriod> {
            val covered = offers
                .filter { it.phase == HabitPhase.PROBE }
                .mapNotNull { parsePeriod(it.period) }
                .toSet()
            return PacePeriod.entries.filter { it !in covered }
        }

        fun isSyncPredictionAccurate(
            actualEpochMs: Long,
            predictedEpochMs: Long,
            intervalMs: Long
        ): Boolean {
            val toleranceMs = max(
                HabitConfig.SYNC_ACCURACY_MIN_MS,
                (HabitConfig.SYNC_ACCURACY_RATIO * intervalMs.coerceAtLeast(0L)).toLong()
            )
            return abs(actualEpochMs - predictedEpochMs) <= toleranceMs
        }

        fun shouldSuggestSpecialist(todayLogCount: Int): Boolean {
            return todayLogCount >= HabitConfig.QUIT_HIGH_SLIP_COUNT
        }

        fun detectEmotionalDistress(text: String?): Boolean {
            if (text.isNullOrBlank()) return false
            val lower = text.lowercase()
            val keywords = listOf(
                "أؤذي نفسي",
                "ايذاء النفس",
                "إيذاء النفس",
                "أكره نفسي",
                "لا أريد العيش",
                "يأس شديد",
                "انتحار",
                "منهار",
                "لا أتحمل الحياة",
                "hurt myself",
                "end my life",
                "suicid",
                "hopeless",
                "can't go on",
                "cannot go on"
            )
            return keywords.any { lower.contains(it) }
        }

        fun encodeActivePeriods(periods: Set<PacePeriod>): String {
            return periods.sortedBy { it.ordinal }.joinToString(",") { it.name }
        }

        fun decodeActivePeriods(encoded: String?): Set<PacePeriod> {
            if (encoded.isNullOrBlank()) return emptySet()
            return encoded.split(",")
                .mapNotNull { parsePeriod(it.trim()) }
                .toSet()
        }

        fun encodeDelayMap(map: Map<PacePeriod, Int>): String {
            return PacePeriod.entries
                .mapNotNull { p -> map[p]?.let { "${p.name}:${it.coerceIn(HabitConfig.MIN_DELAY_MIN, HabitConfig.MAX_DELAY_MIN)}" } }
                .joinToString(",")
        }

        fun decodeDelayMap(encoded: String?): Map<PacePeriod, Int> {
            if (encoded.isNullOrBlank()) return emptyMap()
            val result = mutableMapOf<PacePeriod, Int>()
            encoded.split(",").forEach { pair ->
                val parts = pair.split(":")
                if (parts.size == 2) {
                    val period = parsePeriod(parts[0].trim())
                    val value = parts[1].trim().toIntOrNull()
                    if (period != null && value != null) {
                        result[period] = value.coerceIn(HabitConfig.MIN_DELAY_MIN, HabitConfig.MAX_DELAY_MIN)
                    }
                }
            }
            return result
        }

        fun parsePeriod(name: String?): PacePeriod? = when (name?.trim()?.uppercase()) {
            "P1" -> PacePeriod.P1
            "P2" -> PacePeriod.P2
            "P3" -> PacePeriod.P3
            "P4" -> PacePeriod.P4
            else -> null
        }
    }
}
