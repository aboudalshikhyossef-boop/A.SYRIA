package com.example.prayer

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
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
                PrayerAlarmScheduler.scheduleUpcoming(context)
                return
            }
            PrayerAlarmScheduler.ACTION_PRAYER_ALARM -> Unit
            else -> return
        }

        val prayer = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER).orEmpty()
        if (prayer.isBlank()) return
        val requestCode = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REQUEST_CODE, -1)
        val triggerAtMillis = intent.getLongExtra(PrayerAlarmScheduler.EXTRA_TRIGGER_AT_MILLIS, -1L)
        PrayerAlarmScheduler.markAlarmDelivered(context, requestCode, triggerAtMillis, prayer)

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                    ensurePrayerChannel(context)
                    val isArabic = runCatching { SovereignDataStore(context).isArabic.first() }
                        .getOrDefault(java.util.Locale.getDefault().language == "ar")
                    val name = prayerName(prayer, isArabic)
                    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.btn_star_big_on)
                        .setContentTitle(if (isArabic) "حان وقت صلاة $name" else "$name prayer time")
                        .setContentText(if (isArabic) "الصلاة خير من كل ما يشغلك." else "Prayer is better than everything that distracts you.")
                        .setColor(notificationAccentColor(context))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setAutoCancel(true)
                        .build()
                    NotificationManagerCompat.from(context).notify(5_000 + (prayer.hashCode() and Int.MAX_VALUE), notification)
                }
            } finally {
                PrayerAlarmScheduler.scheduleUpcoming(context)
                pendingResult.finish()
                scope.cancel()
            }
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
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager?.getNotificationChannel(CHANNEL_ID) == null) {
            manager?.createNotificationChannel(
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
    }

    private fun notificationAccentColor(context: Context): Int {
        return if (AdaptiveEngine(context).uiConfig.value.resolvedVisualTheme() == "amber") {
            android.graphics.Color.rgb(232, 137, 43)
        } else {
            android.graphics.Color.rgb(47, 107, 255)
        }
    }

    companion object {
        private const val CHANNEL_ID = "prayer_alerts"
    }
}
