package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import java.io.ByteArrayInputStream

internal const val PREVIEW_ASSET_HOST = "appassets.androidplatform.net"
internal const val PREVIEW_ASSET_PREFIX = "/assets/ui/"
internal const val PREVIEW_START_URL = "https://$PREVIEW_ASSET_HOST/assets/ui/index.html"
private const val PREVIEW_BACKGROUND_COLOR = 0xFF070D2B.toInt()
private const val JS_BRIDGE_NAME = "AsyriaBridge"

enum class HtmlStartupDestination {
    SPLASH,
    INTRO,
    DASHBOARD
}

/**
 * Resolves where tapping "ادخل إلى التطبيق" on `#splash` should lead.
 * Returns `null` while persisted onboarding state is still loading.
 */
internal fun resolveSplashEntryDestination(
    isDataLoaded: Boolean,
    onboardingCompleted: Boolean
): HtmlStartupDestination? = when {
    !isDataLoaded -> null
    onboardingCompleted -> HtmlStartupDestination.DASHBOARD
    else -> HtmlStartupDestination.INTRO
}

/**
 * Allows only local preview assets served by [WebViewAssetLoader] under `/assets/ui/`.
 * Rejects every external scheme/host, file URI, path traversal, and unrelated asset path.
 */
internal fun isAllowedPreviewAssetUri(uri: Uri): Boolean {
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (!uri.host.equals(PREVIEW_ASSET_HOST, ignoreCase = true)) return false
    val path = uri.path ?: return false
    if (path.contains("..") || path.contains('\\')) return false
    return path.startsWith(PREVIEW_ASSET_PREFIX)
}

private fun blockedResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)

class StartupJsBridge(
    private val onEnter: () -> Unit,
    private val onDone: () -> Unit
) {
    @JavascriptInterface
    fun onEnterFromSplash() = onEnter()

    @JavascriptInterface
    fun onOnboardingDone() = onDone()
}

/**
 * Full-screen WebView host that renders `#splash` and `#intro` directly from
 * `assets/ui/index.html` via [WebViewAssetLoader], with local bundled fonts,
 * strict blocking of external URLs, dynamic CSS safe-area insets for system bars,
 * and a minimal JS bridge wired to `onboardingCompleted` / `completeOnboarding()`.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreviewScreen(
    startOnIntro: Boolean = false,
    isDataLoaded: Boolean = true,
    onboardingCompleted: Boolean = false,
    isArabic: Boolean = true,
    onOnboardingCompleted: () -> Unit = {},
    onEnterDashboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentIsDataLoaded by rememberUpdatedState(isDataLoaded)
    val currentOnboardingCompleted by rememberUpdatedState(onboardingCompleted)
    val currentIsArabic by rememberUpdatedState(isArabic)
    val currentOnOnboardingCompleted by rememberUpdatedState(onOnboardingCompleted)
    val currentOnEnterDashboard by rememberUpdatedState(onEnterDashboard)

    var pendingSplashEnter by remember { mutableStateOf(false) }
    var completedOnce by remember { mutableStateOf(false) }
    var pageLoaded by remember { mutableStateOf(false) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .setDomain(PREVIEW_ASSET_HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val webView = remember(context, assetLoader) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(HtmlThemePrefs.backgroundColor(HtmlThemePrefs.isAmber(context)))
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
                val topPx = "${bars.top / density}px"
                val rightPx = "${bars.right / density}px"
                val bottomPx = "${bars.bottom / density}px"
                val leftPx = "${bars.left / density}px"
                lastInsetsCss = topPx to Triple(rightPx, bottomPx, leftPx)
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
                StartupJsBridge(
                    onEnter = {
                        // Diagnostic trace written onto the page itself so the
                        // instrumented test can read it back through
                        // evaluateJavascript (Logcat does not reach CI logs).
                        // TODO(asyria-diag): remove once the splash flow is green.
                        evaluateJavascript(
                            "window.__asyriaDiag=(window.__asyriaDiag||[]).concat(['bridge-invoked loaded=" +
                                "${currentIsDataLoaded} pageLoaded=$pageLoaded']);true;"
                        ) { _ ->
                            post {
                                evaluateJavascript(
                                    "window.__asyriaDiag=(window.__asyriaDiag||[]).concat(['post-ran loaded=" +
                                        "${currentIsDataLoaded} onboarded=${currentOnboardingCompleted} pageLoaded=$pageLoaded']);true;"
                                ) { _ ->
                        post {
                            when (resolveSplashEntryDestination(currentIsDataLoaded, currentOnboardingCompleted)) {
                                null -> pendingSplashEnter = true
                                HtmlStartupDestination.DASHBOARD -> {
                                    if (!completedOnce) {
                                        completedOnce = true
                                        currentOnEnterDashboard()
                                    }
                                }
                                HtmlStartupDestination.INTRO -> {
                                    // If the tap arrives through the bridge before
                                    // the page script has finished executing,
                                    // go('intro') does not exist yet and an
                                    // immediate evaluateJavascript call would be
                                    // silently dropped. Queue the tap instead;
                                    // the pending effect replays it once
                                    // pageLoaded is true.
                                    if (pageLoaded) {
                                        evaluateJavascript(
                                            "(function(){var r;try{go('intro');r='introOn='+(document.querySelector('#intro.on')!==null)}catch(e){r='ERR:'+e}window.__asyriaDiag=(window.__asyriaDiag||[]).concat(['direct-go '+r]);return r})()"
                                        ) { _ -> }
                                    } else {
                                        evaluateJavascript(
                                            "window.__asyriaDiag=(window.__asyriaDiag||[]).concat(['queued-no-page']);true;"
                                        ) { _ -> }
                                        pendingSplashEnter = true
                                    }
                                }
                                HtmlStartupDestination.SPLASH -> Unit
                            }
                        }
                                }
                            }
                        }
                    },
                    onDone = {
                        post {
                            if (!completedOnce) {
                                completedOnce = true
                                currentOnOnboardingCompleted()
                                currentOnEnterDashboard()
                            }
                        }
                    }
                ),
                JS_BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse {
                    val uri = request.url
                    if (!isAllowedPreviewAssetUri(uri)) {
                        return blockedResponse()
                    }
                    val response = assetLoader.shouldInterceptRequest(uri) ?: return blockedResponse()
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
                ): Boolean {
                    return !isAllowedPreviewAssetUri(request.url)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    ViewCompat.requestApplyInsets(view)
                    applyInsetsToPage(view)
                    val initScript = buildString {
                        append(HtmlThemePrefs.applyThemeJs(HtmlThemePrefs.isAmber(context)))
                        append("window.__setLocale && window.__setLocale($currentIsArabic);")
                        if (startOnIntro) {
                            append("go('intro');")
                        }
                    }
                    view.evaluateJavascript(initScript, null)
                    pageLoaded = true
                }
            }

            loadUrl(PREVIEW_START_URL)
        }
    }

    LaunchedEffect(pageLoaded, isArabic) {
        if (pageLoaded) {
            webView.evaluateJavascript("window.__setLocale && window.__setLocale($isArabic);", null)
        }
    }

    LaunchedEffect(isDataLoaded, onboardingCompleted, pendingSplashEnter, pageLoaded) {
        // Keep a queued splash tap until both persisted routing state and the
        // WebView document are ready. Clearing it before pageLoaded becomes true
        // loses the tap and leaves a first-run user stranded on the splash screen.
        webView.evaluateJavascript(
            "window.__asyriaDiag=(window.__asyriaDiag||[]).concat(['effect pending=$pendingSplashEnter loaded=$isDataLoaded pageLoaded=$pageLoaded']);true;"
        ) { _ -> }
        if (pendingSplashEnter && isDataLoaded && pageLoaded) {
            when (resolveSplashEntryDestination(isDataLoaded, onboardingCompleted)) {
                HtmlStartupDestination.DASHBOARD -> {
                    pendingSplashEnter = false
                    if (!completedOnce) {
                        completedOnce = true
                        currentOnEnterDashboard()
                    }
                }
                HtmlStartupDestination.INTRO -> {
                    // Only clear the queued tap after the page confirms it
                    // navigated. If the script is not ready yet, keep the tap
                    // queued so a later recomposition can retry instead of
                    // losing the user's tap.
                    webView.evaluateJavascript(
                        "typeof go === 'function' ? (go('intro'), document.querySelector('#intro.on') !== null ? 'ok' : 'pending') : 'pending'"
                    ) { result ->
                        webView.evaluateJavascript(
                            "window.__asyriaDiag=(window.__asyriaDiag||[]).concat(['effect-go result=$result']);true;"
                        ) { _ -> }
                        if (result == "\"ok\"") {
                            pendingSplashEnter = false
                        }
                    }
                }
                else -> Unit
            }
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
            webView.removeJavascriptInterface(JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(0xFF070D2B))
            .testTag("html_preview_webview")
            .semantics {
                contentDescription = "A.SYRIA HTML design screen"
            }
    )
}
