package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.test.core.app.ApplicationProvider
import com.example.prayer.PrayerAlarmReceiver
import com.example.prayer.PrayerAlarmScheduler
import com.example.ui.screens.V9AboutScreen
import com.example.ui.screens.V9StartupScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.PrayerViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationsAndStartupTest {

    @Test
    fun mainActivityLaunchesSafelyWhenNotificationPermissionIsDenied() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(notificationManager).setNotificationsEnabled(false)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()

        val activity = controller.get()
        assertFalse("Activity should stay open when notifications are denied", activity.isFinishing)
        assertFalse("Activity should not be destroyed when notifications are denied", activity.isDestroyed)
    }

    @Test
    fun mainActivityLaunchesSafelyWhenNotificationPermissionIsGranted() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(notificationManager).setNotificationsEnabled(true)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()

        val activity = controller.get()
        assertFalse("Activity should stay open when notifications are granted", activity.isFinishing)
        assertFalse("Activity should not be destroyed when notifications are granted", activity.isDestroyed)
    }

    @Test
    fun prayerAlarmReceiverHandlesAlarmAndRescheduleSafelyWhenNotificationsDisabled() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(notificationManager).setNotificationsEnabled(false)

        val receiver = PrayerAlarmReceiver()
        val alarmIntent = Intent(app, PrayerAlarmReceiver::class.java).apply {
            action = PrayerAlarmScheduler.ACTION_PRAYER_ALARM
            putExtra(PrayerAlarmScheduler.EXTRA_PRAYER, "FAJR")
            putExtra(PrayerAlarmScheduler.EXTRA_REQUEST_CODE, 40_001)
            putExtra(PrayerAlarmScheduler.EXTRA_TRIGGER_AT_MILLIS, System.currentTimeMillis() - 5_000L)
        }
        receiver.onReceive(app, alarmIntent)

        ShadowLooper.idleMainLooper()
        Thread.sleep(150)
        ShadowLooper.idleMainLooper()

        assertTrue(
            "No notification should be posted while disabled",
            shadowOf(notificationManager).allNotifications.isEmpty()
        )

        receiver.onReceive(
            app,
            Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        )
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun prayerAlarmSchedulerAndViewModelDoNotThrowWhenExactAlarmsDenied() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val vm = PrayerViewModel(app)
        assertNotNull(vm.nextPrayerName.value)
        assertTrue(
            "Inexact fallback alarms should still be scheduled",
            shadowOf(alarmManager).scheduledAlarms.isNotEmpty()
        )
        assertFalse(PrayerAlarmScheduler.canScheduleExactAlarms(app))
    }

    @Test
    fun v9StartupAndAboutScreensComposeSafely() {
        val startupActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        startupActivity.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                V9StartupScreen(startOnIntro = false, isDataLoaded = true, onboardingCompleted = false)
            }
        }
        ShadowLooper.idleMainLooper()
        assertFalse(startupActivity.isFinishing)

        val aboutActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        aboutActivity.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                V9AboutScreen(isArabic = true, onBack = {})
            }
        }
        ShadowLooper.idleMainLooper()
        assertFalse(aboutActivity.isFinishing)
    }
}
