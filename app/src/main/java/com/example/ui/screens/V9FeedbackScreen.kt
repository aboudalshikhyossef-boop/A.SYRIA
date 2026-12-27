package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.adaptive.FeedbackResult
import com.example.adaptive.RateLimiter
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun formatV9Countdown(secs: Long): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    val s = secs % 60
    return if (h > 0) "${h}h ${m}m ${s}s" else "${m}m ${s}s"
}

@Composable
fun V9FeedbackScreen(
    viewModel: DashboardViewModel,
    isArabic: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var requestDraft by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FeedbackResult?>(null) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }
    var remaining by remember { mutableIntStateOf(RateLimiter.getRemainingCount(context)) }
    var resetSecs by remember { mutableLongStateOf(RateLimiter.getResetSeconds(context)) }
    var toastMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            remaining = RateLimiter.getRemainingCount(context)
            resetSecs = RateLimiter.getResetSeconds(context)
            delay(1000)
        }
    }

    val isBlocked = remaining == 0 && resetSecs > 0

    V9PageScaffold(
        title = if (isArabic) "تخصيص الواجهة" else "UI Customizer",
        subtitle = if (isArabic) "اقتراحات ذكية بموافقتك" else "AI-assisted adjustments",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_feedback_screen",
        toastMessage = toastMsg,
        onDismissToast = { toastMsg = null }
    ) {
        item(key = "fb_intro") {
            V9NoteCard(
                icon = V9IconType.SPARK,
                title = if (isArabic) "تخصيص الواجهة" else "UI Customizer",
                text = if (isArabic) {
                    "اكتب التعديل الذي تريده بكلماتك. سيقترح الذكاء الاصطناعي التعديلات وأنت تؤكد تطبيقها."
                } else {
                    "Describe what you want changed. AI proposes edits and you confirm before applying."
                }
            )
        }
        item(key = "fb_quota") {
            V9NoteCard(
                icon = if (isBlocked) V9IconType.CLOCK else V9IconType.SPARK,
                title = if (isBlocked) {
                    if (isArabic) "تم بلوغ الحد المؤقت" else "Rate limit reached"
                } else {
                    if (isArabic) "الطلبات المتبقية" else "Requests remaining"
                },
                text = if (isBlocked) {
                    if (isArabic) "إعادة التعيين خلال ${formatV9Countdown(resetSecs)}"
                    else "Resets in ${formatV9Countdown(resetSecs)}"
                } else {
                    "$remaining / 5"
                }
            )
        }
        item(key = "fb_field") {
            V9GlassTextField(
                value = requestDraft,
                onValueChange = { requestDraft = it },
                enabled = !isBlocked && !isLoading,
                singleLine = false,
                minLines = 4,
                maxLength = 300,
                label = if (isArabic) "وصف التعديل المطلوب (حتى 300 حرف)" else "Requested change (max 300 chars)",
                placeholder = if (isArabic) "مثال: أريد خطاً أكبر، أو تبديل المظهر إلى العنبر..."
                else "Example: Larger text, switch to amber theme...",
                modifier = Modifier.testTag("v9_feedback_input")
            )
        }
        item(key = "fb_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                V9ActionPill(
                    label = if (isLoading) {
                        if (isArabic) "جارٍ التحليل..." else "Analyzing..."
                    } else {
                        if (isArabic) "تحليل الطلب" else "Analyze request"
                    },
                    isActive = !isBlocked && !isLoading && requestDraft.isNotBlank(),
                    enabled = !isBlocked && !isLoading,
                    onClick = {
                        val trimmed = requestDraft.trim().take(300)
                        if (trimmed.isBlank()) {
                            toastMsg = if (isArabic) "اكتب وصف التعديل أولاً" else "Enter a request first"
                        } else if (!isBlocked && !isLoading) {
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
                    },
                    modifier = Modifier.weight(1f).testTag("v9_feedback_submit")
                )
                V9ActionPill(
                    label = if (isArabic) "إعادة الافتراضي" else "Reset defaults",
                    onClick = {
                        viewModel.resetUIToDefaults()
                        toastMsg = if (isArabic) "تمت إعادة الواجهة للافتراضي" else "UI reset to defaults"
                    }
                )
            }
        }

        when (val res = result) {
            is FeedbackResult.Success -> {
                item(key = "fb_changes_label") {
                    V9SectionLabel(if (isArabic) "التغييرات المقترحة" else "Proposed changes")
                }
                items(items = res.changes, key = { it.key }) { change ->
                    val selected = change.key in selectedKeys
                    V9PageRowCard(
                        icon = if (selected) V9IconType.CHECK else V9IconType.SETTINGS,
                        title = change.label,
                        subtitle = change.preview.ifBlank { change.key },
                        isChecked = selected,
                        onClick = {
                            selectedKeys = if (selected) selectedKeys - change.key else selectedKeys + change.key
                        }
                    )
                }
                item(key = "fb_apply") {
                    V9ActionPill(
                        label = if (isArabic) "تطبيق المحدد (${selectedKeys.size})"
                        else "Apply selected (${selectedKeys.size})",
                        isActive = selectedKeys.isNotEmpty(),
                        enabled = selectedKeys.isNotEmpty(),
                        onClick = {
                            val toApply = res.changes.filter { it.key in selectedKeys }
                            if (toApply.isNotEmpty()) {
                                viewModel.applyUIChanges(toApply)
                                result = null
                                selectedKeys = emptySet()
                                requestDraft = ""
                                toastMsg = if (isArabic) "تم تطبيق التعديلات المحددة" else "Selected changes applied"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is FeedbackResult.RateLimited -> {
                item(key = "fb_limited") {
                    V9NoteCard(
                        icon = V9IconType.CLOCK,
                        text = if (isArabic) "الحد الأقصى للطلبات مكتمل. يُعاد تعيينه خلال ${formatV9Countdown(res.resetSeconds)}"
                        else "Request limit reached. Resets in ${formatV9Countdown(res.resetSeconds)}"
                    )
                }
            }
            is FeedbackResult.Empty -> {
                item(key = "fb_empty") {
                    V9NoteCard(icon = V9IconType.INFO, text = res.message)
                }
            }
            is FeedbackResult.Error -> {
                item(key = "fb_err") {
                    V9NoteCard(icon = V9IconType.ALERT, text = res.message)
                }
            }
            null -> Unit
        }
    }
}
