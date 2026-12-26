package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.PrayerViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val HOME_PREFS_NAME = "html_home_prefs"
private const val KEY_LAST_CHECK_MS = "last_posture_check_ms"
private const val HOME_JS_BRIDGE_NAME = "AsyriaBridge"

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

private fun blockedHomeResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)

class HomeJsBridge(
    private val onAction: (String) -> Unit,
    private val onScan: () -> Unit,
    private val onLock: () -> Unit,
    private val onToggleTheme: (Boolean) -> Unit,
    private val onTabChanged: (Int) -> Unit
) {
    @JavascriptInterface
    fun onHomeAction(action: String) = onAction(action)

    @JavascriptInterface
    fun onScanNow() = onScan()

    @JavascriptInterface
    fun onHomeLock() = onLock()

    @JavascriptInterface
    fun onToggleTheme(isAmber: Boolean) {
        this.onToggleTheme.invoke(isAmber)
    }

    @JavascriptInterface
    fun onDialTabChanged(index: Int) = onTabChanged(index)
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
 * Replaces the Compose `DashboardScreen` home surface with the exact `#home` and
 * `#dial` astrolabe wheel from `assets/ui/index.html`, wired to real ViewModel state,
 * real navigation destinations, and persisted Cobalt/Amber theme selection.
 */
@SuppressLint("SetJavaScriptEnabled")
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

    val latestPosture by rememberUpdatedState(posture)
    val latestConnectionType by rememberUpdatedState(connectionType)
    val latestIpAddress by rememberUpdatedState(ipAddress)
    val latestBatteryPct by rememberUpdatedState(batteryPct)
    val latestAppPinEnabled by rememberUpdatedState(appPinEnabled)
    val latestArabic by rememberUpdatedState(isArabic)
    val latestOpenTab by rememberUpdatedState(onOpenTab)
    val latestOpenRoute by rememberUpdatedState(onOpenRoute)
    val latestOpenVault by rememberUpdatedState(onOpenVault)
    val latestLockApp by rememberUpdatedState(onLockApp)
    val latestScreenActive by rememberUpdatedState(isScreenActive)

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
        }
    }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .setDomain(PREVIEW_ASSET_HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    lateinit var pushHomeData: (WebView) -> Unit

    val webView = remember(context, assetLoader) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(HtmlThemePrefs.backgroundColor(isAmber))
            visibility = View.INVISIBLE
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isHapticFeedbackEnabled = true

            var lastInsetsCss = "0px" to Triple("0px", "0px", "0px")
            fun applyInsetsToPage(view: WebView) {
                val (top, rest) = lastInsetsCss
                val (right, bottom, left) = rest
                val js = buildString {
                    append("(function(){var r=document.documentElement.style;")
                    append("r.setProperty('--safe-top','$top');")
                    append("r.setProperty('--safe-right','$right');")
                    append("r.setProperty('--safe-bottom','$bottom');")
                    append("r.setProperty('--safe-left','$left');")
                    append("})();")
                }
                view.evaluateJavascript(js, null)
            }

            ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
                val bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                val density = view.resources.displayMetrics.density.coerceAtLeast(1f)
                lastInsetsCss = "${bars.top / density}px" to Triple(
                    "${bars.right / density}px",
                    "${bars.bottom / density}px",
                    "${bars.left / density}px"
                )
                applyInsetsToPage(this)
                windowInsets
            }

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_NO_CACHE
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mediaPlaybackRequiresUserGesture = true
                useWideViewPort = false
                loadWithOverviewMode = false
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
            }

            addJavascriptInterface(
                HomeJsBridge(
                    onAction = { rawAction ->
                        post {
                            val action = sanitizeHomeAction(rawAction) ?: return@post
                            when (action) {
                                "library", "prayer" -> latestOpenTab("library")
                                "resources" -> latestOpenTab("resources")
                                "chat" -> latestOpenTab("chat")
                                "academy" -> latestOpenTab("academy")
                                "settings" -> latestOpenTab("settings")
                                "vault" -> latestOpenVault()
                                "link_scanner" -> latestOpenRoute("link_scanner")
                                "app_lock" -> latestOpenRoute("app_lock")
                                "checklist" -> latestOpenRoute("checklist")
                                "posture" -> latestOpenRoute("posture")
                                "glossary" -> latestOpenRoute("glossary")
                                "adaptive_feedback" -> latestOpenRoute("adaptive_feedback")
                                "about" -> latestOpenRoute("about")
                                "network_info" -> {
                                    val msg = if (latestArabic) {
                                        "$latestConnectionType · $latestIpAddress · البطارية $latestBatteryPct%"
                                    } else {
                                        "$latestConnectionType · $latestIpAddress · Battery $latestBatteryPct%"
                                    }
                                    evaluateJavascript("window.__showHomeToast && window.__showHomeToast(${JSONObject.quote(msg)});", null)
                                }
                            }
                        }
                    },
                    onScan = {
                        post {
                            val now = System.currentTimeMillis()
                            deviceSecure = isDeviceSecureNow()
                            lastCheckMs = now
                            homePrefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
                            pushHomeData(this)
                            latestOpenRoute("posture")
                        }
                    },
                    onLock = {
                        post {
                            if (latestAppPinEnabled) {
                                latestLockApp()
                            } else {
                                latestOpenRoute("app_lock")
                            }
                        }
                    },
                    onToggleTheme = { newAmber ->
                        post {
                            isAmber = newAmber
                            HtmlThemePrefs.setAmber(context, newAmber)
                            setBackgroundColor(HtmlThemePrefs.backgroundColor(newAmber))
                        }
                    },
                    onTabChanged = { index ->
                        post { selectedDialTab = index }
                    }
                ),
                HOME_JS_BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse {
                    val uri = request.url
                    if (!isAllowedPreviewAssetUri(uri)) {
                        return blockedHomeResponse()
                    }
                    val response = assetLoader.shouldInterceptRequest(uri) ?: return blockedHomeResponse()
                    if (uri.path?.endsWith(".ttf", ignoreCase = true) == true &&
                        response.mimeType.isNullOrBlank()
                    ) {
                        response.mimeType = "font/ttf"
                    }
                    return response
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean = !isAllowedPreviewAssetUri(request.url)

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    ViewCompat.requestApplyInsets(view)
                    applyInsetsToPage(view)
                    val savedAmber = HtmlThemePrefs.isAmber(context)
                    val initScript = buildString {
                        append(HtmlThemePrefs.applyThemeJs(savedAmber))
                        append("go('home');")
                        if (latestScreenActive) {
                            append("window.__setHomeData && window.__setHomeData(")
                            append(buildHomePayloadJson().toString())
                            append(");")
                        }
                    }
                    view.evaluateJavascript(initScript) {
                        pageLoaded = true
                        val targetVisibility = if (latestScreenActive) View.VISIBLE else View.INVISIBLE
                        if (view.visibility != targetVisibility) {
                            view.visibility = targetVisibility
                        }
                    }
                }
            }

            loadUrl(PREVIEW_START_URL)
        }
    }

    pushHomeData = { view ->
        if (latestScreenActive) {
            val json = buildHomePayloadJson().toString()
            view.evaluateJavascript(
                "window.__setHomeData && window.__setHomeData($json);",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, isScreenActive) {
        if (pageLoaded) {
            val targetVisibility = if (isScreenActive) View.VISIBLE else View.INVISIBLE
            if (webView.visibility != targetVisibility) {
                webView.visibility = targetVisibility
            }
            if (isScreenActive) {
                webView.onResume()
                val savedAmber = HtmlThemePrefs.isAmber(context)
                if (savedAmber != isAmber) {
                    isAmber = savedAmber
                }
                webView.setBackgroundColor(HtmlThemePrefs.backgroundColor(savedAmber))
                webView.evaluateJavascript(
                    HtmlThemePrefs.applyThemeJs(savedAmber),
                    null
                )
                pushHomeData(webView)
            } else {
                webView.onPause()
            }
        }
    }

    LaunchedEffect(
        pageLoaded, isAmber, posture, nextPrayerName, nextPrayerTime,
        qiblaDirection, connectionType, ipAddress, batteryPct, ambientInsight, appPinEnabled, isArabic
    ) {
        if (pageLoaded && isScreenActive) {
            pushHomeData(webView)
        }
    }

    LaunchedEffect(pageLoaded, isScreenActive, nextPrayerCountdown) {
        if (pageLoaded && isScreenActive) {
            webView.evaluateJavascript(
                "window.__setHomeCountdown && window.__setHomeCountdown(${JSONObject.quote(nextPrayerCountdown)});",
                null
            )
        }
    }

    // Pressing Back on any secondary dial tab (1..5) returns smoothly to tab 0 (Home).
    BackHandler(enabled = isScreenActive && selectedDialTab != 0) {
        webView.evaluateJavascript("pick(0)", null)
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    deviceSecure = isDeviceSecureNow()
                    lastCheckMs = homePrefs.getLong(KEY_LAST_CHECK_MS, lastCheckMs)
                    if (latestScreenActive) webView.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> webView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webView.removeJavascriptInterface(HOME_JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(HtmlThemePrefs.backgroundColor(isAmber)))
            .testTag("html_home_webview")
            .semantics {
                contentDescription = "A.SYRIA home and astrolabe navigation"
            }
    )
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
