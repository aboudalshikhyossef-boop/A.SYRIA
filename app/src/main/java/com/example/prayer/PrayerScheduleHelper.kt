package com.example.prayer

import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Date
import java.util.Locale

data class MonthlyPrayerDay(
    val dateKey: String,
    val isToday: Boolean,
    val dayOfWeekLabel: String,
    val gregorianLabel: String,
    val hijriLabel: String,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String
)

object PrayerScheduleHelper {

    private val HIJRI_MONTHS_AR = listOf(
        "محرم",
        "صفر",
        "ربيع الأول",
        "ربيع الآخر",
        "جمادى الأولى",
        "جمادى الآخرة",
        "رجب",
        "شعبان",
        "رمضان",
        "شوال",
        "ذو القعدة",
        "ذو الحجة"
    )

    private val HIJRI_MONTHS_EN = listOf(
        "Muharram",
        "Safar",
        "Rabi' al-Awwal",
        "Rabi' al-Thani",
        "Jumada al-Ula",
        "Jumada al-Akhirah",
        "Rajab",
        "Sha'ban",
        "Ramadan",
        "Shawwal",
        "Dhu al-Qa'dah",
        "Dhu al-Hijjah"
    )

    fun formatHijriDate(
        localDate: LocalDate = LocalDate.now(),
        isArabic: Boolean
    ): String {
        val hijrah = HijrahDate.from(localDate)
        val day = hijrah.get(ChronoField.DAY_OF_MONTH)
        val monthIdx = (hijrah.get(ChronoField.MONTH_OF_YEAR) - 1).coerceIn(0, 11)
        val year = hijrah.get(ChronoField.YEAR)
        return if (isArabic) {
            "$day ${HIJRI_MONTHS_AR[monthIdx]} $year هـ"
        } else {
            "$day ${HIJRI_MONTHS_EN[monthIdx]} $year AH"
        }
    }

    fun computeMonthlyPrayerSchedule(
        coordinates: Coordinates,
        startDate: LocalDate = LocalDate.now(),
        days: Int = 30,
        isArabic: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
        is12HourFormat: Boolean = false
    ): List<MonthlyPrayerDay> {
        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
        val timeFmt = SimpleDateFormat(if (is12HourFormat) "hh:mm a" else "HH:mm", locale)
        val gregFmt = SimpleDateFormat(if (isArabic) "d MMM" else "d MMM", locale)
        val params = PrayerCalculation.parameters()
        val safeDays = days.coerceIn(1, 31)

        return (0 until safeDays).map { offset ->
            val current = startDate.plusDays(offset.toLong())
            val utilDate = Date.from(current.atStartOfDay(zoneId).toInstant())
            val pt = PrayerTimes(coordinates, DateComponents.from(utilDate), params)
            val isToday = offset == 0
            val dayName = current.dayOfWeek.getDisplayName(
                TextStyle.SHORT,
                locale
            )
            val dayLabel = if (isToday) {
                if (isArabic) "اليوم · $dayName" else "Today · $dayName"
            } else {
                dayName
            }

            MonthlyPrayerDay(
                dateKey = current.toString(),
                isToday = isToday,
                dayOfWeekLabel = dayLabel,
                gregorianLabel = gregFmt.format(utilDate),
                hijriLabel = formatHijriDate(current, isArabic),
                fajr = timeFmt.format(pt.fajr),
                sunrise = timeFmt.format(pt.sunrise),
                dhuhr = timeFmt.format(pt.dhuhr),
                asr = timeFmt.format(pt.asr),
                maghrib = timeFmt.format(pt.maghrib),
                isha = timeFmt.format(pt.isha)
            )
        }
    }
}
