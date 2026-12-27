package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.adaptive.UIConfig
import com.example.data.SovereignDataStore
import com.example.data.chat.ChatMessage
import com.example.data.chat.ChatSession
import com.example.data.database.AppDatabase
import com.example.data.remote.GeminiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class GeminiChatViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val dao = db.chatMessageDao()
    private val dataStore = SovereignDataStore(application)
    private val gemini = GeminiRepository()
    private val sessionPrefs = application.getSharedPreferences(SESSION_PREFS_NAME, Context.MODE_PRIVATE)

    private val _currentSessionId = MutableStateFlow(
        sessionPrefs.getString(KEY_ACTIVE_SESSION_ID, DEFAULT_SESSION_ID).orEmpty().ifBlank { DEFAULT_SESSION_ID }
    )
    val currentSessionId: StateFlow<String> = _currentSessionId.asStateFlow()

    val sessions: StateFlow<List<ChatSession>> = dao.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val messages: StateFlow<List<ChatMessage>> = _currentSessionId
        .flatMapLatest { sessionId -> dao.observeBySession(sessionId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<ChatMessage>> = _searchQuery
        .flatMapLatest { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                flowOf(emptyList())
            } else {
                dao.searchMessages(escapeLikeWildcards(trimmed))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var lastFailedPrompt: String? = null
    private val _geminiKey = MutableStateFlow("")

    private var analysisJob: Job? = null
    private var sendJob: Job? = null
    private var isClearingHistory = false

    init {
        viewModelScope.launch {
            dataStore.migrateLegacyGeminiApiKey()
            dataStore.geminiApiKey.collect { _geminiKey.value = it }
        }
        viewModelScope.launch(Dispatchers.IO) {
            ensureSessionExists(_currentSessionId.value, isArabicDefault = true)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun createNewSession(isArabic: Boolean) {
        if (isClearingHistory) return
        val pendingSend = sendJob
        sendJob = null
        val newId = UUID.randomUUID().toString()
        val title = if (isArabic) DEFAULT_TITLE_AR else DEFAULT_TITLE_EN
        val now = System.currentTimeMillis()
        sessionPrefs.edit().putString(KEY_ACTIVE_SESSION_ID, newId).apply()
        _lastError.value = null
        lastFailedPrompt = null
        _isTyping.value = false
        _currentSessionId.value = newId

        viewModelScope.launch(Dispatchers.IO) {
            pendingSend?.cancelAndJoin()
            dao.upsertSession(ChatSession(id = newId, title = title, createdAt = now, updatedAt = now))
        }
    }

    fun switchSession(sessionId: String) {
        if (sessionId.isBlank() || sessionId == _currentSessionId.value || isClearingHistory) return
        val pendingSend = sendJob
        sendJob = null
        sessionPrefs.edit().putString(KEY_ACTIVE_SESSION_ID, sessionId).apply()
        _lastError.value = null
        lastFailedPrompt = null
        _isTyping.value = false
        _currentSessionId.value = sessionId
        viewModelScope.launch(Dispatchers.IO) {
            pendingSend?.cancelAndJoin()
            ensureSessionExists(sessionId, isArabicDefault = true)
        }
    }

    fun deleteSession(sessionId: String, isArabic: Boolean) {
        if (isClearingHistory) return
        val isDeletingCurrent = sessionId == _currentSessionId.value
        val pendingSend = if (isDeletingCurrent) sendJob.also { sendJob = null } else null

        viewModelScope.launch(Dispatchers.IO) {
            pendingSend?.cancelAndJoin()
            dao.clearSession(sessionId)
            dao.deleteSessionById(sessionId)
            if (isDeletingCurrent) {
                val remaining = dao.observeSessions().first()
                val nextSession = remaining.firstOrNull() ?: run {
                    val freshId = UUID.randomUUID().toString()
                    val now = System.currentTimeMillis()
                    ChatSession(
                        id = freshId,
                        title = if (isArabic) DEFAULT_TITLE_AR else DEFAULT_TITLE_EN,
                        createdAt = now,
                        updatedAt = now
                    ).also { dao.upsertSession(it) }
                }
                sessionPrefs.edit().putString(KEY_ACTIVE_SESSION_ID, nextSession.id).apply()
                _lastError.value = null
                lastFailedPrompt = null
                _isTyping.value = false
                _currentSessionId.value = nextSession.id
            }
        }
    }

    fun sendMessage(text: String, uiConfig: UIConfig? = null) {
        dispatchMessage(text, uiConfig, persistUserMessage = true)
    }

    /** Retry the last failed prompt without inserting a duplicate user message. */
    fun retryLastMessage(uiConfig: UIConfig? = null) {
        val prompt = lastFailedPrompt ?: return
        dispatchMessage(prompt, uiConfig, persistUserMessage = false)
    }

    private fun dispatchMessage(
        text: String,
        uiConfig: UIConfig?,
        persistUserMessage: Boolean
    ) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || isClearingHistory || _isTyping.value) return

        val targetSessionId = _currentSessionId.value
        _isTyping.value = true
        _lastError.value = null
        if (persistUserMessage) lastFailedPrompt = trimmed

        sendJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                touchSessionWithPrompt(targetSessionId, trimmed)
                if (persistUserMessage) {
                    dao.insert(ChatMessage(role = "user", content = trimmed, sessionId = targetSessionId))
                }

                val key = dataStore.geminiApiKey.first().also { _geminiKey.value = it }
                if (key.isBlank()) {
                    dao.insert(
                        ChatMessage(
                            role = "assistant",
                            content = "No Gemini API key detected. Head to Settings and add your key to activate me.",
                            sessionId = targetSessionId
                        )
                    )
                    touchSessionTimestamp(targetSessionId)
                    lastFailedPrompt = null
                    return@launch
                }

                val history = dao.getRecentForSession(targetSessionId, 12)
                    .reversed()
                    .filter { it.role == "user" || it.role == "assistant" }
                    .map { it.role to it.content }

                val reply = gemini.chat(
                    systemPrompt = buildSystemPrompt(uiConfig),
                    history = history,
                    apiKey = key
                )
                dao.insert(ChatMessage(role = "assistant", content = reply, sessionId = targetSessionId))
                touchSessionTimestamp(targetSessionId)
                lastFailedPrompt = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _lastError.value = error.message?.take(180)
                    ?: "The request could not be completed. Please try again."
            } finally {
                _isTyping.value = false
            }
        }
    }

    fun runBackgroundAnalysis(uiConfig: UIConfig) {
        if (isClearingHistory || _isTyping.value || analysisJob?.isActive == true) return
        val targetSessionId = _currentSessionId.value
        analysisJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = dataStore.geminiApiKey.first().also { _geminiKey.value = it }
                if (key.isBlank()) return@launch

                val recent = dao.getRecentForSession(targetSessionId, 6)
                if (recent.any { it.role == "suggestion" }) return@launch
                if (targetSessionId != DEFAULT_SESSION_ID && recent.isEmpty()) return@launch

                val insight = gemini.generateText(
                    systemInstruction = """You are an intelligent UI advisor embedded in A.SYRIA, a sovereign privacy-first app.
  Analyse the provided configuration and write ONE short, proactive suggestion (2-3 sentences max).
  Start with "I noticed..." and end with a clear, specific question asking if the user wants you to apply the change.
  Be warm, direct, and useful. Plain conversational text only — no JSON, no markdown, no lists.""",
                    input = "Config — accent: ${uiConfig.accentColor}, " +
                        "compact: ${uiConfig.compactMode}, " +
                        "fontSize: ${uiConfig.fontSize}sp, " +
                        "cardStyle: ${uiConfig.cardStyle}, " +
                        "animations: ${uiConfig.animationsEnabled}",
                    apiKey = key
                )
                ensureSessionExists(targetSessionId, isArabicDefault = true)
                dao.insert(ChatMessage(role = "suggestion", content = insight, sessionId = targetSessionId))
                touchSessionTimestamp(targetSessionId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort analysis; a later explicit attempt may retry.
            }
        }
    }

    fun clearHistory() {
        if (isClearingHistory) return
        isClearingHistory = true
        _lastError.value = null
        lastFailedPrompt = null
        val targetSessionId = _currentSessionId.value
        val pendingSend = sendJob
        val pendingAnalysis = analysisJob
        sendJob = null
        analysisJob = null

        viewModelScope.launch(Dispatchers.IO) {
            try {
                pendingSend?.cancelAndJoin()
                pendingAnalysis?.cancelAndJoin()
                dao.clearSession(targetSessionId)
                touchSessionTimestamp(targetSessionId)
            } finally {
                _isTyping.value = false
                isClearingHistory = false
            }
        }
    }

    private suspend fun ensureSessionExists(sessionId: String, isArabicDefault: Boolean) {
        if (dao.getSessionById(sessionId) != null) return
        val now = System.currentTimeMillis()
        val fallbackTitle = when {
            sessionId == DEFAULT_SESSION_ID && isArabicDefault -> "المحادثة الرئيسية"
            sessionId == DEFAULT_SESSION_ID -> "Main Conversation"
            isArabicDefault -> DEFAULT_TITLE_AR
            else -> DEFAULT_TITLE_EN
        }
        dao.upsertSession(ChatSession(id = sessionId, title = fallbackTitle, createdAt = now, updatedAt = now))
    }

    private suspend fun touchSessionWithPrompt(sessionId: String, prompt: String) {
        val now = System.currentTimeMillis()
        val existing = dao.getSessionById(sessionId)
        val snippetTitle = prompt.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(44)
        val updatedTitle = when {
            existing == null -> snippetTitle ?: DEFAULT_TITLE_AR
            existing.title in DEFAULT_TITLES -> snippetTitle ?: existing.title
            else -> existing.title
        }
        dao.upsertSession(
            ChatSession(
                id = sessionId,
                title = updatedTitle,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    private suspend fun touchSessionTimestamp(sessionId: String) {
        val now = System.currentTimeMillis()
        val existing = dao.getSessionById(sessionId)
        dao.upsertSession(
            ChatSession(
                id = sessionId,
                title = existing?.title ?: DEFAULT_TITLE_AR,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    private fun buildSystemPrompt(uiConfig: UIConfig?): String {
        val config = uiConfig?.let {
            "\nActive UI config — accent: ${it.accentColor}, compact: ${it.compactMode}, " +
                "fontSize: ${it.fontSize}sp, cardStyle: ${it.cardStyle}"
        }.orEmpty()

        return "You are the Master Brain of A.SYRIA — a sovereign, privacy-first Android app for Syrians and Arabic-speaking users.\n" +
            "You are articulate, precise, and deeply helpful.\n\n" +
            "You can:\n" +
            "  • Customise the app UI (colors, fonts, layout, animations) by describing changes\n" +
            "  • Answer questions about app features, privacy, and cybersecurity\n" +
            "  • Converse naturally in English or Arabic — always reply in the user's language\n" +
            "$config\n\n" +
            "Keep responses focused and under 180 words unless detail is specifically requested."
    }

    private companion object {
        const val SESSION_PREFS_NAME = "chat_session_prefs"
        const val KEY_ACTIVE_SESSION_ID = "active_session_id"
        const val DEFAULT_SESSION_ID = "default"
        const val DEFAULT_TITLE_AR = "محادثة جديدة"
        const val DEFAULT_TITLE_EN = "New chat"
        val DEFAULT_TITLES = setOf(
            DEFAULT_TITLE_AR,
            DEFAULT_TITLE_EN,
            "المحادثة الرئيسية",
            "Main Conversation",
            "المحادثة السابقة",
            "default"
        )

        fun escapeLikeWildcards(input: String): String =
            input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
    }
}
