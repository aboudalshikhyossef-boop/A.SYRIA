package com.example

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.adaptive.LocalAdaptiveConfig
import com.example.adaptive.ProvideWindowAdaptiveLayout
import com.example.prayer.PrayerAlarmScheduler
import com.example.ui.design.ayriaForwardEnterTransition
import com.example.ui.design.ayriaForwardExitTransition
import com.example.ui.design.ayriaPopEnterTransition
import com.example.ui.design.ayriaPopExitTransition
import com.example.ui.screens.AppPinSettingsScreen
import com.example.ui.screens.V9AboutScreen
import com.example.ui.screens.V9AcademyScreen
import com.example.ui.screens.V9ChecklistScreen
import com.example.ui.screens.V9GeminiChatScreen
import com.example.ui.screens.V9GlossaryScreen
import com.example.ui.screens.V9HomeScreen
import com.example.ui.screens.V9LibraryScreen
import com.example.ui.screens.V9LinkScannerScreen
import com.example.ui.screens.V9PinLockScreen
import com.example.ui.screens.V9ResourcesScreen
import com.example.ui.screens.V9SecureVaultScreen
import com.example.ui.screens.V9SecurityPostureScreen
import com.example.ui.screens.V9SettingsScreen
import com.example.ui.screens.V9StartupScreen
import com.example.habit.system.HabitNotifications
import com.example.habit.ui.HabitScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.GeminiChatViewModel
import com.example.worker.NotificationWorker
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class MainActivity : FragmentActivity() {

    private var hasCompletedStartupGate = false
    private var isAuthInProgress       = false
    private var hasRequestedStartupAuthentication = false
    private var hasRequestedPermissions = false
    private var hasScheduledBackgroundWork = false
    private var showingHtmlStartup = true
    private val pendingSharedText = mutableStateOf<String?>(null)
    private val pendingHabitOpen = mutableStateOf(false)
    private val pendingHabitEveningCheck = mutableStateOf(false)

    companion object {
        @Volatile
        private var workManagerInitialized = false
        private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

        private fun extractSharedText(intent: Intent?): String? {
            if (intent?.action != Intent.ACTION_SEND) return null
            if (intent.type?.startsWith("text/") != true) return null
            return intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun extractHabitExtras(intent: Intent?) {
        if (intent?.getBooleanExtra(HabitNotifications.EXTRA_OPEN_HABIT_TAB, false) == true) {
            pendingHabitOpen.value = true
            pendingHabitEveningCheck.value = intent.getBooleanExtra(
                HabitNotifications.EXTRA_OPEN_EVENING_CHECK,
                false
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedText(intent)?.let { shared ->
            pendingSharedText.value = shared
        }
        extractHabitExtras(intent)
    }

    /** Keep both status and navigation bars visible with edge-to-edge transparency. */
    private fun applySystemBarAppearance() {
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBarAppearance()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.post { applySystemBarAppearance() }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.POST_NOTIFICATIONS] ?: false
        android.util.Log.i("A.SYRIA.Startup", "Optional notification permission result: granted=$granted")
    }

    private fun scheduleBackgroundWorkSafely() {
        if (hasScheduledBackgroundWork) return
        hasScheduledBackgroundWork = true

        lifecycleScope.launch {
            try {
                // WorkManager auto-initialization is disabled in the manifest.
                // Initialize it here, only after the user reaches the dashboard.
                synchronized(MainActivity::class.java) {
                    if (!workManagerInitialized) {
                        if (!WorkManager.isInitialized()) {
                            WorkManager.initialize(
                                applicationContext,
                                androidx.work.Configuration.Builder().build()
                            )
                        }
                        workManagerInitialized = true
                    }
                }

                val workRequest =
                    PeriodicWorkRequestBuilder<NotificationWorker>(15, TimeUnit.MINUTES).build()
                WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
                    "sovereign_pulse",
                    ExistingPeriodicWorkPolicy.UPDATE,
                    workRequest
                )
                PrayerAlarmScheduler.scheduleUpcoming(applicationContext)
                android.util.Log.i("A.SYRIA.Startup", "Optional notification work scheduled")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                // Notifications are optional; WorkManager initialization must not close the app.
                android.util.Log.e(
                    "A.SYRIA.Startup",
                    "Optional WorkManager scheduling failed; continuing without background notifications",
                    error
                )
            }
        }
    }

    private fun requestEssentialPermissionsOnce() {
        if (hasRequestedPermissions) return
        hasRequestedPermissions = true
        requestEssentialPermissions()
    }

    private fun requestEssentialPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = getSharedPreferences("startup_permissions", MODE_PRIVATE)
        val alreadyPrompted = prefs.getBoolean("notification_permission_prompted", false)
        if (alreadyPrompted) {
            android.util.Log.i("A.SYRIA.Startup", "Optional notification permission already handled previously; skipping launch prompt")
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return

        // Post after the basic dashboard UI is attached so permission UI never blocks app entry.
        window.decorView.post {
            if (isFinishing || isDestroyed) return@post
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@post
            prefs.edit().putBoolean("notification_permission_prompted", true).apply()
            try {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            } catch (error: Exception) {
                android.util.Log.e(
                    "A.SYRIA.Startup",
                    "Optional notification permission prompt could not launch; continuing without notifications",
                    error
                )
            }
        }
    }

    /**
     * Device authentication is used only after the user explicitly selects
     * "Forgot app PIN". It never gates an ordinary app launch.
     */
    private fun authenticateForPinRecovery(
        isArabic: Boolean,
        onAuthenticated: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (isAuthInProgress || isFinishing || isDestroyed) return

        val keyguard = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        val hasSecureDeviceCredential = runCatching { keyguard?.isDeviceSecure == true }.getOrDefault(false)
        if (!hasSecureDeviceCredential) {
            onFailure(
                if (isArabic) "لا يوجد قفل شاشة آمن على الهاتف. أضف PIN أو نمطاً أو كلمة مرور إلى الهاتف ثم أعد الاسترداد."
                else "No secure phone screen lock is configured. Set a phone PIN, pattern, or password before recovering the app PIN."
            )
            return
        }

        val biometricManager = BiometricManager.from(this)
        val hasStrongBiometric = runCatching {
            biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)

        val title = if (isArabic) "استرداد قفل A.SYRIA" else "Recover A.SYRIA app lock"
        val subtitle = if (isArabic) "أكد هويتك باستخدام وسيلة حماية الهاتف" else "Verify with your phone's secure authentication"
        val allowedAuthenticators = BiometricManager.Authenticators.DEVICE_CREDENTIAL or
            if (hasStrongBiometric) BiometricManager.Authenticators.BIOMETRIC_STRONG else 0

        try {
            val prompt = BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        isAuthInProgress = false
                        onFailure(
                            if (isArabic) "لم تكتمل المصادقة. أعد المحاولة أو استخدم رمز الهاتف."
                            else "Authentication did not complete. Retry or use your phone credential."
                        )
                    }

                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        isAuthInProgress = false
                        onAuthenticated()
                    }

                    override fun onAuthenticationFailed() {
                        android.util.Log.w("A.SYRIA.Auth", "Recovery biometric sample was not recognized")
                    }
                }
            )

            val infoBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(allowedAuthenticators)

            isAuthInProgress = true
            prompt.authenticate(infoBuilder.build())
        } catch (error: Exception) {
            isAuthInProgress = false
            android.util.Log.e("A.SYRIA.Auth", "Could not launch device authentication for app PIN recovery", error)
            onFailure(
                if (isArabic) "تعذّر تشغيل مصادقة الهاتف. أعد المحاولة."
                else "Phone authentication could not start. Please retry."
            )
        }
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applySystemBarAppearance()
        extractSharedText(intent)?.let { shared ->
            pendingSharedText.value = shared
        }
        extractHabitExtras(intent)

        android.util.Log.i("A.SYRIA.Startup", "MainActivity.onCreate started on API ${Build.VERSION.SDK_INT}")

        setContent {
            val vm: DashboardViewModel = viewModel()
            LaunchedEffect(Unit) {
                android.util.Log.i("A.SYRIA.Startup", "Compose root attached; waiting for initial preferences")
            }

            val uiConfig             by vm.uiConfig.collectAsState()
            val isAr                 by vm.isArabic.collectAsState()
            val onboardingCompleted  by vm.onboardingCompleted.collectAsState()
            val isDataLoaded         by vm.isDataLoaded.collectAsState()
            val appPinSettingsLoaded by vm.isAppPinSettingsLoaded.collectAsState()
            val appPinEnabled        by vm.isAppPinEnabled.collectAsState()
            val appPinUnlocked       by vm.isAppPinUnlocked.collectAsState()
            val appPinFailedAttempts by vm.appPinFailedAttempts.collectAsState()
            val appPinLockoutUntil   by vm.appPinLockoutUntilMillis.collectAsState()
            var appPinRecoveryMode by remember { mutableStateOf(false) }
            var keepPinOverlayForFlood by remember { mutableStateOf(false) }
            var startupGateUnlocked by remember { mutableStateOf(false) }
            var startupGateMessage by remember { mutableStateOf<String?>(null) }
            var sharedUrlForScanner by remember { mutableStateOf<String?>(null) }
            var sharedTextForChat by remember { mutableStateOf<String?>(null) }

            MyApplicationTheme(darkTheme = true, dynamicColor = false, uiConfig = uiConfig) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val navController = rememberNavController()

                    fun triggerBiometricAuth(
                        title: String,
                        subtitle: String,
                        onSuccess: () -> Unit,
                        closeOnCancel: Boolean = false,
                        onNoDeviceLock: (() -> Unit)? = null
                    ) {
                        if (isAuthInProgress || isFinishing || isDestroyed) return

                        val biometricAuthenticator = BiometricManager.Authenticators.BIOMETRIC_STRONG
                        val deviceCredentialAuthenticator = BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        val biometricManager = BiometricManager.from(this@MainActivity)
                        val keyguardManager = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
                        val hasSecureDeviceCredential = runCatching { keyguardManager?.isDeviceSecure == true }.getOrDefault(false)

                        val hasStrongBiometric = try {
                            biometricManager.canAuthenticate(biometricAuthenticator) == BiometricManager.BIOMETRIC_SUCCESS
                        } catch (error: RuntimeException) {
                            android.util.Log.e("A.SYRIA.Auth", "Biometric availability check failed", error)
                            false
                        }

                        val allowedAuthenticators = when {
                            hasSecureDeviceCredential && hasStrongBiometric ->
                                biometricAuthenticator or deviceCredentialAuthenticator
                            hasSecureDeviceCredential ->
                                deviceCredentialAuthenticator
                            hasStrongBiometric ->
                                biometricAuthenticator
                            else -> 0
                        }

                        if (allowedAuthenticators == 0) {
                            if (onNoDeviceLock != null) {
                                onNoDeviceLock()
                                return
                            }
                            val message = if (isAr) {
                                "هذا الجهاز لا يحتوي على بصمة مسجلة أو قفل شاشة آمن. تم إيقاف قفل التطبيق عند الفتح حتى تتمكن من استخدام A.SYRIA."
                            } else {
                                "This device has no enrolled biometric or secure screen lock. App launch lock has been disabled so you can use A.SYRIA."
                            }
                            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()

                            if (closeOnCancel) {
                                hasCompletedStartupGate = true
                                startupGateUnlocked = true
                                vm.setLockAppOnLaunch(false)
                                requestEssentialPermissionsOnce()
                            }
                            return
                        }

                        fun launchPrompt(authenticators: Int) {
                            val prompt = BiometricPrompt(
                                this@MainActivity,
                                ContextCompat.getMainExecutor(this@MainActivity),
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationError(code: Int, msg: CharSequence) {
                                        isAuthInProgress = false
                                        android.util.Log.w(
                                            "A.SYRIA.Auth",
                                            "Authentication ended with code=$code: $msg"
                                        )
                                        if (closeOnCancel) {
                                            startupGateMessage = if (code == BiometricPrompt.ERROR_USER_CANCELED) {
                                                if (isAr) "ألغيت المصادقة. التطبيق ما زال مقفلًا؛ أعد المحاولة أو اختر المتابعة دون قفل."
                                                else "Authentication was cancelled. The app remains locked; retry or continue without the app lock."
                                            } else {
                                                msg.toString().ifBlank {
                                                    if (isAr) "لم تكتمل المصادقة. أعد المحاولة." else "Authentication did not complete. Please retry."
                                                }
                                            }
                                        } else if (
                                            onNoDeviceLock != null && (
                                                code == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL ||
                                                code == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                                                code == BiometricPrompt.ERROR_HW_NOT_PRESENT ||
                                                code == BiometricPrompt.ERROR_HW_UNAVAILABLE
                                            )
                                        ) {
                                            onNoDeviceLock()
                                        }
                                    }

                                    override fun onAuthenticationFailed() {
                                        android.util.Log.w("A.SYRIA.Auth", "Biometric sample was not recognized")
                                    }

                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        isAuthInProgress = false
                                        if (closeOnCancel) {
                                            hasCompletedStartupGate = true
                                            startupGateUnlocked = true
                                            startupGateMessage = null
                                            requestEssentialPermissionsOnce()
                                        }
                                        onSuccess()
                                    }
                                }
                            )

                            val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                                .setTitle(title)
                                .setSubtitle(subtitle)
                                .setAllowedAuthenticators(authenticators)

                            prompt.authenticate(promptInfoBuilder.build())
                        }

                        isAuthInProgress = true
                        try {
                            launchPrompt(allowedAuthenticators)
                        } catch (error: Exception) {
                            isAuthInProgress = false
                            android.util.Log.e(
                                "A.SYRIA.Auth",
                                "Failed to build or launch authentication prompt",
                                error
                            )

                            if (
                                hasSecureDeviceCredential &&
                                allowedAuthenticators != deviceCredentialAuthenticator
                            ) {
                                isAuthInProgress = true
                                try {
                                    launchPrompt(deviceCredentialAuthenticator)
                                    return
                                } catch (fallbackError: Exception) {
                                    isAuthInProgress = false
                                    android.util.Log.e("A.SYRIA.Auth", "Device credential fallback failed", fallbackError)
                                }
                            }

                            startupGateMessage = if (isAr) {
                                "تعذّر فتح نافذة المصادقة. أعد المحاولة أو اختر المتابعة دون قفل."
                            } else {
                                "The authentication prompt could not be opened. Retry or continue without the app lock."
                            }
                            Toast.makeText(
                                this@MainActivity,
                                startupGateMessage ?: if (isAr) "تعذّر فتح نافذة المصادقة." else "Unable to open the authentication prompt.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    var isExternalVaultPickerActive by remember { mutableStateOf(false) }
                    DisposableEffect(appPinEnabled) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_STOP && !isAuthInProgress && !isExternalVaultPickerActive) {
                                vm.lockAppSession()
                            }
                        }
                        lifecycle.addObserver(observer)
                        onDispose { lifecycle.removeObserver(observer) }
                    }

                    val isPinOverlayVisible = isDataLoaded &&
                        appPinSettingsLoaded &&
                        appPinEnabled &&
                        (!appPinUnlocked || keepPinOverlayForFlood)

                    val currentBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = currentBackStackEntry?.destination?.route
                    LaunchedEffect(currentRoute, isPinOverlayVisible) {
                        val isHtmlStartup = isPinOverlayVisible ||
                            currentRoute == null ||
                            currentRoute == "splash" ||
                            currentRoute == "onboarding" ||
                            currentRoute == "dashboard" ||
                            currentRoute == "about" ||
                            currentRoute == "glossary" ||
                            currentRoute == "checklist" ||
                            currentRoute == "posture" ||
                            currentRoute == "link_scanner" ||
                            currentRoute == "app_lock" ||
                            currentRoute == "habit"
                        if (showingHtmlStartup != isHtmlStartup) {
                            showingHtmlStartup = isHtmlStartup
                            applySystemBarAppearance()
                        }
                    }

                    val activeThemeKeyForSync = if (uiConfig.autoVisualTheme) {
                        uiConfig.resolvedVisualTheme()
                    } else {
                        uiConfig.visualTheme
                    }
                    LaunchedEffect(activeThemeKeyForSync) {
                        com.example.ui.brand.AyriaColors.selectTheme(activeThemeKeyForSync)
                        com.example.ui.screens.V9ThemePrefs.setThemeKey(this@MainActivity, activeThemeKeyForSync)
                    }
                    val v9ThemeController: (String) -> Unit = { nextKey ->
                        com.example.ui.screens.V9ThemePrefs.setThemeKey(this@MainActivity, nextKey)
                        com.example.ui.brand.AyriaColors.selectTheme(nextKey)
                        vm.setAutomaticVisualTheme(false)
                        vm.setVisualTheme(nextKey)
                    }
                    CompositionLocalProvider(
                        LocalAdaptiveConfig provides uiConfig,
                        com.example.ui.v9.LocalV9ThemeController provides v9ThemeController
                    ) {
                        ProvideWindowAdaptiveLayout {
                        Box(modifier = Modifier.fillMaxSize()) {
                        val routeLayoutDirection = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                        NavHost(
                            navController = navController,
                            startDestination = "splash",
                            enterTransition = { ayriaForwardEnterTransition(routeLayoutDirection) },
                            exitTransition = { ayriaForwardExitTransition(routeLayoutDirection) },
                            popEnterTransition = { ayriaPopEnterTransition(routeLayoutDirection) },
                            popExitTransition = { ayriaPopExitTransition(routeLayoutDirection) }
                        ) {
                            composable("splash") {
                                V9StartupScreen(
                                    startOnIntro = false,
                                    isDataLoaded = isDataLoaded,
                                    onboardingCompleted = onboardingCompleted,
                                    isArabic = isAr,
                                    onOnboardingCompleted = { vm.completeOnboarding() },
                                    onEnterDashboard = {
                                        android.util.Log.i("A.SYRIA.Startup", "V9 startup completed; navigating to dashboard")
                                        navController.navigate("dashboard") {
                                            popUpTo("splash") { inclusive = true }
                                        }
                                    }
                                )
                            }
                            composable("onboarding") {
                                V9StartupScreen(
                                    startOnIntro = true,
                                    isDataLoaded = isDataLoaded,
                                    onboardingCompleted = false,
                                    isArabic = isAr,
                                    onOnboardingCompleted = { vm.completeOnboarding() },
                                    onEnterDashboard = {
                                        navController.navigate("dashboard") {
                                            popUpTo("onboarding") { inclusive = true }
                                        }
                                    }
                                )
                            }
                            composable("dashboard") {
                                val isArLocal by vm.isArabic.collectAsState()
                                var activeTab by rememberSaveable { mutableStateOf("home") }
                                val currentEntry by navController.currentBackStackEntryAsState()
                                val isDashboardRoute = currentEntry?.destination?.route == "dashboard"
                                BackHandler(enabled = isDashboardRoute && activeTab != "home") {
                                    activeTab = "home"
                                    vm.setSettingsOpen(false)
                                }

                                DisposableEffect(vm, appPinEnabled, appPinUnlocked) {
                                    fun startDashboardServices() {
                                        if (appPinEnabled && !appPinUnlocked) return
                                        runCatching {
                                            vm.startTelemetry()
                                            vm.startSensors()
                                        }.onFailure { error ->
                                            android.util.Log.e("A.SYRIA.Startup", "Dashboard telemetry could not start", error)
                                        }
                                    }

                                    val observer = LifecycleEventObserver { _, event ->
                                        when (event) {
                                            Lifecycle.Event.ON_RESUME -> startDashboardServices()
                                            Lifecycle.Event.ON_PAUSE -> vm.stopSensors()
                                            Lifecycle.Event.ON_STOP -> {
                                                vm.stopSensors()
                                                vm.stopTelemetry()
                                            }
                                            else -> Unit
                                        }
                                    }
                                    lifecycle.addObserver(observer)

                                    // ON_RESUME may have happened before this observer was attached
                                    // during an in-app navigation. Start explicitly for that case.
                                    startDashboardServices()

                                    onDispose {
                                        lifecycle.removeObserver(observer)
                                        vm.stopSensors()
                                        vm.stopTelemetry()
                                    }
                                }

                                LaunchedEffect(appPinEnabled, appPinUnlocked) {
                                    if (!appPinEnabled || appPinUnlocked) {
                                        requestEssentialPermissionsOnce()
                                        scheduleBackgroundWorkSafely()
                                    } else {
                                        vm.stopSensors()
                                        vm.stopTelemetry()
                                    }
                                }
                                val isAcademyOpen   by vm.isAcademyOpen.collectAsState()
                                val isResourcesOpen by vm.isResourcesOpen.collectAsState()
                                val isSettingsOpen  by vm.isSettingsOpen.collectAsState()
                                val isVaultViewOpen by vm.isVaultViewOpen.collectAsState()

                                LaunchedEffect(isAcademyOpen)   { if (isAcademyOpen)   { activeTab = "academy";   vm.setAcademyOpen(false) } }
                                LaunchedEffect(isResourcesOpen) { if (isResourcesOpen) { activeTab = "resources"; vm.setResourcesOpen(false) } }
                                LaunchedEffect(isSettingsOpen)  { if (isSettingsOpen && activeTab != "settings") { activeTab = "settings" } }

                                LaunchedEffect(activeTab, isVaultViewOpen, isPinOverlayVisible) {
                                    // All V9 native Compose screens handle edge-to-edge system bar insets properly.
                                    if (!showingHtmlStartup) {
                                        showingHtmlStartup = true
                                        applySystemBarAppearance()
                                    }
                                }

                                BackHandler(enabled = isVaultViewOpen) {
                                    vm.setVaultViewOpen(false)
                                }

                                if (!appPinEnabled || appPinUnlocked) {
                                    val openHabitFromNotif = pendingHabitOpen.value
                                    LaunchedEffect(openHabitFromNotif) {
                                        if (openHabitFromNotif) {
                                            pendingHabitOpen.value = false
                                            vm.setVaultViewOpen(false)
                                            navController.navigate("habit") { launchSingleTop = true }
                                        }
                                    }
                                    val incomingShared = pendingSharedText.value
                                    LaunchedEffect(incomingShared) {
                                        if (!incomingShared.isNullOrBlank()) {
                                            val matchedUrl = URL_REGEX.find(incomingShared)?.value
                                            pendingSharedText.value = null
                                            if (matchedUrl != null) {
                                                sharedUrlForScanner = matchedUrl
                                                vm.setVaultViewOpen(false)
                                                navController.navigate("link_scanner") { launchSingleTop = true }
                                            } else {
                                                sharedTextForChat = incomingShared
                                                vm.setVaultViewOpen(false)
                                                vm.setSettingsOpen(false)
                                                activeTab = "chat"
                                            }
                                        }
                                    }

                                    val prayerVm: com.example.ui.viewmodel.PrayerViewModel = viewModel()
                                    LaunchedEffect(uiConfig.is12HourFormat) {
                                        prayerVm.setUse12HourFormat(uiConfig.is12HourFormat)
                                    }
                                    val isHomeScreenActive = isDashboardRoute &&
                                        activeTab == "home" &&
                                        !isVaultViewOpen &&
                                        !isPinOverlayVisible

                                    Box(Modifier.fillMaxSize()) {
                                        V9HomeScreen(
                                            viewModel = vm,
                                            prayerViewModel = prayerVm,
                                            onOpenTab = { tab ->
                                                activeTab = tab
                                                vm.setSettingsOpen(tab == "settings")
                                            },
                                            onOpenRoute = { route ->
                                                navController.navigate(route) { launchSingleTop = true }
                                            },
                                            onOpenVault = {
                                                if (vm.isVaultAuthenticated.value) {
                                                    vm.setVaultViewOpen(true)
                                                } else {
                                                    triggerBiometricAuth(
                                                        title = if (isArLocal) "فتح خزنة الملفات" else "Unlock Secure Vault",
                                                        subtitle = if (isArLocal) "أكد هويتك للوصول إلى ملفاتك المشفرة" else "Verify identity to access encrypted files",
                                                        onSuccess = {
                                                            vm.setVaultAuthenticated(true)
                                                            vm.setVaultViewOpen(true)
                                                        },
                                                        onNoDeviceLock = {
                                                            vm.setVaultAuthenticated(true)
                                                            vm.setVaultViewOpen(true)
                                                            val note = if (isArLocal) {
                                                                if (vm.isAppPinEnabled.value) {
                                                                    "تم فتح الخزينة (محمية برمز قفل التطبيق)."
                                                                } else {
                                                                    "تم فتح الخزينة بدون قفل هاتف. يُنصح بتفعيل رمز قفل التطبيق أو قفل الشاشة."
                                                                }
                                                            } else {
                                                                if (vm.isAppPinEnabled.value) {
                                                                    "Vault opened (protected by your app PIN)."
                                                                } else {
                                                                    "Vault opened without a device screen lock. Consider enabling App PIN or a screen lock."
                                                                }
                                                            }
                                                            Toast.makeText(this@MainActivity, note, Toast.LENGTH_LONG).show()
                                                        }
                                                    )
                                                }
                                            },
                                            onLockApp = {
                                                vm.lockAppSession()
                                            },
                                            isScreenActive = isHomeScreenActive
                                        )

                                        if (activeTab == "home" && isVaultViewOpen) {
                                            V9SecureVaultScreen(
                                                viewModel = vm,
                                                isArabic = isArLocal,
                                                onClose = {
                                                    isExternalVaultPickerActive = false
                                                    vm.setVaultViewOpen(false)
                                                },
                                                onExternalPickerActiveChange = { active -> isExternalVaultPickerActive = active }
                                            )
                                        } else if (activeTab != "home") {
                                            when (activeTab) {
                                                "academy" -> V9AcademyScreen(
                                                    viewModel = vm,
                                                    onBack = { activeTab = "home"; vm.setSettingsOpen(false) },
                                                    onNavigateToGlossary = { navController.navigate("glossary") { launchSingleTop = true } },
                                                    onNavigateToChecklist = { navController.navigate("checklist") { launchSingleTop = true } }
                                                )
                                                "resources" -> V9ResourcesScreen(
                                                    viewModel = vm,
                                                    onClose = { activeTab = "home"; vm.setSettingsOpen(false) }
                                                )
                                                "library" -> V9LibraryScreen(
                                                    viewModel = vm,
                                                    prayerViewModel = prayerVm,
                                                    onBack = {
                                                        activeTab = "home"
                                                        vm.setSettingsOpen(false)
                                                    }
                                                )
                                                "chat" -> {
                                                    val chatVm: GeminiChatViewModel = viewModel()
                                                    val currentApiKey by vm.customApiKey.collectAsState()
                                                    V9GeminiChatScreen(
                                                        viewModel = chatVm,
                                                        uiConfig = uiConfig,
                                                        isArabic = isArLocal,
                                                        onBack = { activeTab = "home"; vm.setSettingsOpen(false) },
                                                        hasApiKey = currentApiKey.isNotBlank(),
                                                        initialDraft = sharedTextForChat,
                                                        onConsumeInitialDraft = { sharedTextForChat = null },
                                                        onOpenSettings = {
                                                            activeTab = "settings"
                                                            vm.setSettingsOpen(true)
                                                        },
                                                        onSaveToVault = { noteTitle, noteText ->
                                                            fun persistNote() {
                                                                vm.setVaultAuthenticated(true)
                                                                lifecycleScope.launch {
                                                                    runCatching {
                                                                        vm.saveVaultText(noteTitle, noteText)
                                                                    }.onSuccess {
                                                                        val msg = if (isArLocal) {
                                                                            "تم حفظ الرد مشفّراً في الخزينة."
                                                                        } else {
                                                                            "Reply encrypted & saved to Vault."
                                                                        }
                                                                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                                                                    }.onFailure {
                                                                        val msg = if (isArLocal) {
                                                                            "تعذّر حفظ الرد في الخزينة."
                                                                        } else {
                                                                            "Could not save reply to Vault."
                                                                        }
                                                                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                                                                    }
                                                                }
                                                            }
                                                            if (vm.isVaultAuthenticated.value) {
                                                                persistNote()
                                                            } else {
                                                                triggerBiometricAuth(
                                                                    title = if (isArLocal) "حفظ في الخزينة" else "Save to Vault",
                                                                    subtitle = if (isArLocal) "أكد هويتك لتشفير وحفظ هذه الملاحظة" else "Verify identity to encrypt and save this note",
                                                                    onSuccess = ::persistNote,
                                                                    onNoDeviceLock = ::persistNote
                                                                )
                                                            }
                                                        }
                                                    )
                                                }
                                                "settings" -> V9SettingsScreen(
                                                    viewModel = vm,
                                                    onClose = { activeTab = "home"; vm.setSettingsOpen(false) },
                                                    onOpenAbout = { navController.navigate("about") { launchSingleTop = true } },
                                                    onOpenAppLock = { navController.navigate("app_lock") { launchSingleTop = true } }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            composable("link_scanner") {
                                V9LinkScannerScreen(
                                    viewModel = vm,
                                    onBack = { navController.popBackStack() },
                                    initialUrl = sharedUrlForScanner,
                                    onConsumeInitialUrl = { sharedUrlForScanner = null }
                                )
                            }
                            composable("about") {
                                V9AboutScreen(
                                    isArabic = isAr,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable("glossary") {
                                V9GlossaryScreen(
                                    viewModel = vm,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable("checklist") {
                                V9ChecklistScreen(
                                    viewModel = vm,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable("posture") {
                                V9SecurityPostureScreen(
                                    viewModel = vm,
                                    onBack = { navController.popBackStack() },
                                    onOpenAppLock = {
                                        navController.navigate("app_lock") { launchSingleTop = true }
                                    },
                                    onOpenSettings = {
                                        vm.setSettingsOpen(true)
                                        navController.popBackStack()
                                    },
                                    onOpenChecklist = {
                                        navController.navigate("checklist") { launchSingleTop = true }
                                    }
                                )
                            }
                            composable("app_lock") {
                                AppPinSettingsScreen(
                                    viewModel = vm,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable("habit") {
                                HabitScreen(
                                    isArabic = isAr,
                                    openEveningCheckIn = pendingHabitEveningCheck.value,
                                    onConsumeEveningCheckIn = { pendingHabitEveningCheck.value = false },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }


                        if (isPinOverlayVisible) {
                            V9PinLockScreen(
                                isArabic = isAr,
                                failedAttempts = appPinFailedAttempts,
                                lockoutUntilMillis = appPinLockoutUntil,
                                recoveryMode = appPinRecoveryMode,
                                onVerify = { pin, result ->
                                    vm.verifyAppPin(pin) { verified ->
                                        if (verified) keepPinOverlayForFlood = true
                                        result(verified)
                                    }
                                },
                                onForgotPin = {
                                    authenticateForPinRecovery(
                                        isArabic = isAr,
                                        onAuthenticated = { appPinRecoveryMode = true },
                                        onFailure = { message ->
                                            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                },
                                onResetPin = { pin, result ->
                                    vm.enableAppPin(pin) { saved ->
                                        if (saved) keepPinOverlayForFlood = true
                                        result(saved)
                                    }
                                },
                                onUnlockAnimationStarted = {
                                    keepPinOverlayForFlood = true
                                },
                                onUnlockAnimationComplete = {
                                    if (appPinUnlocked) {
                                        appPinRecoveryMode = false
                                        keepPinOverlayForFlood = false
                                    }
                                }
                            )
                        }
                        }
                        }
                        }
                    }
                }
            }
        }
    }

