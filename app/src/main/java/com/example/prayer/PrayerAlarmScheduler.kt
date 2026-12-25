package com.example.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.VisibleForTesting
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
    const val EXTRA_REQUEST_CODE = "extra_request_code"
    const val EXTRA_TRIGGER_AT_MILLIS = "extra_trigger_at_millis"

    private const val PREFS_NAME = "prayer_alarm_schedule"
    private const val KEY_SCHEDULED_IDS = "scheduled_ids"
    private const val KEY_SCHEDULED_ALARMS = "scheduled_alarms"
    private const val REQUEST_CODE_BASE = 40_000
    internal const val MIN_SCHEDULE_LEAD_MS = 30_000L
    internal const val DUE_ALARM_GRACE_MS = 60L * 60_000L

    internal data class ScheduledAlarmRecord(
        val requestCode: Int,
        val triggerAtMillis: Long,
        val prayerName: String
    ) {
        fun serialize(): String = "$requestCode:$triggerAtMillis:$prayerName"

        companion object {
            fun parse(raw: String): ScheduledAlarmRecord? {
                val parts = raw.split(':', limit = 3)
                if (parts.size < 2) return null
                val code = parts[0].toIntOrNull() ?: return null
                val trigger = parts[1].toLongOrNull() ?: return null
                val prayer = parts.getOrNull(2).orEmpty()
                return ScheduledAlarmRecord(code, trigger, prayer)
            }
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return false
        return try {
            alarmManager.canScheduleExactAlarms()
        } catch (_: SecurityException) {
            false
        }
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    fun scheduleUpcoming(context: Context) {
        scheduleUpcoming(context, System.currentTimeMillis())
    }

    @VisibleForTesting
    internal fun scheduleUpcoming(context: Context, nowMillis: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val preferences = appContext.getSharedPreferences("prayer_prefs", Context.MODE_PRIVATE)
        val coordinates = readCoordinates(preferences)
        val now = Date(nowMillis)
        val schedulePrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val retainedRecords = cancelOutdatedAndFutureScheduled(appContext, alarmManager, schedulePrefs, nowMillis)
        val retainedCodes = retainedRecords.mapTo(mutableSetOf()) { it.requestCode }
        val updatedRecords = retainedRecords.toMutableList()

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
                if (prayerDate.time <= nowMillis + MIN_SCHEDULE_LEAD_MS) return@forEachIndexed
                val requestCode = requestCode(prayerDate, index)
                if (requestCode in retainedCodes) return@forEachIndexed

                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    requestCode,
                    Intent(appContext, PrayerAlarmReceiver::class.java).apply {
                        action = ACTION_PRAYER_ALARM
                        putExtra(EXTRA_PRAYER, prayer.name)
                        putExtra(EXTRA_REQUEST_CODE, requestCode)
                        putExtra(EXTRA_TRIGGER_AT_MILLIS, prayerDate.time)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                scheduleAlarm(alarmManager, prayerDate.time, pendingIntent)
                updatedRecords += ScheduledAlarmRecord(requestCode, prayerDate.time, prayer.name)
            }
        }

        schedulePrefs
            .edit()
            .putStringSet(KEY_SCHEDULED_ALARMS, updatedRecords.mapTo(mutableSetOf()) { it.serialize() })
            .remove(KEY_SCHEDULED_IDS)
            .apply()
    }

    internal fun markAlarmDelivered(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        prayerName: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        val schedulePrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = schedulePrefs.getStringSet(KEY_SCHEDULED_ALARMS, emptySet()).orEmpty()
            .mapNotNull(ScheduledAlarmRecord::parse)
        if (current.isEmpty()) return

        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        val delivered = mutableListOf<ScheduledAlarmRecord>()
        val remaining = mutableListOf<ScheduledAlarmRecord>()
        current.forEach { record ->
            val matches = when {
                requestCode > 0 && triggerAtMillis > 0L ->
                    record.requestCode == requestCode && record.triggerAtMillis == triggerAtMillis
                requestCode > 0 ->
                    record.requestCode == requestCode
                else ->
                    record.prayerName == prayerName && record.triggerAtMillis <= nowMillis + MIN_SCHEDULE_LEAD_MS
            }
            if (matches) delivered += record else remaining += record
        }

        if (alarmManager != null) {
            delivered.forEach { cancelRequestCode(appContext, alarmManager, it.requestCode) }
        }

        schedulePrefs.edit()
            .putStringSet(KEY_SCHEDULED_ALARMS, remaining.mapTo(mutableSetOf()) { it.serialize() })
            .apply()
    }

    private fun scheduleAlarm(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = try {
            alarmManager.canScheduleExactAlarms()
        } catch (_: SecurityException) {
            false
        }
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall back to inexact while-idle alarm if exact permission was revoked mid-call.
            }
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    internal fun shouldPreservePendingAlarm(record: ScheduledAlarmRecord, nowMillis: Long): Boolean {
        val dueOrImminent = record.triggerAtMillis <= nowMillis + MIN_SCHEDULE_LEAD_MS
        val withinDueGraceWindow = (nowMillis - record.triggerAtMillis) <= DUE_ALARM_GRACE_MS
        return dueOrImminent && withinDueGraceWindow
    }

    private fun cancelOutdatedAndFutureScheduled(
        context: Context,
        alarmManager: AlarmManager,
        schedulePrefs: android.content.SharedPreferences,
        nowMillis: Long
    ): List<ScheduledAlarmRecord> {
        // Legacy ID-only entries (without timestamps) cannot be verified against due times; cancel cleanly once.
        schedulePrefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().forEach { value ->
            value.toIntOrNull()?.let { requestCode -> cancelRequestCode(context, alarmManager, requestCode) }
        }

        val retained = mutableListOf<ScheduledAlarmRecord>()
        schedulePrefs.getStringSet(KEY_SCHEDULED_ALARMS, emptySet()).orEmpty().forEach { raw ->
            val record = ScheduledAlarmRecord.parse(raw) ?: return@forEach
            if (shouldPreservePendingAlarm(record, nowMillis)) {
                retained += record
            } else {
                cancelRequestCode(context, alarmManager, record.requestCode)
            }
        }
        return retained
    }

    private fun cancelRequestCode(context: Context, alarmManager: AlarmManager, requestCode: Int) {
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
