package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.security.UrlRiskLevel
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9EmptyState
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.DashboardViewModel

@Composable
fun V9LinkScannerScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    initialUrl: String? = null,
    onConsumeInitialUrl: () -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val isArabic by viewModel.isArabic.collectAsState()
    val isAnalyzing by viewModel.isAnalyzingLink.collectAsState()
    val analysisResult by viewModel.linkAnalysisResult.collectAsState()
    val localInspection by viewModel.localLinkInspection.collectAsState()
    val localError by viewModel.localLinkError.collectAsState()
    val apiKey by viewModel.customApiKey.collectAsState()

    var urlInput by remember { mutableStateOf("") }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val hasApiKey = apiKey.isNotBlank()
    val hasAnyResult = localInspection != null || !localError.isNullOrBlank() || !analysisResult.isNullOrBlank()

    fun runScan() {
        val trimmed = urlInput.trim()
        if (trimmed.isNotEmpty() && !isAnalyzing) {
            viewModel.analyzeResourceLink(trimmed)
        }
    }

    LaunchedEffect(initialUrl) {
        val candidate = initialUrl?.trim().orEmpty()
        if (candidate.isNotEmpty()) {
            urlInput = candidate
            viewModel.analyzeResourceLink(candidate)
            onConsumeInitialUrl()
        }
    }

    V9PageScaffold(
        title = if (isArabic) "فاحص الروابط" else "Link Inspector",
        subtitle = if (isArabic) "فحص فوري محلي · رابط غير مفتوح" else "Instant local scan · link never opened",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_link_scanner_screen",
        toastMessage = toastMessage,
        onDismissToast = { toastMessage = null }
    ) {
        item(key = "scan_note") {
            V9NoteCard(
                icon = V9IconType.LINK,
                title = if (isArabic) "فحص فوري محلي + تحليل Gemini اختياري"
                else "Instant On-Device Scan + Optional Gemini Review",
                text = if (isArabic) {
                    "لا يُفتح الرابط ولا يُفحص محتوى الصفحة أو DNS أو TLS. يبدأ الفحص محلياً فوراً دون إنترنت، ويمكنك بعدها طلب مراجعة Gemini اختيارياً."
                } else {
                    "The URL is not opened, and page content, DNS, or TLS are not checked. Instant structural inspection runs offline first, with optional Gemini AI review."
                }
            )
        }
        item(key = "scan_input") {
            V9GlassTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                enabled = !isAnalyzing,
                label = if (isArabic) "ألصق رابطاً لفحصه محلياً فوراً" else "Paste a URL for instant local inspection",
                placeholder = "https://example.com",
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { runScan() }),
                modifier = Modifier.testTag("v9_link_input")
            )
        }
        item(key = "scan_actions") {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "فحص محلي فوري" else "Scan Locally",
                    isActive = urlInput.isNotBlank() && !isAnalyzing,
                    enabled = urlInput.isNotBlank() && !isAnalyzing,
                    onClick = ::runScan,
                    modifier = Modifier.testTag("v9_link_scan_btn")
                )
                V9ActionPill(
                    label = if (isArabic) "لصق وفحص" else "Paste & Scan",
                    enabled = !isAnalyzing,
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isEmpty()) {
                            toastMessage = if (isArabic) "الحافظة فارغة." else "Clipboard is empty."
                        } else {
                            urlInput = pasted
                            viewModel.analyzeResourceLink(pasted)
                        }
                    },
                    modifier = Modifier.testTag("v9_link_paste_btn")
                )
                if (hasAnyResult) {
                    V9ActionPill(
                        label = if (isArabic) "مسح" else "Clear",
                        onClick = {
                            urlInput = ""
                            viewModel.clearLinkAnalysis()
                        }
                    )
                }
            }
        }

        if (!localError.isNullOrBlank()) {
            item(key = "scan_err") {
                V9NoteCard(
                    icon = V9IconType.ALERT,
                    title = if (isArabic) "رابط غير صالح" else "Invalid URL",
                    text = localError.orEmpty()
                )
            }
        } else if (localInspection != null) {
            val result = localInspection!!
            item(key = "scan_local_label") {
                V9SectionLabel(
                    if (isArabic) "الفحص المحلي على الجهاز" else "On-Device Heuristic Scan"
                )
            }
            item(key = "scan_local_result") {
                V9PageRowCard(
                    icon = if (result.riskLevel == UrlRiskLevel.LOW) V9IconType.CHECK else V9IconType.ALERT,
                    title = "${result.riskLabel} (${result.score}/100)",
                    subtitle = "${result.host} · ${result.scheme.uppercase()}",
                    badge = if (isArabic) "${result.findings.size} ملاحظات" else "${result.findings.size} flags",
                    isChecked = result.riskLevel == UrlRiskLevel.LOW,
                    isExpanded = true,
                    detail = result.summaryText,
                    footnote = if (isArabic) "فحص فوري محلي دون اتصال" else "Instant offline structural check"
                )
            }
            if (result.allowsOptionalAiReview) {
                item(key = "scan_ai_btn") {
                    V9ActionPill(
                        label = when {
                            isAnalyzing -> if (isArabic) "جارٍ مراجعة Gemini..." else "Running Gemini review..."
                            hasApiKey -> if (isArabic) "مراجعة عميقة عبر Gemini (اختياري)" else "Deep Review with Gemini (Optional)"
                            else -> if (isArabic) "أضف مفتاح Gemini في الإعدادات للمراجعة العميقة" else "Add Gemini key in Settings for AI review"
                        },
                        isActive = hasApiKey && !isAnalyzing,
                        enabled = hasApiKey && !isAnalyzing,
                        onClick = { viewModel.runOptionalGeminiUrlReview() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        when {
            isAnalyzing -> {
                item(key = "scan_ai_loading") {
                    V9NoteCard(
                        icon = V9IconType.SPARK,
                        title = if (isArabic) "جارٍ مراجعة Gemini..." else "Running Gemini AI review...",
                        text = if (isArabic) "يتم تحليل نص الرابط فقط دون فتحه." else "Reviewing visible URL structure without opening it."
                    )
                }
            }
            !analysisResult.isNullOrBlank() -> {
                item(key = "scan_ai_label") {
                    V9SectionLabel(if (isArabic) "نتيجة مراجعة Gemini" else "Gemini AI Review")
                }
                item(key = "scan_ai_note") {
                    V9NoteCard(
                        icon = V9IconType.SPARK,
                        title = if (isArabic) "التحليل البنيوي المساعد" else "AI Structural Assessment",
                        text = analysisResult.orEmpty()
                    )
                }
            }
            !hasAnyResult -> {
                item(key = "scan_empty") {
                    V9EmptyState(
                        text = if (isArabic) "بانتظار رابط لبدء الفحص المحلي الفوري."
                        else "Waiting for a URL to begin instant local scan."
                    )
                }
            }
        }
    }
}
