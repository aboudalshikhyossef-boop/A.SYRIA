package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.adaptive.UIConfig
import com.example.data.chat.ChatMessage
import com.example.ui.viewmodel.GeminiChatViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatChatTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

internal fun buildChatPagePayload(
    isArabic: Boolean,
    messages: List<ChatMessage>,
    isTyping: Boolean,
    lastError: String?,
    confirmingClear: Boolean
): JSONObject {
    val blocks = JSONArray().apply {
        if (confirmingClear) {
            put(
                pageBlock("note") {
                    put("icon", "del")
                    put("title", if (isArabic) "مسح المحادثة؟" else "Clear conversation?")
                    put(
                        "text",
                        if (isArabic) "سيتم حذف جميع الرسائل المحفوظة في سجل المحادثة."
                        else "All saved messages in chat history will be deleted."
                    )
                }
            )
            put(
                pageBlock("actions") {
                    put("items", JSONArray().apply {
                        put(pageActionBtn(if (isArabic) "إلغاء" else "Cancel", "cancel_clear"))
                        put(pageActionBtn(if (isArabic) "تأكيد المسح" else "Clear", "confirm_clear"))
                    })
                }
            )
        } else if (messages.isNotEmpty()) {
            put(
                pageBlock("actions") {
                    put("items", JSONArray().apply {
                        put(pageActionBtn(if (isArabic) "مسح المحادثة" else "Clear chat", "ask_clear"))
                    })
                }
            )
        }

        if (messages.isEmpty() && !isTyping && lastError == null) {
            put(
                pageBlock("hero") {
                    put("icon", "chat")
                    put("title", "A.SYRIA")
                    put("subtitle", if (isArabic) "المساعد الذكي" else "AI Assistant")
                    put(
                        "description",
                        if (isArabic) "اسأل بالعربية أو الإنجليزية في الأمان الرقمي والخصوصية."
                        else "Ask anything about digital security, privacy, or everyday clarity."
                    )
                }
            )
            val prompts = if (isArabic) {
                listOf(
                    "prompt_1" to "كيف أميّز رسائل التصيد الاحتيالي؟",
                    "prompt_2" to "اشرح لي التشفير من طرف إلى طرف ببساطة",
                    "prompt_3" to "خطوات سريعة لحماية حساباتي اليوم"
                )
            } else {
                listOf(
                    "prompt_1" to "How do I spot a phishing message?",
                    "prompt_2" to "Explain end-to-end encryption simply",
                    "prompt_3" to "Quick steps to secure my accounts today"
                )
            }
            prompts.forEach { (id, text) ->
                put(
                    pageBlock("row") {
                        put("icon", "chat")
                        put("title", text)
                        put("subtitle", if (isArabic) "اضغط لإرسال السؤال" else "Tap to send")
                        put("action", "prompt:$id")
                    }
                )
            }
        } else {
            messages.forEach { msg ->
                val isUser = msg.role.equals("user", ignoreCase = true)
                put(
                    pageBlock("chat_bubble") {
                        put("role", if (isUser) "user" else "assistant")
                        put("text", msg.content)
                        put("meta", formatChatTime(msg.timestamp))
                    }
                )
            }
            if (!lastError.isNullOrBlank()) {
                put(
                    pageBlock("note") {
                        put("icon", "shield")
                        put("title", if (isArabic) "تعذّر الاتصال" else "Connection failed")
                        put("text", lastError)
                    }
                )
                put(
                    pageBlock("actions") {
                        put("items", JSONArray().apply {
                            put(pageActionBtn(if (isArabic) "إعادة المحاولة" else "Retry", "retry_last"))
                        })
                    }
                )
            }
            if (isTyping) {
                put(
                    pageBlock("chat_bubble") {
                        put("role", "assistant")
                        put("text", if (isArabic) "جارٍ كتابة الإجابة..." else "Thinking...")
                        put("meta", "")
                    }
                )
            }
        }
    }

    val composer = JSONObject().apply {
        put("action", "send_chat")
        put("placeholder", if (isArabic) "اكتب رسالتك..." else "Type your message...")
        put("sendLabel", if (isArabic) "إرسال" else "Send")
        put("disabled", isTyping)
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "المساعد" else "Assistant",
        subtitle = if (isArabic) "محادثة مع Gemini" else "Gemini assistant",
        blocks = blocks,
        composer = composer,
        scrollToBottom = messages.isNotEmpty() || isTyping
    )
}

@Composable
fun HtmlGeminiChatScreen(
    viewModel: GeminiChatViewModel,
    uiConfig: UIConfig,
    isArabic: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val messages by viewModel.messages.collectAsState()
    val isTyping by viewModel.isTyping.collectAsState()
    val lastError by viewModel.lastError.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    var confirmingClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.runBackgroundAnalysis(uiConfig)
    }

    val starterMap = remember(isArabic) {
        if (isArabic) {
            mapOf(
                "prompt_1" to "كيف أميّز رسائل التصيد الاحتيالي؟",
                "prompt_2" to "اشرح لي التشفير من طرف إلى طرف ببساطة",
                "prompt_3" to "خطوات سريعة لحماية حساباتي اليوم"
            )
        } else {
            mapOf(
                "prompt_1" to "How do I spot a phishing message?",
                "prompt_2" to "Explain end-to-end encryption simply",
                "prompt_3" to "Quick steps to secure my accounts today"
            )
        }
    }

    val payload = remember(isArabic, messages, isTyping, lastError, confirmingClear) {
        buildChatPagePayload(isArabic, messages, isTyping, lastError, confirmingClear)
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_gemini_chat_screen",
        contentDescription = if (isArabic) "المساعد الذكي" else "Gemini Assistant",
        onBack = {
            if (confirmingClear) confirmingClear = false else onBack()
        },
        onInput = { action, value ->
            if (action == "send_chat") {
                val trimmed = value.trim()
                if (trimmed.isNotEmpty() && !isTyping) {
                    confirmingClear = false
                    viewModel.sendMessage(trimmed, uiConfig)
                }
            }
        },
        onAction = { action ->
            when {
                action == "ask_clear" -> confirmingClear = true
                action == "cancel_clear" -> confirmingClear = false
                action == "confirm_clear" -> {
                    viewModel.clearHistory()
                    confirmingClear = false
                }
                action == "retry_last" -> viewModel.retryLastMessage(uiConfig)
                action.startsWith("prompt:") -> {
                    val prompt = starterMap[action.removePrefix("prompt:")] ?: return@NativePageScaffold
                    if (!isTyping) viewModel.sendMessage(prompt, uiConfig)
                }
            }
        }
    )
}
