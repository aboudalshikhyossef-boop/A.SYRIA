package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.adaptive.FeedbackResult
import com.example.adaptive.RateLimiter
import com.example.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun formatResetCountdown(secs: Long): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    val s = secs % 60
    return if (h > 0) "${h}h ${m}m ${s}s" else "${m}m ${s}s"
}

internal fun buildFeedbackPagePayload(
    isArabic: Boolean,
    remaining: Int,
    resetSecs: Long,
    isLoading: Boolean,
    result: FeedbackResult?,
    selectedKeys: Set<String>
): JSONObject {
    val isBlocked = remaining == 0 && resetSecs > 0
    val blocks = JSONArray().apply {
        put(
            pageBlock("note") {
                put("icon", "set")
                put("title", if (isArabic) "تخصيص الواجهة" else "UI Customizer")
                put(
                    "text",
                    if (isArabic) {
                        "اكتب التعديل الذي تريده بكلماتك. سيقترح الذكاء الاصطناعي التعديلات وأنت تؤكد تطبيقها."
                    } else {
                        "Describe what you want changed. AI proposes edits and you confirm before applying."
                    }
                )
            }
        )
        put(
            pageBlock("note") {
                put("icon", if (isBlocked) "shield" else "learn")
                put(
                    "title",
                    if (isBlocked) {
                        if (isArabic) "تم بلوغ الحد المؤقت" else "Rate limit reached"
                    } else {
                        if (isArabic) "الطلبات المتبقية" else "Requests remaining"
                    }
                )
                put(
                    "text",
                    if (isBlocked) {
                        if (isArabic) "إعادة التعيين خلال ${formatResetCountdown(resetSecs)}"
                        else "Resets in ${formatResetCountdown(resetSecs)}"
                    } else {
                        "$remaining / 5"
                    }
                )
            }
        )
        put(
            pageBlock("field") {
                put("id", "feedback_input")
                put("multiline", true)
                put("rows", 4)
                put("maxLength", 300)
                put("disabled", isBlocked || isLoading)
                put("label", if (isArabic) "وصف التعديل المطلوب (حتى 300 حرف)" else "Requested change (max 300 chars)")
                put(
                    "placeholder",
                    if (isArabic) "مثال: أريد خطاً أكبر، أو تبديل المظهر إلى العنبر..."
                    else "Example: Larger text, switch to amber theme..."
                )
                put("submitAction", "submit_feedback")
                put(
                    "submitLabel",
                    when {
                        isLoading -> if (isArabic) "جارٍ التحليل..." else "Analyzing..."
                        else -> if (isArabic) "تحليل الطلب" else "Analyze request"
                    }
                )
                put("secondaryAction", "reset_defaults")
                put("secondaryLabel", if (isArabic) "إعادة الافتراضي" else "Reset defaults")
            }
        )

        when (result) {
            is FeedbackResult.Success -> {
                put(
                    pageBlock("section") {
                        put("text", if (isArabic) "التغييرات المقترحة" else "Proposed changes")
                    }
                )
                result.changes.forEach { change ->
                    val selected = change.key in selectedKeys
                    put(
                        pageBlock("row") {
                            put("icon", if (selected) "shield" else "set")
                            put("title", change.label)
                            put("subtitle", change.preview.ifBlank { change.key })
                            put("checked", selected)
                            put("action", "toggle_change:${change.key}")
                        }
                    )
                }
                put(
                    pageBlock("actions") {
                        put("items", JSONArray().apply {
                            put(
                                pageActionBtn(
                                    label = if (isArabic) "تطبيق المحدد (${selectedKeys.size})" else "Apply selected (${selectedKeys.size})",
                                    action = "apply_selected",
                                    disabled = selectedKeys.isEmpty()
                                )
                            )
                        })
                    }
                )
            }
            is FeedbackResult.RateLimited -> {
                put(
                    pageBlock("note") {
                        put("icon", "shield")
                        put(
                            "text",
                            if (isArabic) "الحد الأقصى للطلبات مكتمل. يُعاد تعيينه خلال ${formatResetCountdown(result.resetSeconds)}"
                            else "Request limit reached. Resets in ${formatResetCountdown(result.resetSeconds)}"
                        )
                    }
                )
            }
            is FeedbackResult.Empty -> {
                put(pageBlock("note") { put("icon", "learn"); put("text", result.message) })
            }
            is FeedbackResult.Error -> {
                put(pageBlock("note") { put("icon", "shield"); put("text", result.message) })
            }
            null -> Unit
        }
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "تخصيص الواجهة" else "UI Customizer",
        subtitle = if (isArabic) "اقتراحات ذكية بموافقتك" else "AI-assisted adjustments",
        blocks = blocks
    )
}

@Composable
fun HtmlFeedbackScreen(
    viewModel: DashboardViewModel,
    isArabic: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

    var isLoading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FeedbackResult?>(null) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }
    var remaining by remember { mutableIntStateOf(RateLimiter.getRemainingCount(context)) }
    var resetSecs by remember { mutableLongStateOf(RateLimiter.getResetSeconds(context)) }
    var clearDraftSignal by remember { mutableIntStateOf(0) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastSignal by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            remaining = RateLimiter.getRemainingCount(context)
            resetSecs = RateLimiter.getResetSeconds(context)
            delay(1000)
        }
    }

    val payload = remember(isArabic, remaining, resetSecs, isLoading, result, selectedKeys) {
        buildFeedbackPagePayload(isArabic, remaining, resetSecs, isLoading, result, selectedKeys)
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_feedback_screen",
        contentDescription = if (isArabic) "تخصيص الواجهة" else "UI Customizer",
        onBack = onBack,
        clearDraftSignal = clearDraftSignal,
        toastMessage = toastMsg,
        toastSignal = toastSignal,
        onInput = { action, value ->
            if (action == "submit_feedback") {
                val trimmed = value.trim().take(300)
                val blocked = remaining == 0 && resetSecs > 0
                if (trimmed.isBlank()) {
                    toastMsg = if (isArabic) "اكتب وصف التعديل أولاً" else "Enter a request first"
                    toastSignal++
                } else if (!blocked && !isLoading) {
                    isLoading = true
                    result = null
                    selectedKeys = emptySet()
                    scope.launch {
                        result = viewModel.submitFeedback(trimmed)
                        remaining = RateLimiter.getRemainingCount(context)
                        resetSecs = RateLimiter.getResetSeconds(context)
                        isLoading = false
                    }
                }
            }
        },
        onAction = { action ->
            when {
                action.startsWith("toggle_change:") -> {
                    val key = action.removePrefix("toggle_change:")
                    selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                }
                action == "apply_selected" -> {
                    val success = result as? FeedbackResult.Success ?: return@NativePageScaffold
                    val toApply = success.changes.filter { it.key in selectedKeys }
                    if (toApply.isNotEmpty()) {
                        viewModel.applyUIChanges(toApply)
                        result = null
                        selectedKeys = emptySet()
                        clearDraftSignal++
                        toastMsg = if (isArabic) "تم تطبيق التعديلات المحددة" else "Selected changes applied"
                        toastSignal++
                    }
                }
                action == "reset_defaults" -> {
                    viewModel.resetUIToDefaults()
                    toastMsg = if (isArabic) "تمت إعادة الواجهة للافتراضي" else "UI reset to defaults"
                    toastSignal++
                }
            }
        }
    )
}
