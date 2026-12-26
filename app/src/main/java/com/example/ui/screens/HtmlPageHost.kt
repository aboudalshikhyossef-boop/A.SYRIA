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
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

private const val HOST_JS_BRIDGE_NAME = "AsyriaBridge"

internal fun blockedPageResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)

class GenericPageJsBridge(
    private val onBack: () -> Unit,
    private val onAction: (String) -> Unit,
    private val onInput: (String, String) -> Unit,
    private val onForm: (String, String) -> Unit
) {
    @JavascriptInterface
    fun onPageBack() = onBack()

    @JavascriptInterface
    fun onPageAction(action: String) = onAction(action)

    @JavascriptInterface
    fun onPageInput(action: String, value: String) = onInput(action, value)

    @JavascriptInterface
    fun onPageForm(action: String, json: String) = onForm(action, json)
}

/**
 * Shared hardened WebView host for converted `#page` screens from `assets/ui/index.html`.
 * Blocks all external network/subresource requests, applies saved Cobalt/Amber theme and
 * WindowInsets safe-area vars, and handles Back navigation cleanly.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPageHost(
    payload: JSONObject,
    isAmber: Boolean,
    testTag: String,
    contentDescription: String,
    onBack: () -> Unit,
    onAction: (String) -> Unit = {},
    onInput: (String, String) -> Unit = { _, _ -> },
    onForm: (String, JSONObject) -> Unit = { _, _ -> },
    clearDraftSignal: Int = 0,
    toastMessage: String? = null,
    toastSignal: Int = 0,
    useBlocksIncrementalUpdate: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pageLoaded by remember { mutableStateOf(false) }

    val latestPayload by rememberUpdatedState(payload)
    val latestAmber by rememberUpdatedState(isAmber)
    val latestOnBack by rememberUpdatedState(onBack)
    val latestOnAction by rememberUpdatedState(onAction)
    val latestOnInput by rememberUpdatedState(onInput)
    val latestOnForm by rememberUpdatedState(onForm)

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
            setBackgroundColor(HtmlThemePrefs.backgroundColor(latestAmber))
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
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()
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
                GenericPageJsBridge(
                    onBack = { post { latestOnBack() } },
                    onAction = { action -> post { latestOnAction(action) } },
                    onInput = { action, value -> post { latestOnInput(action, value) } },
                    onForm = { action, raw ->
                        post {
                            val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                            latestOnForm(action, obj)
                        }
                    }
                ),
                HOST_JS_BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse {
                    val uri = request.url
                    if (!isAllowedPreviewAssetUri(uri)) {
                        return blockedPageResponse()
                    }
                    val response = assetLoader.shouldInterceptRequest(uri) ?: return blockedPageResponse()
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
                        "__setPage source=onPageFinished title=${latestPayload.optString("title")} " +
                            "mode=${latestPayload.optString("mode")} length=${initialPagePayload.length} " +
                            "hash=${initialPagePayload.hashCode()}"
                    )
                    val initScript = buildString {
                        append(HtmlThemePrefs.applyThemeJs(latestAmber))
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

    LaunchedEffect(pageLoaded, isAmber) {
        if (pageLoaded) {
            webView.setBackgroundColor(HtmlThemePrefs.backgroundColor(isAmber))
            webView.evaluateJavascript(HtmlThemePrefs.applyThemeJs(isAmber), null)
        }
    }

    LaunchedEffect(pageLoaded, payload) {
        if (pageLoaded) {
            val payloadJson = payload.toString()
            android.util.Log.d(
                "A.SYRIA.Page",
                "__setPage source=payload-effect title=${payload.optString("title")} " +
                    "mode=${payload.optString("mode")} length=${payloadJson.length} " +
                    "hash=${payloadJson.hashCode()}"
            )
            webView.evaluateJavascript(
                "window.__setPage && window.__setPage($payloadJson);",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, clearDraftSignal) {
        if (pageLoaded && clearDraftSignal > 0) {
            webView.evaluateJavascript("window.__clearPageDraft && window.__clearPageDraft();", null)
        }
    }

    LaunchedEffect(pageLoaded, toastSignal, toastMessage) {
        if (pageLoaded && !toastMessage.isNullOrBlank() && toastSignal > 0) {
            webView.evaluateJavascript(
                "window.__showHomeToast && window.__showHomeToast(${JSONObject.quote(toastMessage)});",
                null
            )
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
            webView.removeJavascriptInterface(HOST_JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(HtmlThemePrefs.backgroundColor(isAmber)))
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription }
    )
}

internal fun pageBlock(type: String, block: JSONObject.() -> Unit): JSONObject =
    JSONObject().apply {
        put("type", type)
        block()
    }

internal fun pageChip(label: String, action: String, active: Boolean): JSONObject =
    JSONObject().apply {
        put("label", label)
        put("action", action)
        put("active", active)
    }

internal fun pageActionBtn(
    label: String,
    action: String,
    disabled: Boolean = false,
    active: Boolean = false
): JSONObject = JSONObject().apply {
    put("label", label)
    put("action", action)
    put("disabled", disabled)
    put("active", active)
}

internal fun blocksPage(
    isArabic: Boolean,
    title: String,
    subtitle: String,
    blocks: JSONArray,
    composer: JSONObject? = null,
    scrollToBottom: Boolean = false
): JSONObject = JSONObject().apply {
    put("mode", "blocks")
    put("dir", if (isArabic) "rtl" else "ltr")
    put("lang", if (isArabic) "ar" else "en")
    put("title", title)
    put("subtitle", subtitle)
    put("backLabel", if (isArabic) "رجوع" else "Back")
    put("blocks", blocks)
    put("scrollToBottom", scrollToBottom)
    if (composer != null) put("composer", composer)
}
