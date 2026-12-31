package com.example.habit.domain

import com.example.habit.HabitConfig
import com.example.habit.HabitOffDaySleepMode
import com.example.habit.data.DayNote
import com.example.habit.data.GapAnswer
import com.example.habit.data.HabitProfile
import com.example.habit.data.SmokeEvent
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.max
import kotlin.math.min

enum class GapQuestionType {
    DID_YOU_SLEEP,
    FORGOTTEN_LOG
}

data class PendingGapQuestion(
    val type: GapQuestionType,
    val prevEventId: Long,
    val nextEventId: Long,
    val prevAtEpochMs: Long,
    val prevZoneOffsetSec: Int,
    val nextAtEpochMs: Long,
    val nextZoneOffsetSec: Int
)

data class SleepNight(
    val sleepAt: SmokeEvent,
    val wakeAt: SmokeEvent,
    val isOffDay: Boolean
)

data class ActiveSleepWindow(
    val startMin: Int,
    val endMin: Int
)

data class SleepWindowUpdate(
    val workdayStartMin: Int? = null,
    val workdayEndMin: Int? = null,
    val offDayStartMin: Int? = null,
    val offDayEndMin: Int? = null
) {
    val hasChanges: Boolean
        get() = workdayStartMin != null || workdayEndMin != null ||
            offDayStartMin != null || offDayEndMin != null
}

data class BioDay(
    val events: List<SmokeEvent>,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val closed: Boolean,
    val incomplete: Boolean,
    val isOffDay: Boolean,
    val reportedMissed: Int,
    val awaitingNote: Boolean,
    val goodDay: Boolean,
    val ttfcBucket: String?
) {
    val firstEvent: SmokeEvent get() = events.first()
    val lastEvent: SmokeEvent get() = events.last()
    val loggedCount: Int get() = events.size
}

data class BioDayResult(
    val days: List<BioDay>,
    val pendingQuestions: List<PendingGapQuestion>,
    val excludedIntervals: Set<Pair<Long, Long>>,
    val confirmedNights: List<SleepNight>,
    val goodDaysCount: Int,
    val calendarDaysElapsed: Int,
    val suggestedSleepUpdate: SleepWindowUpdate?
)

/**
 * Pure Kotlin biological-day resolver (ZERO Android imports).
 * Always computes durations from `atEpochMs` differences so timezone/DST shifts
 * never corrupt interval lengths.
 */
class BioDayResolver(
    private val clock: Clock = Clock.systemUTC()
) {
    private data class MutableDay(
        val events: MutableList<SmokeEvent>,
        var startedAfterSleepBoundary: Boolean
    )

    fun resolve(
        events: List<SmokeEvent>,
        profile: HabitProfile,
        gapAnswers: List<GapAnswer> = emptyList(),
        dayNotes: List<DayNote> = emptyList()
    ): BioDayResult {
        val sorted = events.sortedBy { it.atEpochMs }
        if (sorted.isEmpty()) {
            return BioDayResult(
                days = emptyList(),
                pendingQuestions = emptyList(),
                excludedIntervals = emptySet(),
                confirmedNights = emptyList(),
                goodDaysCount = 0,
                calendarDaysElapsed = 0,
                suggestedSleepUpdate = null
            )
        }

        val answerMap = gapAnswers.associateBy { it.prevEventId to it.nextEventId }
        val noteMap = dayNotes.associateBy { it.firstEventId }

        val builtDays = mutableListOf<BioDay>()
        val pendingQuestions = mutableListOf<PendingGapQuestion>()
        val excludedIntervals = mutableSetOf<Pair<Long, Long>>()
        val confirmedNights = mutableListOf<SleepNight>()

        var current = MutableDay(
            events = mutableListOf(sorted.first()),
            startedAfterSleepBoundary = false
        )

        for (idx in 1 until sorted.size) {
            val prev = sorted[idx - 1]
            val curr = sorted[idx]
            val gapMs = curr.atEpochMs - prev.atEpochMs
            val dayStartMs = current.events.first().atEpochMs

            // Max day length rule (> 30h with no sleep boundary)
            if (curr.atEpochMs - dayStartMs > HabitConfig.MAX_DAY_LENGTH_MS &&
                gapMs < HabitConfig.FORGOTTEN_LOG_GAP_MS
            ) {
                val overlap = computeSleepWindowOverlapMs(
                    startMs = prev.atEpochMs,
                    endMs = curr.atEpochMs,
                    referenceOffsetSec = prev.zoneOffsetSec,
                    profile = profile
                )
                val isSleep = overlap >= HabitConfig.MIN_WINDOW_OVERLAP_MS ||
                    answerMap[prev.id to curr.id]?.slept == true

                builtDays += finalizeDay(
                    events = current.events.toList(),
                    closed = true,
                    incomplete = true,
                    profile = profile,
                    noteMap = noteMap
                )
                if (isSleep) {
                    confirmedNights += SleepNight(
                        sleepAt = prev,
                        wakeAt = curr,
                        isOffDay = isTimestampOffDay(prev.atEpochMs, prev.zoneOffsetSec, profile)
                    )
                }
                current = MutableDay(
                    events = mutableListOf(curr),
                    startedAfterSleepBoundary = isSleep
                )
                continue
            }

            val answerForGap = answerMap[prev.id to curr.id]
            val isExplicitShortSleep = answerForGap?.slept == true && gapMs >= 2 * 3600_000L
            val shortWindowOverlapMs = if (gapMs in (150 * 60_000L) until HabitConfig.MIN_SLEEP_GAP_MS) {
                computeSleepWindowOverlapMs(prev.atEpochMs, curr.atEpochMs, prev.zoneOffsetSec, profile)
            } else {
                0L
            }
            val isAnchorNightSleep = gapMs >= 150 * 60_000L && shortWindowOverlapMs >= 2 * 3600_000L
            if (gapMs < HabitConfig.MIN_SLEEP_GAP_MS && !isExplicitShortSleep && !isAnchorNightSleep) {
                current.events += curr
                continue
            }

            if (gapMs >= HabitConfig.FORGOTTEN_LOG_GAP_MS) {
                builtDays += finalizeDay(
                    events = current.events.toList(),
                    closed = true,
                    incomplete = false,
                    profile = profile,
                    noteMap = noteMap
                )
                val key = prev.id to curr.id
                excludedIntervals += key
                if (!answerMap.containsKey(key)) {
                    pendingQuestions += PendingGapQuestion(
                        type = GapQuestionType.FORGOTTEN_LOG,
                        prevEventId = prev.id,
                        nextEventId = curr.id,
                        prevAtEpochMs = prev.atEpochMs,
                        prevZoneOffsetSec = prev.zoneOffsetSec,
                        nextAtEpochMs = curr.atEpochMs,
                        nextZoneOffsetSec = curr.zoneOffsetSec
                    )
                }
                current = MutableDay(
                    events = mutableListOf(curr),
                    startedAfterSleepBoundary = false
                )
                continue
            }

            val overlapMs = computeSleepWindowOverlapMs(
                startMs = prev.atEpochMs,
                endMs = curr.atEpochMs,
                referenceOffsetSec = prev.zoneOffsetSec,
                profile = profile
            )
            val answer = answerMap[prev.id to curr.id]
            val confirmedSleep = overlapMs >= HabitConfig.MIN_WINDOW_OVERLAP_MS ||
                answer?.slept == true ||
                isAnchorNightSleep

            if (confirmedSleep) {
                val ageMs = prev.atEpochMs - current.events.first().atEpochMs
                if (ageMs < HabitConfig.MIN_DAY_AGE_MS &&
                    current.startedAfterSleepBoundary &&
                    builtDays.isNotEmpty()
                ) {
                    // Night awakening merge rule: fold brief night awakening into previous day
                    val previousDay = builtDays.removeAt(builtDays.lastIndex)
                    val mergedEvents = previousDay.events + current.events
                    builtDays += finalizeDay(
                        events = mergedEvents,
                        closed = true,
                        incomplete = previousDay.incomplete,
                        profile = profile,
                        noteMap = noteMap
                    )
                    if (confirmedNights.isNotEmpty()) {
                        val priorNight = confirmedNights.removeAt(confirmedNights.lastIndex)
                        confirmedNights += priorNight.copy(wakeAt = curr)
                    } else {
                        confirmedNights += SleepNight(
                            sleepAt = prev,
                            wakeAt = curr,
                            isOffDay = isTimestampOffDay(prev.atEpochMs, prev.zoneOffsetSec, profile)
                        )
                    }
                } else {
                    builtDays += finalizeDay(
                        events = current.events.toList(),
                        closed = true,
                        incomplete = false,
                        profile = profile,
                        noteMap = noteMap
                    )
                    confirmedNights += SleepNight(
                        sleepAt = prev,
                        wakeAt = curr,
                        isOffDay = isTimestampOffDay(prev.atEpochMs, prev.zoneOffsetSec, profile)
                    )
                }
                current = MutableDay(
                    events = mutableListOf(curr),
                    startedAfterSleepBoundary = true
                )
                continue
            }

            // Not a confirmed sleep boundary
            val intervalKey = prev.id to curr.id
            when {
                answer?.slept == false -> {
                    current.events += curr
                    excludedIntervals += intervalKey
                }
                gapMs >= HabitConfig.AWAKE_GAP_ASK_THRESHOLD_MS -> {
                    current.events += curr
                    excludedIntervals += intervalKey
                    pendingQuestions += PendingGapQuestion(
                        type = GapQuestionType.DID_YOU_SLEEP,
                        prevEventId = prev.id,
                        nextEventId = curr.id,
                        prevAtEpochMs = prev.atEpochMs,
                        prevZoneOffsetSec = prev.zoneOffsetSec,
                        nextAtEpochMs = curr.atEpochMs,
                        nextZoneOffsetSec = curr.zoneOffsetSec
                    )
                }
                else -> {
                    // Short busy gap (4h–6h): stay in same day without nagging user, exclude from pace medians
                    current.events += curr
                    excludedIntervals += intervalKey
                }
            }
        }

        // Trailing active day (unclosed)
        builtDays += finalizeDay(
            events = current.events.toList(),
            closed = false,
            incomplete = false,
            profile = profile,
            noteMap = noteMap
        )

        val goodDaysCount = builtDays.count { it.goodDay }
        val firstEvent = sorted.first()
        val firstOffset = ZoneOffset.ofTotalSeconds(firstEvent.zoneOffsetSec)
        val firstDate = Instant.ofEpochMilli(firstEvent.atEpochMs).atOffset(firstOffset).toLocalDate()
        val nowDate = Instant.now(clock).atOffset(firstOffset).toLocalDate()
        val calendarDaysElapsed = max(
            1,
            (nowDate.toEpochDay() - firstDate.toEpochDay()).toInt() + 1
        )

        val suggestedUpdate = computeSleepWindowUpdate(confirmedNights, profile)

        return BioDayResult(
            days = builtDays,
            pendingQuestions = pendingQuestions,
            excludedIntervals = excludedIntervals,
            confirmedNights = confirmedNights,
            goodDaysCount = goodDaysCount,
            calendarDaysElapsed = calendarDaysElapsed,
            suggestedSleepUpdate = suggestedUpdate
        )
    }

    /**
     * Resolves Ramadan nights using Maghrib -> next Fajr boundaries (via `PrayerTimes` + `PrayerCalculation.parameters()`).
     * Daytime events (Fajr -> Maghrib) are kept untouched in the DB and intentionally excluded from night counts/prompts.
     */
    fun resolveRamadanNights(
        events: List<SmokeEvent>,
        lat: Double,
        lon: Double,
        ramadanCalendar: RamadanCalendar = RamadanCalendar(clock),
        dayNotes: List<DayNote> = emptyList()
    ): BioDayResult {
        val sorted = events.sortedBy { it.atEpochMs }
        if (sorted.isEmpty()) {
            return BioDayResult(
                days = emptyList(),
                pendingQuestions = emptyList(),
                excludedIntervals = emptySet(),
                confirmedNights = emptyList(),
                goodDaysCount = 0,
                calendarDaysElapsed = 0,
                suggestedSleepUpdate = null
            )
        }
        val noteMap = dayNotes.associateBy { it.firstEventId }
        val grouped = linkedMapOf<LocalDate, Pair<Pair<Long, Long>, MutableList<SmokeEvent>>>()
        val nowMs = Instant.now(clock).toEpochMilli()

        for (event in sorted) {
            val offset = ZoneOffset.ofTotalSeconds(event.zoneOffsetSec)
            val localDate = Instant.ofEpochMilli(event.atEpochMs).atOffset(offset).toLocalDate()
            val todaySun = ramadanCalendar.sunTimesFor(localDate, lat, lon)
            val prevSun = ramadanCalendar.sunTimesFor(localDate.minusDays(1), lat, lon)
            val nextSun = ramadanCalendar.sunTimesFor(localDate.plusDays(1), lat, lon)

            val nightEntry = when {
                event.atEpochMs >= todaySun.maghribEpochMs && event.atEpochMs < nextSun.fajrEpochMs ->
                    localDate to (todaySun.maghribEpochMs to nextSun.fajrEpochMs)
                event.atEpochMs >= prevSun.maghribEpochMs && event.atEpochMs < todaySun.fajrEpochMs ->
                    localDate.minusDays(1) to (prevSun.maghribEpochMs to todaySun.fajrEpochMs)
                else -> null // Daytime fast (Fajr -> Maghrib): silently excluded from night rhythm
            }
            if (nightEntry != null) {
                val (nightKey, bounds) = nightEntry
                grouped.getOrPut(nightKey) { bounds to mutableListOf() }.second.add(event)
            }
        }

        val nights = grouped.entries
            .sortedBy { it.key }
            .map { (_, pair) ->
                val (bounds, nightEvents) = pair
                val first = nightEvents.first()
                val note = noteMap[first.id]
                val closed = nowMs >= bounds.second
                BioDay(
                    events = nightEvents,
                    startEpochMs = bounds.first,
                    endEpochMs = bounds.second,
                    closed = closed,
                    incomplete = false,
                    isOffDay = false,
                    reportedMissed = parseMissedBucketUpperBound(note?.missedBucket),
                    awaitingNote = false,
                    goodDay = closed,
                    ttfcBucket = note?.ttfcBucket
                )
            }

        return BioDayResult(
            days = nights,
            pendingQuestions = emptyList(),
            excludedIntervals = emptySet(),
            confirmedNights = emptyList(),
            goodDaysCount = nights.count { it.goodDay },
            calendarDaysElapsed = nights.size,
            suggestedSleepUpdate = null
        )
    }

    private fun finalizeDay(
        events: List<SmokeEvent>,
        closed: Boolean,
        incomplete: Boolean,
        profile: HabitProfile,
        noteMap: Map<Long, DayNote>
    ): BioDay {
        val first = events.first()
        val last = events.last()
        val note = noteMap[first.id]
        val awaitingNote = note == null || note.missedBucket == UNSET_BUCKET
        val reportedMissed = parseMissedBucketUpperBound(note?.missedBucket)
        val maxAllowedMissed = max(2, (events.size * 0.2).toInt())
        val goodDay = closed && !incomplete && reportedMissed <= maxAllowedMissed
        val isOffDay = isTimestampOffDay(first.atEpochMs, first.zoneOffsetSec, profile)

        return BioDay(
            events = events,
            startEpochMs = first.atEpochMs,
            endEpochMs = last.atEpochMs,
            closed = closed,
            incomplete = incomplete,
            isOffDay = isOffDay,
            reportedMissed = reportedMissed,
            awaitingNote = awaitingNote,
            goodDay = goodDay,
            ttfcBucket = note?.ttfcBucket
        )
    }

    companion object {
        private const val ONE_DAY_MIN = 1440
        private const val UNSET_BUCKET = "UNSET"

        fun isOffDay(dayOfWeek: DayOfWeek, offDaysBitmask: Int): Boolean {
            return (offDaysBitmask and (1 shl (dayOfWeek.value - 1))) != 0
        }

        fun isTimestampOffDay(epochMs: Long, zoneOffsetSec: Int, profile: HabitProfile): Boolean {
            val offset = ZoneOffset.ofTotalSeconds(zoneOffsetSec)
            val date = Instant.ofEpochMilli(epochMs).atOffset(offset).toLocalDate()
            return isOffDay(date.dayOfWeek, profile.offDaysBitmask)
        }

        fun activeSleepWindow(profile: HabitProfile, date: LocalDate): ActiveSleepWindow {
            if (!isOffDay(date.dayOfWeek, profile.offDaysBitmask)) {
                return ActiveSleepWindow(
                    startMin = wrapMinuteOfDay(profile.sleepStartMin),
                    endMin = wrapMinuteOfDay(profile.sleepEndMin)
                )
            }
            return when (profile.offDaySleepMode) {
                HabitOffDaySleepMode.SAME -> ActiveSleepWindow(
                    startMin = wrapMinuteOfDay(profile.sleepStartMin),
                    endMin = wrapMinuteOfDay(profile.sleepEndMin)
                )
                HabitOffDaySleepMode.LATER_2H -> ActiveSleepWindow(
                    startMin = wrapMinuteOfDay(profile.sleepStartMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN),
                    endMin = wrapMinuteOfDay(profile.sleepEndMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN)
                )
                HabitOffDaySleepMode.CUSTOM -> ActiveSleepWindow(
                    startMin = wrapMinuteOfDay(profile.offDaySleepStartMin ?: profile.sleepStartMin),
                    endMin = wrapMinuteOfDay(profile.offDaySleepEndMin ?: profile.sleepEndMin)
                )
                else -> ActiveSleepWindow(
                    startMin = wrapMinuteOfDay(profile.sleepStartMin),
                    endMin = wrapMinuteOfDay(profile.sleepEndMin)
                )
            }
        }

        fun sleepIntervalEpochMs(date: LocalDate, window: ActiveSleepWindow, offset: ZoneOffset): Pair<Long, Long> {
            val startMs = date.atTime(window.startMin / 60, window.startMin % 60)
                .toInstant(offset)
                .toEpochMilli()
            if (window.endMin == window.startMin) return startMs to startMs
            val endDate = if (window.endMin > window.startMin) date else date.plusDays(1)
            val endMs = endDate.atTime(window.endMin / 60, window.endMin % 60)
                .toInstant(offset)
                .toEpochMilli()
            return startMs to endMs
        }

        fun computeSleepWindowOverlapMs(
            startMs: Long,
            endMs: Long,
            referenceOffsetSec: Int,
            profile: HabitProfile
        ): Long {
            if (endMs <= startMs) return 0L
            val offset = ZoneOffset.ofTotalSeconds(referenceOffsetSec)
            val startDate = Instant.ofEpochMilli(startMs).atOffset(offset).toLocalDate()
            val endDate = Instant.ofEpochMilli(endMs).atOffset(offset).toLocalDate()

            val windows = mutableListOf<Pair<Long, Long>>()
            var d = startDate.minusDays(1)
            val last = endDate.plusDays(1)
            while (!d.isAfter(last)) {
                val active = activeSleepWindow(profile, d)
                val (wStart, wEnd) = sleepIntervalEpochMs(d, active, offset)
                val clippedStart = max(startMs, wStart)
                val clippedEnd = min(endMs, wEnd)
                if (clippedEnd > clippedStart) {
                    windows += clippedStart to clippedEnd
                }
                d = d.plusDays(1)
            }
            if (windows.isEmpty()) return 0L

            // Merge overlapping windows so custom extended windows never double-count
            val sorted = windows.sortedBy { it.first }
            var total = 0L
            var curStart = sorted[0].first
            var curEnd = sorted[0].second
            for (i in 1 until sorted.size) {
                val next = sorted[i]
                if (next.first <= curEnd) {
                    curEnd = max(curEnd, next.second)
                } else {
                    total += curEnd - curStart
                    curStart = next.first
                    curEnd = next.second
                }
            }
            total += curEnd - curStart
            return total
        }

        fun computeSleepWindowUpdate(
            confirmedNights: List<SleepNight>,
            profile: HabitProfile
        ): SleepWindowUpdate? {
            val workdayNights = confirmedNights
                .filter { !it.isOffDay }
                .takeLast(HabitConfig.SLEEP_UPDATE_LOOKBACK_NIGHTS)
            val offDayNights = confirmedNights
                .filter { it.isOffDay }
                .takeLast(HabitConfig.SLEEP_UPDATE_LOOKBACK_NIGHTS)

            var wdStart: Int? = null
            var wdEnd: Int? = null
            var odStart: Int? = null
            var odEnd: Int? = null

            if (workdayNights.size >= HabitConfig.MIN_NIGHTS_FOR_SLEEP_UPDATE) {
                val newStart = circularMedianMinute(
                    workdayNights.map { minuteOfDay(it.sleepAt) },
                    anchorMin = profile.sleepStartMin
                )
                val newEnd = circularMedianMinute(
                    workdayNights.map { minuteOfDay(it.wakeAt) },
                    anchorMin = profile.sleepEndMin
                )
                if (newStart != wrapMinuteOfDay(profile.sleepStartMin)) wdStart = newStart
                if (newEnd != wrapMinuteOfDay(profile.sleepEndMin)) wdEnd = newEnd
            }

            if (offDayNights.size >= HabitConfig.MIN_NIGHTS_FOR_SLEEP_UPDATE) {
                val currentOffStart = when (profile.offDaySleepMode) {
                    HabitOffDaySleepMode.CUSTOM -> profile.offDaySleepStartMin ?: profile.sleepStartMin
                    HabitOffDaySleepMode.LATER_2H -> profile.sleepStartMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN
                    else -> profile.sleepStartMin
                }
                val currentOffEnd = when (profile.offDaySleepMode) {
                    HabitOffDaySleepMode.CUSTOM -> profile.offDaySleepEndMin ?: profile.sleepEndMin
                    HabitOffDaySleepMode.LATER_2H -> profile.sleepEndMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN
                    else -> profile.sleepEndMin
                }
                val newOffStart = circularMedianMinute(
                    offDayNights.map { minuteOfDay(it.sleepAt) },
                    anchorMin = currentOffStart
                )
                val newOffEnd = circularMedianMinute(
                    offDayNights.map { minuteOfDay(it.wakeAt) },
                    anchorMin = currentOffEnd
                )
                if (newOffStart != wrapMinuteOfDay(currentOffStart)) odStart = newOffStart
                if (newOffEnd != wrapMinuteOfDay(currentOffEnd)) odEnd = newOffEnd
            }

            val update = SleepWindowUpdate(wdStart, wdEnd, odStart, odEnd)
            return if (update.hasChanges) update else null
        }

        private fun minuteOfDay(event: SmokeEvent): Int {
            val offset = ZoneOffset.ofTotalSeconds(event.zoneOffsetSec)
            val ldt = Instant.ofEpochMilli(event.atEpochMs).atOffset(offset).toLocalDateTime()
            return ldt.hour * 60 + ldt.minute
        }

        private fun circularMedianMinute(minutes: List<Int>, anchorMin: Int): Int {
            val anchor = wrapMinuteOfDay(anchorMin)
            val unwrapped = minutes.map { raw ->
                var delta = wrapMinuteOfDay(raw) - anchor
                if (delta > ONE_DAY_MIN / 2) delta -= ONE_DAY_MIN
                if (delta < -ONE_DAY_MIN / 2) delta += ONE_DAY_MIN
                anchor + delta
            }.sorted()
            val mid = unwrapped.size / 2
            val median = if (unwrapped.size % 2 == 1) {
                unwrapped[mid]
            } else {
                (unwrapped[mid - 1] + unwrapped[mid]) / 2
            }
            return wrapMinuteOfDay(median)
        }

        fun parseMissedBucketUpperBound(bucket: String?): Int = when (bucket?.trim()) {
            "0", null, "", UNSET_BUCKET -> 0
            "1-2", "1–2" -> 2
            "3-5", "3–5" -> 5
            "6+" -> 6
            else -> bucket.toIntOrNull() ?: 0
        }

        fun wrapMinuteOfDay(minute: Int): Int {
            val mod = minute % ONE_DAY_MIN
            return if (mod < 0) mod + ONE_DAY_MIN else mod
        }
    }
}
