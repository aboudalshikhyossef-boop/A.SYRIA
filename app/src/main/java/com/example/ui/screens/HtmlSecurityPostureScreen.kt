package com.example.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray
import org.json.JSONObject

private const val POSTURE_HOME_PREFS = "html_home_prefs"
private const val POSTURE_LAST_CHECK_KEY = "last_posture_check_ms"

internal fun buildSecurityPosturePagePayload(
    isArabic: Boolean,
    deviceScreenLockSecure: Boolean,
    appPinEnabled: Boolean,
    networkValidated: Boolean,
    connectionType: String,
    apiKeyConfigured: Boolean,
    apiKeyStatus: String,
    geminiModelId: String?,
    lastCheckEpochMs: Long
): JSONObject {
    val posture = evaluateLocalSecurityPosture(
        deviceScreenLockSecure = deviceScreenLockSecure,
        appPinEnabled = appPinEnabled,
        networkValidated = networkValidated,
        apiKeyConfigured = apiKeyConfigured,
        lastCheckEpochMs = lastCheckEpochMs,
        isArabic = isArabic
    )

    val activeBadge = if (isArabic) "مفعّل" else "Active"
    val missingBadge = if (isArabic) "يتطلب إجراء" else "Fix available"

    val blocks = JSONArray().apply {
        put(
            pageBlock("gauge") {
                put("icon", "shield")
                put("percent", posture.percent)
                put("title", posture.title)
                put("subtitle", posture.subtitle)
            }
        )
        put(
            pageBlock("section") {
                put(
                    "text",
                    if (isArabic) "تفاصيل البنود المحلية الأربعة" else "4 Local Security Checks"
                )
            }
        )
        put(
            pageBlock("row") {
                put("icon", if (deviceScreenLockSecure) "shield" else "touch")
                put("title", if (isArabic) "قفل شاشة الجهاز" else "Device Screen Lock")
                put(
                    "subtitle",
                    if (deviceScreenLockSecure) {
                        if (isArabic) "شاشة الجهاز مؤمّنة بقفل نظام · اضغط لمراجعة إعدادات الأمان"
                        else "System lock screen is enabled · tap to review device security"
                    } else {
                        if (isArabic) "غير مؤمّن · اضغط الآن لفتح إعدادات الأمان وتعيين قفل للشاشة"
                        else "Not configured · tap to open device security and set a screen lock"
                    }
                )
                put("badge", if (deviceScreenLockSecure) activeBadge else missingBadge)
                put("checked", deviceScreenLockSecure)
                put("action", "fix:device_lock")
            }
        )
        put(
            pageBlock("row") {
                put("icon", if (appPinEnabled) "shield" else "touch")
                put("title", if (isArabic) "رمز قفل التطبيق (PIN)" else "App Lock PIN")
                put(
                    "subtitle",
                    if (appPinEnabled) {
                        if (isArabic) "مفعّل لحماية الدخول إلى التطبيق · اضغط للإدارة أو التعديل"
                        else "Enabled to protect app entry · tap to manage or change PIN"
                    } else {
                        if (isArabic) "غير مفعّل · اضغط لإنشاء رمز PIN لحماية التطبيق"
                        else "Disabled · tap to create an App Lock PIN"
                    }
                )
                put("badge", if (appPinEnabled) activeBadge else missingBadge)
                put("checked", appPinEnabled)
                put("action", "fix:app_lock")
            }
        )
        put(
            pageBlock("row") {
                put("icon", if (networkValidated) "shield" else "set")
                put("title", if (isArabic) "اتصال شبكة مُتحقَّق منه" else "Validated Network Connection")
                put(
                    "subtitle",
                    if (networkValidated) {
                        if (isArabic) "متصل ($connectionType) · اضغط لفتح إعدادات الشبكة"
                        else "Connected ($connectionType) · tap to open network settings"
                    } else {
                        if (isArabic) "لا يوجد اتصال شبكة مُتحقَّق منه · اضغط لفتح إعدادات الواي فاي والشبكة"
                        else "No validated internet connection · tap to open Wi-Fi & network settings"
                    }
                )
                put("badge", if (networkValidated) activeBadge else missingBadge)
                put("checked", networkValidated)
                put("action", "fix:network")
            }
        )
        put(
            pageBlock("row") {
                put("icon", if (apiKeyConfigured) "shield" else "touch")
                put("title", if (isArabic) "مفتاح Gemini API" else "Gemini API Key")
                put(
                    "subtitle",
                    if (apiKeyConfigured) {
                        val modelPart = geminiModelId?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                        if (isArabic) "$apiKeyStatus$modelPart · اضغط للاختبار أو التحديث في الإعدادات"
                        else "$apiKeyStatus$modelPart · tap to re-test or update in Settings"
                    } else {
                        if (isArabic) "غير مُعدّ · اضغط لإضافة والتحقق من مفتاح Gemini في الإعدادات"
                        else "Not configured · tap to verify and add your Gemini key in Settings"
                    }
                )
                put("badge", if (apiKeyConfigured) activeBadge else missingBadge)
                put("checked", apiKeyConfigured)
                put("action", "fix:api_key")
            }
        )
        put(
            pageBlock("actions") {
                put(
                    "items",
                    JSONArray().apply {
                        put(
                            pageActionBtn(
                                label = if (isArabic) "تحديث الفحص" else "Re-run check",
                                action = "rescan",
                                active = true
                            )
                        )
                        put(
                            pageActionBtn(
                                label = if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
                                action = "open_checklist"
                            )
                        )
                    }
                )
            }
        )
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "فحص الأمان المحلي" else "Local Security Posture",
        subtitle = if (isArabic) "اضغط على أي بند لإصلاحه مباشرة" else "Tap any item for quick action",
        blocks = blocks
    )
}

@Composable
fun HtmlSecurityPostureScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    onOpenAppLock: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChecklist: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isArabic by viewModel.isArabic.collectAsState()
    val appPinEnabled by viewModel.isAppPinEnabled.collectAsState()
    val hasInternet by viewModel.hasInternetConnection.collectAsState()
    val connectionType by viewModel.connectionType.collectAsState()
    val apiKey by viewModel.customApiKey.collectAsState()
    val geminiStatus by viewModel.geminiStatus.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    val prefs = remember(context) {
        context.getSharedPreferences(POSTURE_HOME_PREFS, Context.MODE_PRIVATE)
    }

    fun isDeviceSecureNow(): Boolean {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return runCatching { kg?.isDeviceSecure == true }.getOrDefault(false)
    }

    var deviceSecure by remember { mutableStateOf(isDeviceSecureNow()) }
    var lastCheckMs by remember(prefs) {
        mutableLongStateOf(prefs.getLong(POSTURE_LAST_CHECK_KEY, 0L))
    }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastSignal by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                deviceSecure = isDeviceSecureNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val payload = remember(
        isArabic,
        deviceSecure,
        appPinEnabled,
        hasInternet,
        connectionType,
        apiKey,
        geminiStatus.selectedModelId,
        lastCheckMs
    ) {
        buildSecurityPosturePagePayload(
            isArabic = isArabic,
            deviceScreenLockSecure = deviceSecure,
            appPinEnabled = appPinEnabled,
            networkValidated = hasInternet,
            connectionType = connectionType,
            apiKeyConfigured = apiKey.isNotBlank(),
            apiKeyStatus = maskApiKeyStatus(apiKey, isArabic),
            geminiModelId = geminiStatus.selectedModelId,
            lastCheckEpochMs = lastCheckMs
        )
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_security_posture_screen",
        contentDescription = if (isArabic) "فحص الأمان المحلي" else "Local Security Posture",
        onBack = onBack,
        toastMessage = toastMsg,
        toastSignal = toastSignal,
        onAction = { action ->
            when (action) {
                "fix:device_lock" -> {
                    val primary = Intent(Settings.ACTION_SECURITY_SETTINGS)
                    val fallback = Intent(Settings.ACTION_SETTINGS)
                    runCatching {
                        if (primary.resolveActivity(context.packageManager) != null) {
                            context.startActivity(primary)
                        } else {
                            context.startActivity(fallback)
                        }
                    }.onFailure {
                        runCatching { context.startActivity(fallback) }
                    }
                }
                "fix:app_lock" -> onOpenAppLock()
                "fix:network" -> {
                    val primary = Intent(Settings.ACTION_WIRELESS_SETTINGS)
                    val fallback = Intent(Settings.ACTION_WIFI_SETTINGS)
                    runCatching {
                        if (primary.resolveActivity(context.packageManager) != null) {
                            context.startActivity(primary)
                        } else {
                            context.startActivity(fallback)
                        }
                    }.onFailure {
                        runCatching { context.startActivity(fallback) }
                    }
                }
                "fix:api_key" -> onOpenSettings()
                "open_checklist" -> onOpenChecklist()
                "rescan" -> {
                    val now = System.currentTimeMillis()
                    deviceSecure = isDeviceSecureNow()
                    lastCheckMs = now
                    prefs.edit().putLong(POSTURE_LAST_CHECK_KEY, now).apply()
                    val summary = evaluateLocalSecurityPosture(
                        deviceScreenLockSecure = deviceSecure,
                        appPinEnabled = appPinEnabled,
                        networkValidated = hasInternet,
                        apiKeyConfigured = apiKey.isNotBlank(),
                        lastCheckEpochMs = now,
                        isArabic = isArabic
                    ).summaryToast
                    toastMsg = summary
                    toastSignal++
                }
            }
        }
    )
}
