package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.security.LocalUrlInspectionResult
import com.example.security.UrlRiskLevel
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray
import org.json.JSONObject

internal fun buildLinkScannerPagePayload(
    isArabic: Boolean,
    isAnalyzing: Boolean,
    analysisResult: String?,
    localInspection: LocalUrlInspectionResult? = null,
    localError: String? = null,
    hasApiKey: Boolean = false
): JSONObject {
    val hasAnyResult = localInspection != null || !localError.isNullOrBlank() || !analysisResult.isNullOrBlank()

    val blocks = JSONArray().apply {
        put(
            pageBlock("note") {
                put("icon", "shield")
                put(
                    "title",
                    if (isArabic) "فحص فوري محلي + تحليل Gemini اختياري"
                    else "Instant On-Device Scan + Optional Gemini Review"
                )
                put(
                    "text",
                    if (isArabic) {
                        "لا يُفتح الرابط ولا يُفحص محتوى الصفحة أو DNS أو TLS. يبدأ الفحص محلياً فوراً دون إنترنت، ويمكنك بعدها طلب مراجعة Gemini اختيارياً."
                    } else {
                        "The URL is not opened, and page content, DNS, or TLS are not checked. Instant structural inspection runs offline first, with optional Gemini AI review."
                    }
                )
            }
        )
        put(
            pageBlock("field") {
                put("id", "link_input")
                put("inputType", "url")
                put("disabled", isAnalyzing)
                put("label", if (isArabic) "ألصق رابطاً لفحصه محلياً فوراً" else "Paste a URL for instant local inspection")
                put("placeholder", "https://example.com")
                put("submitAction", "inspect_url")
                put("submitLabel", if (isArabic) "فحص محلي فوري" else "Scan Locally")
                if (hasAnyResult) {
                    put("secondaryAction", "clear_result")
                    put("secondaryLabel", if (isArabic) "مسح" else "Clear")
                }
            }
        )

        if (!localError.isNullOrBlank()) {
            put(
                pageBlock("note") {
                    put("icon", "touch")
                    put("title", if (isArabic) "رابط غير صالح" else "Invalid URL")
                    put("text", localError)
                }
            )
        } else if (localInspection != null) {
            put(
                pageBlock("section") {
                    put("text", if (isArabic) "الفحص المحلي على الجهاز" else "On-Device Heuristic Scan")
                }
            )
            put(
                pageBlock("row") {
                    put("icon", if (localInspection.riskLevel == UrlRiskLevel.LOW) "shield" else "touch")
                    put("title", "${localInspection.riskLabel} (${localInspection.score}/100)")
                    put("subtitle", "${localInspection.host} · ${localInspection.scheme.uppercase()}")
                    put(
                        "badge",
                        if (isArabic) "${localInspection.findings.size} ملاحظات"
                        else "${localInspection.findings.size} flags"
                    )
                    put("checked", localInspection.riskLevel == UrlRiskLevel.LOW)
                    put("expanded", true)
                    put("detail", localInspection.summaryText)
                    put(
                        "footnote",
                        if (isArabic) "فحص فوري محلي دون اتصال"
                        else "Instant offline structural check"
                    )
                }
            )

            if (localInspection.allowsOptionalAiReview) {
                put(
                    pageBlock("actions") {
                        put(
                            "items",
                            JSONArray().apply {
                                put(
                                    pageActionBtn(
                                        label = when {
                                            isAnalyzing -> if (isArabic) "جارٍ مراجعة Gemini..." else "Running Gemini review..."
                                            hasApiKey -> if (isArabic) "مراجعة عميقة عبر Gemini (اختياري)" else "Deep Review with Gemini (Optional)"
                                            else -> if (isArabic) "أضف مفتاح Gemini في الإعدادات للمراجعة العميقة" else "Add Gemini key in Settings for AI review"
                                        },
                                        action = "deep_gemini_review",
                                        active = hasApiKey && !isAnalyzing,
                                        disabled = isAnalyzing || !hasApiKey
                                    )
                                )
                            }
                        )
                    }
                )
            }
        }

        when {
            isAnalyzing -> {
                put(
                    pageBlock("note") {
                        put("icon", "learn")
                        put("title", if (isArabic) "جارٍ مراجعة Gemini..." else "Running Gemini AI review...")
                        put("text", if (isArabic) "يتم تحليل نص الرابط فقط دون فتحه." else "Reviewing visible URL structure without opening it.")
                    }
                )
            }
            !analysisResult.isNullOrBlank() -> {
                put(
                    pageBlock("section") {
                        put("text", if (isArabic) "نتيجة مراجعة Gemini" else "Gemini AI Review")
                    }
                )
                put(
                    pageBlock("note") {
                        put("icon", "learn")
                        put("title", if (isArabic) "التحليل البنيوي المساعد" else "AI Structural Assessment")
                        put("text", analysisResult)
                    }
                )
            }
            !hasAnyResult -> {
                put(
                    pageBlock("empty") {
                        put(
                            "text",
                            if (isArabic) "بانتظار رابط لبدء الفحص المحلي الفوري."
                            else "Waiting for a URL to begin instant local scan."
                        )
                    }
                )
            }
        }
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "فاحص الروابط" else "Link Inspector",
        subtitle = if (isArabic) "فحص فوري محلي · رابط غير مفتوح" else "Instant local scan · link never opened",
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
    val localInspection by viewModel.localLinkInspection.collectAsState()
    val localError by viewModel.localLinkError.collectAsState()
    val apiKey by viewModel.customApiKey.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

    val payload = remember(isArabic, isAnalyzing, analysisResult, localInspection, localError, apiKey) {
        buildLinkScannerPagePayload(
            isArabic = isArabic,
            isAnalyzing = isAnalyzing,
            analysisResult = analysisResult,
            localInspection = localInspection,
            localError = localError,
            hasApiKey = apiKey.isNotBlank()
        )
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_link_scanner_screen",
        contentDescription = if (isArabic) "فاحص الروابط" else "Link Inspector",
        onBack = onBack,
        onInput = { action, value ->
            if (action == "inspect_url" && value.isNotBlank() && !isAnalyzing) {
                viewModel.analyzeResourceLink(value.trim())
            }
        },
        onAction = { action ->
            when (action) {
                "clear_result" -> viewModel.clearLinkAnalysis()
                "deep_gemini_review" -> viewModel.runOptionalGeminiUrlReview()
            }
        }
    )
}
