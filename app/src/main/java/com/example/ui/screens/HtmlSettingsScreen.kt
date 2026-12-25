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
import com.example.prayer.PrayerAlarmScheduler
import com.example.ui.viewmodel.DashboardViewModel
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
    apiKeyConfigured: Boolean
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

        put(
            pageBlock("section") {
                put("text", if (isArabic) "مفتاح Gemini API" else "Gemini API Key")
            }
        )
        put(
            pageBlock("note") {
                put("icon", "touch")
                put("title", if (isArabic) "حالة المفتاح" else "Key status")
                put("text", apiKeyStatus)
            }
        )
        put(
            pageBlock("field") {
                put("id", "api_key_input")
                put("inputType", "password")
                put("label", if (isArabic) "إدخال مفتاح جديد (يُحفظ محلياً فقط)" else "Enter a new key (stored locally only)")
                put("placeholder", if (isArabic) "ألصق مفتاح Gemini API" else "Paste Gemini API key")
                put("submitAction", "save_api_key")
                put("submitLabel", if (isArabic) "حفظ المفتاح" else "Save key")
                if (apiKeyConfigured) {
                    put("secondaryAction", "clear_api_key")
                    put("secondaryLabel", if (isArabic) "مسح المفتاح" else "Clear key")
                }
            }
        )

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
    var isAmber by remember(context) { mutableStateOf(HtmlThemePrefs.isAmber(context)) }
    var canScheduleExactAlarms by remember(context) {
        mutableStateOf(PrayerAlarmScheduler.canScheduleExactAlarms(context))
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
        apiKey
    ) {
        buildSettingsPagePayload(
            isArabic = isArabic,
            isAmber = isAmber,
            autoTheme = uiConfig.autoVisualTheme,
            appPinEnabled = appPinEnabled,
            canScheduleExactAlarms = canScheduleExactAlarms,
            apiKeyStatus = maskApiKeyStatus(apiKey, isArabic),
            apiKeyConfigured = apiKey.isNotBlank()
        )
    }

    HtmlPageHost(
        payload = payload,
        isAmber = isAmber,
        testTag = "html_settings_webview",
        contentDescription = if (isArabic) "الإعدادات" else "Settings",
        onBack = onClose,
        clearDraftSignal = clearDraftSignal,
        toastMessage = toastMsg,
        toastSignal = toastSignal,
        onInput = { action, value ->
            if (action == "save_api_key") {
                val trimmed = value.trim()
                if (trimmed.isNotEmpty()) {
                    viewModel.updateCustomApiKey(trimmed)
                    clearDraftSignal++
                    toastMsg = if (isArabic) "تم حفظ مفتاح API محلياً" else "API key saved locally"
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
                "clear_api_key" -> {
                    viewModel.updateCustomApiKey("")
                    clearDraftSignal++
                    toastMsg = if (isArabic) "تم مسح مفتاح API" else "API key cleared"
                    toastSignal++
                }
                "open_app_lock" -> onOpenAppLock()
                "open_customize" -> onOpenCustomize()
                "open_about" -> onOpenAbout()
            }
        }
    )
}
