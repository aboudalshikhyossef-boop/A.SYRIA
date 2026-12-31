package com.example.habit.system

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.asyria.v4.R
import com.example.MainActivity
import com.example.habit.HabitConfig
import com.example.habit.data.DelayOffer
import com.example.habit.domain.DelayOfferEngine

object HabitNotifications {

    const val ACTION_LOG_NOW = "com.example.habit.action.LOG_NOW"
    const val ACTION_SHOW_BACKDATE = "com.example.habit.action.SHOW_BACKDATE"
    const val ACTION_LOG_BACKDATE = "com.example.habit.action.LOG_BACKDATE"
    const val ACTION_UNDO = "com.example.habit.action.UNDO"
    const val ACTION_TOGGLE_BLOCKED = "com.example.habit.action.TOGGLE_BLOCKED"
    const val ACTION_RESTORE_LOGGER = "com.example.habit.action.RESTORE_LOGGER"
    const val ACTION_EVENING_ANSWER = "com.example.habit.action.EVENING_ANSWER"
    const val ACTION_EVENING_MORE = "com.example.habit.action.EVENING_MORE"

    // Phase 3 urge-based delay & SYNC actions
    const val ACTION_START_WAIT = "com.example.habit.action.START_WAIT"
    const val ACTION_REFUSE_WAIT = "com.example.habit.action.REFUSE_WAIT"
    const val ACTION_LOG_AFTER_WAIT = "com.example.habit.action.LOG_AFTER_WAIT"
    const val ACTION_DISMISS_PROMPT = "com.example.habit.action.DISMISS_PROMPT"
    const val ACTION_SYNC_YES = "com.example.habit.action.SYNC_YES"
    const val ACTION_SYNC_NOT_YET = "com.example.habit.action.SYNC_NOT_YET"

    // Phase 4 Ramadan & Eid confirmation actions
    const val ACTION_RAMADAN_YES = "com.example.habit.action.RAMADAN_YES"
    const val ACTION_RAMADAN_NOT_YET = "com.example.habit.action.RAMADAN_NOT_YET"
    const val ACTION_RAMADAN_OPT_OUT = "com.example.habit.action.RAMADAN_OPT_OUT"
    const val ACTION_EID_YES = "com.example.habit.action.EID_YES"
    const val ACTION_EID_NOT_YET = "com.example.habit.action.EID_NOT_YET"

    const val EXTRA_BACKDATE_MIN = "extra_backdate_min"
    const val EXTRA_EVENT_ID = "extra_event_id"
    const val EXTRA_LOGGED_WALL_MS = "extra_logged_wall_ms"
    const val EXTRA_MISSED_BUCKET = "extra_missed_bucket"
    const val EXTRA_OPEN_HABIT_TAB = "extra_open_habit"
    const val EXTRA_OPEN_EVENING_CHECK = "extra_open_evening_check"
    const val EXTRA_OFFER_ID = "extra_offer_id"
    const val EXTRA_PROMPT_KIND = "extra_prompt_kind"

    const val PROMPT_KIND_SYNC = "SYNC"
    const val PROMPT_KIND_DAY7 = "DAY7"
    const val PROMPT_KIND_URGE = "URGE"

    private const val RC_OPEN_HABIT = 71100
    private const val RC_LOG_NOW = 71101
    private const val RC_SHOW_BACKDATE = 71102
    private const val RC_TOGGLE_BLOCKED = 71103
    private const val RC_BACKDATE_5 = 71104
    private const val RC_BACKDATE_10 = 71105
    private const val RC_BACKDATE_30 = 71106
    private const val RC_UNDO = 71107
    private const val RC_RESTORE = 71108
    private const val RC_EVENING_OPEN = 71120
    private const val RC_EVENING_NO = 71121
    private const val RC_EVENING_1_2 = 71122
    private const val RC_EVENING_MORE = 71123
    private const val RC_EVENING_3_5 = 71124
    private const val RC_EVENING_OVER = 71125
    private const val RC_START_WAIT = 71130
    private const val RC_REFUSE_WAIT = 71131
    private const val RC_LOG_AFTER_WAIT = 71132
    private const val RC_DISMISS_PROMPT = 71133
    private const val RC_SYNC_YES = 71134
    private const val RC_SYNC_NOT_YET = 71135
    private const val RC_RAMADAN_YES = 71140
    private const val RC_RAMADAN_NOT_YET = 71141
    private const val RC_RAMADAN_OPT_OUT = 71142
    private const val RC_EID_YES = 71143
    private const val RC_EID_NOT_YET = 71144

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(HabitConfig.CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            HabitConfig.CHANNEL_ID,
            "إيقاعي — تسجيل التدخين",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعارات هادئة وصامتة لتسجيل التدخين ومتابعة إيقاع الانتظار"
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun postQuietLogger(
        context: Context,
        isBlockedActive: Boolean,
        showWaitAction: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val blockedLabel = if (isBlockedActive) "إنهاء عدم القدرة" else "لا أستطيع الآن"
        val bodyText = if (isBlockedActive) {
            "فترة عدم القدرة على التدخين نشطة حالياً"
        } else {
            "اضغط لتسجيل سيجارة بلمسة واحدة"
        }

        val builder = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — تسجيل التدخين")
            .setContentText(bodyText)
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .addAction(0, "سجّل سيجارة", actionPendingIntent(context, ACTION_LOG_NOW, RC_LOG_NOW))

        if (showWaitAction) {
            builder.addAction(0, "انتظر معي", actionPendingIntent(context, ACTION_START_WAIT, RC_START_WAIT))
        } else {
            builder.addAction(0, "قبل قليل", actionPendingIntent(context, ACTION_SHOW_BACKDATE, RC_SHOW_BACKDATE))
        }
        builder.addAction(0, blockedLabel, actionPendingIntent(context, ACTION_TOGGLE_BLOCKED, RC_TOGGLE_BLOCKED))

        notifySafely(context, HabitConfig.NOTIFICATION_ID_LOGGER, builder.build())
    }

    fun postActiveCountdown(
        context: Context,
        offer: DelayOffer,
        reason: String?,
        copingChoices: String?
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val endMs = DelayOfferEngine.countdownEndEpochMs(offer)
        val suggestions = DelayOfferEngine.copingSuggestions(copingChoices, isArabic = true)
        val tipIndex = ((offer.urgeAtEpochMs / 60_000L) % suggestions.size.coerceAtLeast(1)).toInt()
        val suggestion = suggestions.getOrElse(tipIndex) { "خذ 5 أنفاس عميقة وبطيئة" }

        val contentLine = buildString {
            if (!reason.isNullOrBlank()) {
                append(reason.trim())
                append(" · ")
            }
            append(suggestion)
        }

        val refuseIntent = Intent(context, HabitActionReceiver::class.java).apply {
            action = ACTION_REFUSE_WAIT
            putExtra(EXTRA_OFFER_ID, offer.id)
        }
        val refusePending = PendingIntent.getBroadcast(
            context,
            RC_REFUSE_WAIT,
            refuseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val logAfterIntent = Intent(context, HabitActionReceiver::class.java).apply {
            action = ACTION_LOG_AFTER_WAIT
            putExtra(EXTRA_OFFER_ID, offer.id)
        }
        val logAfterPending = PendingIntent.getBroadcast(
            context,
            RC_LOG_AFTER_WAIT,
            logAfterIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — انتظار هادئ (${offer.delayMin} د)")
            .setContentText(contentLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentLine))
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(endMs)
            .setShowWhen(true)
            .addAction(0, "لن أنتظر", refusePending)
            .addAction(0, "انتظرت — سجّل", logAfterPending)
            .build()

        notifySafely(context, HabitConfig.NOTIFICATION_ID_LOGGER, notification)
    }

    fun postSyncPrompt(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — معايرة التوقع")
            .setContentText("نتوقع أنك تشتهي سيجارة الآن، صحيح؟")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "نعم", actionPendingIntent(context, ACTION_SYNC_YES, RC_SYNC_YES))
            .addAction(0, "ليس بعد", actionPendingIntent(context, ACTION_SYNC_NOT_YET, RC_SYNC_NOT_YET))
            .build()

        notifySafely(context, HabitConfig.NOTIFICATION_ID_PROMPT, notification)
    }

    fun postDay7MorningPrompt(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — صباح هادئ")
            .setContentText("صباح الخير. حين تشتهي، اضغط «انتظر معي» قبل أن تشعل.")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "انتظر معي", actionPendingIntent(context, ACTION_START_WAIT, RC_START_WAIT))
            .build()

        notifySafely(context, HabitConfig.NOTIFICATION_ID_PROMPT, notification)
    }

    fun postOptionalUrgePrompt(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — تسجيل التدخين")
            .setContentText("تشتهي سيجارة الآن؟")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "انتظر معي", actionPendingIntent(context, ACTION_START_WAIT, RC_START_WAIT))
            .addAction(0, "ليس الآن", actionPendingIntent(context, ACTION_DISMISS_PROMPT, RC_DISMISS_PROMPT))
            .build()

        notifySafely(context, HabitConfig.NOTIFICATION_ID_PROMPT, notification)
    }

    fun postBackdateChoices(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val builder = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — تسجيل التدخين")
            .setContentText("اختر وقت التدخين التقريبي")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setOnlyAlertOnce(true)

        val options = HabitConfig.MAX_RECENT_BACKDATE_OPTIONS_MIN
        val requestCodes = listOf(RC_BACKDATE_5, RC_BACKDATE_10, RC_BACKDATE_30)
        options.forEachIndexed { idx, minutes ->
            val intent = Intent(context, HabitActionReceiver::class.java).apply {
                action = ACTION_LOG_BACKDATE
                putExtra(EXTRA_BACKDATE_MIN, minutes)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                requestCodes.getOrElse(idx) { RC_BACKDATE_5 + idx },
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "قبل $minutes د", pending)
        }

        notifySafely(context, HabitConfig.NOTIFICATION_ID_LOGGER, builder.build())
    }

    fun postLoggedConfirmation(
        context: Context,
        eventId: Long,
        loggedWallMs: Long,
        deduplicated: Boolean
    ) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val text = if (deduplicated) "سُجّلت قبل لحظات" else "تم تسجيل سيجارة"
        val builder = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — تسجيل التدخين")
            .setContentText(text)
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setOnlyAlertOnce(true)

        if (!deduplicated && eventId > 0L) {
            val undoIntent = Intent(context, HabitActionReceiver::class.java).apply {
                action = ACTION_UNDO
                putExtra(EXTRA_EVENT_ID, eventId)
                putExtra(EXTRA_LOGGED_WALL_MS, loggedWallMs)
            }
            val undoPending = PendingIntent.getBroadcast(
                context,
                RC_UNDO,
                undoIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "تراجع", undoPending)
        }

        builder.addAction(
            0,
            "العودة للتسجيل",
            actionPendingIntent(context, ACTION_RESTORE_LOGGER, RC_RESTORE)
        )

        notifySafely(context, HabitConfig.NOTIFICATION_ID_LOGGER, builder.build())
    }

    fun postEveningCheckIn(context: Context, expandedMore: Boolean = false) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val builder = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — تسجيل التدخين")
            .setContentText("هل فاتك تسجيل سيجارة اليوم؟")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = true))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)

        if (!expandedMore) {
            builder.addAction(0, "لا", eveningAnswerIntent(context, "0", RC_EVENING_NO))
            builder.addAction(0, "1–2", eveningAnswerIntent(context, "1-2", RC_EVENING_1_2))
            builder.addAction(0, "3–5 / أكثر", actionPendingIntent(context, ACTION_EVENING_MORE, RC_EVENING_MORE))
        } else {
            builder.addAction(0, "3–5", eveningAnswerIntent(context, "3-5", RC_EVENING_3_5))
            builder.addAction(0, "أكثر", eveningAnswerIntent(context, "6+", RC_EVENING_OVER))
            builder.addAction(0, "لا", eveningAnswerIntent(context, "0", RC_EVENING_NO))
        }

        notifySafely(context, HabitConfig.NOTIFICATION_ID_EVENING, builder.build())
    }

    fun postRamadanConfirmPrompt(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — بداية رمضان")
            .setContentText("هل غدًا أول رمضان في بلدك؟")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "نعم", actionPendingIntent(context, ACTION_RAMADAN_YES, RC_RAMADAN_YES))
            .addAction(0, "ليس بعد", actionPendingIntent(context, ACTION_RAMADAN_NOT_YET, RC_RAMADAN_NOT_YET))
            .addAction(0, "لا أصوم", actionPendingIntent(context, ACTION_RAMADAN_OPT_OUT, RC_RAMADAN_OPT_OUT))
            .build()

        notifySafely(context, HabitConfig.NOTIFICATION_ID_RAMADAN, notification)
    }

    fun postEidConfirmPrompt(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, HabitConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_habit_rhythm)
            .setContentTitle("إيقاعي — عيد الفطر")
            .setContentText("هل غدًا العيد؟")
            .setContentIntent(openHabitPendingIntent(context, openEveningCheck = false))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "نعم", actionPendingIntent(context, ACTION_EID_YES, RC_EID_YES))
            .addAction(0, "ليس بعد", actionPendingIntent(context, ACTION_EID_NOT_YET, RC_EID_NOT_YET))
            .build()

        notifySafely(context, HabitConfig.NOTIFICATION_ID_RAMADAN, notification)
    }

    fun cancelEveningCheckIn(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context)
                .cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_EVENING)
        }
    }

    fun cancelPrompt(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context)
                .cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_PROMPT)
        }
    }

    fun cancelRamadanPrompt(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context)
                .cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_RAMADAN)
        }
    }

    fun cancelAll(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        runCatching { manager.cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_LOGGER) }
        runCatching { manager.cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_EVENING) }
        runCatching { manager.cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_PROMPT) }
        runCatching { manager.cancel(HabitConfig.NOTIFICATION_TAG, HabitConfig.NOTIFICATION_ID_RAMADAN) }
    }

    fun pulseShortHaptic(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private fun openHabitPendingIntent(context: Context, openEveningCheck: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_HABIT_TAB, true)
            putExtra(EXTRA_OPEN_EVENING_CHECK, openEveningCheck)
        }
        return PendingIntent.getActivity(
            context,
            if (openEveningCheck) RC_EVENING_OPEN else RC_OPEN_HABIT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(context: Context, actionName: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, HabitActionReceiver::class.java).apply {
            action = actionName
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun eveningAnswerIntent(context: Context, bucket: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, HabitActionReceiver::class.java).apply {
            action = ACTION_EVENING_ANSWER
            putExtra(EXTRA_MISSED_BUCKET, bucket)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifySafely(context: Context, id: Int, notification: Notification) {
        if (!canPostNotifications(context)) return
        runCatching {
            NotificationManagerCompat.from(context).notify(HabitConfig.NOTIFICATION_TAG, id, notification)
        }
    }
}
