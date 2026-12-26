package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray

@Composable
fun AppPinSettingsScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val isArabic by viewModel.isArabic.collectAsState()
    val isEnabled by viewModel.isAppPinEnabled.collectAsState()
    val hasPin by viewModel.hasAppPin.collectAsState()
    val failedAttempts by viewModel.appPinFailedAttempts.collectAsState()
    val lockoutUntilMillis by viewModel.appPinLockoutUntilMillis.collectAsState()
    var mode by remember {
        mutableStateOf(if (isEnabled && hasPin) "overview" else "disabled")
    }
    LaunchedEffect(isEnabled, hasPin) {
        // Keep an active PIN flow mounted until its own completion callback fires.
        // This is required for the 1150ms flood to finish after a new credential is saved.
        if (mode == "overview" || mode == "disabled") {
            mode = if (isEnabled && hasPin) "overview" else "disabled"
        }
    }

    val pinMode = when (mode) {
        "verify_change" -> HtmlPinMode.VERIFY_CURRENT_CHANGE
        "verify_disable" -> HtmlPinMode.VERIFY_CURRENT_DISABLE
        "create" -> HtmlPinMode.SETUP_CREATE
        "confirm" -> HtmlPinMode.SETUP_CONFIRM
        else -> null
    }
    if (pinMode != null) {
        NativePinEntryScreen(
            initialMode = pinMode,
            isArabic = isArabic,
            failedAttempts = failedAttempts,
            lockoutUntilMillis = lockoutUntilMillis,
            onVerifyCurrent = { pin, result -> viewModel.verifyAppPin(pin, result) },
            onSaveNewPin = { pin, result -> viewModel.enableAppPin(pin, result) },
            onDisablePin = { result -> viewModel.disableAppPin(result) },
            onCancel = {
                mode = if (isEnabled && hasPin) "overview" else "disabled"
            },
            onCompleted = {
                mode = if (pinMode == HtmlPinMode.VERIFY_CURRENT_DISABLE) "disabled" else "overview"
            }
        )
        return
    }

    val context = LocalContext.current
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    val pagePayload = remember(mode, isArabic, isEnabled, hasPin) {
        val isOverview = mode == "overview"
        val blocks = JSONArray().apply {
            put(
                pageBlock("hero") {
                    put("icon", "shield")
                    put("title", "A.SYRIA")
                    put("subtitle", if (isArabic) "قفل التطبيق المحلي" else "Local App Lock")
                    put(
                        "description",
                        if (isOverview) {
                            if (isArabic) "القفل مفعّل. رمزك مخصص لهذا التطبيق ولا يرتبط برمز الهاتف."
                            else "Protection is enabled. This PIN belongs only to this app."
                        } else {
                            if (isArabic) "أنشئ رمز PIN خاصاً من 6 أرقام لحماية الدخول إلى التطبيق."
                            else "Create a private 6-digit PIN to protect app access."
                        }
                    )
                }
            )
            if (isOverview) {
                put(
                    pageBlock("note") {
                        put("icon", "shield")
                        put("title", if (isArabic) "حالة الحماية" else "Protection status")
                        put("text", if (isArabic) "نشط ومشفّر محلياً" else "Active · encrypted locally")
                    }
                )
                put(
                    pageBlock("row") {
                        put("icon", "touch")
                        put("title", if (isArabic) "تغيير رمز PIN" else "Change app PIN")
                        put("subtitle", if (isArabic) "تحقق من الرمز الحالي أولاً" else "Verify current PIN first")
                        put("action", "change_pin")
                    }
                )
                put(
                    pageBlock("row") {
                        put("icon", "shield")
                        put("title", if (isArabic) "قفل التطبيق الآن" else "Lock app now")
                        put("subtitle", if (isArabic) "إغلاق الجلسة وطلب الرمز عند العودة" else "Lock this session immediately")
                        put("action", "lock_now")
                    }
                )
                put(
                    pageBlock("row") {
                        put("icon", "del")
                        put("title", if (isArabic) "إيقاف قفل التطبيق" else "Disable app lock")
                        put("subtitle", if (isArabic) "سيُطلب الرمز الحالي قبل الإيقاف" else "Current PIN required")
                        put("action", "disable_pin")
                    }
                )
            } else {
                put(
                    pageBlock("row") {
                        put("icon", "shield")
                        put("title", if (isArabic) "إنشاء رمز PIN وتفعيل القفل" else "Create PIN and enable lock")
                        put("subtitle", if (isArabic) "رمز محلي مستقل من 6 أرقام" else "Independent local 6-digit PIN")
                        put("action", "create_pin")
                    }
                )
            }
            put(
                pageBlock("note") {
                    put("icon", "touch")
                    put("title", if (isArabic) "سياسة الاسترداد" else "Recovery policy")
                    put(
                        "text",
                        if (isArabic) "بعد 5 محاولات خاطئة يمكنك استرداد الوصول ببصمة أو قفل شاشة الهاتف."
                        else "After 5 failed attempts, you can recover access with your device biometric or screen lock."
                    )
                }
            )
        }
        blocksPage(
            isArabic = isArabic,
            title = if (isArabic) "قفل التطبيق" else "App Lock",
            subtitle = if (isOverview) {
                if (isArabic) "مفعّل" else "Enabled"
            } else {
                if (isArabic) "غير مفعّل" else "Disabled"
            },
            blocks = blocks
        )
    }

    HtmlPageHost(
        payload = pagePayload,
        isAmber = isAmber,
        testTag = "html_app_lock_webview",
        contentDescription = if (isArabic) "إعدادات قفل التطبيق" else "App Lock Settings",
        onBack = onBack,
        onAction = { action ->
            when (action) {
                "change_pin" -> mode = "verify_change"
                "lock_now" -> { viewModel.lockAppSession(); onBack() }
                "disable_pin" -> mode = "verify_disable"
                "create_pin" -> mode = "create"
            }
        }
    )
}
