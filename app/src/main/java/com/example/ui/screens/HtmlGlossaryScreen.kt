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
import androidx.compose.runtime.collectAsState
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
import com.example.data.CyberGlossaryData
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

private const val GLOSSARY_JS_BRIDGE_NAME = "AsyriaBridge"

internal fun glossaryIconForCategory(category: String): String = when (category) {
    "هجمات", "برمجيات خبيثة", "دفاع", "أمن الجوال" -> "shield"
    "تشفير", "مصادقة" -> "touch"
    "شبكات", "سحابة" -> "learn"
    "خصوصية", "أخلاقيات" -> "book"
    else -> "book"
}

/**
 * Builds the real Cyber Glossary payload from [CyberGlossaryData] for `#page` searchable list mode.
 */
internal fun buildGlossaryPagePayload(isArabic: Boolean): JSONObject {
    val allLabel = if (isArabic) "الكل" else "All"
    val categories = JSONArray().apply {
        put(allLabel)
        CyberGlossaryData.categories.forEach { put(it) }
    }
    val items = JSONArray().apply {
        CyberGlossaryData.terms.forEach { term ->
            val title = if (isArabic) term.termAr else term.termEn
            val otherTerm = if (isArabic) term.termEn else term.termAr
            val definition = if (isArabic) term.definitionAr else term.definitionEn
            put(
                JSONObject().apply {
                    put("id", term.termEn)
                    put("icon", glossaryIconForCategory(term.category))
                    put("category", term.category)
                    put("title", title)
                    put("subtitle", "$otherTerm · ${term.category}")
                    put("detail", definition)
                    put("footnote", if (isArabic) "[ ${term.termEn} ]" else "[ ${term.termAr} ]")
                    put(
                        "searchText",
                        "${term.termAr} ${term.termEn} ${term.definitionAr} ${term.definitionEn} ${term.category}"
                    )
                }
            )
        }
    }
    return JSONObject().apply {
        put("mode", "searchable_list")
        put("dir", if (isArabic) "rtl" else "ltr")
        put("lang", if (isArabic) "ar" else "en")
        put("title", if (isArabic) "قاموس الأمن السيبراني" else "Cyber Glossary")
        put("subtitle", if (isArabic) "${CyberGlossaryData.terms.size} مصطلح" else "${CyberGlossaryData.terms.size} terms")
        put("backLabel", if (isArabic) "رجوع" else "Back")
        put("searchPlaceholder", if (isArabic) "ابحث عن مصطلح..." else "Search terms...")
        put("countTemplate", if (isArabic) "{n} مصطلح" else "{n} terms")
        put("emptyTemplate", if (isArabic) "لا توجد نتائج لـ \"{q}\"" else "No results for \"{q}\"")
        put("categories", categories)
        put("items", items)
    }
}

private fun blockedGlossaryResponse(): WebResourceResponse = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0))
)

class GlossaryJsBridge(
    private val onBack: () -> Unit
) {
    @JavascriptInterface
    fun onPageBack() = onBack()
}

/**
 * Replaces the legacy Compose `CyberGlossaryScreen` using the shared `#page` surface from
 * `assets/ui/index.html` with real [CyberGlossaryData] search, category filtering, and expandable definitions.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlGlossaryScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isArabic by viewModel.isArabic.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    var pageLoaded by remember { mutableStateOf(false) }
    val latestOnBack by rememberUpdatedState(onBack)

    val payload = remember(isArabic) { buildGlossaryPagePayload(isArabic) }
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
                GlossaryJsBridge(onBack = { post { latestOnBack() } }),
                GLOSSARY_JS_BRIDGE_NAME
            )

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse {
                    val uri = request.url
                    if (!isAllowedPreviewAssetUri(uri)) {
                        return blockedGlossaryResponse()
                    }
                    val response = assetLoader.shouldInterceptRequest(uri) ?: return blockedGlossaryResponse()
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
                        "__setPage source=glossary-onPageFinished length=${initialPagePayload.length} " +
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
                "__setPage source=glossary-payload-effect length=${payloadJson.length} " +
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
            webView.removeJavascriptInterface(GLOSSARY_JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(HtmlThemePrefs.backgroundColor(isAmber)))
            .testTag("html_glossary_webview")
            .semantics {
                contentDescription = if (isArabic) "قاموس الأمن السيبراني" else "Cyber Security Glossary"
            }
    )
}
