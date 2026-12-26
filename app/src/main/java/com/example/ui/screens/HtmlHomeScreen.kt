package com.example.ui.screens

import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.PrayerViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val HOME_PREFS_NAME = "html_home_prefs"
private const val KEY_LAST_CHECK_MS = "last_posture_check_ms"

internal data class LocalSecurityPosture(
    val passedCount: Int,
    val totalCount: Int,
    val percent: Int,
    val title: String,
    val subtitle: String,
    val summaryToast: String
)

/**
 * Evaluates only real, locally verifiable security and readiness signals.
 * Never claims "no threats" or simulates antivirus/device scanning.
 */
internal fun evaluateLocalSecurityPosture(
    deviceScreenLockSecure: Boolean,
    appPinEnabled: Boolean,
    networkValidated: Boolean,
    apiKeyConfigured: Boolean,
    lastCheckEpochMs: Long,
    isArabic: Boolean
): LocalSecurityPosture {
    val passed = listOf(
        deviceScreenLockSecure,
        appPinEnabled,
        networkValidated,
        apiKeyConfigured
    ).count { it }
    val total = 4
    val percent = (passed * 100) / total
    val timeLabel = if (lastCheckEpochMs > 0L) {
        val formatted = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastCheckEpochMs))
        if (isArabic) "آخر تحقق: $formatted" else "Last check: $formatted"
    } else {
        if (isArabic) "لم يُجرَ تحقق بعد" else "Not checked yet"
    }
    val title = if (isArabic) "$passed من $total بنود مفعّلة" else "$passed of $total active"
    val missing = buildList {
        if (!deviceScreenLockSecure) add(if (isArabic) "قفل الهاتف" else "phone lock")
        if (!appPinEnabled) add(if (isArabic) "قفل التطبيق" else "app PIN")
        if (!networkValidated) add(if (isArabic) "شبكة مُتحققة" else "validated network")
        if (!apiKeyConfigured) add(if (isArabic) "مفتاح Gemini" else "Gemini key")
    }
    val summary = if (missing.isEmpty()) {
        if (isArabic) "جميع البنود المحلية الأربعة مفعّلة" else "All 4 local checks active"
    } else {
        if (isArabic) "غير مفعّل: ${missing.joinToString("، ")}" else "Inactive: ${missing.joinToString(", ")}"
    }
    return LocalSecurityPosture(
        passedCount = passed,
        totalCount = total,
        percent = percent,
        title = title,
        subtitle = timeLabel,
        summaryToast = summary
    )
}

internal fun sanitizeHomeAction(raw: String): String? = when (raw) {
    "library", "prayer", "resources", "vault", "link_scanner", "app_lock",
    "checklist", "posture", "chat", "academy", "glossary", "settings",
    "adaptive_feedback", "about", "network_info" -> raw
    else -> null
}

internal fun localizePrayerLabel(name: String, isArabic: Boolean): String {
    return when (name.trim()) {
        "الفجر", "FAJR", "Fajr" -> if (isArabic) "الفجر" else "Fajr"
        "الشروق", "SUNRISE", "Sunrise" -> if (isArabic) "الشروق" else "Sunrise"
        "الظهر", "DHUHR", "Dhuhr" -> if (isArabic) "الظهر" else "Dhuhr"
        "العصر", "ASR", "Asr" -> if (isArabic) "العصر" else "Asr"
        "المغرب", "MAGHRIB", "Maghrib" -> if (isArabic) "المغرب" else "Maghrib"
        "العشاء", "ISHA", "Isha" -> if (isArabic) "العشاء" else "Isha"
        else -> name
    }
}

/**
 * Native Compose implementation of the #home dashboard and astrolabe navigation in index.html.
 */
@Composable
fun HtmlHomeScreen(
    viewModel: DashboardViewModel,
    prayerViewModel: PrayerViewModel,
    onOpenTab: (String) -> Unit,
    onOpenRoute: (String) -> Unit,
    onOpenVault: () -> Unit,
    onLockApp: () -> Unit,
    isScreenActive: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val homePrefs = remember(context) {
        context.getSharedPreferences(HOME_PREFS_NAME, Context.MODE_PRIVATE)
    }

    val isArabic by viewModel.isArabic.collectAsState()
    val appPinEnabled by viewModel.isAppPinEnabled.collectAsState()
    val customApiKey by viewModel.customApiKey.collectAsState()
    val connectionType by viewModel.connectionType.collectAsState()
    val ipAddress by viewModel.ipAddress.collectAsState()
    val hasInternet by viewModel.hasInternetConnection.collectAsState()
    val batteryPct by viewModel.batteryPercentage.collectAsState()
    val ambientInsight by viewModel.ambientInsight.collectAsState()

    val nextPrayerName by prayerViewModel.nextPrayerName.collectAsState()
    val nextPrayerTime by prayerViewModel.nextPrayerTime.collectAsState()
    val nextPrayerCountdown by prayerViewModel.nextPrayerCountdown.collectAsState()
    val qiblaDirection by prayerViewModel.qiblaDirection.collectAsState()

    fun isDeviceSecureNow(): Boolean {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return runCatching { kg?.isDeviceSecure == true }.getOrDefault(false)
    }

    var isAmber by remember(context) { mutableStateOf(HtmlThemePrefs.isAmber(context)) }
    var lastCheckMs by remember(homePrefs) {
        mutableLongStateOf(homePrefs.getLong(KEY_LAST_CHECK_MS, 0L))
    }
    var deviceSecure by remember { mutableStateOf(isDeviceSecureNow()) }
    var selectedDialTab by remember { mutableIntStateOf(0) }
    var pageLoaded by remember { mutableStateOf(false) }

    val posture = remember(deviceSecure, appPinEnabled, hasInternet, customApiKey, lastCheckMs, isArabic) {
        evaluateLocalSecurityPosture(
            deviceScreenLockSecure = deviceSecure,
            appPinEnabled = appPinEnabled,
            networkValidated = hasInternet,
            apiKeyConfigured = customApiKey.isNotBlank(),
            lastCheckEpochMs = lastCheckMs,
            isArabic = isArabic
        )
    }

    fun buildHomePayloadJson(): JSONObject {
        val themeSubtitle = if (isArabic) {
            if (isAmber) "العنبر (مفعّل)" else "الكوبالت (مفعّل)"
        } else {
            if (isAmber) "Amber (Active)" else "Cobalt (Active)"
        }
        val pinSubtitle = if (isArabic) {
            if (appPinEnabled) "مفعّل · تعديل أو إيقاف" else "غير مفعّل · إنشاء رمز"
        } else {
            if (appPinEnabled) "Enabled · change or turn off" else "Off · create a PIN"
        }
        val qiblaDeg = qiblaDirection.roundToInt()
        val displayPrayerName = localizePrayerLabel(nextPrayerName, isArabic)
        val verseText = if (isArabic) ambientInsight.verseArabic else ambientInsight.verseTranslation
        val versePreview = verseText.replace('\n', ' ').trim().take(72) +
            if (verseText.length > 72) "…" else ""

        val homeRows = JSONArray().apply {
            put(
                rowJson(
                    "prayer",
                    "book",
                    if (isArabic) "مواقيت الصلاة" else "Prayer Times",
                    "$displayPrayerName $nextPrayerTime · $nextPrayerCountdown",
                    countdownPrefix = "$displayPrayerName $nextPrayerTime · ",
                    countdown = nextPrayerCountdown
                )
            )
            put(
                rowJson(
                    "prayer",
                    "learn",
                    if (isArabic) "اتجاه القبلة" else "Qibla Direction",
                    if (isArabic) "$qiblaDeg° من الشمال" else "$qiblaDeg° from North"
                )
            )
            put(
                rowJson(
                    "link_scanner",
                    "shield",
                    if (isArabic) "فاحص الروابط" else "Link Scanner",
                    if (isArabic) "تحليل بنية الروابط المشبوهة" else "Inspect suspicious URL structure"
                )
            )
            put(
                rowJson(
                    "network_info",
                    "set",
                    if (isArabic) "حالة الشبكة" else "Network Status",
                    "$connectionType · $ipAddress · $batteryPct%"
                )
            )
            put(
                rowJson(
                    "library",
                    "book",
                    if (isArabic) "آية وتأمل" else "Verse & Reflection",
                    "$versePreview (${ambientInsight.verseReference})"
                )
            )
        }

        val tabRows = JSONObject().apply {
            put("1", JSONArray().apply {
                put(
                    rowJson(
                        "library",
                        "book",
                        if (isArabic) "المكتبة والأدعية" else "Duas & Hadiths",
                        if (isArabic) "الأدعية والأحاديث والمصادر الموثقة" else "Duas, hadiths, and verified sources"
                    )
                )
                put(
                    rowJson(
                        "prayer",
                        "learn",
                        if (isArabic) "مواقيت الصلاة والقبلة" else "Prayer & Live Qibla",
                        if (isArabic) "$displayPrayerName $nextPrayerTime · القبلة $qiblaDeg°"
                        else "$displayPrayerName $nextPrayerTime · Qibla $qiblaDeg°"
                    )
                )
                put(
                    rowJson(
                        "resources",
                        "book",
                        if (isArabic) "المصادر والأدلة" else "Security Resources",
                        if (isArabic) "مراجع وأدلة مختارة" else "Curated references and tools"
                    )
                )
            })
            put("2", JSONArray().apply {
                put(
                    rowJson(
                        "vault",
                        "shield",
                        if (isArabic) "خزنة الملفات" else "Secure Vault",
                        if (isArabic) "ملفات وملاحظات مشفّرة محلياً" else "Locally encrypted files and notes"
                    )
                )
                put(
                    rowJson(
                        "link_scanner",
                        "shield",
                        if (isArabic) "فاحص الروابط" else "Link Scanner",
                        if (isArabic) "تحليل الروابط المشبوهة دون فتحها" else "Check suspicious links safely"
                    )
                )
                put(
                    rowJson(
                        "app_lock",
                        "shield",
                        if (isArabic) "رمز القفل" else "App Lock PIN",
                        pinSubtitle
                    )
                )
                put(
                    rowJson(
                        "posture",
                        "shield",
                        if (isArabic) "فحص الأمان المحلي" else "Local Security Posture",
                        posture.title
                    )
                )
                put(
                    rowJson(
                        "checklist",
                        "shield",
                        if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
                        if (isArabic) "خطوات حماية عملية يومية" else "Daily practical protection steps"
                    )
                )
            })
            put("3", JSONArray().apply {
                put(
                    rowJson(
                        "chat",
                        "chat",
                        if (isArabic) "سؤال جديد" else "New Question",
                        if (isArabic) "ابدأ محادثة مع المساعد" else "Start a conversation with AI"
                    )
                )
                put(
                    rowJson(
                        "chat",
                        "chat",
                        if (isArabic) "شرح نص" else "Explain Text",
                        if (isArabic) "ألصق نصاً لتبسيطه وشرحه" else "Paste text to simplify and clarify"
                    )
                )
                put(
                    rowJson(
                        "chat",
                        "chat",
                        if (isArabic) "المحادثات" else "Conversations",
                        if (isArabic) "استعرض المحادثات المحفوظة" else "Review saved conversations"
                    )
                )
            })
            put("4", JSONArray().apply {
                put(
                    rowJson(
                        "academy",
                        "learn",
                        if (isArabic) "الأكاديمية والتدريب" else "Cyber Academy",
                        if (isArabic) "سيناريوهات وتحديات أمنية" else "Interactive security scenarios"
                    )
                )
                put(
                    rowJson(
                        "glossary",
                        "book",
                        if (isArabic) "قاموس الأمن السيبراني" else "Security Glossary",
                        if (isArabic) "مصطلحات الحماية والتشفير" else "Privacy and encryption terms"
                    )
                )
                put(
                    rowJson(
                        "checklist",
                        "shield",
                        if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
                        if (isArabic) "مراجعة إجراءات الأمان" else "Review protection habits"
                    )
                )
            })
            put("5", JSONArray().apply {
                put(
                    rowJson(
                        "toggle_theme",
                        "set",
                        if (isArabic) "المظهر" else "Appearance",
                        themeSubtitle
                    )
                )
                put(
                    rowJson(
                        "settings",
                        "set",
                        if (isArabic) "اللغة والإعدادات" else "Language & Settings",
                        if (isArabic) "تغيير اللغة والمفتاح والإعدادات" else "Change language, alerts, and keys"
                    )
                )
                put(
                    rowJson(
                        "adaptive_feedback",
                        "set",
                        if (isArabic) "تخصيص الواجهة" else "UI Customizer",
                        if (isArabic) "اقتراح تعديلات للواجهة" else "Suggest interface adjustments"
                    )
                )
                put(
                    rowJson(
                        "about",
                        "book",
                        if (isArabic) "حول التطبيق" else "About App",
                        if (isArabic) "معلومات A.SYRIA" else "About A.SYRIA"
                    )
                )
            })
        }

        return JSONObject().apply {
            put("isArabic", isArabic)
            put("gaugePercent", posture.percent)
            put("gaugeTitle", posture.title)
            put("gaugeSubtitle", posture.subtitle)
            put("homeRows", homeRows)
            put("tabRows", tabRows)
            put("connectionType", connectionType)
            put("ipAddress", ipAddress)
            put("batteryPct", batteryPct)
        }
    }

    val nativeHomePayload = remember(
        isArabic, isAmber, posture, nextPrayerName, nextPrayerTime,
        nextPrayerCountdown, qiblaDirection, connectionType, ipAddress,
        batteryPct, ambientInsight, appPinEnabled, customApiKey, lastCheckMs
    ) {
        buildHomePayloadJson()
    }

    BackHandler(enabled = isScreenActive && selectedDialTab != 0) {
        selectedDialTab = 0
    }

    DisposableEffect(lifecycleOwner, homePrefs, isAmber) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                deviceSecure = isDeviceSecureNow()
                lastCheckMs = homePrefs.getLong(KEY_LAST_CHECK_MS, lastCheckMs)
                val storedAmber = HtmlThemePrefs.isAmber(context)
                if (storedAmber != isAmber) isAmber = storedAmber
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (isScreenActive) {
        NativeHomeContent(
            payload = nativeHomePayload,
            isArabic = isArabic,
            isAmber = isAmber,
            selectedTab = selectedDialTab,
            onTabChanged = { selectedDialTab = it },
            onLock = {
                if (appPinEnabled) onLockApp() else onOpenRoute("app_lock")
            },
            onScan = {
                val now = System.currentTimeMillis()
                deviceSecure = isDeviceSecureNow()
                lastCheckMs = now
                homePrefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
                onOpenRoute("posture")
            },
            onAction = { rawAction ->
                if (rawAction == "toggle_theme") {
                    isAmber = !isAmber
                    HtmlThemePrefs.setAmber(context, isAmber)
                } else {
                    when (sanitizeHomeAction(rawAction)) {
                        "library", "prayer" -> onOpenTab("library")
                        "resources" -> onOpenTab("resources")
                        "chat" -> onOpenTab("chat")
                        "academy" -> onOpenTab("academy")
                        "settings" -> onOpenTab("settings")
                        "vault" -> onOpenVault()
                        "link_scanner" -> onOpenRoute("link_scanner")
                        "app_lock" -> onOpenRoute("app_lock")
                        "checklist" -> onOpenRoute("checklist")
                        "posture" -> onOpenRoute("posture")
                        "glossary" -> onOpenRoute("glossary")
                        "adaptive_feedback" -> onOpenRoute("adaptive_feedback")
                        "about" -> onOpenRoute("about")
                        else -> Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Box(Modifier.fillMaxSize().testTag("native_home_inactive"))
    }
}

private fun rowJson(
    action: String,
    icon: String,
    title: String,
    subtitle: String,
    countdownPrefix: String? = null,
    countdown: String? = null
): JSONObject = JSONObject().apply {
    put("action", action)
    put("icon", icon)
    put("title", title)
    put("subtitle", subtitle)
    if (countdownPrefix != null && countdown != null) {
        put("countdownPrefix", countdownPrefix)
        put("countdown", countdown)
    }
}
