package com.example.habit.system

import com.example.habit.HabitConfig
import com.example.habit.HabitOffDaySleepMode
import com.example.habit.data.HabitProfile
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

data class SleepWindow(
    val startMin: Int,
    val endMin: Int
)

/**
 * Resolves the active day's sleep window and next evening check-in alarm trigger.
 * Respects `offDaysBitmask` (Monday = bit 0 .. Sunday = bit 6) and `offDaySleepMode`.
 */
object HabitScheduleResolver {

    fun dayBit(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)

    fun isOffDay(dayOfWeek: DayOfWeek, offDaysBitmask: Int): Boolean {
        return (offDaysBitmask and dayBit(dayOfWeek)) != 0
    }

    fun toggleOffDay(dayOfWeek: DayOfWeek, offDaysBitmask: Int): Int {
        return offDaysBitmask xor dayBit(dayOfWeek)
    }

    fun resolveSleepWindow(profile: HabitProfile, date: LocalDate): SleepWindow {
        val offDay = isOffDay(date.dayOfWeek, profile.offDaysBitmask)
        if (!offDay) {
            return SleepWindow(
                startMin = wrapMinuteOfDay(profile.sleepStartMin),
                endMin = wrapMinuteOfDay(profile.sleepEndMin)
            )
        }
        return when (profile.offDaySleepMode) {
            HabitOffDaySleepMode.SAME -> SleepWindow(
                startMin = wrapMinuteOfDay(profile.sleepStartMin),
                endMin = wrapMinuteOfDay(profile.sleepEndMin)
            )
            HabitOffDaySleepMode.LATER_2H -> SleepWindow(
                startMin = wrapMinuteOfDay(profile.sleepStartMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN),
                endMin = wrapMinuteOfDay(profile.sleepEndMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN)
            )
            HabitOffDaySleepMode.CUSTOM -> SleepWindow(
                startMin = wrapMinuteOfDay(profile.offDaySleepStartMin ?: profile.sleepStartMin),
                endMin = wrapMinuteOfDay(profile.offDaySleepEndMin ?: profile.sleepEndMin)
            )
            else -> SleepWindow(
                startMin = wrapMinuteOfDay(profile.sleepStartMin),
                endMin = wrapMinuteOfDay(profile.sleepEndMin)
            )
        }
    }

    /**
     * Returns the next epoch millisecond trigger scheduled [HabitConfig.EVENING_CHECK_OFFSET_MIN]
     * minutes before the active day's resolved `sleepStartMin`.
     */
    fun nextEveningCheckInTrigger(profile: HabitProfile, nowZoned: ZonedDateTime): ZonedDateTime {
        val baseDate = nowZoned.toLocalDate()
        for (dayOffset in 0..7) {
            val candidateDate = baseDate.plusDays(dayOffset.toLong())
            val window = resolveSleepWindow(profile, candidateDate)
            val sleepStartZdt = candidateDate
                .atTime(window.startMin / 60, window.startMin % 60)
                .atZone(nowZoned.zone)
            val checkInZdt = sleepStartZdt.minusMinutes(HabitConfig.EVENING_CHECK_OFFSET_MIN.toLong())
            if (checkInZdt.isAfter(nowZoned)) {
                return checkInZdt
            }
        }
        return baseDate
            .plusDays(1)
            .atTime(wrapMinuteOfDay(profile.sleepStartMin) / 60, wrapMinuteOfDay(profile.sleepStartMin) % 60)
            .atZone(nowZoned.zone)
            .minusMinutes(HabitConfig.EVENING_CHECK_OFFSET_MIN.toLong())
    }

    fun nextEveningCheckInTriggerMs(profile: HabitProfile, nowZoned: ZonedDateTime): Long {
        return nextEveningCheckInTrigger(profile, nowZoned).toInstant().toEpochMilli()
    }

    /**
     * Returns the next wake time trigger respecting `offDaysBitmask` and `offDaySleepMode`.
     */
    fun nextWakeTrigger(profile: HabitProfile, nowZoned: ZonedDateTime): ZonedDateTime {
        val baseDate = nowZoned.toLocalDate()
        for (dayOffset in 0..7) {
            val candidateDate = baseDate.plusDays(dayOffset.toLong())
            val window = resolveSleepWindow(profile, candidateDate)
            val wakeZdt = candidateDate
                .atTime(window.endMin / 60, window.endMin % 60)
                .atZone(nowZoned.zone)
            if (wakeZdt.isAfter(nowZoned)) {
                return wakeZdt
            }
        }
        val tomorrow = baseDate.plusDays(1)
        val tomorrowWindow = resolveSleepWindow(profile, tomorrow)
        return tomorrow
            .atTime(tomorrowWindow.endMin / 60, tomorrowWindow.endMin % 60)
            .atZone(nowZoned.zone)
    }

    fun nextWakeTriggerMs(profile: HabitProfile, nowZoned: ZonedDateTime): Long {
        return nextWakeTrigger(profile, nowZoned).toInstant().toEpochMilli()
    }

    fun wrapMinuteOfDay(minute: Int): Int {
        val mod = minute % 1440
        return if (mod < 0) mod + 1440 else mod
    }

    fun formatMinuteOfDay(minute: Int, isArabic: Boolean): String {
        val safe = wrapMinuteOfDay(minute)
        val hour24 = safe / 60
        val min = safe % 60
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val suffix = if (isArabic) {
            if (hour24 < 12) "ص" else "م"
        } else {
            if (hour24 < 12) "AM" else "PM"
        }
        return String.format(java.util.Locale.US, "%d:%02d %s", hour12, min, suffix)
    }

    fun currentZoneOffsetSec(epochMs: Long = System.currentTimeMillis()): Int {
        return java.time.ZoneId.systemDefault().rules
            .getOffset(java.time.Instant.ofEpochMilli(epochMs))
            .totalSeconds
    }
}
