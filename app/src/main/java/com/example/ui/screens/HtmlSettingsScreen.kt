package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.batoulapps.adhan.Prayer
import com.example.data.remote.GeminiConnectionPhase
import com.example.data.remote.GeminiModelStatus
import com.example.prayer.PrayerAlarmScheduler
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.formatGeminiVerificationFailure
import org.json.JSONArray
import org.json.JSONObject

/**
 * Masks the API key status so the actual secret key string is NEVER injected into WebView JS.
 */
internal fun maskApiKeyStatus(apiKey: String, isArabic: Boolean): String {
    if (apiKey.isBlank()) {
        return if (isArabic) "غير مُعدّ حالياً" else "Not configured"
    }
    val tail = if (apiKey.length >= 8) "••••${apiKey.takeLast(4)}" else "••••"
    return if (isArabic) "مُعدّ ($tail)" else "Configured ($tail)"
}

internal fun buildSettingsPagePayload(
    isArabic: Boolean,
    isAmber: Boolean,
    autoTheme: Boolean,
    appPinEnabled: Boolean,
    canScheduleExactAlarms: Boolean,
    apiKeyStatus: String,
    apiKeyConfigured: Boolean,
    prayerNotificationStates: Map<Prayer, Boolean> =
        PrayerAlarmScheduler.OBLIGATORY_PRAYERS.associateWith { true },
    reminderLeadMinutes: Int = 0,
    geminiStatus: GeminiModelStatus = GeminiModelStatus(),
    isVerifyingGeminiKey: Boolean = false,
    geminiVerificationMessage: String? = null,
    geminiVerificationSucceeded: Boolean? = null
): JSONObject {
    val blocks = JSONArray().apply {
        put(
            pageBlock("section") {
                put("text", if (isArabic) "المظهر واللغة" else "Appearance & Language")
            }
        )
        put(
            pageBlock("actions") {
                put("items", JSONArray().apply {
                    put(pageActionBtn(if (isArabic) "الكوبالت" else "Cobalt", "theme:cobalt", active = !isAmber))
                    put(pageActionBtn(if (isArabic) "العنبر" else "Amber", "theme:amber", active = isAmber))
                })
            }
        )
        put(
            pageBlock("row") {
                put("icon", "set")
                put("title", if (isArabic) "التبديل التلقائي للمظهر" else "Automatic theme switch")
                put(
                    "subtitle",
                    if (autoTheme) {
                        if (isArabic) "مفعّل · أزرق نهاراً وعنبر مساءً" else "Enabled · blue by day, amber at night"
                    } else {
                        if (isArabic) "متوقف · اختيار يدوي" else "Disabled · manual choice"
                    }
                )
                put("checked", autoTheme)
                put("action", "toggle_auto_theme")
            }
        )
        put(
            pageBlock("row") {
                put("icon", "chat")
                put("title", if (isArabic) "لغة الواجهة" else "Interface language")
                put("subtitle", if (isArabic) "العربية · اضغط للتبديل إلى English" else "English · tap to switch to العربية")
                put("action", "toggle_language")
            }
        )

        put(
            pageBlock("section") {
                put("text", if (isArabic) "الأمان" else "Security")
            }
        )
        put(
            pageBlock("row") {
                put("icon", "shield")
                put("title", if (isArabic) "إدارة رمز قفل التطبيق" else "Manage app PIN")
                put(
                    "subtitle",
                    if (appPinEnabled) {
                        if (isArabic) "مفعّل · اضغط للتعديل أو الإيقاف" else "Enabled · tap to manage"
                    } else {
                        if (isArabic) "غير مفعّل · اضغط لإنشاء رمز" else "Disabled · tap to set up"
                    }
                )
                put("action", "open_app_lock")
            }
        )

        put(
            pageBlock("section") {
                put("text", if (isArabic) "إشعارات الصلاة" else "Prayer Notifications")
            }
        )
        put(
            pageBlock("note") {
                put("icon", "book")
                put(
                    "title",
                    if (canScheduleExactAlarms) {
                        if (isArabic) "التنبيهات الدقيقة مفعّلة" else "Exact alarms enabled"
                    } else {
                        if (isArabic) "التنبيهات الدقيقة غير مفعّلة" else "Exact alarms not allowed"
                    }
                )
                put(
                    "text",
                    if (isArabic) {
                        "يحتاج تنبيه الأذان إلى إذن «التنبيهات والتذكيرات الدقيقة» ليصل في موعد الصلاة تماماً حتى عند سكون الجهاز. بدون هذا الإذن، قد يؤخّر النظام الإشعار بضع دقائق."
                    } else {
                        "Prayer alerts use the Exact Alarms & Reminders permission so notifications arrive right on time even when the device is idle. Without it, Android may delay delivery slightly."
                    }
                )
            }
        )
        put(
            pageBlock("actions") {
                put(
                    "items",
                    JSONArray().apply {
                        put(
                            pageActionBtn(
                                label = if (canScheduleExactAlarms) {
                                    if (isArabic) "إعدادات المنبّه الدقيق (مفعّل)" else "Exact Alarm Settings (Allowed)"
                                } else {
                                    if (isArabic) "تفعيل المنبّه الدقيق للصلاة" else "Allow Exact Prayer Alarms"
                                },
                                action = "request_exact_alarm",
                                active = canScheduleExactAlarms
                            )
                        )
                    }
                )
            }
        )
        val enabledPrayersCount = PrayerAlarmScheduler.OBLIGATORY_PRAYERS.count { prayer ->
            prayerNotificationStates[prayer] ?: true
        }
        put(
            pageBlock("note") {
                put("icon", "book")
                put(
                    "title",
                    if (isArabic) "تنبيهات الصلوات ($enabledPrayersCount من 5)"
                    else "Alerts per prayer ($enabledPrayersCount of 5)"
                )
                put(
                    "text",
                    if (isArabic) "اختر الصلوات المفعّلة واضبط تذكيراً استباقياً قبل الأذان."
                    else "Choose which prayers notify you and optional pre-adhan reminder."
                )
            }
        )
        put(
            pageBlock("chips") {
                put(
                    "items",
                    JSONArray().apply {
                        PrayerAlarmScheduler.OBLIGATORY_PRAYERS.forEach { prayer ->
                            val enabled = prayerNotificationStates[prayer] ?: true
                            val label = localizePrayerLabel(prayer.name, isArabic)
                            put(pageChip(label, "notif_prayer:${prayer.name}", active = enabled))
                        }
                    }
                )
            }
        )
        put(
            pageBlock("actions") {
                put(
                    "items",
                    JSONArray().apply {
                        PrayerAlarmScheduler.ALLOWED_REMINDER_LEAD_MINUTES.forEach { mins ->
                            val label = if (mins == 0) {
                                if (isArabic) "عند الأذان" else "At adhan"
                            } else {
                                if (isArabic) "قبل $mins د" else "${mins}m early"
                            }
                            put(
                                pageActionBtn(
                                    label = label,
                                    action = "notif_lead:$mins",
                                    active = (reminderLeadMinutes == mins)
                                )
                            )
                        }
                    }
                )
            }
        )

        put(
            pageBlock("section") {
                put("text", if (isArabic) "مفتاح Gemini API" else "Gemini API Key")
            }
        )
        val isChecking = isVerifyingGeminiKey || geminiStatus.phase == GeminiConnectionPhase.VERIFYING
        val selectedModel = geminiStatus.selectedModelId?.takeIf { it.isNotBlank() }
        val isConnected = !isChecking &&
            apiKeyConfigured &&
            selectedModel != null &&
            geminiStatus.phase == GeminiConnectionPhase.CONNECTED

        val statusTitle = when {
            isChecking ->
                if (isArabic) "جارٍ التحقق من الاتصال..." else "Verifying connection..."
            isConnected ->
                if (isArabic) "متصل وجاهز للاستخدام" else "Connected and ready"
            geminiStatus.phase == GeminiConnectionPhase.ERROR && geminiVerificationSucceeded != true ->
                if (isArabic) "تعذر التحقق من الاتصال" else "Connection check failed"
            apiKeyConfigured ->
                if (isArabic) "المفتاح محفوظ محلياً" else "Key saved locally"
            else ->
                if (isArabic) "حالة المفتاح" else "Key status"
        }

        val statusText = buildString {
            append(apiKeyStatus)
            when {
                isChecking -> {
                    append(
                        if (isArabic) {
                            " · جارٍ فحص الصلاحية واكتشاف النماذج المتوافقة وتجربة المحادثة..."
                        } else {
                            " · Checking key validity, discovering compatible models, and testing generation..."
                        }
                    )
                }
                isConnected -> {
                    val activeModel = selectedModel!!
                    append(
                        if (isArabic) " · النموذج المختار: $activeModel"
                        else " · Selected model: $activeModel"
                    )
                    append(
                        if (geminiStatus.freeTierVerified) {
                            if (isArabic) " (فئة Flash الموثّقة للمستوى المجاني)"
                            else " (Verified free-tier Flash family)"
                        } else {
                            if (isArabic) " (نموذج متوافق؛ الفوترة والحصة حسب إعداد حسابك)"
                            else " (Compatible model; billing and quota depend on your account)"
                        }
                    )
                    if (geminiStatus.availableModelsCount > 0) {
                        append(
                            if (isArabic) " · النماذج المتوافقة: ${geminiStatus.availableModelsCount}"
                            else " · Compatible models: ${geminiStatus.availableModelsCount}"
                        )
                    }
                }
                apiKeyConfigured && geminiStatus.phase == GeminiConnectionPhase.NOT_CONFIGURED -> {
                    append(
                        if (isArabic) " · اضغط «إعادة الاختبار» لاكتشاف النموذج وتأكيد الاتصال."
                        else " · Tap \"Re-test connection\" to discover a model and verify."
                    )
                }
            }
        }

        put(
            pageBlock("note") {
                put("icon", "touch")
                put("title", statusTitle)
                put("text", statusText)
            }
        )

        val feedbackNoteText = geminiVerificationMessage?.takeIf { it.isNotBlank() }
            ?: if (geminiStatus.phase == GeminiConnectionPhase.ERROR && geminiStatus.failureReason != null) {
                formatGeminiVerificationFailure(
                    reason = geminiStatus.failureReason,
                    httpStatus = null,
                    hadPreviousKey = false,
                    isArabic = isArabic
                )
            } else {
                null
            }
        if (feedbackNoteText != null && !isChecking) {
            put(
                pageBlock("note") {
                    put("icon", if (geminiVerificationSucceeded == true) "shield" else "book")
                    put(
                        "title",
                        if (geminiVerificationSucceeded == true) {
                            if (isArabic) "نتيجة التحقق" else "Verification result"
                        } else {
                            if (isArabic) "تنبيه التحقق" else "Verification alert"
                        }
                    )
                    put("text", feedbackNoteText)
                }
            )
        }

        put(
            pageBlock("field") {
                put("id", "api_key_input")
                put("inputType", "password")
                put("disabled", isChecking)
                put(
                    "label",
                    if (isArabic) "إدخال مفتاح جديد (يُفحص قبل الحفظ ويُحفظ مشفّراً)"
                    else "Enter a new key (verified before saving, stored encrypted)"
                )
                put("placeholder", if (isArabic) "ألصق مفتاح Gemini API" else "Paste Gemini API key")
                put("submitAction", "save_api_key")
                put(
                    "submitLabel",
                    when {
                        isChecking -> if (isArabic) "جارٍ التحقق..." else "Verifying..."
                        else -> if (isArabic) "تحقق واتصل" else "Verify & Connect"
                    }
                )
            }
        )
        if (apiKeyConfigured) {
            put(
                pageBlock("actions") {
                    put(
                        "items",
                        JSONArray().apply {
                            put(
                                pageActionBtn(
                                    label = if (isChecking) {
                                        if (isArabic) "جارٍ الاختبار..." else "Testing..."
                                    } else {
                                        if (isArabic) "إعادة الاختبار" else "Re-test connection"
                                    },
                                    action = "retest_api_key",
                                    active = isConnected,
                                    disabled = isChecking
                                )
                            )
                            put(
                                pageActionBtn(
                                    label = if (isArabic) "مسح المفتاح" else "Clear key",
                                    action = "clear_api_key",
                                    disabled = isChecking
                                )
                            )
                        }
                    )
                }
            )
        }

        put(
            pageBlock("section") {
                put("text", if (isArabic) "إضافي" else "More")
            }
        )
        put(
            pageBlock("row") {
                put("icon", "learn")
                put("title", if (isArabic) "تخصيص الواجهة" else "UI Customizer")
                put("subtitle", if (isArabic) "اقتراح تعديلات بموافقتك" else "AI-assisted adjustments")
                put("action", "open_customize")
            }
        )
        put(
            pageBlock("row") {
                put("icon", "book")
                put("title", if (isArabic) "حول التطبيق" else "About App")
                put("subtitle", "A.SYRIA")
                put("action", "open_about")
            }
        )
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "الإعدادات" else "Settings",
        subtitle = if (isArabic) "اللغة · المظهر · الأمان" else "Language · Theme · Security",
        blocks = blocks
    )
}

@Composable
fun HtmlSettingsScreen(
    viewModel: DashboardViewModel,
    onClose: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenCustomize: () -> Unit,
    onOpenAppLock: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isArabic by viewModel.isArabic.collectAsState()
    val appPinEnabled by viewModel.isAppPinEnabled.collectAsState()
    val uiConfig by viewModel.uiConfig.collectAsState()
    val apiKey by viewModel.customApiKey.collectAsState()
    val geminiStatus by viewModel.geminiStatus.collectAsState()
    val isVerifyingGeminiKey by viewModel.isVerifyingGeminiKey.collectAsState()
    val geminiVerificationMessage by viewModel.geminiVerificationMessage.collectAsState()
    val geminiVerificationSucceeded by viewModel.geminiVerificationSucceeded.collectAsState()
    var isAmber by remember(context) { mutableStateOf(HtmlThemePrefs.isAmber(context)) }
    var canScheduleExactAlarms by remember(context) {
        mutableStateOf(PrayerAlarmScheduler.canScheduleExactAlarms(context))
    }
    var prayerNotificationStates by remember(context) {
        mutableStateOf(PrayerAlarmScheduler.getPrayerNotificationStates(context))
    }
    var reminderLeadMinutes by remember(context) {
        mutableIntStateOf(PrayerAlarmScheduler.getReminderLeadMinutes(context))
    }
    var clearDraftSignal by remember { mutableIntStateOf(0) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastSignal by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = PrayerAlarmScheduler.canScheduleExactAlarms(context)
                if (updated != canScheduleExactAlarms) {
                    canScheduleExactAlarms = updated
                    PrayerAlarmScheduler.scheduleUpcoming(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val payload = remember(
        isArabic,
        isAmber,
        uiConfig.autoVisualTheme,
        appPinEnabled,
        canScheduleExactAlarms,
        apiKey,
        prayerNotificationStates,
        reminderLeadMinutes,
        geminiStatus,
        isVerifyingGeminiKey,
        geminiVerificationMessage,
        geminiVerificationSucceeded
    ) {
        buildSettingsPagePayload(
            isArabic = isArabic,
            isAmber = isAmber,
            autoTheme = uiConfig.autoVisualTheme,
            appPinEnabled = appPinEnabled,
            canScheduleExactAlarms = canScheduleExactAlarms,
            apiKeyStatus = maskApiKeyStatus(apiKey, isArabic),
            apiKeyConfigured = apiKey.isNotBlank(),
            prayerNotificationStates = prayerNotificationStates,
            reminderLeadMinutes = reminderLeadMinutes,
            geminiStatus = geminiStatus,
            isVerifyingGeminiKey = isVerifyingGeminiKey,
            geminiVerificationMessage = geminiVerificationMessage,
            geminiVerificationSucceeded = geminiVerificationSucceeded
        )
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_settings_screen",
        contentDescription = if (isArabic) "الإعدادات" else "Settings",
        onBack = onClose,
        clearDraftSignal = clearDraftSignal,
        toastMessage = toastMsg,
        toastSignal = toastSignal,
        onInput = { action, value ->
            if (action == "save_api_key") {
                viewModel.verifyAndSaveGeminiApiKey(value) { verified, message ->
                    if (verified) {
                        clearDraftSignal++
                    }
                    toastMsg = message
                    toastSignal++
                }
            }
        },
        onAction = { action ->
            when (action) {
                "theme:cobalt" -> {
                    isAmber = false
                    HtmlThemePrefs.setAmber(context, false)
                    viewModel.setAutomaticVisualTheme(false)
                    viewModel.setVisualTheme("blue")
                }
                "theme:amber" -> {
                    isAmber = true
                    HtmlThemePrefs.setAmber(context, true)
                    viewModel.setAutomaticVisualTheme(false)
                    viewModel.setVisualTheme("amber")
                }
                "toggle_auto_theme" -> viewModel.setAutomaticVisualTheme(!uiConfig.autoVisualTheme)
                "toggle_language" -> viewModel.setArabic(!isArabic)
                "request_exact_alarm" -> {
                    val exactIntent = PrayerAlarmScheduler.buildExactAlarmSettingsIntent(context)
                    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    runCatching {
                        if (exactIntent.resolveActivity(context.packageManager) != null) {
                            context.startActivity(exactIntent)
                        } else {
                            context.startActivity(fallbackIntent)
                        }
                    }.onFailure {
                        runCatching { context.startActivity(fallbackIntent) }
                    }
                }
                "retest_api_key" -> {
                    viewModel.retestGeminiApiKey { _, message ->
                        toastMsg = message
                        toastSignal++
                    }
                }
                "clear_api_key" -> {
                    viewModel.clearGeminiApiKey { message ->
                        clearDraftSignal++
                        toastMsg = message
                        toastSignal++
                    }
                }
                "open_app_lock" -> onOpenAppLock()
                "open_customize" -> onOpenCustomize()
                "open_about" -> onOpenAbout()
                else -> when {
                    action.startsWith("notif_prayer:") -> {
                        val prayerName = action.removePrefix("notif_prayer:")
                        val prayer = PrayerAlarmScheduler.OBLIGATORY_PRAYERS.firstOrNull { it.name == prayerName }
                        if (prayer != null) {
                            val nextEnabled = !(prayerNotificationStates[prayer] ?: true)
                            PrayerAlarmScheduler.setPrayerNotificationEnabled(context, prayer, nextEnabled)
                            prayerNotificationStates = PrayerAlarmScheduler.getPrayerNotificationStates(context)
                            PrayerAlarmScheduler.scheduleUpcoming(context)
                            toastMsg = if (isArabic) "تم تحديث تنبيهات الصلاة" else "Prayer alerts updated"
                            toastSignal++
                        }
                    }
                    action.startsWith("notif_lead:") -> {
                        val mins = action.removePrefix("notif_lead:").toIntOrNull()
                        if (mins != null && mins in PrayerAlarmScheduler.ALLOWED_REMINDER_LEAD_MINUTES) {
                            PrayerAlarmScheduler.setReminderLeadMinutes(context, mins)
                            reminderLeadMinutes = PrayerAlarmScheduler.getReminderLeadMinutes(context)
                            PrayerAlarmScheduler.scheduleUpcoming(context)
                            toastMsg = if (isArabic) "تم ضبط وقت التذكير" else "Reminder timing updated"
                            toastSignal++
                        }
                    }
                }
            }
        }
    )
}
