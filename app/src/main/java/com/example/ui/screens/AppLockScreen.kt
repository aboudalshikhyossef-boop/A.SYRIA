package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.v9.V9HeroCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.viewmodel.DashboardViewModel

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
    var mode by remember(isEnabled, hasPin) {
        mutableStateOf(if (isEnabled && hasPin) "overview" else "disabled")
    }

    val pinHtmlMode = when (mode) {
        "verify_change" -> V9PinMode.VERIFY_CURRENT_CHANGE
        "verify_disable" -> HtmlPinMode.VERIFY_CURRENT_DISABLE
        "create" -> HtmlPinMode.SETUP_CREATE
        "confirm" -> HtmlPinMode.SETUP_CONFIRM
        else -> null
    }
    if (pinHtmlMode != null) {
        V9PinEntryScreen(
            initialMode = pinHtmlMode,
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
                mode = if (pinHtmlMode == HtmlPinMode.VERIFY_CURRENT_DISABLE) "disabled" else "overview"
            }
        )
        return
    }

    val isOverview = mode == "overview"
    V9PageScaffold(
        title = if (isArabic) "قفل التطبيق" else "App Lock",
        subtitle = if (isOverview) {
            if (isArabic) "مفعّل" else "Enabled"
        } else {
            if (isArabic) "غير مفعّل" else "Disabled"
        },
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_app_lock_screen"
    ) {
        item(key = "app_lock_hero") {
            V9HeroCard(
                icon = V9IconType.LOCK,
                title = "A.SYRIA",
                subtitle = if (isArabic) "قفل التطبيق المحلي" else "Local App Lock",
                description = if (isOverview) {
                    if (isArabic) "القفل مفعّل. رمزك مخصص لهذا التطبيق ولا يرتبط برمز الهاتف."
                    else "Protection is enabled. This PIN belongs only to this app."
                } else {
                    if (isArabic) "أنشئ رمز PIN خاصاً من 6 أرقام لحماية الدخول إلى التطبيق."
                    else "Create a private 6-digit PIN to protect app access."
                }
            )
        }
        if (isOverview) {
            item(key = "app_lock_status") {
                V9NoteCard(
                    icon = V9IconType.SHIELD,
                    title = if (isArabic) "حالة الحماية" else "Protection status",
                    text = if (isArabic) "نشط ومشفّر محلياً" else "Active · encrypted locally"
                )
            }
            item(key = "app_lock_change") {
                V9PageRowCard(
                    icon = V9IconType.KEY,
                    title = if (isArabic) "تغيير رمز PIN" else "Change app PIN",
                    subtitle = if (isArabic) "تحقق من الرمز الحالي أولاً" else "Verify current PIN first",
                    onClick = { mode = "verify_change" },
                    modifier = Modifier.testTag("v9_app_lock_change")
                )
            }
            item(key = "app_lock_now") {
                V9PageRowCard(
                    icon = V9IconType.LOCK,
                    title = if (isArabic) "قفل التطبيق الآن" else "Lock app now",
                    subtitle = if (isArabic) "إغلاق الجلسة وطلب الرمز عند العودة" else "Lock this session immediately",
                    onClick = {
                        viewModel.lockAppSession()
                        onBack()
                    },
                    modifier = Modifier.testTag("v9_app_lock_now")
                )
            }
            item(key = "app_lock_disable") {
                V9PageRowCard(
                    icon = V9IconType.DELETE,
                    title = if (isArabic) "إيقاف قفل التطبيق" else "Disable app lock",
                    subtitle = if (isArabic) "سيُطلب الرمز الحالي قبل الإيقاف" else "Current PIN required",
                    onClick = { mode = "verify_disable" },
                    modifier = Modifier.testTag("v9_app_lock_disable")
                )
            }
        } else {
            item(key = "app_lock_create") {
                V9PageRowCard(
                    icon = V9IconType.LOCK,
                    title = if (isArabic) "إنشاء رمز PIN وتفعيل القفل" else "Create PIN and enable lock",
                    subtitle = if (isArabic) "رمز محلي مستقل من 6 أرقام" else "Independent local 6-digit PIN",
                    onClick = { mode = "create" },
                    modifier = Modifier.testTag("v9_app_lock_create")
                )
            }
        }
        item(key = "app_lock_recovery") {
            V9NoteCard(
                icon = V9IconType.TOUCH,
                title = if (isArabic) "سياسة الاسترداد" else "Recovery policy",
                text = if (isArabic) {
                    "بعد 5 محاولات خاطئة يمكنك استرداد الوصول ببصمة أو قفل شاشة الهاتف."
                } else {
                    "After 5 failed attempts, you can recover access with your device biometric or screen lock."
                }
            )
        }
    }
}
