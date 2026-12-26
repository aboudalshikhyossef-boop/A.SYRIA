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
import com.asyria.v4.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

private const val PAGE_JS_BRIDGE_NAME = "AsyriaBridge"

/**
 * Builds the factual About page payload for the shared `#page` surface in `assets/ui/index.html`.
 * Uses real BuildConfig version metadata and the actual cipher transformation in `SovereigntyCipher`.
 */
internal fun buildAboutPagePayload(
    isArabic: Boolean,
    isAmber: Boolean,
    versionName: String,
    versionCode: Int
): JSONObject {
    val themeName = if (isArabic) {
        if (isAmber) "العنبر" else "الكوبالت"
    } else {
        if (isAmber) "Amber" else "Cobalt"
    }
    val hero = JSONObject().apply {
        put("icon", "shield")
        put("title", "A.SYRIA")
        put("subtitle", if (isArabic) "السيادة الرقمية" else "Digital Sovereignty")
        put(
            "description",
            if (isArabic) {
                "جسر بين الوعي السيبراني والحكمة الروحية."
            } else {
                "A bridge between cyber-awareness and spiritual wisdom."
            }
        )
    }
    val rows = JSONArray().apply {
        put(
            aboutRowJson(
                icon = "shield",
                title = if (isArabic) "الإصدار" else "Version",
                subtitle = if (isArabic) "v$versionName (بناء $versionCode)" else "v$versionName (Build $versionCode)"
            )
        )
        put(
            aboutRowJson(
                icon = "learn",
                title = if (isArabic) "التصميم والهندسة" else "Designed & Engineered by",
                subtitle = "ABOUDA.AL.SHEKH.YOSSEF"
            )
        )
        put(
            aboutRowJson(
                icon = "shield",
                title = if (isArabic) "تشفير الخزنة المحلي" else "Local Vault Encryption",
                subtitle = "AES-GCM (NoPadding)"
            )
        )
        put(
            aboutRowJson(
                icon = "book",
                title = if (isArabic) "الخصوصية المحلية" else "Local Privacy",
                subtitle = if (isArabic) {
                    "بياناتك المحلية وإعدادات القفل تبقى على جهازك"
                } else {
                    "Your local data and lock settings remain on device"
                }
            )
        )
        put(
            aboutRowJson(
                icon = "set",
                title = if (isArabic) "اللغة والمظهر" else "Language & Theme",
                subtitle = if (isArabic) "العربية · $themeName" else "English · $themeName"
            )
        )
    }
    return JSONObject().apply {
        put("dir", if (isArabic) "rtl" else "ltr")
        put("lang", if (isArabic) "ar" else "en")
        put("subtitle", "A.SYRIA")
        put("title", if (isArabic) "حول التطبيق" else "About App")
        put("backLabel", if (isArabic) "رجوع" else "Back")
        put("hero", hero)
        put("rows", rows)
    }
}

private fun aboutRowJson(icon: String, title: String, subtitle: String): JSONObject =
    JSONObject().apply {
        put("icon", icon)
        put("title", title)
        put("subtitle", subtitle)
    }

private fun blockedAboutResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)

class AboutJsBridge(
    private val onBack: () -> Unit
) {
    @JavascriptInterface
    fun onPageBack() = onBack()
}

/**
 * Replaces the legacy Compose `AboutScreen` using the exact glass surface, `.row`, `.well`,
 * bundled fonts, SVG symbols, and Cobalt/Amber palette from `assets/ui/index.html`.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlAboutScreen(
    isArabic: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    var pageLoaded by remember { mutableStateOf(false) }
    val latestOnBack by rememberUpdatedState(onBack)

    val payload = remember(isArabic, isAmber) {
        buildAboutPagePayload(
            isArabic = isArabic,
            isAmber = isAmber,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE
        )
    }
    val latestPayload by rememberUpdatedState(payload)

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
                AboutJsBridge(onBack = { post { latestOnBack() } }),
                PAGE_JS_BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse {
                    val uri = request.url
                    if (!isAllowedPreviewAssetUri(uri)) {
                        return blockedAboutResponse()
                    }
                    val response = assetLoader.shouldInterceptRequest(uri) ?: return blockedAboutResponse()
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
                    val initialPagePayload = latestPayload.toString()
                    android.util.Log.d(
                        "A.SYRIA.Page",
                        "__setPage source=about-onPageFinished length=${initialPagePayload.length} " +
                            "hash=${initialPagePayload.hashCode()}"
                    )
                    val initScript = buildString {
                        append(HtmlThemePrefs.applyThemeJs(HtmlThemePrefs.isAmber(context)))
                        append("window.__setPage && window.__setPage(")
                        append(initialPagePayload)
                        append(");")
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

    LaunchedEffect(pageLoaded, payload) {
        if (pageLoaded) {
            val payloadJson = payload.toString()
            android.util.Log.d(
                "A.SYRIA.Page",
                "__setPage source=about-payload-effect length=${payloadJson.length} " +
                    "hash=${payloadJson.hashCode()}"
            )
            webView.evaluateJavascript("window.__setPage && window.__setPage($payloadJson);", null)
        }
    }

    BackHandler(enabled = true) {
        onBack()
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
            webView.removeJavascriptInterface(PAGE_JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(HtmlThemePrefs.backgroundColor(isAmber)))
            .testTag("html_about_webview")
            .semantics {
                contentDescription = if (isArabic) "حول التطبيق A.SYRIA" else "About A.SYRIA"
            }
    )
}
