package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.test.core.app.ApplicationProvider
import com.example.prayer.PrayerAlarmReceiver
import com.example.prayer.PrayerAlarmScheduler
import com.example.ui.screens.HtmlAboutScreen
import com.example.ui.screens.HtmlHomeScreen
import com.example.ui.screens.HtmlPreviewScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.PrayerViewModel
import org.junit.Assert.assertEquals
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

        val webView = findFirstWebView(activity.window.decorView)
        assertNotNull("Expected startup WebView to be attached", webView)
        assertEquals(
            "Real startup splash/onboarding WebView must start VISIBLE",
            View.VISIBLE,
            webView!!.visibility
        )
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
        assertNotNull(findFirstWebView(activity.window.decorView))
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

        assertTrue("No notification should be posted while disabled", shadowOf(notificationManager).allNotifications.isEmpty())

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
        assertTrue("Inexact fallback alarms should still be scheduled", shadowOf(alarmManager).scheduledAlarms.isNotEmpty())
        assertFalse(PrayerAlarmScheduler.canScheduleExactAlarms(app))
    }

    @Test
    fun internalHtmlScreensStartInvisibleBeforePageInjectionWhilePreviewStartsVisible() {
        val previewActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        previewActivity.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlPreviewScreen(startOnIntro = false, isDataLoaded = true, onboardingCompleted = false)
            }
        }
        ShadowLooper.idleMainLooper()
        val previewWebView = findFirstWebView(previewActivity.window.decorView)
        assertNotNull(previewWebView)
        assertEquals(View.VISIBLE, previewWebView!!.visibility)

        val aboutActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        aboutActivity.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlAboutScreen(isArabic = true, onBack = {})
            }
        }
        ShadowLooper.idleMainLooper()
        val aboutWebView = findFirstWebView(aboutActivity.window.decorView)
        assertNotNull(aboutWebView)
        assertEquals(
            "Internal HTML screen WebView must remain INVISIBLE until destination injection completes",
            View.INVISIBLE,
            aboutWebView!!.visibility
        )

        val homeActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        homeActivity.setContent {
            val dashboardVm = androidx.lifecycle.viewmodel.compose.viewModel<DashboardViewModel>()
            val prayerVm = androidx.lifecycle.viewmodel.compose.viewModel<PrayerViewModel>()
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlHomeScreen(
                    viewModel = dashboardVm,
                    prayerViewModel = prayerVm,
                    onOpenTab = {},
                    onOpenRoute = {},
                    onOpenVault = {},
                    onLockApp = {},
                    isScreenActive = false
                )
            }
        }
        ShadowLooper.idleMainLooper()
        val inactiveHomeWebView = findFirstWebView(homeActivity.window.decorView)
        assertNotNull(inactiveHomeWebView)
        assertEquals(
            "Cached Home WebView must stay INVISIBLE while another tab is active",
            View.INVISIBLE,
            inactiveHomeWebView!!.visibility
        )

        val englishPreviewActivity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        englishPreviewActivity.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlPreviewScreen(
                    startOnIntro = true,
                    isDataLoaded = true,
                    onboardingCompleted = false,
                    isArabic = false
                )
            }
        }
        ShadowLooper.idleMainLooper()
        assertNotNull(findFirstWebView(englishPreviewActivity.window.decorView))
    }

    private fun findFirstWebView(root: View): WebView? {
        if (root is WebView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findFirstWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
