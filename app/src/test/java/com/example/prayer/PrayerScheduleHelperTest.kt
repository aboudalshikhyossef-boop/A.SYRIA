package com.example.prayer

import com.batoulapps.adhan.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PrayerScheduleHelperTest {

    @Test
    fun formatHijriDateOutputsExpectedArabicAndEnglishLabels() {
        val date = LocalDate.of(2026, 12, 25)
        val ar = PrayerScheduleHelper.formatHijriDate(date, isArabic = true)
        val en = PrayerScheduleHelper.formatHijriDate(date, isArabic = false)

        assertTrue(ar.contains("1448"))
        assertTrue(ar.endsWith("هـ"))
        assertTrue(en.contains("1448"))
        assertTrue(en.endsWith("AH"))
    }

    @Test
    fun computeMonthlyPrayerScheduleReturns30ConsecutiveDaysWithAllPrayers() {
        val start = LocalDate.of(2026, 12, 25)
        val schedule = PrayerScheduleHelper.computeMonthlyPrayerSchedule(
            coordinates = Coordinates(33.5138, 36.2765),
            startDate = start,
            days = 30,
            isArabic = true,
            zoneId = ZoneId.of("Asia/Damascus")
        )

        assertEquals(30, schedule.size)
        assertTrue(schedule.first().isToday)
        assertEquals("2026-12-25", schedule.first().dateKey)
        assertTrue(schedule.drop(1).none { it.isToday })
        assertEquals("2027-01-23", schedule.last().dateKey)
        assertTrue(schedule.all { day ->
            day.hijriLabel.isNotBlank() &&
                day.fajr.isNotBlank() &&
                day.sunrise.isNotBlank() &&
                day.dhuhr.isNotBlank() &&
                day.asr.isNotBlank() &&
                day.maghrib.isNotBlank() &&
                day.isha.isNotBlank()
        })
        assertFalse(schedule[0].hijriLabel == schedule[29].hijriLabel)
    }
}
