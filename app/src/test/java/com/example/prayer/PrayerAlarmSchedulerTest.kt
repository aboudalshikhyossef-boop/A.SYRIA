package com.example.prayer

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.batoulapps.adhan.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerAlarmSchedulerTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager
    private lateinit var shadowAlarmManager: ShadowAlarmManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        alarmManager = context.getSystemService(AlarmManager::class.java)
        shadowAlarmManager = shadowOf(alarmManager)
        context.getSharedPreferences("prayer_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("prayer_alarm_schedule", Context.MODE_PRIVATE).edit().clear().commit()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    @Test
    fun usesExactAlarmWhenPermissionGrantedAndInexactWhenDenied() {
        val nowMillis = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 0, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 1. Exact alarm permission denied -> setAndAllowWhileIdle (allowWhileIdle=true, windowLengthMs != 0)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        PrayerAlarmScheduler.scheduleUpcoming(context, nowMillis)

        val inexactAlarms = shadowAlarmManager.scheduledAlarms
        assertTrue("Expected upcoming prayer alarms to be scheduled", inexactAlarms.size >= 5)
        assertTrue(inexactAlarms.all { it.isAllowWhileIdle && !isExactAlarm(it) })

        // 2. Exact alarm permission granted -> setExactAndAllowWhileIdle (allowWhileIdle=true, windowLengthMs == 0)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        PrayerAlarmScheduler.scheduleUpcoming(context, nowMillis)

        val exactAlarms = shadowAlarmManager.scheduledAlarms
        assertEquals(inexactAlarms.size, exactAlarms.size)
        assertTrue(exactAlarms.all { it.isAllowWhileIdle && isExactAlarm(it) })
    }

    @Test
    @Suppress("DEPRECATION")
    fun preservesDueUndeliveredAlarmOnRescheduleUntilDelivered() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        val initialNow = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 0, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        PrayerAlarmScheduler.scheduleUpcoming(context, initialNow)

        val scheduledBefore = shadowAlarmManager.scheduledAlarms
        assertTrue("Expected at least one upcoming prayer alarm", scheduledBefore.isNotEmpty())

        val nextAlarm = scheduledBefore.minBy { it.triggerAtMs }
        val dueTimeMillis = nextAlarm.triggerAtMs
        val operation = nextAlarm.operation!!
        val prayerName = shadowOf(operation).savedIntent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER).orEmpty()
        val requestCode = shadowOf(operation).requestCode

        // 1. Reschedule 10 seconds before the alarm (within lead window) -> must NOT cancel
        PrayerAlarmScheduler.scheduleUpcoming(context, dueTimeMillis - 10_000L)
        assertTrue(
            "Imminent alarm within lead window must NOT be cancelled on reschedule",
            shadowAlarmManager.scheduledAlarms.any { it.triggerAtMs == dueTimeMillis }
        )

        // 2. Reschedule 10 seconds AFTER dueTimeMillis while alarm hasn't arrived yet -> must NOT cancel
        val atDuePlus10s = dueTimeMillis + 10_000L
        PrayerAlarmScheduler.scheduleUpcoming(context, atDuePlus10s)
        assertTrue(
            "Due alarm that has not arrived yet must NOT be cancelled on reschedule",
            shadowAlarmManager.scheduledAlarms.any { it.triggerAtMs == dueTimeMillis }
        )

        // 3. Once the receiver receives the alarm, markAlarmDelivered removes it from pending
        PrayerAlarmScheduler.markAlarmDelivered(
            context = context,
            requestCode = requestCode,
            triggerAtMillis = dueTimeMillis,
            prayerName = prayerName,
            nowMillis = atDuePlus10s
        )
        PrayerAlarmScheduler.scheduleUpcoming(context, atDuePlus10s + 5_000L)

        assertFalse(
            "Delivered alarm should be cleaned up on subsequent reschedule",
            shadowAlarmManager.scheduledAlarms.any { it.triggerAtMs == dueTimeMillis }
        )
    }

    @Test
    fun receiverReschedulesOnPackageReplacedAndExactAlarmStateChanged() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val receiver = PrayerAlarmReceiver()

        receiver.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(
            "MY_PACKAGE_REPLACED should schedule upcoming prayer alarms",
            shadowAlarmManager.scheduledAlarms.isNotEmpty()
        )

        shadowAlarmManager.scheduledAlarms.clear()
        receiver.onReceive(context, Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
        assertTrue(
            "SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED should reschedule upcoming prayer alarms",
            shadowAlarmManager.scheduledAlarms.isNotEmpty()
        )
    }

    @Test
    fun buildsExactAlarmSettingsIntentForAppPackage() {
        val intent = PrayerAlarmScheduler.buildExactAlarmSettingsIntent(context)
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
    }

    @Test
    @Suppress("DEPRECATION")
    fun respectsPerPrayerEnableAndDisablePreferences() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val nowMillis = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 0, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        PrayerAlarmScheduler.setPrayerNotificationEnabled(context, Prayer.FAJR, false)
        PrayerAlarmScheduler.setPrayerNotificationEnabled(context, Prayer.MAGHRIB, false)
        PrayerAlarmScheduler.scheduleUpcoming(context, nowMillis)

        val scheduledPrayers = shadowAlarmManager.scheduledAlarms.mapNotNull { alarm ->
            alarm.operation?.let { shadowOf(it).savedIntent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER) }
        }
        assertTrue(scheduledPrayers.isNotEmpty())
        assertFalse("Muted FAJR must not be scheduled", Prayer.FAJR.name in scheduledPrayers)
        assertFalse("Muted MAGHRIB must not be scheduled", Prayer.MAGHRIB.name in scheduledPrayers)
        assertTrue(Prayer.DHUHR.name in scheduledPrayers)
        assertTrue(Prayer.ASR.name in scheduledPrayers)
        assertTrue(Prayer.ISHA.name in scheduledPrayers)
    }

    @Test
    @Suppress("DEPRECATION")
    fun schedulesAndClearsPrePrayerRemindersWhenLeadMinutesConfigured() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val nowMillis = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 0, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        PrayerAlarmScheduler.scheduleUpcoming(context, nowMillis)
        val baseCount = shadowAlarmManager.scheduledAlarms.size

        PrayerAlarmScheduler.setReminderLeadMinutes(context, 10)
        PrayerAlarmScheduler.scheduleUpcoming(context, nowMillis)
        val withReminders = shadowAlarmManager.scheduledAlarms
        assertEquals("Each prayer should gain one 10-min pre-prayer reminder", baseCount * 2, withReminders.size)
        val leadValues = withReminders.mapNotNull { alarm ->
            alarm.operation?.let {
                shadowOf(it).savedIntent.getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_LEAD_MINUTES, -1)
            }
        }
        assertEquals(baseCount, leadValues.count { it == 10 })

        PrayerAlarmScheduler.setReminderLeadMinutes(context, 0)
        PrayerAlarmScheduler.scheduleUpcoming(context, nowMillis)
        assertEquals(baseCount, shadowAlarmManager.scheduledAlarms.size)
    }

    private fun isExactAlarm(alarm: ShadowAlarmManager.ScheduledAlarm): Boolean {
        return alarm.isAllowWhileIdle && alarm.windowLengthMs == 0L
    }
}
