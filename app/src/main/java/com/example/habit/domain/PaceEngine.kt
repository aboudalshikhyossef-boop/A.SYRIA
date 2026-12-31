package com.example.habit.domain

import com.example.habit.HabitConfig
import com.example.habit.data.BlockedPeriod
import com.example.habit.data.HabitProfile
import java.time.Instant
import java.time.ZoneOffset

enum class PacePeriod {
    P1, // 0-4h since estimated wake
    P2, // 4-8h since estimated wake
    P3, // 8-12h since estimated wake
    P4  // >12h since estimated wake
}

data class PaceStats(
    val periodMediansMs: Map<PacePeriod, Long?>,
    val periodSampleCounts: Map<PacePeriod, Int>,
    val overallMedianMs: Long?,
    val overallSampleCount: Int,
    val nextPredictedUrgeEpochMs: Long?,
    val peakPeriod: PacePeriod?,
    val calmestPeriod: PacePeriod?,
    val longestNaturalGapMs: Long,
    val workdayMedianMin: Int?,
    val offDayMedianMin: Int?
) {
    val overallMedianMin: Int?
        get() = overallMedianMs?.let { (it / 60_000L).toInt() }
}

/**
 * Pure Kotlin pacing engine (ZERO Android imports).
 * Always uses medians (never means) so single outlier gaps never distort rhythm estimates.
 */
object PaceEngine {

    private const val FOUR_HOURS_MS = 4 * 3600_000L
    private const val EIGHT_HOURS_MS = 8 * 3600_000L
    private const val TWELVE_HOURS_MS = 12 * 3600_000L

    fun estimatedWakeEpochMs(day: BioDay): Long {
        val ttfcMin = HabitConfig.TTFC_MEDIAN_MIN[day.ttfcBucket] ?: HabitConfig.DEFAULT_TTFC_MEDIAN_MIN
        return day.firstEvent.atEpochMs - ttfcMin * 60_000L
    }

    fun periodForElapsedMs(elapsedSinceWakeMs: Long): PacePeriod = when {
        elapsedSinceWakeMs < FOUR_HOURS_MS -> PacePeriod.P1
        elapsedSinceWakeMs < EIGHT_HOURS_MS -> PacePeriod.P2
        elapsedSinceWakeMs < TWELVE_HOURS_MS -> PacePeriod.P3
        else -> PacePeriod.P4
    }

    fun compute(
        result: BioDayResult,
        blockedPeriods: List<BlockedPeriod> = emptyList()
    ): PaceStats {
        val perPeriod = PacePeriod.entries.associateWith { mutableListOf<Long>() }
        val allSamples = mutableListOf<Long>()
        val workdaySamples = mutableListOf<Long>()
        val offDaySamples = mutableListOf<Long>()
        var longestNaturalGapMs = 0L

        for (day in result.days) {
            if (day.events.size < 2) continue
            val wakeMs = estimatedWakeEpochMs(day)
            for (i in 1 until day.events.size) {
                val prev = day.events[i - 1]
                val curr = day.events[i]
                if ((prev.id to curr.id) in result.excludedIntervals) continue
                if (prev.estimated || curr.estimated) continue
                if (overlapsAnyBlockedPeriod(prev.atEpochMs, curr.atEpochMs, blockedPeriods)) continue

                val deltaMs = curr.atEpochMs - prev.atEpochMs
                if (deltaMs <= 0L) continue

                val period = periodForElapsedMs(prev.atEpochMs - wakeMs)
                perPeriod.getValue(period) += deltaMs
                allSamples += deltaMs
                if (day.isOffDay) {
                    offDaySamples += deltaMs
                } else {
                    workdaySamples += deltaMs
                }
                if (deltaMs > longestNaturalGapMs) {
                    longestNaturalGapMs = deltaMs
                }
            }
        }

        val overallMedianMs = median(allSamples)
        val periodSampleCounts = PacePeriod.entries.associateWith { perPeriod.getValue(it).size }
        val periodMediansMs = PacePeriod.entries.associateWith { period ->
            val samples = perPeriod.getValue(period)
            if (samples.size >= HabitConfig.MIN_SAMPLES_FOR_PERIOD_MEDIAN) {
                median(samples)
            } else {
                overallMedianMs
            }
        }

        // Peak / calmest periods prefer periods with enough real samples; fall back to any sampled period
        val rawPeriodMedians = PacePeriod.entries
            .mapNotNull { period ->
                val list = perPeriod.getValue(period)
                if (list.size >= HabitConfig.MIN_SAMPLES_FOR_PERIOD_MEDIAN) {
                    period to median(list)!!
                } else {
                    null
                }
            }
            .ifEmpty {
                PacePeriod.entries.mapNotNull { period ->
                    median(perPeriod.getValue(period))?.let { period to it }
                }
            }

        val peakPeriod = rawPeriodMedians.minByOrNull { it.second }?.first
        val calmestPeriod = rawPeriodMedians.maxByOrNull { it.second }?.first

        val latestDay = result.days.lastOrNull()
        val nextPredictedUrgeEpochMs = if (latestDay != null) {
            val wakeMs = estimatedWakeEpochMs(latestDay)
            val activePeriod = periodForElapsedMs(latestDay.lastEvent.atEpochMs - wakeMs)
            val medianForActive = periodMediansMs[activePeriod] ?: overallMedianMs
            medianForActive?.let { latestDay.lastEvent.atEpochMs + it }
        } else {
            null
        }

        val workdayMedianMin = median(workdaySamples)?.let { (it / 60_000L).toInt() }
        val offDayMedianMin = median(offDaySamples)?.let { (it / 60_000L).toInt() }

        return PaceStats(
            periodMediansMs = periodMediansMs,
            periodSampleCounts = periodSampleCounts,
            overallMedianMs = overallMedianMs,
            overallSampleCount = allSamples.size,
            nextPredictedUrgeEpochMs = nextPredictedUrgeEpochMs,
            peakPeriod = peakPeriod,
            calmestPeriod = calmestPeriod,
            longestNaturalGapMs = longestNaturalGapMs,
            workdayMedianMin = workdayMedianMin,
            offDayMedianMin = offDayMedianMin
        )
    }

    fun isInsideSleepWindow(
        epochMs: Long,
        profile: HabitProfile,
        zoneOffsetSec: Int
    ): Boolean {
        val offset = ZoneOffset.ofTotalSeconds(zoneOffsetSec)
        val date = Instant.ofEpochMilli(epochMs).atOffset(offset).toLocalDate()
        for (candidate in listOf(date.minusDays(1), date)) {
            val window = BioDayResolver.activeSleepWindow(profile, candidate)
            val (startMs, endMs) = BioDayResolver.sleepIntervalEpochMs(candidate, window, offset)
            if (epochMs in startMs until endMs) {
                return true
            }
        }
        return false
    }

    fun median(values: List<Long>): Long? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
    }

    private fun overlapsAnyBlockedPeriod(
        startMs: Long,
        endMs: Long,
        blockedPeriods: List<BlockedPeriod>
    ): Boolean {
        for (period in blockedPeriods) {
            val blockEnd = period.endEpochMs ?: Long.MAX_VALUE
            if (startMs < blockEnd && endMs > period.startEpochMs) {
                return true
            }
        }
        return false
    }
}
