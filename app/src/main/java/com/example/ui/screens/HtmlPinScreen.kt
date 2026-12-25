package com.example.ui.screens

import android.annotation.SuppressLint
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest

private const val PIN_LENGTH = 6
private const val PIN_LOCKOUT_DURATION_MS = 30_000f
private const val UNLOCK_FLOOD_FALLBACK_MS = 1_400L
private const val PIN_JS_BRIDGE_NAME = "AsyriaBridge"
private const val PIN_BACKGROUND_COLOR = 0xFF070D2B.toInt()

enum class HtmlPinMode {
    LOCK,
    RECOVERY_CREATE,
    RECOVERY_CONFIRM,
    VERIFY_CURRENT_CHANGE,
    VERIFY_CURRENT_DISABLE,
    SETUP_CREATE,
    SETUP_CONFIRM
}

internal fun sanitizePinKey(raw: String): String? = when (raw) {
    "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "del", "touch" -> raw
    else -> null
}

internal fun computeCooldownSeconds(lockoutUntilMillis: Long, nowMillis: Long): Int {
    val remaining = (lockoutUntilMillis - nowMillis).coerceAtLeast(0L)
    return if (remaining <= 0L) 0 else ((remaining + 999L) / 1000L).toInt()
}

internal fun buildPinTitle(mode: HtmlPinMode, isArabic: Boolean): String = when (mode) {
    HtmlPinMode.LOCK -> if (isArabic) "أدخل رمز القفل" else "Enter App PIN"
    HtmlPinMode.VERIFY_CURRENT_CHANGE,
    HtmlPinMode.VERIFY_CURRENT_DISABLE -> if (isArabic) "أدخل الرمز الحالي" else "Enter Current PIN"
    HtmlPinMode.RECOVERY_CREATE,
    HtmlPinMode.SETUP_CREATE -> if (isArabic) "أنشئ رمزاً جديداً" else "Create New PIN"
    HtmlPinMode.RECOVERY_CONFIRM,
    HtmlPinMode.SETUP_CONFIRM -> if (isArabic) "أكد الرمز الجديد" else "Confirm New PIN"
}

internal fun buildPinSubtitle(
    mode: HtmlPinMode,
    isArabic: Boolean,
    digitCount: Int,
    failedAttempts: Int,
    cooldownSeconds: Int,
    transientMessage: String?,
    isBusy: Boolean
): String {
    if (cooldownSeconds > 0 && mode == HtmlPinMode.LOCK) {
        return if (isArabic) "تم إيقاف المحاولات · انتظر $cooldownSeconds ثانية"
        else "Paused · retry in $cooldownSeconds seconds"
    }
    if (isBusy) {
        return if (isArabic) "جارٍ التحقق..." else "Verifying..."
    }
    if (!transientMessage.isNullOrBlank()) {
        return transientMessage
    }
    if (digitCount > 0) {
        return if (isArabic) "$digitCount من $PIN_LENGTH" else "$digitCount of $PIN_LENGTH"
    }
    return when (mode) {
        HtmlPinMode.LOCK -> when {
            failedAttempts >= 5 -> if (isArabic) "اضغط البصمة لاسترداد الرمز" else "Tap fingerprint to recover PIN"
            failedAttempts in 1..4 -> if (isArabic) "رمز غير صحيح · تبقّت ${5 - failedAttempts} محاولات" else "Incorrect PIN · ${5 - failedAttempts} attempts left"
            else -> if (isArabic) "أدخل الرمز المكوّن من 6 أرقام" else "Enter your 6-digit PIN"
        }
        HtmlPinMode.VERIFY_CURRENT_CHANGE,
        HtmlPinMode.VERIFY_CURRENT_DISABLE -> if (isArabic) "للتحقق قبل تعديل القفل" else "Required before changing lock"
        HtmlPinMode.RECOVERY_CREATE,
        HtmlPinMode.SETUP_CREATE -> if (isArabic) "اختر 6 أرقام خاصة بالتطبيق" else "Choose 6 digits for this app"
        HtmlPinMode.RECOVERY_CONFIRM,
        HtmlPinMode.SETUP_CONFIRM -> if (isArabic) "أعد إدخال الأرقام الستة للتأكيد" else "Re-enter the same 6 digits"
    }
}

private fun blockedPinResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)

private class PinJsBridge(
    private val onReady: () -> Unit,
    private val onKey: (String) -> Unit,
    private val onFloodDone: () -> Unit
) {
    @JavascriptInterface
    fun onPinScreenReady() = onReady()

    @JavascriptInterface
    fun onPinKey(key: String) = onKey(key)

    @JavascriptInterface
    fun onUnlockAnimationDone() = onFloodDone()
}

/**
 * Replaces `AppPinLockScreen` using the exact `#pin` screen from `assets/ui/index.html`.
 * Verification stays strictly inside Kotlin via `onVerify` (`vm.verifyAppPin`).
 * Digits are never buffered in JavaScript, DOM, or logs, and the water flood unlock
 * animation runs only after `onVerify` returns `true`.
 */
@Composable
fun HtmlPinLockScreen(
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    recoveryMode: Boolean,
    onVerify: (String, (Boolean) -> Unit) -> Unit,
    onForgotPin: () -> Unit,
    onResetPin: (String, (Boolean) -> Unit) -> Unit,
    onUnlockAnimationStarted: () -> Unit,
    onUnlockAnimationComplete: () -> Unit
) {
    // Cannot bypass the app lock screen using the system Back button.
    BackHandler(enabled = true) {}

    val initialMode = if (recoveryMode) HtmlPinMode.RECOVERY_CREATE else HtmlPinMode.LOCK
    HtmlPinWebViewHost(
        modeKey = recoveryMode,
        initialMode = initialMode,
        isArabic = isArabic,
        failedAttempts = failedAttempts,
        lockoutUntilMillis = lockoutUntilMillis,
        isLockOverlay = true,
        onVerifyCurrent = onVerify,
        onSaveNewPin = onResetPin,
        onBiometricTap = {
            if (failedAttempts >= 5) {
                onForgotPin()
                null
            } else {
                if (isArabic) "استرداد البصمة متاح بعد 5 محاولات خاطئة"
                else "Biometric recovery is available after 5 failed attempts"
            }
        },
        onCancel = null,
        onSuccessBeforeFlood = onUnlockAnimationStarted,
        onSuccessAfterFlood = onUnlockAnimationComplete
    )
}

/**
 * Replaces the PIN entry screens in `AppPinSettingsScreen` (`verify_change`,
 * `verify_disable`, `create`, `confirm`) using the exact `#pin` elements from
 * `assets/ui/index.html`.
 */
@Composable
fun HtmlPinEntryScreen(
    initialMode: HtmlPinMode,
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    onVerifyCurrent: (String, (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, (Boolean) -> Unit) -> Unit,
    onDisablePin: ((Boolean) -> Unit) -> Unit,
    onCancel: () -> Unit,
    onCompleted: () -> Unit
) {
    BackHandler(enabled = true) { onCancel() }

    HtmlPinWebViewHost(
        modeKey = initialMode,
        initialMode = initialMode,
        isArabic = isArabic,
        failedAttempts = failedAttempts,
        lockoutUntilMillis = lockoutUntilMillis,
        isLockOverlay = false,
        onVerifyCurrent = onVerifyCurrent,
        onSaveNewPin = onSaveNewPin,
        onDisablePin = onDisablePin,
        onBiometricTap = {
            if (isArabic) "أدخل الرمز المكوّن من 6 أرقام"
            else "Enter your 6-digit PIN"
        },
        onCancel = onCancel,
        onSuccessBeforeFlood = {},
        onSuccessAfterFlood = onCompleted
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HtmlPinWebViewHost(
    modeKey: Any,
    initialMode: HtmlPinMode,
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    isLockOverlay: Boolean,
    onVerifyCurrent: (String, (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, (Boolean) -> Unit) -> Unit,
    onDisablePin: (((Boolean) -> Unit) -> Unit)? = null,
    onBiometricTap: () -> String?,
    onCancel: (() -> Unit)?,
    onSuccessBeforeFlood: () -> Unit,
    onSuccessAfterFlood: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val pinBuffer = remember { CharArray(PIN_LENGTH) }
    val firstEntryBuffer = remember { CharArray(PIN_LENGTH) }
    var digitCount by remember { mutableIntStateOf(0) }
    var currentMode by remember(modeKey) { mutableStateOf(initialMode) }
    var transientMessage by remember(modeKey) { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var unlockAnimating by remember { mutableStateOf(false) }
    var completionDelivered by remember { mutableStateOf(false) }
    var pageLoaded by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun clearEntryBuffer() {
        pinBuffer.fill('\u0000')
        digitCount = 0
    }

    fun clearFirstEntryBuffer() {
        firstEntryBuffer.fill('\u0000')
    }

    LaunchedEffect(modeKey) {
        clearEntryBuffer()
        clearFirstEntryBuffer()
        isBusy = false
        transientMessage = null
    }

    LaunchedEffect(lockoutUntilMillis) {
        while (lockoutUntilMillis > System.currentTimeMillis()) {
            nowMillis = System.currentTimeMillis()
            delay(200)
        }
        nowMillis = System.currentTimeMillis()
    }

    val cooldownSeconds = if (currentMode == HtmlPinMode.LOCK) {
        computeCooldownSeconds(lockoutUntilMillis, nowMillis)
    } else {
        0
    }
    val cooldownPercent = if (cooldownSeconds > 0) {
        ((lockoutUntilMillis - nowMillis).coerceAtLeast(0L) / PIN_LOCKOUT_DURATION_MS * 100f)
            .coerceIn(0f, 100f)
    } else {
        null
    }

    val latestMode by rememberUpdatedState(currentMode)
    val latestArabic by rememberUpdatedState(isArabic)
    val latestFailed by rememberUpdatedState(failedAttempts)
    val latestLockoutUntil by rememberUpdatedState(lockoutUntilMillis)
    val latestCooldown by rememberUpdatedState(cooldownSeconds)
    val latestBusy by rememberUpdatedState(isBusy)
    val latestUnlockAnimating by rememberUpdatedState(unlockAnimating)
    val latestVerify by rememberUpdatedState(onVerifyCurrent)
    val latestSave by rememberUpdatedState(onSaveNewPin)
    val latestDisable by rememberUpdatedState(onDisablePin)
    val latestBiometric by rememberUpdatedState(onBiometricTap)
    val latestBeforeFlood by rememberUpdatedState(onSuccessBeforeFlood)
    val latestAfterFlood by rememberUpdatedState(onSuccessAfterFlood)

    fun deliverCompletionOnce() {
        if (!completionDelivered) {
            completionDelivered = true
            clearEntryBuffer()
            clearFirstEntryBuffer()
            latestAfterFlood()
        }
    }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .setDomain(PREVIEW_ASSET_HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    lateinit var pushPinUi: (WebView) -> Unit

    fun triggerFloodAndFinish(webView: WebView) {
        if (unlockAnimating) return
        unlockAnimating = true
        latestBeforeFlood()
        webView.evaluateJavascript("window.__triggerUnlockFlood && window.__triggerUnlockFlood();", null)
        scope.launch {
            delay(UNLOCK_FLOOD_FALLBACK_MS)
            deliverCompletionOnce()
        }
    }

    fun handleSixDigits(webView: WebView) {
        val candidate = String(pinBuffer, 0, PIN_LENGTH)
        clearEntryBuffer()
        when (val mode = latestMode) {
            HtmlPinMode.LOCK -> {
                isBusy = true
                transientMessage = null
                pushPinUi(webView)
                latestVerify(candidate) { valid ->
                    isBusy = false
                    if (valid) {
                        transientMessage = null
                        triggerFloodAndFinish(webView)
                    } else {
                        transientMessage = if (latestArabic) "رمز غير صحيح." else "Incorrect app PIN."
                        pushPinUi(webView)
                    }
                }
            }
            HtmlPinMode.VERIFY_CURRENT_CHANGE -> {
                isBusy = true
                transientMessage = null
                pushPinUi(webView)
                latestVerify(candidate) { valid ->
                    isBusy = false
                    if (valid) {
                        clearFirstEntryBuffer()
                        transientMessage = null
                        currentMode = HtmlPinMode.SETUP_CREATE
                    } else {
                        transientMessage = if (latestArabic) {
                            "الرمز غير صحيح أو مهلة الانتظار فعّالة."
                        } else {
                            "Incorrect PIN or cooldown is active."
                        }
                    }
                    pushPinUi(webView)
                }
            }
            HtmlPinMode.VERIFY_CURRENT_DISABLE -> {
                isBusy = true
                transientMessage = null
                pushPinUi(webView)
                latestVerify(candidate) { valid ->
                    if (!valid) {
                        isBusy = false
                        transientMessage = if (latestArabic) {
                            "الرمز غير صحيح أو مهلة الانتظار فعّالة."
                        } else {
                            "Incorrect PIN or cooldown is active."
                        }
                        pushPinUi(webView)
                        return@latestVerify
                    }
                    val disableFn = latestDisable
                    if (disableFn != null) {
                        disableFn { disabled ->
                            isBusy = false
                            if (disabled) {
                                deliverCompletionOnce()
                            } else {
                                transientMessage = if (latestArabic) {
                                    "تعذّر إيقاف القفل. حاول مجدداً."
                                } else {
                                    "Could not disable app lock. Retry."
                                }
                                pushPinUi(webView)
                            }
                        }
                    } else {
                        isBusy = false
                        deliverCompletionOnce()
                    }
                }
            }
            HtmlPinMode.RECOVERY_CREATE,
            HtmlPinMode.SETUP_CREATE -> {
                candidate.toCharArray().copyInto(firstEntryBuffer)
                transientMessage = null
                currentMode = if (mode == HtmlPinMode.RECOVERY_CREATE) {
                    HtmlPinMode.RECOVERY_CONFIRM
                } else {
                    HtmlPinMode.SETUP_CONFIRM
                }
                pushPinUi(webView)
            }
            HtmlPinMode.RECOVERY_CONFIRM,
            HtmlPinMode.SETUP_CONFIRM -> {
                val firstBytes = String(firstEntryBuffer, 0, PIN_LENGTH).toByteArray(Charsets.UTF_8)
                val secondBytes = candidate.toByteArray(Charsets.UTF_8)
                val matches = try {
                    MessageDigest.isEqual(firstBytes, secondBytes)
                } finally {
                    firstBytes.fill(0)
                    secondBytes.fill(0)
                }
                clearFirstEntryBuffer()
                if (!matches) {
                    transientMessage = if (latestArabic) {
                        "الرمزان غير متطابقين. ابدأ من جديد."
                    } else {
                        "PINs do not match. Start again."
                    }
                    currentMode = if (mode == HtmlPinMode.RECOVERY_CONFIRM) {
                        HtmlPinMode.RECOVERY_CREATE
                    } else {
                        HtmlPinMode.SETUP_CREATE
                    }
                    pushPinUi(webView)
                } else {
                    isBusy = true
                    transientMessage = null
                    pushPinUi(webView)
                    latestSave(candidate) { saved ->
                        isBusy = false
                        if (saved) {
                            transientMessage = null
                            triggerFloodAndFinish(webView)
                        } else {
                            transientMessage = if (latestArabic) {
                                "تعذّر حفظ الرمز بأمان. حاول مجدداً."
                            } else {
                                "Could not save PIN securely. Retry."
                            }
                            currentMode = if (mode == HtmlPinMode.RECOVERY_CONFIRM) {
                                HtmlPinMode.RECOVERY_CREATE
                            } else {
                                HtmlPinMode.SETUP_CREATE
                            }
                            pushPinUi(webView)
                        }
                    }
                }
            }
        }
    }

    fun buildPinUiScript(): String {
        val title = buildPinTitle(latestMode, latestArabic)
        val subtitle = buildPinSubtitle(
            mode = latestMode,
            isArabic = latestArabic,
            digitCount = digitCount,
            failedAttempts = latestFailed,
            cooldownSeconds = latestCooldown,
            transientMessage = transientMessage,
            isBusy = latestBusy
        )
        val percentJs = if (latestMode == HtmlPinMode.LOCK && latestCooldown > 0) {
            val rem = (latestLockoutUntil - System.currentTimeMillis()).coerceAtLeast(0L)
            ((rem / PIN_LOCKOUT_DURATION_MS) * 100f).coerceIn(0f, 100f).toString()
        } else if (latestUnlockAnimating) {
            "100"
        } else {
            "null"
        }
        return "window.__setPinUi && window.__setPinUi($digitCount,${JSONObject.quote(subtitle)},${JSONObject.quote(title)},$percentJs);"
    }

    pushPinUi = { view ->
        view.evaluateJavascript(buildPinUiScript(), null)
    }

    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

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
                PinJsBridge(
                    onReady = {
                        post { pushPinUi(this) }
                    },
                    onKey = { rawKey ->
                        post {
                            if (latestBusy || latestUnlockAnimating) return@post
                            val key = sanitizePinKey(rawKey) ?: return@post
                            when (key) {
                                "touch" -> {
                                    clearEntryBuffer()
                                    transientMessage = latestBiometric()
                                    pushPinUi(this)
                                }
                                "del" -> {
                                    if (latestMode == HtmlPinMode.LOCK && latestCooldown > 0) return@post
                                    if (digitCount > 0) {
                                        digitCount -= 1
                                        pinBuffer[digitCount] = '\u0000'
                                    }
                                    transientMessage = null
                                    pushPinUi(this)
                                }
                                else -> {
                                    if (latestMode == HtmlPinMode.LOCK && latestCooldown > 0) {
                                        pushPinUi(this)
                                        return@post
                                    }
                                    if (digitCount < PIN_LENGTH) {
                                        transientMessage = null
                                        pinBuffer[digitCount] = key[0]
                                        digitCount += 1
                                        pushPinUi(this)
                                        if (digitCount == PIN_LENGTH) {
                                            handleSixDigits(this)
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onFloodDone = {
                        post { deliverCompletionOnce() }
                    }
                ),
                PIN_JS_BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse {
                    val uri = request.url
                    if (!isAllowedPreviewAssetUri(uri)) {
                        return blockedPinResponse()
                    }
                    val response = assetLoader.shouldInterceptRequest(uri) ?: return blockedPinResponse()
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
                    val initScript = buildString {
                        append(HtmlThemePrefs.applyThemeJs(HtmlThemePrefs.isAmber(context)))
                        append("go('pin');")
                        append(buildPinUiScript())
                    }
                    view.evaluateJavascript(initScript) {
                        pageLoaded = true
                        if (view.visibility != View.VISIBLE) {
                            view.visibility = View.VISIBLE
                        }
                    }
                }
            }

            loadUrl(PREVIEW_START_URL)
        }
    }

    LaunchedEffect(pageLoaded, currentMode, failedAttempts, cooldownSeconds, cooldownPercent, isArabic) {
        if (pageLoaded) {
            pushPinUi(webView)
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> webView.onResume()
                Lifecycle.Event.ON_PAUSE -> webView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            clearEntryBuffer()
            clearFirstEntryBuffer()
            webView.removeJavascriptInterface(PIN_JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(HtmlThemePrefs.backgroundColor(isAmber)))
            .testTag(if (isLockOverlay) "html_pin_lock_webview" else "html_pin_entry_webview")
            .semantics {
                contentDescription = if (isLockOverlay) "A.SYRIA app lock screen" else "A.SYRIA PIN setup screen"
            }
    )
}
