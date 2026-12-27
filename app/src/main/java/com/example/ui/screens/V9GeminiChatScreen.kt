package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adaptive.UIConfig
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9BubbleShapeAssistant
import com.example.ui.v9.V9BubbleShapeUser
import com.example.ui.v9.V9EmptyState
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9HeroCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.GeminiChatViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatV9ChatTime(ts: Long, is12HourFormat: Boolean): String =
    SimpleDateFormat(if (is12HourFormat) "hh:mm a" else "HH:mm", Locale.getDefault()).format(Date(ts))

private fun formatV9SessionDate(ts: Long, is12HourFormat: Boolean): String =
    SimpleDateFormat(if (is12HourFormat) "MM/dd · hh:mm a" else "MM/dd · HH:mm", Locale.getDefault()).format(Date(ts))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V9GeminiChatScreen(
    viewModel: GeminiChatViewModel,
    uiConfig: UIConfig,
    isArabic: Boolean,
    onBack: () -> Unit,
    hasApiKey: Boolean = true,
    initialDraft: String? = null,
    onConsumeInitialDraft: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onSaveToVault: ((title: String, text: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalV9Palette.current
    val messages by viewModel.messages.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val currentSessionId by viewModel.currentSessionId.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isTyping by viewModel.isTyping.collectAsState()
    val lastError by viewModel.lastError.collectAsState()

    var confirmingClear by remember { mutableStateOf(false) }
    var showSessionsPanel by remember { mutableStateOf(false) }
    var showSearchPanel by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val activeSessionTitle = remember(sessions, currentSessionId, isArabic) {
        sessions.firstOrNull { it.id == currentSessionId }?.title
            ?.takeIf { it.isNotBlank() }
            ?: if (isArabic) "محادثة مع Gemini" else "Gemini assistant"
    }
    val sessionTitlesById = remember(sessions) {
        sessions.associate { it.id to it.title }
    }

    LaunchedEffect(Unit) {
        viewModel.runBackgroundAnalysis(uiConfig)
    }

    LaunchedEffect(initialDraft) {
        if (!initialDraft.isNullOrBlank()) {
            draft = initialDraft
            onConsumeInitialDraft()
        }
    }

    LaunchedEffect(messages.size, isTyping, isImeVisible, showSessionsPanel, showSearchPanel) {
        if (!showSessionsPanel && !showSearchPanel) {
            val lastIndex = listState.layoutInfo.totalItemsCount - 1
            if (lastIndex >= 0 && (messages.isNotEmpty() || isTyping)) {
                runCatching { listState.animateScrollToItem(lastIndex) }
            }
        }
    }

    val starterPrompts = remember(isArabic) {
        if (isArabic) {
            listOf(
                "كيف أميّز رسائل التصيد الاحتيالي؟",
                "اشرح لي التشفير من طرف إلى طرف ببساطة",
                "خطوات سريعة لحماية حساباتي اليوم"
            )
        } else {
            listOf(
                "How do I spot a phishing message?",
                "Explain end-to-end encryption simply",
                "Quick steps to secure my accounts today"
            )
        }
    }

    fun sendCurrentDraft() {
        val trimmed = draft.trim()
        if (trimmed.isNotEmpty() && !isTyping) {
            draft = ""
            confirmingClear = false
            showSessionsPanel = false
            showSearchPanel = false
            viewModel.sendMessage(trimmed, uiConfig)
        }
    }

    V9PageScaffold(
        title = if (isArabic) "المساعد" else "Assistant",
        subtitle = activeSessionTitle,
        isArabic = isArabic,
        onBack = {
            when {
                showSearchPanel -> {
                    showSearchPanel = false
                    viewModel.updateSearchQuery("")
                }
                showSessionsPanel -> showSessionsPanel = false
                confirmingClear -> confirmingClear = false
                else -> onBack()
            }
        },
        testTag = "v9_chat_screen",
        toastMessage = toastMessage,
        onDismissToast = { toastMessage = null },
        listState = listState,
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V9GlassTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = if (isArabic) "اكتب رسالتك..." else "Type your message...",
                    enabled = !isTyping,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendCurrentDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("v9_chat_input")
                )
                V9ActionPill(
                    label = if (isArabic) "إرسال" else "Send",
                    isActive = draft.isNotBlank() && !isTyping,
                    enabled = draft.isNotBlank() && !isTyping,
                    onClick = ::sendCurrentDraft,
                    modifier = Modifier.testTag("v9_chat_send")
                )
            }
        }
    ) {
        if (!hasApiKey) {
            item(key = "chat_missing_key_banner") {
                V9NoteCard(
                    icon = V9IconType.KEY,
                    title = if (isArabic) "مفتاح Gemini غير مضاف" else "Gemini API key not configured",
                    text = if (isArabic) {
                        "أضف مفتاح Gemini في الإعدادات لتفعيل المحادثة الذكية والتحليل المتقدم."
                    } else {
                        "Add your Gemini API key in Settings to enable smart replies and deep review."
                    }
                )
            }
            item(key = "chat_missing_key_cta") {
                V9ActionPill(
                    label = if (isArabic) "فتح الإعدادات لإضافة المفتاح" else "Open Settings to Add Key",
                    isActive = true,
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("v9_chat_open_settings")
                )
            }
        }

        item(key = "chat_top_toolbar") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "المحادثات (${sessions.size.coerceAtLeast(1)})" else "Chats (${sessions.size.coerceAtLeast(1)})",
                    isActive = showSessionsPanel,
                    onClick = {
                        showSessionsPanel = !showSessionsPanel
                        if (showSessionsPanel) showSearchPanel = false
                        confirmingClear = false
                    },
                    modifier = Modifier.testTag("v9_chat_sessions_btn")
                )
                V9ActionPill(
                    label = if (isArabic) "+ محادثة جديدة" else "+ New chat",
                    onClick = {
                        viewModel.createNewSession(isArabic)
                        showSessionsPanel = false
                        showSearchPanel = false
                        confirmingClear = false
                        toastMessage = if (isArabic) "تم فتح محادثة جديدة." else "Started a new chat."
                    },
                    modifier = Modifier.testTag("v9_chat_new_session_btn")
                )
                V9ActionPill(
                    label = if (isArabic) "بحث" else "Search",
                    isActive = showSearchPanel,
                    onClick = {
                        showSearchPanel = !showSearchPanel
                        if (showSearchPanel) {
                            showSessionsPanel = false
                        } else {
                            viewModel.updateSearchQuery("")
                        }
                        confirmingClear = false
                    },
                    modifier = Modifier.testTag("v9_chat_search_btn")
                )
                if (messages.isNotEmpty() && !showSessionsPanel && !showSearchPanel) {
                    V9ActionPill(
                        label = if (isArabic) "مسح" else "Clear",
                        onClick = { confirmingClear = !confirmingClear },
                        modifier = Modifier.testTag("v9_chat_clear")
                    )
                }
            }
        }

        if (showSearchPanel) {
            item(key = "chat_search_input") {
                V9GlassTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    label = if (isArabic) "ابحث في كل المحادثات" else "Search all conversations",
                    placeholder = if (isArabic) "كلمة مفتاحية من سجل المحادثات..." else "Keyword across all saved chats...",
                    trailing = if (searchQuery.isNotBlank()) {
                        {
                            Text(
                                text = if (isArabic) "مسح" else "Clear",
                                color = palette.t2,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { viewModel.updateSearchQuery("") }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    } else null,
                    modifier = Modifier.testTag("v9_chat_search_input")
                )
            }
            if (searchQuery.isBlank()) {
                item(key = "chat_search_hint") {
                    V9NoteCard(
                        icon = V9IconType.INFO,
                        text = if (isArabic) {
                            "اكتب أي عبارة للبحث في جميع جلسات المحادثة المحفوظة والانتقال إليها مباشرة."
                        } else {
                            "Type a phrase to search across every saved chat session and jump to it."
                        }
                    )
                }
            } else if (searchResults.isEmpty()) {
                item(key = "chat_search_empty") {
                    V9EmptyState(
                        text = if (isArabic) "لا توجد رسائل مطابقة في السجل." else "No matching messages found."
                    )
                }
            } else {
                item(key = "chat_search_count") {
                    V9SectionLabel(
                        if (isArabic) "النتائج (${searchResults.size})" else "Matches (${searchResults.size})"
                    )
                }
                items(items = searchResults, key = { "search_${it.id}" }) { match ->
                    val sessionTitle = sessionTitlesById[match.sessionId]
                        ?: if (isArabic) "محادثة محفوظة" else "Saved chat"
                    val roleLabel = if (match.role.equals("user", ignoreCase = true)) {
                        if (isArabic) "أنت" else "You"
                    } else {
                        "Gemini"
                    }
                    V9PageRowCard(
                        icon = V9IconType.CHAT,
                        title = sessionTitle,
                        subtitle = "$roleLabel · ${formatV9SessionDate(match.timestamp, uiConfig.is12HourFormat)}\n${match.content}",
                        badge = if (isArabic) "فتح" else "Open",
                        onClick = {
                            viewModel.switchSession(match.sessionId)
                            showSearchPanel = false
                            viewModel.updateSearchQuery("")
                        },
                        modifier = Modifier.testTag("v9_chat_search_hit_${match.id}")
                    )
                }
            }
            return@V9PageScaffold
        }

        if (showSessionsPanel) {
            item(key = "chat_sessions_header") {
                V9SectionLabel(
                    if (isArabic) "المحادثات المحفوظة (${sessions.size})"
                    else "Saved Conversations (${sessions.size})"
                )
            }
            if (sessions.isEmpty()) {
                item(key = "chat_sessions_empty") {
                    V9EmptyState(
                        text = if (isArabic) "لا توجد محادثات أخرى بعد." else "No other saved chats yet."
                    )
                }
            } else {
                items(items = sessions, key = { "session_${it.id}" }) { session ->
                    val isCurrent = session.id == currentSessionId
                    V9PageRowCard(
                        icon = V9IconType.CHAT,
                        title = session.title,
                        subtitle = formatV9SessionDate(session.updatedAt, uiConfig.is12HourFormat),
                        badge = if (isCurrent) {
                            if (isArabic) "الحالية" else "Active"
                        } else {
                            if (isArabic) "فتح" else "Open"
                        },
                        isChecked = isCurrent,
                        isExpanded = sessions.size > 1 && isCurrent,
                        detailActionLabel = if (sessions.size > 1 && isCurrent) {
                            if (isArabic) "حذف هذه المحادثة" else "Delete this chat"
                        } else null,
                        onDetailAction = if (sessions.size > 1 && isCurrent) {
                            {
                                viewModel.deleteSession(session.id, isArabic)
                                toastMessage = if (isArabic) "تم حذف المحادثة." else "Conversation deleted."
                            }
                        } else null,
                        onClick = {
                            viewModel.switchSession(session.id)
                            showSessionsPanel = false
                        },
                        modifier = Modifier.testTag("v9_chat_session_${session.id}")
                    )
                }
            }
            return@V9PageScaffold
        }

        if (confirmingClear) {
            item(key = "chat_confirm_clear") {
                V9NoteCard(
                    icon = V9IconType.DELETE,
                    title = if (isArabic) "مسح هذه المحادثة؟" else "Clear this conversation?",
                    text = if (isArabic) {
                        "سيتم حذف رسائل هذه الجلسة فقط مع بقاء المحادثات الأخرى محفوظة."
                    } else {
                        "Only messages in the current chat will be deleted; other saved chats stay intact."
                    }
                )
            }
            item(key = "chat_confirm_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V9ActionPill(
                        label = if (isArabic) "إلغاء" else "Cancel",
                        onClick = { confirmingClear = false },
                        modifier = Modifier.weight(1f)
                    )
                    V9ActionPill(
                        label = if (isArabic) "تأكيد المسح" else "Clear",
                        isActive = true,
                        onClick = {
                            viewModel.clearHistory()
                            confirmingClear = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (messages.isEmpty() && !isTyping && lastError == null) {
            item(key = "chat_hero") {
                V9HeroCard(
                    icon = V9IconType.CHAT,
                    title = "A.SYRIA",
                    subtitle = if (isArabic) "المساعد الذكي" else "AI Assistant",
                    description = if (isArabic) {
                        "اسأل بالعربية أو الإنجليزية في الأمان الرقمي والخصوصية."
                    } else {
                        "Ask anything about digital security, privacy, or everyday clarity."
                    }
                )
            }
            starterPrompts.forEachIndexed { idx, prompt ->
                val promptIcon = when (idx) {
                    0 -> V9IconType.ALERT
                    1 -> V9IconType.LOCK
                    else -> V9IconType.SPARK
                }
                item(key = "chat_prompt_$idx") {
                    V9PageRowCard(
                        icon = promptIcon,
                        title = prompt,
                        subtitle = if (isArabic) "اضغط لإرسال السؤال" else "Tap to send",
                        onClick = {
                            if (!isTyping) viewModel.sendMessage(prompt, uiConfig)
                        },
                        modifier = Modifier.testTag("v9_chat_prompt_$idx")
                    )
                }
            }
        } else {
            items(items = messages, key = { it.id }) { msg ->
                val isUser = msg.role.equals("user", ignoreCase = true)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    V9ChatBubble(
                        text = msg.content,
                        meta = formatV9ChatTime(msg.timestamp, uiConfig.is12HourFormat),
                        isUser = isUser
                    )
                    if (!isUser) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "نسخ" else "Copy",
                                onClick = {
                                    clipboard.setText(AnnotatedString(msg.content))
                                    toastMessage = if (isArabic) "تم نسخ الرد." else "Reply copied."
                                },
                                modifier = Modifier.testTag("v9_chat_copy_${msg.id}")
                            )
                            V9ActionPill(
                                label = if (isArabic) "مشاركة" else "Share",
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg.content)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, null))
                                    }
                                },
                                modifier = Modifier.testTag("v9_chat_share_${msg.id}")
                            )
                            if (onSaveToVault != null) {
                                V9ActionPill(
                                    label = if (isArabic) "للخزينة" else "Vault",
                                    onClick = {
                                        val firstLine = msg.content
                                            .lineSequence()
                                            .map { it.trim() }
                                            .firstOrNull { it.isNotEmpty() }
                                            ?.take(48)
                                            ?: if (isArabic) "رد المساعد" else "AI Note"
                                        onSaveToVault(firstLine, msg.content)
                                    },
                                    modifier = Modifier.testTag("v9_chat_vault_${msg.id}")
                                )
                            }
                        }
                    }
                }
            }
            if (!lastError.isNullOrBlank()) {
                item(key = "chat_error") {
                    V9NoteCard(
                        icon = V9IconType.ALERT,
                        title = if (isArabic) "تعذّر الاتصال" else "Connection failed",
                        text = lastError.orEmpty()
                    )
                }
                item(key = "chat_retry") {
                    V9ActionPill(
                        label = if (isArabic) "إعادة المحاولة" else "Retry",
                        isActive = true,
                        onClick = { viewModel.retryLastMessage(uiConfig) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (isTyping) {
                item(key = "chat_typing") {
                    V9ChatBubble(
                        text = if (isArabic) "جارٍ كتابة الإجابة..." else "Thinking...",
                        meta = "",
                        isUser = false
                    )
                }
            }
        }
    }
}

@Composable
private fun V9ChatBubble(
    text: String,
    meta: String,
    isUser: Boolean
) {
    val palette = LocalV9Palette.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        V9GlassSurface(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = if (isUser) V9BubbleShapeUser else V9BubbleShapeAssistant,
            borderWidth = 1.05.dp,
            activeTintColor = if (isUser) palette.a.copy(alpha = 0.22f) else null,
            bottomGlowColor = if (isUser) palette.b else palette.c
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = text,
                    color = if (isUser) palette.t1 else palette.ink,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = meta,
                        color = palette.soft.copy(alpha = 0.78f),
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}
