package com.example.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.adaptive.LocalAdaptiveConfig
import com.example.security.LocalPrivacyRadar
import com.example.security.PrivacyRadarPrefs
import com.example.security.PrivacyRadarReport
import com.example.security.PrivacyRiskTag
import com.example.ui.brand.AyriaColors
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.ProvideV9Theme
import com.example.ui.v9.V9AstrolabeDial
import com.example.ui.v9.V9AstrolabeTab
import com.example.ui.v9.V9DropShape
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassIcon
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GradientText
import com.example.ui.v9.V9HangingLantern
import com.example.ui.v9.V9HueOrbButton
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9IconWell
import com.example.ui.v9.V9LiquidGlassBackdrop
import com.example.ui.v9.V9Palette
import com.example.ui.v9.V9PillButtonShape
import com.example.ui.v9.V9RowShape
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.PrayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

private const val V9_HOME_PREFS_NAME = "html_home_prefs"
private const val V9_KEY_LAST_CHECK_MS = "last_posture_check_ms"

private val V9_HOME_TABS = listOf(
    V9AstrolabeTab(0, V9IconType.HOME, "الرئيسية", "Home", "مساحتك الآمنة", "Your Safe Space"),
    V9AstrolabeTab(1, V9IconType.BOOK, "المكتبة", "Library", "المكتبة", "Library"),
    V9AstrolabeTab(2, V9IconType.SHIELD, "الأمان", "Security", "مركز الأمان", "Security Center"),
    V9AstrolabeTab(3, V9IconType.CHAT, "المساعد", "Assistant", "المساعد", "Assistant"),
    V9AstrolabeTab(4, V9IconType.LEARN, "التعلم", "Learn", "التعلم", "Learning"),
    V9AstrolabeTab(5, V9IconType.SETTINGS, "الإعدادات", "Settings", "الإعدادات", "Settings")
)

private data class V9HomeRowItem(
    val id: String,
    val action: String,
    val icon: V9IconType,
    val title: String,
    val subtitle: String
)

private val V9NicheShape = RoundedCornerShape(36.dp)

/**
 * Native Kotlin + Jetpack Compose Home Screen matching `#home` and `#dial`
 * in `a_syria_v9_93e1619c.html`, wired to real ViewModel telemetry, prayer times,
 * local security posture checks, and all app destinations.
 */
@Composable
fun V9HomeScreen(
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
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val homePrefs = remember(context) {
        context.getSharedPreferences(V9_HOME_PREFS_NAME, Context.MODE_PRIVATE)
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

    val uiConfig = LocalAdaptiveConfig.current
    val activeThemeKey = if (uiConfig.autoVisualTheme) uiConfig.resolvedVisualTheme() else uiConfig.visualTheme
    var lastCheckMs by remember(homePrefs) {
        mutableLongStateOf(homePrefs.getLong(V9_KEY_LAST_CHECK_MS, 0L))
    }
    var deviceSecure by remember { mutableStateOf(isDeviceSecureNow()) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    // 100% local phone privacy check state
    var showDisclosure by remember { mutableStateOf(false) }
    var radarReport by remember(context) {
        mutableStateOf(
            if (PrivacyRadarPrefs.hasAcceptedDisclosure(context)) {
                PrivacyRadarPrefs.loadLastReport(context)
            } else {
                null
            }
        )
    }
    var selectedRadarTag by remember { mutableStateOf<PrivacyRiskTag?>(null) }
    var showAllFlaggedApps by remember { mutableStateOf(false) }
    var trustedPackages by remember(context) {
        mutableStateOf(PrivacyRadarPrefs.getTrustedPackages(context))
    }
    var showTrustedApps by remember { mutableStateOf(false) }
    var lastRadarScanMs by remember(context) {
        mutableLongStateOf(PrivacyRadarPrefs.getLastScanEpochMs(context))
    }

    fun showToast(message: String) {
        toastMessage = message
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2200)
            toastMessage = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                deviceSecure = isDeviceSecureNow()
                lastCheckMs = homePrefs.getLong(V9_KEY_LAST_CHECK_MS, lastCheckMs)
                trustedPackages = PrivacyRadarPrefs.getTrustedPackages(context)
                lastRadarScanMs = PrivacyRadarPrefs.getLastScanEpochMs(context)
                radarReport = if (PrivacyRadarPrefs.hasAcceptedDisclosure(context)) {
                    PrivacyRadarPrefs.loadLastReport(context)
                } else {
                    null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = isScreenActive && showDisclosure) {
        showDisclosure = false
    }

    BackHandler(enabled = isScreenActive && !showDisclosure && selectedTabIndex != 0) {
        selectedTabIndex = 0
    }

    fun toggleTheme() {
        val nextKey = V9Palette.nextThemeKey(activeThemeKey)
        V9ThemePrefs.setThemeKey(context, nextKey)
        AyriaColors.selectTheme(nextKey)
        viewModel.setAutomaticVisualTheme(false)
        viewModel.setVisualTheme(nextKey)
    }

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

    fun executeLocalRadarAudit() {
        if (isScanning) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        isScanning = true
        scope.launch {
            val report = LocalPrivacyRadar.runAudit(context, isArabic)
            val now = report.scannedAtEpochMs
            deviceSecure = isDeviceSecureNow()
            lastCheckMs = now
            lastRadarScanMs = now
            homePrefs.edit().putLong(V9_KEY_LAST_CHECK_MS, now).apply()
            radarReport = report
            selectedRadarTag = null
            showAllFlaggedApps = false
            isScanning = false
            showToast(report.excludingTrusted(trustedPackages).verdictTitle(isArabic))
        }
    }

    fun openDeviceSecuritySettings() {
        val securityIntent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(securityIntent) }
            .onFailure {
                runCatching { context.startActivity(fallbackIntent) }
                    .onFailure {
                        showToast(
                            if (isArabic) "تعذّر فتح إعدادات الأمان"
                            else "Could not open security settings"
                        )
                    }
            }
    }

    fun toggleTrustedPackage(pkg: String, trusted: Boolean) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val updated = PrivacyRadarPrefs.setPackageTrusted(context, pkg, trusted)
        trustedPackages = updated
        val remainingCounts = radarReport?.excludingTrusted(updated)?.countsByTag
        if (selectedRadarTag != null && (remainingCounts?.get(selectedRadarTag) ?: 0) == 0) {
            selectedRadarTag = null
        }
        showToast(
            if (trusted) {
                if (isArabic) "تم تجاهل التطبيق كمصدر موثوق" else "App marked trusted & muted"
            } else {
                if (isArabic) "تمت إعادة التطبيق إلى المراجعة" else "App restored to review"
            }
        )
    }

    fun handleLanternScan() {
        if (isScanning) return
        if (!PrivacyRadarPrefs.hasAcceptedDisclosure(context)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showDisclosure = true
            return
        }
        executeLocalRadarAudit()
    }

    fun handleRowAction(action: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (action) {
            "toggle_theme" -> toggleTheme()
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
            "about" -> onOpenRoute("about")
            "habit" -> onOpenRoute("habit")
            "network_info" -> {
                val msg = if (isArabic) {
                    "$connectionType · $ipAddress · البطارية $batteryPct%"
                } else {
                    "$connectionType · $ipAddress · Battery $batteryPct%"
                }
                showToast(msg)
            }
        }
    }

    val isMorning = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12 }
    val greeting = when {
        isArabic && isMorning -> "صباح الخير"
        isArabic -> "مساء الخير"
        isMorning -> "Good morning"
        else -> "Good evening"
    }
    val activeTab = V9_HOME_TABS[selectedTabIndex]
    val displayPrayerName = localizePrayerLabel(nextPrayerName, isArabic)
    val qiblaDeg = qiblaDirection.roundToInt()
    val versePreview = remember(ambientInsight, isArabic) {
        val raw = if (isArabic) ambientInsight.verseArabic else ambientInsight.verseTranslation
        val clean = raw.replace('\n', ' ').trim()
        if (clean.length > 72) clean.take(72) + "…" else clean
    }

    val currentRows = remember(
        selectedTabIndex, isArabic, activeThemeKey, appPinEnabled, posture,
        displayPrayerName, nextPrayerTime, nextPrayerCountdown, qiblaDeg,
        connectionType, ipAddress, batteryPct, versePreview, ambientInsight.verseReference
    ) {
        when (selectedTabIndex) {
            0 -> listOf(
                V9HomeRowItem(
                    "home_prayer", "prayer", V9IconType.CLOCK,
                    if (isArabic) "مواقيت الصلاة" else "Prayer Times",
                    "$displayPrayerName $nextPrayerTime · $nextPrayerCountdown"
                ),
                V9HomeRowItem(
                    "home_qibla", "prayer", V9IconType.COMPASS,
                    if (isArabic) "اتجاه القبلة" else "Qibla Direction",
                    if (isArabic) "$qiblaDeg° من الشمال" else "$qiblaDeg° from North"
                ),
                V9HomeRowItem(
                    "home_scanner", "link_scanner", V9IconType.LINK,
                    if (isArabic) "فاحص الروابط" else "Link Scanner",
                    if (isArabic) "تحليل بنية الروابط المشبوهة" else "Inspect suspicious URL structure"
                ),
                V9HomeRowItem(
                    "home_net", "network_info", V9IconType.NETWORK,
                    if (isArabic) "حالة الشبكة" else "Network Status",
                    "$connectionType · $ipAddress · $batteryPct%"
                ),
                V9HomeRowItem(
                    "home_verse", "library", V9IconType.BOOK,
                    if (isArabic) "آية وتأمل" else "Verse & Reflection",
                    "$versePreview (${ambientInsight.verseReference})"
                ),
                V9HomeRowItem(
                    "home_habit", "habit", V9IconType.CLOCK,
                    if (isArabic) "إيقاعي" else "My Rhythm",
                    if (isArabic) "نظّم إيقاع عاداتك" else "Organize your habit rhythm"
                )
            )
            1 -> listOf(
                V9HomeRowItem(
                    "lib_duas", "library", V9IconType.BOOK,
                    if (isArabic) "المكتبة والأدعية" else "Duas & Hadiths",
                    if (isArabic) "الأدعية والأحاديث والمصادر الموثقة" else "Duas, hadiths, and verified sources"
                ),
                V9HomeRowItem(
                    "lib_prayer", "prayer", V9IconType.COMPASS,
                    if (isArabic) "مواقيت الصلاة والقبلة" else "Prayer & Live Qibla",
                    if (isArabic) "$displayPrayerName $nextPrayerTime · القبلة $qiblaDeg°"
                    else "$displayPrayerName $nextPrayerTime · Qibla $qiblaDeg°"
                ),
                V9HomeRowItem(
                    "lib_resources", "resources", V9IconType.GLOBE,
                    if (isArabic) "المصادر والأدلة" else "Security Resources",
                    if (isArabic) "مراجع وأدلة مختارة" else "Curated references and tools"
                )
            )
            2 -> listOf(
                V9HomeRowItem(
                    "sec_vault", "vault", V9IconType.VAULT,
                    if (isArabic) "خزنة الملفات" else "Secure Vault",
                    if (isArabic) "ملفات وملاحظات مشفّرة محلياً" else "Locally encrypted files and notes"
                ),
                V9HomeRowItem(
                    "sec_scanner", "link_scanner", V9IconType.LINK,
                    if (isArabic) "فاحص الروابط" else "Link Scanner",
                    if (isArabic) "تحليل الروابط المشبوهة دون فتحها" else "Check suspicious links safely"
                ),
                V9HomeRowItem(
                    "sec_pin", "app_lock", V9IconType.LOCK,
                    if (isArabic) "رمز القفل" else "App Lock PIN",
                    if (isArabic) {
                        if (appPinEnabled) "مفعّل · تعديل أو إيقاف" else "غير مفعّل · إنشاء رمز"
                    } else {
                        if (appPinEnabled) "Enabled · change or turn off" else "Off · create a PIN"
                    }
                ),
                V9HomeRowItem(
                    "sec_posture", "posture", V9IconType.SHIELD,
                    if (isArabic) "حالة حماية هاتفك" else "Device Protection",
                    posture.title
                ),
                V9HomeRowItem(
                    "sec_checklist", "checklist", V9IconType.CHECK,
                    if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
                    if (isArabic) "خطوات حماية عملية يومية" else "Daily practical protection steps"
                )
            )
            3 -> listOf(
                V9HomeRowItem(
                    "chat_new", "chat", V9IconType.CHAT,
                    if (isArabic) "سؤال جديد" else "New Question",
                    if (isArabic) "ابدأ محادثة مع المساعد" else "Start a conversation with AI"
                ),
                V9HomeRowItem(
                    "chat_explain", "chat", V9IconType.NOTE,
                    if (isArabic) "شرح نص" else "Explain Text",
                    if (isArabic) "ألصق نصاً لتبسيطه وشرحه" else "Paste text to simplify and clarify"
                ),
                V9HomeRowItem(
                    "chat_history", "chat", V9IconType.BOOK,
                    if (isArabic) "المحادثات" else "Conversations",
                    if (isArabic) "استعرض المحادثات المحفوظة" else "Review saved conversations"
                )
            )
            4 -> listOf(
                V9HomeRowItem(
                    "learn_academy", "academy", V9IconType.LEARN,
                    if (isArabic) "الأكاديمية والتدريب" else "Cyber Academy",
                    if (isArabic) "سيناريوهات وتحديات أمنية" else "Interactive security scenarios"
                ),
                V9HomeRowItem(
                    "learn_glossary", "glossary", V9IconType.BOOK,
                    if (isArabic) "قاموس الأمن السيبراني" else "Security Glossary",
                    if (isArabic) "مصطلحات الحماية والتشفير" else "Privacy and encryption terms"
                ),
                V9HomeRowItem(
                    "learn_checklist", "checklist", V9IconType.CHECK,
                    if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
                    if (isArabic) "مراجعة إجراءات الأمان" else "Review protection habits"
                )
            )
            else -> listOf(
                V9HomeRowItem(
                    "set_theme", "toggle_theme", V9IconType.THEME,
                    if (isArabic) "المظهر" else "Appearance",
                    if (isArabic) {
                        "${V9Palette.displayName(activeThemeKey, true)} (مفعّل)"
                    } else {
                        "${V9Palette.displayName(activeThemeKey, false)} (Active)"
                    }
                ),
                V9HomeRowItem(
                    "set_lang", "settings", V9IconType.GLOBE,
                    if (isArabic) "اللغة والإعدادات" else "Language & Settings",
                    if (isArabic) "تغيير اللغة والمفتاح والإعدادات" else "Change language, alerts, and keys"
                ),
                V9HomeRowItem(
                    "set_about", "about", V9IconType.INFO,
                    if (isArabic) "حول التطبيق" else "About App",
                    if (isArabic) "معلومات A.SYRIA" else "About A.SYRIA"
                )
            )
        }
    }

    val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    ProvideV9Theme(themeKey = activeThemeKey) {
        val palette = LocalV9Palette.current
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            V9LiquidGlassBackdrop(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("v9_home_screen")
            ) {
                // Main column: top header + scrollable content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header (`.top`)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 540.dp)
                            .padding(top = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = greeting,
                                color = palette.soft,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Light,
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                            AnimatedContent(
                                targetState = if (isArabic) activeTab.titleAr else activeTab.titleEn,
                                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                                label = "v9_home_title"
                            ) { titleText ->
                                V9GradientText(
                                    text = titleText,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = V9Fonts.ReemKufi,
                                    lineHeight = 34.sp,
                                    textAlign = TextAlign.Start
                                )
                            }
                        }

                        // Theme toggle orb (`.lockb.glass.drop` + `.hue`)
                        V9HueOrbButton(
                            themeKey = activeThemeKey,
                            onToggle = ::toggleTheme,
                            contentDescriptionText = if (isArabic) "تبديل اللون" else "Switch theme",
                            modifier = Modifier.testTag("v9_home_theme_toggle")
                        )

                        // Lock button (`.lockb.glass.drop` + `shield`)
                        V9GlassSurface(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics {
                                    contentDescription = if (isArabic) "قفل التطبيق" else "Lock app"
                                }
                                .testTag("v9_home_lock_button"),
                            shape = V9DropShape,
                            borderWidth = 1.1.dp,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (appPinEnabled) onLockApp() else onOpenRoute("app_lock")
                            },
                            pressScale = 0.95f
                        ) {
                            V9GlassIcon(
                                type = V9IconType.LOCK,
                                size = 24.dp,
                                strokeWidth = 2.0f
                            )
                        }
                    }

                    // Scrollable view body (`#view`)
                    AnimatedContent(
                        targetState = selectedTabIndex,
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                        label = "v9_home_view",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 540.dp)
                    ) { tabIdx ->
                        val navBottomPadding = WindowInsets.navigationBars
                            .asPaddingValues()
                            .calculateBottomPadding()
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 192.dp + navBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (tabIdx == 0) {
                                val rawReport = radarReport
                                val report = rawReport?.excludingTrusted(trustedPackages)
                                val mutedApps = rawReport?.flaggedApps?.filter { it.packageName in trustedPackages }.orEmpty()
                                val hallTitle = when {
                                    isScanning -> if (isArabic) "جارٍ فحص هاتفك..." else "Checking your phone..."
                                    report != null -> report.verdictTitle(isArabic)
                                    else -> if (isArabic) "افحص هاتفك" else "Check your phone"
                                }
                                val hallSubtitle = when {
                                    isScanning -> if (isArabic) {
                                        "يُفحص داخل الهاتف فقط دون رفع أي بيانات"
                                    } else {
                                        "Checking on-device only — zero data uploaded"
                                    }
                                    report != null -> LocalPrivacyRadar.formatScanTimestamp(report.scannedAtEpochMs, isArabic)
                                    lastRadarScanMs > 0L -> LocalPrivacyRadar.formatScanTimestamp(lastRadarScanMs, isArabic)
                                    else -> if (isArabic) "فحص محلي داخل جهازك · صفر بيانات تغادر هاتفك" else "Local on-device check · zero data leaves your phone"
                                }

                                // Top quick-action alert when phone lock or App Lock PIN is off
                                if (!deviceSecure || !appPinEnabled) {
                                    item(key = "home_missing_lock_alert") {
                                        V9MissingLockAlertCard(
                                            deviceSecure = deviceSecure,
                                            appPinEnabled = appPinEnabled,
                                            isArabic = isArabic,
                                            onOpenDeviceSecurity = ::openDeviceSecuritySettings,
                                            onOpenAppPin = { onOpenRoute("app_lock") }
                                        )
                                    }
                                }

                                // Hero hanging lantern hall (`.hall`)
                                item(key = "home_hall") {
                                    V9HomeLanternHall(
                                        isArabic = isArabic,
                                        isScanning = isScanning,
                                        isProtected = report?.isProtected ?: true,
                                        statusTitle = hallTitle,
                                        statusSubtitle = hallSubtitle,
                                        onScanTap = ::handleLanternScan
                                    )
                                }

                                if (report != null) {
                                    item(key = "radar_summary") {
                                        V9RadarSummaryCard(
                                            report = report,
                                            selectedTag = selectedRadarTag,
                                            isArabic = isArabic,
                                            isScanning = isScanning,
                                            onSelectTag = { tag ->
                                                selectedRadarTag = tag
                                                showAllFlaggedApps = false
                                            },
                                            onRescan = ::handleLanternScan,
                                            onOpenFullPosture = { onOpenRoute("posture") },
                                            trustedMutedCount = mutedApps.size
                                        )
                                    }

                                    item(key = "radar_hygiene") {
                                        V9RadarHygieneCard(
                                            checks = report.hygieneChecks,
                                            isArabic = isArabic
                                        )
                                    }

                                    val filteredApps = if (selectedRadarTag == null) {
                                        report.flaggedApps
                                    } else {
                                        report.flaggedApps.filter { selectedRadarTag in it.tags }
                                    }
                                    val visibleApps = if (showAllFlaggedApps) filteredApps else filteredApps.take(8)
                                    val urgentApps = visibleApps.filter { it.hasHighRisk }
                                    val commonApps = visibleApps.filterNot { it.hasHighRisk }

                                    if (urgentApps.isNotEmpty()) {
                                        item(key = "radar_urgent_header") {
                                            Text(
                                                text = if (isArabic) {
                                                    "تستحق الانتباه فوراً (${filteredApps.count { it.hasHighRisk }})"
                                                } else {
                                                    "Needs quick attention (${filteredApps.count { it.hasHighRisk }})"
                                                },
                                                color = palette.t2,
                                                fontFamily = V9Fonts.Alexandria,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
                                            )
                                        }

                                        items(
                                            items = urgentApps,
                                            key = { "radar_app_${it.packageName}" }
                                        ) { flaggedApp ->
                                            V9FlaggedAppRow(
                                                app = flaggedApp,
                                                isArabic = isArabic,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val opened = LocalPrivacyRadar.openAppInfoSettings(
                                                        context,
                                                        flaggedApp.packageName
                                                    )
                                                    if (!opened) {
                                                        showToast(
                                                            if (isArabic) "تعذّر فتح إعدادات هذا التطبيق"
                                                            else "Could not open app settings"
                                                        )
                                                    }
                                                },
                                                onToggleTrusted = { toggleTrustedPackage(flaggedApp.packageName, true) },
                                                modifier = Modifier.testTag("v9_radar_app_${flaggedApp.packageName}")
                                            )
                                        }
                                    }

                                    if (commonApps.isNotEmpty()) {
                                        item(key = "radar_common_header") {
                                            Text(
                                                text = if (isArabic) {
                                                    "أذونات شائعة للمراجعة (${filteredApps.count { !it.hasHighRisk }})"
                                                } else {
                                                    "Common permissions to review (${filteredApps.count { !it.hasHighRisk }})"
                                                },
                                                color = palette.soft,
                                                fontFamily = V9Fonts.Alexandria,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp)
                                            )
                                        }

                                        items(
                                            items = commonApps,
                                            key = { "radar_app_${it.packageName}" }
                                        ) { flaggedApp ->
                                            V9FlaggedAppRow(
                                                app = flaggedApp,
                                                isArabic = isArabic,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val opened = LocalPrivacyRadar.openAppInfoSettings(
                                                        context,
                                                        flaggedApp.packageName
                                                    )
                                                    if (!opened) {
                                                        showToast(
                                                            if (isArabic) "تعذّر فتح إعدادات هذا التطبيق"
                                                            else "Could not open app settings"
                                                        )
                                                    }
                                                },
                                                onToggleTrusted = { toggleTrustedPackage(flaggedApp.packageName, true) },
                                                modifier = Modifier.testTag("v9_radar_app_${flaggedApp.packageName}")
                                            )
                                        }
                                    }

                                    if (visibleApps.isNotEmpty()) {
                                        if (!showAllFlaggedApps && filteredApps.size > 8) {
                                            item(key = "radar_show_more") {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(V9PillButtonShape)
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null,
                                                            role = Role.Button,
                                                            onClick = { showAllFlaggedApps = true }
                                                        )
                                                        .background(palette.b.copy(alpha = 0.12f))
                                                        .border(1.dp, palette.b.copy(alpha = 0.35f), V9PillButtonShape)
                                                        .heightIn(min = 48.dp)
                                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (isArabic) {
                                                            "عرض بقية التطبيقات (${filteredApps.size - 8})"
                                                        } else {
                                                            "Show remaining apps (${filteredApps.size - 8})"
                                                        },
                                                        color = palette.ink,
                                                        fontFamily = V9Fonts.Alexandria,
                                                        fontWeight = FontWeight.Medium,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (mutedApps.isNotEmpty()) {
                                        item(key = "radar_trusted_toggle") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(V9PillButtonShape)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        role = Role.Button,
                                                        onClick = { showTrustedApps = !showTrustedApps }
                                                    )
                                                    .background(palette.bg.copy(alpha = 0.35f))
                                                    .border(0.9.dp, palette.t2.copy(alpha = 0.25f), V9PillButtonShape)
                                                    .heightIn(min = 48.dp)
                                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                                    .testTag("v9_radar_trusted_toggle"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (showTrustedApps) {
                                                        if (isArabic) "إخفاء التطبيقات الموثوقة (${mutedApps.size})"
                                                        else "Hide trusted apps (${mutedApps.size})"
                                                    } else {
                                                        if (isArabic) "تطبيقات موثوقة ومُتجاهَلة (${mutedApps.size})"
                                                        else "Trusted & muted apps (${mutedApps.size})"
                                                    },
                                                    color = palette.soft,
                                                    fontFamily = V9Fonts.Alexandria,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }

                                        if (showTrustedApps) {
                                            items(
                                                items = mutedApps,
                                                key = { "radar_trusted_${it.packageName}" }
                                            ) { trustedApp ->
                                                V9FlaggedAppRow(
                                                    app = trustedApp,
                                                    isArabic = isArabic,
                                                    isTrusted = true,
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        LocalPrivacyRadar.openAppInfoSettings(
                                                            context,
                                                            trustedApp.packageName
                                                        )
                                                    },
                                                    onToggleTrusted = { toggleTrustedPackage(trustedApp.packageName, false) },
                                                    modifier = Modifier.testTag("v9_radar_trusted_${trustedApp.packageName}")
                                                )
                                            }
                                        }
                                    }
                                }

                                // 3 signature glass niches (`.niches`: Security, Assistant, Library)
                                item(key = "home_niches") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp, bottom = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        listOf(2, 3, 1).forEach { targetIdx ->
                                            val nicheTab = V9_HOME_TABS[targetIdx]
                                            V9NicheCard(
                                                icon = nicheTab.icon,
                                                label = if (isArabic) nicheTab.labelAr else nicheTab.labelEn,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedTabIndex = targetIdx
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("v9_niche_$targetIdx")
                                            )
                                        }
                                    }
                                }
                            }

                            items(items = currentRows, key = { it.id }) { row ->
                                V9GlassRowCard(
                                    icon = row.icon,
                                    title = row.title,
                                    subtitle = row.subtitle,
                                    onClick = { handleRowAction(row.action) },
                                    modifier = Modifier.testTag("v9_row_${row.id}")
                                )
                            }
                        }
                    }
                }

                // Floating glass toast (`#toast`)
                AnimatedVisibility(
                    visible = toastMessage != null,
                    enter = fadeIn(tween(220)) + slideInVertically { -it / 2 },
                    exit = fadeOut(tween(200)) + slideOutVertically { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 18.dp)
                ) {
                    toastMessage?.let { msg ->
                        V9GlassSurface(
                            shape = V9PillButtonShape,
                            borderWidth = 1.05.dp,
                            modifier = Modifier.heightIn(min = 38.dp)
                        ) {
                            Text(
                                text = msg,
                                color = palette.ink,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                // Edge-to-edge rotating liquid-glass horizon navigation dial (`#dial`)
                V9AstrolabeDial(
                    tabs = V9_HOME_TABS,
                    selectedIndex = selectedTabIndex,
                    isArabic = isArabic,
                    onSelectTab = { selectedTabIndex = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // First-use Arabic RTL transparency disclosure before auditing installed apps
                AnimatedVisibility(
                    visible = showDisclosure,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180))
                ) {
                    V9PrivacyDisclosureOverlay(
                        isArabic = isArabic,
                        onAcceptAndScan = {
                            PrivacyRadarPrefs.setDisclosureAccepted(context, true)
                            showDisclosure = false
                            executeLocalRadarAudit()
                        },
                        onDismiss = { showDisclosure = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun V9HomeLanternHall(
    isArabic: Boolean,
    isScanning: Boolean,
    isProtected: Boolean,
    statusTitle: String,
    statusSubtitle: String,
    onScanTap: () -> Unit
) {
    val palette = LocalV9Palette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(198.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 114.dp, height = 198.dp)
                .align(Alignment.Top),
            contentAlignment = Alignment.TopCenter
        ) {
            V9LanternRadarPulse(
                isScanning = isScanning,
                isProtected = isProtected,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(112.dp)
                    .padding(top = 18.dp)
            )
            V9HangingLantern(
                isLit = true,
                extraDrop = 14f,
                width = 96.dp,
                onTap = onScanTap,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .semantics {
                        contentDescription = if (isArabic) "افحص الآن" else "Inspect now"
                    }
                    .testTag("v9_home_lantern_scan")
            )
        }

        val textInteraction = remember { MutableInteractionSource() }
        val textPressed by textInteraction.collectIsPressedAsState()
        val textScale by animateFloatAsState(
            targetValue = if (textPressed) 0.97f else 1f,
            animationSpec = spring(stiffness = 520f, dampingRatio = 0.72f),
            label = "v9_hall_text_scale"
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer(scaleX = textScale, scaleY = textScale)
                .clip(RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = textInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onScanTap
                )
                .background(if (textPressed) palette.b.copy(alpha = 0.08f) else Color.Transparent)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            V9GradientText(
                text = statusTitle,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = V9Fonts.ReemKufi,
                lineHeight = 34.sp,
                textAlign = TextAlign.Start
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = statusSubtitle,
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 13.sp,
                lineHeight = 22.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isScanning) {
                    if (isArabic) "جارٍ فحص التطبيقات والإعدادات داخل جهازك..." else "Checking apps and settings on device..."
                } else {
                    if (isArabic) "المس القنديل لفحص هاتفك" else "Tap the lantern to check your phone"
                },
                color = palette.t2,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun V9NicheCard(
    icon: V9IconType,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier.height(132.dp),
        shape = V9NicheShape,
        borderWidth = 1.2.dp,
        onClick = onClick,
        pressScale = 0.95f
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            V9IconWell(icon = icon)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = label,
                color = palette.ink,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun V9GlassRowCard(
    icon: V9IconType,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = V9RowShape,
        borderWidth = 1.15.dp,
        contentAlignment = Alignment.CenterStart,
        onClick = onClick,
        pressScale = 0.975f,
        useBackdropBlur = false
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V9IconWell(icon = icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.ink,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
