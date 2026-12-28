package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.adaptive.UIChange
import com.example.data.remote.GeminiConnectionPhase
import com.example.prayer.PrayerAlarmScheduler
import com.example.ui.brand.AyriaColors
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9Palette
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.formatGeminiVerificationFailure

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V9SettingsScreen(
    viewModel: DashboardViewModel,
    onClose: () -> Unit,
    onOpenAbout: () -> Unit,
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

    val activeThemeKey = if (uiConfig.autoVisualTheme) uiConfig.resolvedVisualTheme() else uiConfig.visualTheme
    var canScheduleExactAlarms by remember(context) {
        mutableStateOf(PrayerAlarmScheduler.canScheduleExactAlarms(context))
    }
    var prayerNotificationStates by remember(context) {
        mutableStateOf(PrayerAlarmScheduler.getPrayerNotificationStates(context))
    }
    var reminderLeadMinutes by remember(context) {
        mutableIntStateOf(PrayerAlarmScheduler.getReminderLeadMinutes(context))
    }
    var apiKeyDraft by remember { mutableStateOf("") }
    var toastMsg by remember { mutableStateOf<String?>(null) }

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

    fun selectTheme(themeKey: String) {
        V9ThemePrefs.setThemeKey(context, themeKey)
        AyriaColors.selectTheme(themeKey)
        viewModel.setAutomaticVisualTheme(false)
        viewModel.setVisualTheme(themeKey)
    }

    fun applySingleSetting(key: String, value: String, label: String, preview: String) {
        viewModel.applyUIChanges(
            listOf(UIChange(key = key, value = value, label = label, preview = preview))
        )
    }

    val apiKeyConfigured = apiKey.isNotBlank()
    val apiKeyStatus = maskApiKeyStatus(apiKey, isArabic)
    val isChecking = isVerifyingGeminiKey || geminiStatus.phase == GeminiConnectionPhase.VERIFYING
    val selectedModel = geminiStatus.selectedModelId?.takeIf { it.isNotBlank() }
    val isConnected = !isChecking &&
        apiKeyConfigured &&
        selectedModel != null &&
        geminiStatus.phase == GeminiConnectionPhase.CONNECTED

    val statusTitle = when {
        isChecking -> if (isArabic) "جارٍ التحقق من الاتصال..." else "Verifying connection..."
        isConnected -> if (isArabic) "متصل وجاهز للاستخدام" else "Connected and ready"
        geminiStatus.phase == GeminiConnectionPhase.ERROR && geminiVerificationSucceeded != true ->
            if (isArabic) "تعذر التحقق من الاتصال" else "Connection check failed"
        apiKeyConfigured -> if (isArabic) "المفتاح محفوظ محلياً" else "Key saved locally"
        else -> if (isArabic) "حالة المفتاح" else "Key status"
    }

    val statusText = buildString {
        append(apiKeyStatus)
        when {
            isChecking -> append(
                if (isArabic) " · جارٍ فحص الصلاحية واكتشاف النماذج المتوافقة وتجربة المحادثة..."
                else " · Checking key validity, discovering compatible models, and testing generation..."
            )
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
            apiKeyConfigured && geminiStatus.phase == GeminiConnectionPhase.NOT_CONFIGURED -> append(
                if (isArabic) " · اضغط «إعادة الاختبار» لاكتشاف النموذج وتأكيد الاتصال."
                else " · Tap \"Re-test connection\" to discover a model and verify."
            )
        }
    }

    val failureReason = geminiStatus.failureReason
    val feedbackNoteText = geminiVerificationMessage?.takeIf { it.isNotBlank() }
        ?: if (geminiStatus.phase == GeminiConnectionPhase.ERROR && failureReason != null) {
            formatGeminiVerificationFailure(
                reason = failureReason,
                httpStatus = null,
                hadPreviousKey = false,
                isArabic = isArabic
            )
        } else null

    val enabledPrayersCount = PrayerAlarmScheduler.OBLIGATORY_PRAYERS.count { prayer ->
        prayerNotificationStates[prayer] ?: true
    }

    V9PageScaffold(
        title = if (isArabic) "الإعدادات" else "Settings",
        subtitle = if (isArabic) "اللغة · المظهر · الأمان" else "Language · Theme · Security",
        isArabic = isArabic,
        onBack = onClose,
        testTag = "v9_settings_screen",
        themeKeyOverride = activeThemeKey,
        onToggleTheme = { selectTheme(V9Palette.nextThemeKey(activeThemeKey)) },
        toastMessage = toastMsg,
        onDismissToast = { toastMsg = null }
    ) {
        item(key = "sec_appearance") {
            V9SectionLabel(if (isArabic) "المظهر واللغة" else "Appearance & Language")
        }
        item(key = "theme_buttons") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "الكوبالت" else "Cobalt",
                    isActive = activeThemeKey == "blue",
                    onClick = { selectTheme("blue") },
                    modifier = Modifier.weight(1f).testTag("v9_theme_cobalt")
                )
                V9ActionPill(
                    label = if (isArabic) "العنبر" else "Amber",
                    isActive = activeThemeKey == "amber",
                    onClick = { selectTheme("amber") },
                    modifier = Modifier.weight(1f).testTag("v9_theme_amber")
                )
                V9ActionPill(
                    label = if (isArabic) "الزمرد" else "Emerald",
                    isActive = activeThemeKey == "emerald",
                    onClick = { selectTheme("emerald") },
                    modifier = Modifier.weight(1f).testTag("v9_theme_emerald")
                )
            }
        }
        item(key = "auto_theme") {
            V9PageRowCard(
                icon = V9IconType.THEME,
                title = if (isArabic) "التبديل التلقائي للمظهر" else "Automatic theme switch",
                subtitle = if (uiConfig.autoVisualTheme) {
                    if (isArabic) "مفعّل · أزرق نهاراً وعنبر مساءً" else "Enabled · blue by day, amber at night"
                } else {
                    if (isArabic) "متوقف · اختيار يدوي" else "Disabled · manual choice"
                },
                isChecked = uiConfig.autoVisualTheme,
                onClick = { viewModel.setAutomaticVisualTheme(!uiConfig.autoVisualTheme) },
                modifier = Modifier.testTag("v9_settings_auto_theme")
            )
        }
        item(key = "motion_toggle") {
            val reducedMotion = !uiConfig.animationsEnabled
            V9PageRowCard(
                icon = V9IconType.SPARK,
                title = if (isArabic) "تقليل الحركة" else "Reduced motion",
                subtitle = if (reducedMotion) {
                    if (isArabic) "مفعّل · واجهة هادئة وتوفير للبطارية" else "On · calmer glass and battery saving"
                } else {
                    if (isArabic) "متوقف · حركة هادئة وتفاعلات سلسة" else "Off · smooth ambient motion"
                },
                isChecked = reducedMotion,
                onClick = { viewModel.setAnimationsEnabled(reducedMotion) },
                modifier = Modifier.testTag("v9_settings_motion_toggle")
            )
        }
        item(key = "glass_blur_label") {
            V9SectionLabel(if (isArabic) "كثافة الضبابية الزجاجية" else "Glass blur intensity")
        }
        item(key = "glass_blur_buttons") {
            val isLightBlur = uiConfig.glassBlurIntensity == "light"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "قياسي" else "Standard",
                    isActive = !isLightBlur,
                    onClick = { viewModel.setGlassBlurIntensity("standard") },
                    modifier = Modifier.weight(1f).testTag("v9_blur_standard")
                )
                V9ActionPill(
                    label = if (isArabic) "خفيف (أسرع)" else "Light (faster)",
                    isActive = isLightBlur,
                    onClick = { viewModel.setGlassBlurIntensity("light") },
                    modifier = Modifier.weight(1f).testTag("v9_blur_light")
                )
            }
        }
        item(key = "clock_format_toggle") {
            V9PageRowCard(
                icon = V9IconType.CLOCK,
                title = if (isArabic) "تنسيق الساعة" else "Clock format",
                subtitle = if (uiConfig.is12HourFormat) {
                    if (isArabic) "نظام 12 ساعة (ص / م)" else "12-hour format (AM / PM)"
                } else {
                    if (isArabic) "نظام 24 ساعة" else "24-hour format"
                },
                isChecked = uiConfig.is12HourFormat,
                onClick = {
                    val next = !uiConfig.is12HourFormat
                    applySingleSetting(
                        key = "is12HourFormat",
                        value = next.toString(),
                        label = "Clock format",
                        preview = "Switches between 12h and 24h time"
                    )
                },
                modifier = Modifier.testTag("v9_settings_clock_format")
            )
        }
        item(key = "font_size_label") {
            V9SectionLabel(if (isArabic) "حجم الخط" else "Font Size")
        }
        item(key = "font_size_chips") {
            val fontOptions = listOf(
                12f to (if (isArabic) "صغير" else "Small"),
                14f to (if (isArabic) "قياسي" else "Normal"),
                17f to (if (isArabic) "كبير" else "Large"),
                20f to (if (isArabic) "كبير جداً" else "XL")
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fontOptions.forEach { (sizeValue, label) ->
                    val selected = kotlin.math.abs(uiConfig.fontSize - sizeValue) < 1.2f
                    V9FilterChip(
                        label = "$label (${sizeValue.toInt()})",
                        selected = selected,
                        onClick = {
                            applySingleSetting(
                                key = "fontSize",
                                value = sizeValue.toString(),
                                label = "Font size",
                                preview = "Adjusts interface text scale"
                            )
                        },
                        modifier = Modifier.testTag("v9_font_size_${sizeValue.toInt()}")
                    )
                }
            }
        }
        item(key = "language_toggle") {
            V9PageRowCard(
                icon = V9IconType.GLOBE,
                title = if (isArabic) "لغة الواجهة" else "Interface language",
                subtitle = if (isArabic) "العربية · اضغط للتبديل إلى English" else "English · tap to switch to العربية",
                onClick = { viewModel.setArabic(!isArabic) },
                modifier = Modifier.testTag("v9_settings_language")
            )
        }

        item(key = "sec_security") {
            V9SectionLabel(if (isArabic) "الأمان" else "Security")
        }
        item(key = "app_lock_row") {
            V9PageRowCard(
                icon = V9IconType.LOCK,
                title = if (isArabic) "إدارة رمز قفل التطبيق" else "Manage app PIN",
                subtitle = if (appPinEnabled) {
                    if (isArabic) "مفعّل · اضغط للتعديل أو الإيقاف" else "Enabled · tap to manage"
                } else {
                    if (isArabic) "غير مفعّل · اضغط لإنشاء رمز" else "Disabled · tap to set up"
                },
                onClick = onOpenAppLock
            )
        }

        item(key = "sec_prayer") {
            V9SectionLabel(if (isArabic) "إشعارات الصلاة" else "Prayer Notifications")
        }
        item(key = "exact_alarm_note") {
            V9NoteCard(
                icon = V9IconType.BELL,
                title = if (canScheduleExactAlarms) {
                    if (isArabic) "التنبيهات الدقيقة مفعّلة" else "Exact alarms enabled"
                } else {
                    if (isArabic) "التنبيهات الدقيقة غير مفعّلة" else "Exact alarms not allowed"
                },
                text = if (isArabic) {
                    "يحتاج تنبيه الأذان إلى إذن «التنبيهات والتذكيرات الدقيقة» ليصل في موعد الصلاة تماماً حتى عند سكون الجهاز."
                } else {
                    "Prayer alerts use Exact Alarms & Reminders permission so notifications arrive right on time even when idle."
                }
            )
        }
        item(key = "exact_alarm_btn") {
            V9ActionPill(
                label = if (canScheduleExactAlarms) {
                    if (isArabic) "إعدادات المنبّه الدقيق (مفعّل)" else "Exact Alarm Settings (Allowed)"
                } else {
                    if (isArabic) "تفعيل المنبّه الدقيق للصلاة" else "Allow Exact Prayer Alarms"
                },
                isActive = canScheduleExactAlarms,
                onClick = {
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
                    }.onFailure { runCatching { context.startActivity(fallbackIntent) } }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item(key = "prayer_count_note") {
            V9NoteCard(
                icon = V9IconType.CLOCK,
                title = if (isArabic) "تنبيهات الصلوات ($enabledPrayersCount من 5)"
                else "Alerts per prayer ($enabledPrayersCount of 5)",
                text = if (isArabic) "اختر الصلوات المفعّلة واضبط تذكيراً استباقياً قبل الأذان."
                else "Choose which prayers notify you and optional pre-adhan reminder."
            )
        }
        item(key = "prayer_chips") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrayerAlarmScheduler.OBLIGATORY_PRAYERS.forEach { prayer ->
                    val enabled = prayerNotificationStates[prayer] ?: true
                    V9FilterChip(
                        label = localizePrayerLabel(prayer.name, isArabic),
                        selected = enabled,
                        onClick = {
                            PrayerAlarmScheduler.setPrayerNotificationEnabled(context, prayer, !enabled)
                            prayerNotificationStates = PrayerAlarmScheduler.getPrayerNotificationStates(context)
                            PrayerAlarmScheduler.scheduleUpcoming(context)
                            toastMsg = if (isArabic) "تم تحديث تنبيهات الصلاة" else "Prayer alerts updated"
                        }
                    )
                }
            }
        }
        item(key = "prayer_lead_chips") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrayerAlarmScheduler.ALLOWED_REMINDER_LEAD_MINUTES.forEach { mins ->
                    val label = if (mins == 0) {
                        if (isArabic) "عند الأذان" else "At adhan"
                    } else {
                        if (isArabic) "قبل $mins د" else "${mins}m early"
                    }
                    V9FilterChip(
                        label = label,
                        selected = reminderLeadMinutes == mins,
                        onClick = {
                            PrayerAlarmScheduler.setReminderLeadMinutes(context, mins)
                            reminderLeadMinutes = PrayerAlarmScheduler.getReminderLeadMinutes(context)
                            PrayerAlarmScheduler.scheduleUpcoming(context)
                            toastMsg = if (isArabic) "تم ضبط وقت التذكير" else "Reminder timing updated"
                        }
                    )
                }
            }
        }

        item(key = "sec_api_key") {
            V9SectionLabel(if (isArabic) "مفتاح Gemini API" else "Gemini API Key")
        }
        item(key = "api_key_status") {
            V9NoteCard(
                icon = V9IconType.KEY,
                title = statusTitle,
                text = statusText
            )
        }
        if (feedbackNoteText != null && !isChecking) {
            item(key = "api_key_feedback") {
                V9NoteCard(
                    icon = if (geminiVerificationSucceeded == true) V9IconType.CHECK else V9IconType.ALERT,
                    title = if (geminiVerificationSucceeded == true) {
                        if (isArabic) "نتيجة التحقق" else "Verification result"
                    } else {
                        if (isArabic) "تنبيه التحقق" else "Verification alert"
                    },
                    text = feedbackNoteText
                )
            }
        }
        item(key = "api_key_field") {
            V9GlassTextField(
                value = apiKeyDraft,
                onValueChange = { apiKeyDraft = it },
                label = if (isArabic) "إدخال مفتاح جديد (يُفحص قبل الحفظ ويُحفظ مشفّراً)"
                else "Enter a new key (verified before saving, stored encrypted)",
                placeholder = if (isArabic) "ألصق مفتاح Gemini API" else "Paste Gemini API key",
                isPassword = true,
                enabled = !isChecking,
                modifier = Modifier.testTag("v9_settings_api_key_input")
            )
        }
        item(key = "api_key_save") {
            V9ActionPill(
                label = if (isChecking) {
                    if (isArabic) "جارٍ التحقق..." else "Verifying..."
                } else {
                    if (isArabic) "تحقق واتصل" else "Verify & Connect"
                },
                isActive = apiKeyDraft.isNotBlank() && !isChecking,
                enabled = apiKeyDraft.isNotBlank() && !isChecking,
                onClick = {
                    val value = apiKeyDraft.trim()
                    if (value.isNotEmpty()) {
                        viewModel.verifyAndSaveGeminiApiKey(value) { verified, message ->
                            if (verified) apiKeyDraft = ""
                            toastMsg = message
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("v9_settings_verify_key")
            )
        }
        if (apiKeyConfigured) {
            item(key = "api_key_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V9ActionPill(
                        label = if (isChecking) {
                            if (isArabic) "جارٍ الاختبار..." else "Testing..."
                        } else {
                            if (isArabic) "إعادة الاختبار" else "Re-test connection"
                        },
                        isActive = isConnected,
                        enabled = !isChecking,
                        onClick = {
                            viewModel.retestGeminiApiKey { _, message -> toastMsg = message }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    V9ActionPill(
                        label = if (isArabic) "مسح المفتاح" else "Clear key",
                        enabled = !isChecking,
                        onClick = {
                            viewModel.clearGeminiApiKey { message ->
                                apiKeyDraft = ""
                                toastMsg = message
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item(key = "sec_more") {
            V9SectionLabel(if (isArabic) "إضافي" else "More")
        }
        item(key = "open_about") {
            V9PageRowCard(
                icon = V9IconType.INFO,
                title = if (isArabic) "حول التطبيق" else "About App",
                subtitle = "A.SYRIA",
                onClick = onOpenAbout
            )
        }
    }
}
