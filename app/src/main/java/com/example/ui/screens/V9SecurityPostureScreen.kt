package com.example.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9GlassGaugeCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.DashboardViewModel

private const val V9_POSTURE_PREFS = "html_home_prefs"
private const val V9_POSTURE_LAST_CHECK_KEY = "last_posture_check_ms"

@Composable
fun V9SecurityPostureScreen(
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
    val prefs = remember(context) {
        context.getSharedPreferences(V9_POSTURE_PREFS, Context.MODE_PRIVATE)
    }

    fun isDeviceSecureNow(): Boolean {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return runCatching { kg?.isDeviceSecure == true }.getOrDefault(false)
    }

    var deviceSecure by remember { mutableStateOf(isDeviceSecureNow()) }
    var lastCheckMs by remember(prefs) {
        mutableLongStateOf(prefs.getLong(V9_POSTURE_LAST_CHECK_KEY, 0L))
    }
    var toastMsg by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                deviceSecure = isDeviceSecureNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val apiKeyConfigured = apiKey.isNotBlank()
    val apiKeyStatus = maskApiKeyStatus(apiKey, isArabic)
    val posture = remember(deviceSecure, appPinEnabled, hasInternet, apiKeyConfigured, lastCheckMs, isArabic) {
        evaluateLocalSecurityPosture(
            deviceScreenLockSecure = deviceSecure,
            appPinEnabled = appPinEnabled,
            networkValidated = hasInternet,
            apiKeyConfigured = apiKeyConfigured,
            lastCheckEpochMs = lastCheckMs,
            isArabic = isArabic
        )
    }

    val activeBadge = if (isArabic) "مفعّل" else "Active"
    val missingBadge = if (isArabic) "يتطلب إجراء" else "Fix available"

    V9PageScaffold(
        title = if (isArabic) "فحص الأمان المحلي" else "Local Security Posture",
        subtitle = if (isArabic) "اضغط على أي بند لإصلاحه مباشرة" else "Tap any item for quick action",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_security_posture_screen",
        toastMessage = toastMsg,
        onDismissToast = { toastMsg = null }
    ) {
        item(key = "posture_gauge") {
            V9GlassGaugeCard(
                icon = V9IconType.SHIELD,
                percent = posture.percent,
                title = posture.title,
                subtitle = posture.subtitle
            )
        }
        item(key = "posture_section") {
            V9SectionLabel(
                text = if (isArabic) "تفاصيل البنود المحلية الأربعة" else "4 Local Security Checks"
            )
        }
        item(key = "posture_device_lock") {
            V9PageRowCard(
                icon = if (deviceSecure) V9IconType.LOCK else V9IconType.ALERT,
                title = if (isArabic) "قفل شاشة الجهاز" else "Device Screen Lock",
                subtitle = if (deviceSecure) {
                    if (isArabic) "شاشة الجهاز مؤمّنة بقفل نظام · اضغط لمراجعة إعدادات الأمان"
                    else "System lock screen is enabled · tap to review device security"
                } else {
                    if (isArabic) "غير مؤمّن · اضغط الآن لفتح إعدادات الأمان وتعيين قفل للشاشة"
                    else "Not configured · tap to open device security and set a screen lock"
                },
                badge = if (deviceSecure) activeBadge else missingBadge,
                isChecked = deviceSecure,
                onClick = {
                    val primary = Intent(Settings.ACTION_SECURITY_SETTINGS)
                    val fallback = Intent(Settings.ACTION_SETTINGS)
                    runCatching {
                        if (primary.resolveActivity(context.packageManager) != null) {
                            context.startActivity(primary)
                        } else {
                            context.startActivity(fallback)
                        }
                    }.onFailure { runCatching { context.startActivity(fallback) } }
                },
                modifier = Modifier.testTag("v9_posture_device_lock")
            )
        }
        item(key = "posture_app_lock") {
            V9PageRowCard(
                icon = if (appPinEnabled) V9IconType.LOCK else V9IconType.ALERT,
                title = if (isArabic) "رمز قفل التطبيق (PIN)" else "App Lock PIN",
                subtitle = if (appPinEnabled) {
                    if (isArabic) "مفعّل لحماية الدخول إلى التطبيق · اضغط للإدارة أو التعديل"
                    else "Enabled to protect app entry · tap to manage or change PIN"
                } else {
                    if (isArabic) "غير مفعّل · اضغط لإنشاء رمز PIN لحماية التطبيق"
                    else "Disabled · tap to create an App Lock PIN"
                },
                badge = if (appPinEnabled) activeBadge else missingBadge,
                isChecked = appPinEnabled,
                onClick = onOpenAppLock,
                modifier = Modifier.testTag("v9_posture_app_lock")
            )
        }
        item(key = "posture_network") {
            V9PageRowCard(
                icon = if (hasInternet) V9IconType.NETWORK else V9IconType.ALERT,
                title = if (isArabic) "اتصال شبكة مُتحقَّق منه" else "Validated Network Connection",
                subtitle = if (hasInternet) {
                    if (isArabic) "متصل ($connectionType) · اضغط لفتح إعدادات الشبكة"
                    else "Connected ($connectionType) · tap to open network settings"
                } else {
                    if (isArabic) "لا يوجد اتصال شبكة مُتحقَّق منه · اضغط لفتح إعدادات الواي فاي والشبكة"
                    else "No validated internet connection · tap to open Wi-Fi & network settings"
                },
                badge = if (hasInternet) activeBadge else missingBadge,
                isChecked = hasInternet,
                onClick = {
                    val primary = Intent(Settings.ACTION_WIRELESS_SETTINGS)
                    val fallback = Intent(Settings.ACTION_WIFI_SETTINGS)
                    runCatching {
                        if (primary.resolveActivity(context.packageManager) != null) {
                            context.startActivity(primary)
                        } else {
                            context.startActivity(fallback)
                        }
                    }.onFailure { runCatching { context.startActivity(fallback) } }
                },
                modifier = Modifier.testTag("v9_posture_network")
            )
        }
        item(key = "posture_api_key") {
            val modelPart = geminiStatus.selectedModelId?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            V9PageRowCard(
                icon = if (apiKeyConfigured) V9IconType.KEY else V9IconType.ALERT,
                title = if (isArabic) "مفتاح Gemini API" else "Gemini API Key",
                subtitle = if (apiKeyConfigured) {
                    if (isArabic) "$apiKeyStatus$modelPart · اضغط للاختبار أو التحديث في الإعدادات"
                    else "$apiKeyStatus$modelPart · tap to re-test or update in Settings"
                } else {
                    if (isArabic) "غير مُعدّ · اضغط لإضافة والتحقق من مفتاح Gemini في الإعدادات"
                    else "Not configured · tap to verify and add your Gemini key in Settings"
                },
                badge = if (apiKeyConfigured) activeBadge else missingBadge,
                isChecked = apiKeyConfigured,
                onClick = onOpenSettings,
                modifier = Modifier.testTag("v9_posture_api_key")
            )
        }
        item(key = "posture_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "تحديث الفحص" else "Re-run check",
                    isActive = true,
                    onClick = {
                        val now = System.currentTimeMillis()
                        deviceSecure = isDeviceSecureNow()
                        lastCheckMs = now
                        prefs.edit().putLong(V9_POSTURE_LAST_CHECK_KEY, now).apply()
                        toastMsg = evaluateLocalSecurityPosture(
                            deviceScreenLockSecure = deviceSecure,
                            appPinEnabled = appPinEnabled,
                            networkValidated = hasInternet,
                            apiKeyConfigured = apiKeyConfigured,
                            lastCheckEpochMs = now,
                            isArabic = isArabic
                        ).summaryToast
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("v9_posture_rescan")
                )
                V9ActionPill(
                    label = if (isArabic) "قائمة التحقق" else "Checklist",
                    onClick = onOpenChecklist,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("v9_posture_checklist")
                )
            }
        }
    }
}
