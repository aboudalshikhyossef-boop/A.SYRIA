package com.example.prayer

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.adaptive.AdaptiveEngine
import com.example.data.SovereignDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                try {
                    PrayerAlarmScheduler.scheduleUpcoming(context)
                } catch (error: Throwable) {
                    Log.e(TAG, "Failed to schedule prayer alarms for action=${intent.action}", error)
                }
                return
            }
            PrayerAlarmScheduler.ACTION_PRAYER_ALARM -> Unit
            else -> return
        }

        val prayer = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER).orEmpty()
        if (prayer.isBlank()) return
        val requestCode = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REQUEST_CODE, -1)
        val triggerAtMillis = intent.getLongExtra(PrayerAlarmScheduler.EXTRA_TRIGGER_AT_MILLIS, -1L)
        val reminderLeadMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_LEAD_MINUTES, 0)

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            scope.launch {
                try {
                    try {
                        PrayerAlarmScheduler.markAlarmDelivered(context, requestCode, triggerAtMillis, prayer)
                    } catch (error: Throwable) {
                        Log.e(TAG, "Failed to mark prayer alarm delivered for $prayer", error)
                    }
                    if (PrayerAlarmScheduler.isPrayerNotificationEnabled(context, prayer)) {
                        postPrayerNotificationSafely(context, prayer, reminderLeadMinutes)
                    } else {
                        Log.i(TAG, "Prayer alert muted by user settings; skipping notification for $prayer")
                    }
                } catch (error: Throwable) {
                    Log.e(TAG, "Error handling prayer alarm for $prayer", error)
                } finally {
                    try {
                        PrayerAlarmScheduler.scheduleUpcoming(context)
                    } catch (error: Throwable) {
                        Log.e(TAG, "Failed to reschedule upcoming prayer alarms", error)
                    }
                    try {
                        pendingResult.finish()
                    } catch (error: Throwable) {
                        Log.e(TAG, "Failed to finish PendingResult cleanly", error)
                    }
                    scope.cancel()
                }
            }
        } catch (error: Throwable) {
            Log.e(TAG, "Failed to dispatch async prayer alarm handler", error)
            try {
                PrayerAlarmScheduler.scheduleUpcoming(context)
            } catch (scheduleError: Throwable) {
                Log.e(TAG, "Fallback reschedule failed", scheduleError)
            }
            try {
                pendingResult.finish()
            } catch (finishError: Throwable) {
                Log.e(TAG, "Fallback pendingResult.finish failed", finishError)
            }
            scope.cancel()
        }
    }

    private suspend fun postPrayerNotificationSafely(
        context: Context,
        prayer: String,
        reminderLeadMinutes: Int = 0
    ) {
        if (!canPostNotifications(context)) {
            Log.i(TAG, "Notifications disabled or permission denied; skipping alarm notification for $prayer")
            return
        }

        try {
            ensurePrayerChannel(context)
            val isArabic = runCatching { SovereignDataStore(context).isArabic.first() }
                .getOrDefault(java.util.Locale.getDefault().language == "ar")
            val name = prayerName(prayer, isArabic)
            val title = if (reminderLeadMinutes > 0) {
                if (isArabic) "اقتربت صلاة $name خلال $reminderLeadMinutes د" else "$name prayer in $reminderLeadMinutes min"
            } else {
                if (isArabic) "حان وقت صلاة $name" else "$name prayer time"
            }
            val body = if (reminderLeadMinutes > 0) {
                if (isArabic) "استعد لأداء صلاة $name في وقتها." else "Prepare for $name prayer."
            } else {
                if (isArabic) "الصلاة خير من كل ما يشغلك." else "Prayer is better than everything that distracts you."
            }
            val notificationIdBase = if (reminderLeadMinutes > 0) 6_000 else 5_000
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.btn_star_big_on)
                .setContentTitle(title)
                .setContentText(body)
                .setColor(notificationAccentColor(context))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(
                notificationIdBase + (prayer.hashCode() and Int.MAX_VALUE),
                notification
            )
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification permission rejected during notify() for $prayer", error)
        } catch (error: Exception) {
            Log.e(TAG, "Could not post prayer notification for $prayer", error)
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        val permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!permissionGranted) return false
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not check notification enabled state", error)
            false
        }
    }

    private fun prayerName(value: String, isArabic: Boolean): String = when (value) {
        "FAJR" -> if (isArabic) "الفجر" else "Fajr"
        "DHUHR" -> if (isArabic) "الظهر" else "Dhuhr"
        "ASR" -> if (isArabic) "العصر" else "Asr"
        "MAGHRIB" -> if (isArabic) "المغرب" else "Maghrib"
        "ISHA" -> if (isArabic) "العشاء" else "Isha"
        else -> value
    }

    private fun ensurePrayerChannel(context: Context) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "تنبيهات الصلاة",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "تنبيهات مواقيت الصلاة"
                        enableVibration(true)
                    }
                )
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "SecurityException ensuring prayer notification channel", error)
        } catch (error: RuntimeException) {
            Log.e(TAG, "Failed ensuring prayer notification channel", error)
        }
    }

    private fun notificationAccentColor(context: Context): Int {
        return runCatching {
            if (AdaptiveEngine(context).uiConfig.value.resolvedVisualTheme() == "amber") {
                android.graphics.Color.rgb(232, 137, 43)
            } else {
                android.graphics.Color.rgb(47, 107, 255)
            }
        }.getOrDefault(android.graphics.Color.rgb(47, 107, 255))
    }

    companion object {
        private const val TAG = "A.SYRIA.PrayerAlarm"
        private const val CHANNEL_ID = "prayer_alerts"
    }
}
