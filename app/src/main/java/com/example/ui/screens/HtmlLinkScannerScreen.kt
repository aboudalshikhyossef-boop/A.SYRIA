package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray
import org.json.JSONObject

internal fun buildLinkScannerPagePayload(
    isArabic: Boolean,
    isAnalyzing: Boolean,
    analysisResult: String?
): JSONObject {
    val blocks = JSONArray().apply {
        put(
            pageBlock("note") {
                put("icon", "shield")
                put("title", if (isArabic) "مراجعة بنية الرابط فقط" else "URL-string review only")
                put(
                    "text",
                    if (isArabic) {
                        "لا يُفتح الرابط ولا يُفحص محتوى الصفحة أو DNS أو TLS أو قواعد السمعة. النتيجة ليست دليلاً على الأمان."
                    } else {
                        "The URL is not opened, and page content, DNS, TLS certificates, and reputation feeds are not checked."
                    }
                )
            }
        )
        put(
            pageBlock("field") {
                put("id", "link_input")
                put("inputType", "url")
                put("disabled", isAnalyzing)
                put("label", if (isArabic) "ألصق رابطاً لمراجعة مؤشراته الظاهرة" else "Paste a URL to inspect its visible signals")
                put("placeholder", "https://example.com")
                put("submitAction", "inspect_url")
                put(
                    "submitLabel",
                    if (isAnalyzing) {
                        if (isArabic) "جارٍ التحليل..." else "Reviewing..."
                    } else {
                        if (isArabic) "تحليل الرابط" else "Inspect URL"
                    }
                )
                if (!analysisResult.isNullOrBlank()) {
                    put("secondaryAction", "clear_result")
                    put("secondaryLabel", if (isArabic) "مسح النتيجة" else "Clear review")
                }
            }
        )
        when {
            isAnalyzing -> {
                put(
                    pageBlock("note") {
                        put("icon", "learn")
                        put("title", if (isArabic) "جارٍ المراجعة..." else "Reviewing...")
                        put("text", if (isArabic) "تتم مراجعة نص الرابط فقط." else "Reviewing URL string signals only.")
                    }
                )
            }
            !analysisResult.isNullOrBlank() -> {
                put(
                    pageBlock("section") {
                        put("text", if (isArabic) "نتيجة المراجعة" else "Review details")
                    }
                )
                put(
                    pageBlock("note") {
                        put("text", analysisResult)
                    }
                )
            }
            else -> {
                put(
                    pageBlock("empty") {
                        put(
                            "text",
                            if (isArabic) "بانتظار رابط لبدء المراجعة النصية الاستدلالية."
                            else "Waiting for a URL to begin heuristic string review."
                        )
                    }
                )
            }
        }
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "فاحص الروابط" else "Link Inspector",
        subtitle = if (isArabic) "مراجعة نصية دون فتح الرابط" else "Heuristic review · link not opened",
        blocks = blocks
    )
}

@Composable
fun HtmlLinkScannerScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()
    val isAnalyzing by viewModel.isAnalyzingLink.collectAsState()
    val analysisResult by viewModel.linkAnalysisResult.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

    val payload = remember(isArabic, isAnalyzing, analysisResult) {
        buildLinkScannerPagePayload(isArabic, isAnalyzing, analysisResult)
    }

    HtmlPageHost(
        payload = payload,
        isAmber = isAmber,
        testTag = "html_link_scanner_webview",
        contentDescription = if (isArabic) "فاحص الروابط" else "Link Inspector",
        onBack = onBack,
        onInput = { action, value ->
            if (action == "inspect_url" && value.isNotBlank() && !isAnalyzing) {
                viewModel.analyzeResourceLink(value.trim())
            }
        },
        onAction = { action ->
            if (action == "clear_result") {
                viewModel.clearLinkAnalysis()
            }
        }
    )
}
