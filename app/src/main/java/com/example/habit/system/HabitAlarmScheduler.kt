package com.example.habit.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.habit.HabitConfig
import com.example.habit.data.DelayOffer
import com.example.habit.data.HabitProfile
import com.example.habit.domain.DelayOfferEngine
import com.example.habit.domain.PaceEngine
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object HabitAlarmScheduler {

    const val ACTION_HABIT_EVENING_CHECKIN = "com.example.habit.action.EVENING_CHECKIN"
    const val ACTION_HABIT_PROMPT = "com.example.habit.action.PROMPT"
    const val ACTION_HABIT_NOSMOKE_CHECK = "com.example.habit.action.NOSMOKE_CHECK"
    const val ACTION_HABIT_RAMADAN_CHECK = "com.example.habit.action.RAMADAN_CHECK"

    fun scheduleEveningCheckIn(
        context: Context,
        profile: HabitProfile?,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        if (profile == null || !profile.onboardingCompleted || profile.paused) {
            cancelEveningCheckIn(context)
            return
        }

        val nowZoned = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), ZoneId.systemDefault())
        val triggerAtMs = HabitScheduleResolver.nextEveningCheckInTriggerMs(profile, nowZoned)
        scheduleAlarm(context, triggerAtMs, eveningPendingIntent(context))
    }

    /**
     * Schedules a single prompt (`SYNC`, `DAY7`, or optional `URGE`).
     * Strictly suppressed if paused OR if [triggerAtMs] falls inside the active workday/off-day sleep window.
     * Returns `true` if scheduled, `false` if suppressed.
     */
    fun schedulePromptIfAwake(
        context: Context,
        profile: HabitProfile?,
        triggerAtMs: Long,
        promptKind: String,
        zoneOffsetSec: Int = HabitScheduleResolver.currentZoneOffsetSec(triggerAtMs),
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (profile == null || !profile.onboardingCompleted || profile.paused || profile.reducedNotifications) {
            cancelPrompt(context)
            return false
        }
        if (triggerAtMs <= nowEpochMs) {
            return false
        }
        if (PaceEngine.isInsideSleepWindow(triggerAtMs, profile, zoneOffsetSec)) {
            cancelPrompt(context)
            return false
        }

        val intent = Intent(context, HabitAlarmReceiver::class.java).apply {
            action = ACTION_HABIT_PROMPT
            putExtra(HabitNotifications.EXTRA_PROMPT_KIND, promptKind)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            HabitConfig.ALARM_REQUEST_CODE_PROMPT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarm(context, triggerAtMs, pending)
        return true
    }

    fun scheduleNoSmokeResolution(
        context: Context,
        offer: DelayOffer
    ) {
        val triggerAtMs = DelayOfferEngine.noSmokeResolveEpochMs(offer)
        val intent = Intent(context, HabitAlarmReceiver::class.java).apply {
            action = ACTION_HABIT_NOSMOKE_CHECK
            putExtra(HabitNotifications.EXTRA_OFFER_ID, offer.id)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            HabitConfig.ALARM_REQUEST_CODE_NOSMOKE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarm(context, triggerAtMs, pending)
    }

    fun cancelEveningCheckIn(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(eveningPendingIntent(context))
    }

    fun cancelPrompt(context: Context) {
        val intent = Intent(context, HabitAlarmReceiver::class.java).apply {
            action = ACTION_HABIT_PROMPT
        }
        val pending = PendingIntent.getBroadcast(
            context,
            HabitConfig.ALARM_REQUEST_CODE_PROMPT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService(AlarmManager::class.java)?.cancel(pending)
    }

    fun cancelNoSmokeResolution(context: Context) {
        val intent = Intent(context, HabitAlarmReceiver::class.java).apply {
            action = ACTION_HABIT_NOSMOKE_CHECK
        }
        val pending = PendingIntent.getBroadcast(
            context,
            HabitConfig.ALARM_REQUEST_CODE_NOSMOKE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService(AlarmManager::class.java)?.cancel(pending)
    }

    fun scheduleRamadanCheck(
        context: Context,
        profile: HabitProfile?,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        if (profile == null || !profile.onboardingCompleted || profile.paused) {
            cancelRamadanCheck(context)
            return
        }
        val nowZoned = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), ZoneId.systemDefault())
        var candidate = nowZoned
            .withHour(HabitConfig.RAMADAN_CONFIRM_HOUR_LOCAL)
            .withMinute(HabitConfig.RAMADAN_CONFIRM_MINUTE_LOCAL)
            .withSecond(0)
            .withNano(0)
        if (!candidate.isAfter(nowZoned)) {
            candidate = candidate.plusDays(1)
        }
        scheduleAlarm(context, candidate.toInstant().toEpochMilli(), ramadanCheckPendingIntent(context))
    }

    fun cancelRamadanCheck(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(ramadanCheckPendingIntent(context))
    }

    fun cancelAll(context: Context) {
        cancelEveningCheckIn(context)
        cancelPrompt(context)
        cancelNoSmokeResolution(context)
        cancelRamadanCheck(context)
    }

    private fun ramadanCheckPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, HabitAlarmReceiver::class.java).apply {
            action = ACTION_HABIT_RAMADAN_CHECK
        }
        return PendingIntent.getBroadcast(
            context,
            HabitConfig.ALARM_REQUEST_CODE_RAMADAN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleAlarm(context: Context, triggerAtMs: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                pendingIntent
            )
        }
    }

    private fun eveningPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, HabitAlarmReceiver::class.java).apply {
            action = ACTION_HABIT_EVENING_CHECKIN
        }
        return PendingIntent.getBroadcast(
            context,
            HabitConfig.ALARM_REQUEST_CODE_EVENING,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
