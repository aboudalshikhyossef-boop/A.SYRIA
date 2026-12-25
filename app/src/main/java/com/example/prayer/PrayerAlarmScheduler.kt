package com.example.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Prayer
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Schedules the next two local prayer days without GPS or a location permission. */
object PrayerAlarmScheduler {
    const val ACTION_PRAYER_ALARM = "com.example.action.PRAYER_ALARM"
    const val EXTRA_PRAYER = "extra_prayer"

    private const val PREFS_NAME = "prayer_alarm_schedule"
    private const val KEY_SCHEDULED_IDS = "scheduled_ids"
    private const val REQUEST_CODE_BASE = 40_000

    fun scheduleUpcoming(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val preferences = appContext.getSharedPreferences("prayer_prefs", Context.MODE_PRIVATE)
        val coordinates = readCoordinates(preferences)
        val now = Date()
        val scheduledIds = mutableSetOf<String>()

        cancelPreviouslyScheduled(appContext, alarmManager)

        repeat(2) { dayOffset ->
            val calendar = Calendar.getInstance().apply {
                time = now
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val prayerTimes = PrayerTimes(
                coordinates,
                DateComponents.from(calendar.time),
                PrayerCalculation.parameters()
            )
            val entries = listOf(
                Prayer.FAJR to prayerTimes.fajr,
                Prayer.DHUHR to prayerTimes.dhuhr,
                Prayer.ASR to prayerTimes.asr,
                Prayer.MAGHRIB to prayerTimes.maghrib,
                Prayer.ISHA to prayerTimes.isha
            )

            entries.forEachIndexed { index, (prayer, prayerDate) ->
                if (prayerDate.time <= now.time + 30_000L) return@forEachIndexed
                val requestCode = requestCode(prayerDate, index)
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    requestCode,
                    Intent(appContext, PrayerAlarmReceiver::class.java).apply {
                        action = ACTION_PRAYER_ALARM
                        putExtra(EXTRA_PRAYER, prayer.name)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                // Deliberately avoids the special exact-alarm permission. The alarm still runs
                // during idle, while Android may apply its normal delivery window.
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    prayerDate.time,
                    pendingIntent
                )
                scheduledIds += requestCode.toString()
            }
        }

        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SCHEDULED_IDS, scheduledIds)
            .apply()
    }

    private fun cancelPreviouslyScheduled(context: Context, alarmManager: AlarmManager) {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        preferences.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().forEach { value ->
            value.toIntOrNull()?.let { requestCode ->
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    Intent(context, PrayerAlarmReceiver::class.java).apply { action = ACTION_PRAYER_ALARM },
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pendingIntent != null) {
                    alarmManager.cancel(pendingIntent)
                    pendingIntent.cancel()
                }
            }
        }
    }

    private fun requestCode(prayerDate: Date, prayerIndex: Int): Int {
        val dayKey = SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(prayerDate)
        return REQUEST_CODE_BASE + (dayKey.hashCode() and Int.MAX_VALUE) % 10_000 * 10 + prayerIndex
    }

    private fun readCoordinates(preferences: android.content.SharedPreferences): Coordinates {
        val latitude = preferences.getFloat("network_lat", 33.5138f).toDouble()
        val longitude = preferences.getFloat("network_lon", 36.2765f).toDouble()
        return Coordinates(
            latitude.takeIf { it in -90.0..90.0 } ?: 33.5138,
            longitude.takeIf { it in -180.0..180.0 } ?: 36.2765
        )
    }
}
