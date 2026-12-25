package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class GeminiConnectionPhase {
    NOT_CONFIGURED,
    VERIFYING,
    CONNECTED,
    ERROR
}

enum class GeminiFailureReason {
    MISSING_KEY,
    NETWORK_UNREACHABLE,
    INVALID_KEY,
    RATE_LIMITED,
    NO_COMPATIBLE_MODELS,
    MODEL_UNAVAILABLE,
    SERVER_ERROR
}

data class DiscoveredGeminiModel(
    val id: String,
    val displayName: String,
    val description: String,
    val supportedMethods: List<String>,
    val isFlash: Boolean,
    val isLite: Boolean,
    val isPreview: Boolean,
    val freeTierVerified: Boolean
)

data class GeminiModelStatus(
    val phase: GeminiConnectionPhase = GeminiConnectionPhase.NOT_CONFIGURED,
    val selectedModelId: String? = null,
    val freeTierVerified: Boolean = false,
    val availableModelsCount: Int = 0,
    val lastVerifiedAtMillis: Long = 0L,
    val failureReason: GeminiFailureReason? = null,
    val errorDetail: String? = null
)

sealed class GeminiVerificationResult {
    data class Success(
        val modelId: String,
        val freeTierVerified: Boolean,
        val availableModelsCount: Int,
        val verifiedAtMillis: Long
    ) : GeminiVerificationResult()

    data class Failure(
        val reason: GeminiFailureReason,
        val httpStatus: Int? = null,
        val detail: String = ""
    ) : GeminiVerificationResult()
}

class GeminiModelCoordinator {
    internal val mutex = Mutex()

    private val _status = MutableStateFlow(GeminiModelStatus())
    val status: StateFlow<GeminiModelStatus> = _status.asStateFlow()

    @Volatile
    private var cachedKeyHash: String = ""
    @Volatile
    private var cachedModels: List<DiscoveredGeminiModel> = emptyList()
    @Volatile
    private var cachedAtMillis: Long = 0L
    @Volatile
    private var selectedModelId: String? = null
    @Volatile
    private var selectedFreeTierVerified: Boolean = false
    private val failedModelIds = LinkedHashSet<String>()

    fun currentStatus(): GeminiModelStatus = _status.value

    internal suspend fun restorePersistedState(
        hasKey: Boolean,
        persistedModelId: String?,
        persistedFreeTierVerified: Boolean,
        persistedVerifiedAtMillis: Long
    ) = mutex.withLock {
        if (!hasKey) {
            resetLocked(GeminiModelStatus(phase = GeminiConnectionPhase.NOT_CONFIGURED))
            return@withLock
        }
        val current = _status.value
        if (current.phase == GeminiConnectionPhase.VERIFYING) return@withLock
        if (current.selectedModelId != null) return@withLock

        if (!persistedModelId.isNullOrBlank()) {
            selectedModelId = persistedModelId
            selectedFreeTierVerified = persistedFreeTierVerified
            _status.value = GeminiModelStatus(
                phase = GeminiConnectionPhase.CONNECTED,
                selectedModelId = persistedModelId,
                freeTierVerified = persistedFreeTierVerified,
                availableModelsCount = cachedModels.size,
                lastVerifiedAtMillis = persistedVerifiedAtMillis
            )
        }
    }

    internal suspend fun setVerifying() = mutex.withLock {
        val current = _status.value
        _status.value = current.copy(
            phase = GeminiConnectionPhase.VERIFYING,
            failureReason = null,
            errorDetail = null
        )
    }

    internal suspend fun markNotConfigured() = mutex.withLock {
        resetLocked(GeminiModelStatus(phase = GeminiConnectionPhase.NOT_CONFIGURED))
    }

    internal suspend fun updateConnected(
        keyHash: String,
        models: List<DiscoveredGeminiModel>,
        selected: DiscoveredGeminiModel,
        verifiedAtMillis: Long
    ) = mutex.withLock {
        cachedKeyHash = keyHash
        cachedModels = models
        cachedAtMillis = verifiedAtMillis
        selectedModelId = selected.id
        selectedFreeTierVerified = selected.freeTierVerified
        failedModelIds.clear()
        _status.value = GeminiModelStatus(
            phase = GeminiConnectionPhase.CONNECTED,
            selectedModelId = selected.id,
            freeTierVerified = selected.freeTierVerified,
            availableModelsCount = models.size,
            lastVerifiedAtMillis = verifiedAtMillis,
            failureReason = null,
            errorDetail = null
        )
    }

    internal suspend fun cacheDiscoveredModels(
        keyHash: String,
        models: List<DiscoveredGeminiModel>,
        fetchedAtMillis: Long
    ) = mutex.withLock {
        if (cachedKeyHash != keyHash) {
            failedModelIds.clear()
            selectedModelId = null
            selectedFreeTierVerified = false
        }
        cachedKeyHash = keyHash
        cachedModels = models
        cachedAtMillis = fetchedAtMillis
    }

    internal suspend fun selectActiveModel(
        keyHash: String,
        selected: DiscoveredGeminiModel,
        modelsCount: Int,
        nowMillis: Long
    ) = mutex.withLock {
        cachedKeyHash = keyHash
        selectedModelId = selected.id
        selectedFreeTierVerified = selected.freeTierVerified
        val current = _status.value
        _status.value = GeminiModelStatus(
            phase = GeminiConnectionPhase.CONNECTED,
            selectedModelId = selected.id,
            freeTierVerified = selected.freeTierVerified,
            availableModelsCount = modelsCount,
            lastVerifiedAtMillis = if (current.lastVerifiedAtMillis > 0L) current.lastVerifiedAtMillis else nowMillis,
            failureReason = null,
            errorDetail = null
        )
    }

    internal suspend fun markModelFailed(modelId: String) = mutex.withLock {
        failedModelIds.add(modelId)
        if (selectedModelId == modelId) {
            selectedModelId = null
            selectedFreeTierVerified = false
        }
    }

    internal suspend fun restoreStatus(previous: GeminiModelStatus) = mutex.withLock {
        _status.value = previous
    }

    internal suspend fun recordFailure(
        reason: GeminiFailureReason,
        detail: String,
        preserveConnectedModel: Boolean = false
    ) = mutex.withLock {
        val current = _status.value
        if (preserveConnectedModel && !current.selectedModelId.isNullOrBlank()) {
            _status.value = current.copy(
                phase = GeminiConnectionPhase.ERROR,
                failureReason = reason,
                errorDetail = detail
            )
        } else {
            selectedModelId = null
            selectedFreeTierVerified = false
            _status.value = current.copy(
                phase = GeminiConnectionPhase.ERROR,
                selectedModelId = null,
                freeTierVerified = false,
                failureReason = reason,
                errorDetail = detail
            )
        }
    }

    internal suspend fun getFreshSnapshot(
        keyHash: String,
        nowMillis: Long,
        cacheTtlMillis: Long
    ): CacheSnapshot? = mutex.withLock {
        if (cachedKeyHash != keyHash) return@withLock null
        if (cachedModels.isEmpty()) return@withLock null
        if (nowMillis - cachedAtMillis > cacheTtlMillis) return@withLock null
        CacheSnapshot(
            models = cachedModels,
            activeModelId = selectedModelId,
            failedModelIds = failedModelIds.toSet()
        )
    }

    internal suspend fun getFailedModelIds(): Set<String> = mutex.withLock {
        failedModelIds.toSet()
    }

    internal suspend fun clearFailedModelsForRefresh(keyHash: String) = mutex.withLock {
        if (cachedKeyHash != keyHash) {
            failedModelIds.clear()
        }
    }

    private fun resetLocked(newStatus: GeminiModelStatus) {
        cachedKeyHash = ""
        cachedModels = emptyList()
        cachedAtMillis = 0L
        selectedModelId = null
        selectedFreeTierVerified = false
        failedModelIds.clear()
        _status.value = newStatus
    }

    internal data class CacheSnapshot(
        val models: List<DiscoveredGeminiModel>,
        val activeModelId: String?,
        val failedModelIds: Set<String>
    )

    companion object {
        val shared: GeminiModelCoordinator = GeminiModelCoordinator()
    }
}

/**
 * Single centralized entry point for every Gemini API call in the app.
 *
 * Uses `GET /v1beta/models` for real model discovery (via `x-goog-api-key` header)
 * and `POST /v1beta/models/{model}:generateContent`, with bounded 429 backoff and
 * automatic model failover on 404/400 model-unavailability responses.
 */
class GeminiRepository(
    private val client: OkHttpClient = defaultClient(),
    private val coordinator: GeminiModelCoordinator = GeminiModelCoordinator.shared,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val cacheTtlMillis: Long = DEFAULT_CACHE_TTL_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val sleeper: suspend (Long) -> Unit = { millis -> delay(millis) }
) {
    val modelStatus: StateFlow<GeminiModelStatus>
        get() = coordinator.status

    fun currentStatus(): GeminiModelStatus = coordinator.currentStatus()

    suspend fun syncStoredState(
        hasKey: Boolean,
        persistedModelId: String? = null,
        persistedFreeTierVerified: Boolean = false,
        persistedVerifiedAtMillis: Long = 0L
    ) {
        coordinator.restorePersistedState(
            hasKey = hasKey,
            persistedModelId = persistedModelId,
            persistedFreeTierVerified = persistedFreeTierVerified,
            persistedVerifiedAtMillis = persistedVerifiedAtMillis
        )
    }

    suspend fun resetConnectionState() {
        coordinator.markNotConfigured()
    }

    /**
     * Performs full real verification of a candidate Gemini API key without saving it:
     * 1. Calls `GET /v1beta/models` (all pages) using `x-goog-api-key`.
     * 2. Filters `generateContent` general-chat models and ranks free-tier Flash first.
     * 3. Executes a tiny real `generateContent` request and verifies non-empty output,
     *    failing over across discovered candidates if a top model returns 404/400 unavailable.
     */
    suspend fun verifyApiKey(
        candidateKey: String,
        updateSharedStatusOnSuccess: Boolean = true,
        preservePreviousStatusOnFailure: Boolean = false
    ): GeminiVerificationResult = withContext(Dispatchers.IO) {
        val trimmedKey = candidateKey.trim()
        if (trimmedKey.isBlank() || trimmedKey.any { it.isISOControl() }) {
            return@withContext GeminiVerificationResult.Failure(
                reason = GeminiFailureReason.MISSING_KEY,
                detail = "Gemini API key is missing or malformed."
            )
        }

        val previousStatus = coordinator.currentStatus()
        if (updateSharedStatusOnSuccess) {
            coordinator.setVerifying()
        }

        suspend fun failWithStatus(
            reason: GeminiFailureReason,
            httpStatus: Int? = null,
            detail: String
        ): GeminiVerificationResult.Failure {
            if (updateSharedStatusOnSuccess) {
                if (preservePreviousStatusOnFailure && previousStatus.phase == GeminiConnectionPhase.CONNECTED) {
                    coordinator.restoreStatus(previousStatus)
                } else {
                    val keepModel = reason == GeminiFailureReason.RATE_LIMITED ||
                        reason == GeminiFailureReason.NETWORK_UNREACHABLE
                    coordinator.recordFailure(
                        reason = reason,
                        detail = detail,
                        preserveConnectedModel = keepModel
                    )
                }
            }
            return GeminiVerificationResult.Failure(
                reason = reason,
                httpStatus = httpStatus,
                detail = detail
            )
        }

        val discovered = try {
            fetchAndRankModels(trimmedKey)
        } catch (cancelled: CancellationException) {
            if (updateSharedStatusOnSuccess) {
                coordinator.restoreStatus(previousStatus)
            }
            throw cancelled
        } catch (error: GeminiApiException) {
            return@withContext failWithStatus(
                reason = error.reason,
                httpStatus = error.statusCode,
                detail = error.publicMessage
            )
        } catch (error: IOException) {
            return@withContext failWithStatus(
                reason = GeminiFailureReason.NETWORK_UNREACHABLE,
                detail = error.message ?: "Unable to reach Google servers."
            )
        } catch (error: Exception) {
            return@withContext failWithStatus(
                reason = GeminiFailureReason.SERVER_ERROR,
                detail = error.message ?: "Unexpected error verifying key."
            )
        }

        if (discovered.isEmpty()) {
            return@withContext failWithStatus(
                reason = GeminiFailureReason.NO_COMPATIBLE_MODELS,
                detail = "No compatible generateContent chat models found for this API key."
            )
        }

        val candidatesToProbe = discovered.take(MAX_FAILOVER_MODELS)
        var lastModelFailure: GeminiApiException? = null

        for (candidate in candidatesToProbe) {
            try {
                val reply = executeGenerateContentWithRateLimitRetry(
                    modelId = candidate.id,
                    systemInstruction = "Respond strictly with OK.",
                    contents = listOf(ChatTurn(role = "user", text = "Reply with OK.")),
                    apiKey = trimmedKey,
                    maxOutputTokens = 16
                )
                if (reply.isNotBlank()) {
                    val now = nowProvider()
                    if (updateSharedStatusOnSuccess) {
                        coordinator.updateConnected(
                            keyHash = hashKey(trimmedKey),
                            models = discovered,
                            selected = candidate,
                            verifiedAtMillis = now
                        )
                    }
                    return@withContext GeminiVerificationResult.Success(
                        modelId = candidate.id,
                        freeTierVerified = candidate.freeTierVerified,
                        availableModelsCount = discovered.size,
                        verifiedAtMillis = now
                    )
                }
            } catch (cancelled: CancellationException) {
                if (updateSharedStatusOnSuccess) {
                    coordinator.restoreStatus(previousStatus)
                }
                throw cancelled
            } catch (error: GeminiApiException) {
                when (error.reason) {
                    GeminiFailureReason.INVALID_KEY,
                    GeminiFailureReason.RATE_LIMITED -> {
                        return@withContext failWithStatus(
                            reason = error.reason,
                            httpStatus = error.statusCode,
                            detail = error.publicMessage
                        )
                    }
                    GeminiFailureReason.MODEL_UNAVAILABLE -> {
                        lastModelFailure = error
                        continue
                    }
                    else -> {
                        lastModelFailure = error
                        continue
                    }
                }
            } catch (error: IOException) {
                return@withContext failWithStatus(
                    reason = GeminiFailureReason.NETWORK_UNREACHABLE,
                    detail = error.message ?: "Network error while contacting Google servers."
                )
            }
        }

        val finalReason = lastModelFailure?.reason ?: GeminiFailureReason.NO_COMPATIBLE_MODELS
        val finalStatus = lastModelFailure?.statusCode
        val finalDetail = lastModelFailure?.publicMessage
            ?: "No discovered Gemini model succeeded during verification."

        failWithStatus(
            reason = finalReason,
            httpStatus = finalStatus,
            detail = finalDetail
        )
    }

    suspend fun generateText(
        systemInstruction: String,
        input: String,
        apiKey: String
    ): String = generateWithTurns(
        systemInstruction = systemInstruction,
        turns = listOf(ChatTurn(role = "user", text = input)),
        apiKey = apiKey
    )

    suspend fun chat(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        apiKey: String
    ): String {
        val turns = history
            .takeLast(MAX_HISTORY_MESSAGES)
            .mapNotNull { (role, content) ->
                val trimmed = content.trim()
                if (trimmed.isBlank()) return@mapNotNull null
                val mappedRole = if (role.equals("assistant", ignoreCase = true) ||
                    role.equals("model", ignoreCase = true)
                ) "model" else "user"
                ChatTurn(role = mappedRole, text = trimmed)
            }
            .let { raw ->
                // Merge consecutive same-role entries so Gemini generateContent remains valid.
                val merged = mutableListOf<ChatTurn>()
                raw.forEach { turn ->
                    val last = merged.lastOrNull()
                    if (last != null && last.role == turn.role) {
                        merged[merged.lastIndex] = last.copy(text = "${last.text}\n\n${turn.text}")
                    } else {
                        merged += turn
                    }
                }
                merged
            }

        require(turns.isNotEmpty()) { "Gemini conversation history is empty." }
        return generateWithTurns(
            systemInstruction = systemPrompt,
            turns = turns,
            apiKey = apiKey
        )
    }

    private suspend fun generateWithTurns(
        systemInstruction: String,
        turns: List<ChatTurn>,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        require(trimmedKey.isNotBlank()) { "Gemini API key is missing." }
        require(turns.isNotEmpty() && turns.any { it.text.isNotBlank() }) { "Gemini input is empty." }

        val keyHash = hashKey(trimmedKey)
        var forcedRefreshDone = false
        var modelsTried = 0
        var lastError: Throwable? = null

        val snapshot = coordinator.getFreshSnapshot(keyHash, nowProvider(), cacheTtlMillis)
        var models = if (snapshot != null) {
            snapshot.models
        } else {
            forcedRefreshDone = true
            discoverAndCacheModels(keyHash, trimmedKey)
        }

        if (models.isEmpty()) {
            val message = "No compatible Gemini chat models available."
            coordinator.recordFailure(GeminiFailureReason.NO_COMPATIBLE_MODELS, message)
            throw GeminiApiException(404, message, GeminiFailureReason.NO_COMPATIBLE_MODELS)
        }

        val failedInThisRun = LinkedHashSet<String>()
        var currentActiveId = snapshot?.activeModelId

        while (modelsTried < MAX_FAILOVER_MODELS) {
            val failedBefore = coordinator.getFailedModelIds()
            val blocked = failedBefore + failedInThisRun

            val chosen: DiscoveredGeminiModel? =
                currentActiveId?.let { activeId ->
                    models.firstOrNull { it.id == activeId && it.id !in blocked }
                } ?: models.firstOrNull { it.id !in blocked }

            if (chosen == null) {
                if (!forcedRefreshDone) {
                    forcedRefreshDone = true
                    models = discoverAndCacheModels(keyHash, trimmedKey)
                    currentActiveId = null
                    continue
                }
                break
            }

            modelsTried++
            coordinator.selectActiveModel(
                keyHash = keyHash,
                selected = chosen,
                modelsCount = models.size,
                nowMillis = nowProvider()
            )

            try {
                return@withContext executeGenerateContentWithRateLimitRetry(
                    modelId = chosen.id,
                    systemInstruction = systemInstruction,
                    contents = turns,
                    apiKey = trimmedKey
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: GeminiApiException) {
                lastError = error
                when (error.reason) {
                    GeminiFailureReason.INVALID_KEY -> {
                        coordinator.recordFailure(GeminiFailureReason.INVALID_KEY, error.publicMessage)
                        throw error
                    }
                    GeminiFailureReason.RATE_LIMITED -> {
                        // 429 is quota / rate limit, NOT model retirement. Keep current model selected.
                        coordinator.recordFailure(
                            reason = GeminiFailureReason.RATE_LIMITED,
                            detail = error.publicMessage,
                            preserveConnectedModel = true
                        )
                        throw error
                    }
                    GeminiFailureReason.MODEL_UNAVAILABLE -> {
                        coordinator.markModelFailed(chosen.id)
                        failedInThisRun += chosen.id
                        currentActiveId = null
                        if (!forcedRefreshDone) {
                            forcedRefreshDone = true
                            models = discoverAndCacheModels(keyHash, trimmedKey)
                        }
                    }
                    else -> {
                        coordinator.recordFailure(error.reason, error.publicMessage, preserveConnectedModel = true)
                        throw error
                    }
                }
            } catch (error: IOException) {
                val netError = GeminiApiException(
                    statusCode = 0,
                    publicMessage = error.message ?: "Unable to reach Google servers.",
                    reason = GeminiFailureReason.NETWORK_UNREACHABLE
                )
                coordinator.recordFailure(GeminiFailureReason.NETWORK_UNREACHABLE, netError.publicMessage, preserveConnectedModel = true)
                throw netError
            }
        }

        val finalException = (lastError as? GeminiApiException) ?: GeminiApiException(
            statusCode = 404,
            publicMessage = "No available Gemini chat model succeeded.",
            reason = GeminiFailureReason.NO_COMPATIBLE_MODELS
        )
        coordinator.recordFailure(finalException.reason, finalException.publicMessage)
        throw finalException
    }

    private suspend fun discoverAndCacheModels(
        keyHash: String,
        apiKey: String
    ): List<DiscoveredGeminiModel> {
        return try {
            val ranked = fetchAndRankModels(apiKey)
            coordinator.clearFailedModelsForRefresh(keyHash)
            coordinator.cacheDiscoveredModels(keyHash, ranked, nowProvider())
            ranked
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: GeminiApiException) {
            coordinator.recordFailure(error.reason, error.publicMessage)
            throw error
        } catch (error: IOException) {
            val message = error.message ?: "Unable to reach Google servers."
            coordinator.recordFailure(GeminiFailureReason.NETWORK_UNREACHABLE, message, preserveConnectedModel = true)
            throw GeminiApiException(0, message, GeminiFailureReason.NETWORK_UNREACHABLE)
        }
    }

    internal fun fetchAndRankModels(apiKey: String): List<DiscoveredGeminiModel> {
        val allModels = mutableListOf<DiscoveredGeminiModel>()
        var pageToken: String? = null
        var pagesFetched = 0
        val normalizedBase = baseUrl.trimEnd('/')

        do {
            val urlBuilder = "$normalizedBase/v1beta/models".toHttpUrl().newBuilder()
                .addQueryParameter("pageSize", "100")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("x-goog-api-key", apiKey)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw classifyHttpError(response.code, body)
                }
                val root = JSONObject(body)
                val modelsArr = root.optJSONArray("models") ?: JSONArray()
                for (i in 0 until modelsArr.length()) {
                    val obj = modelsArr.optJSONObject(i) ?: continue
                    parseDiscoveredModel(obj)?.let { allModels += it }
                }
                pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
            }
            pagesFetched++
        } while (!pageToken.isNullOrBlank() && pagesFetched < MAX_MODEL_PAGES)

        return rankDiscoveredModels(allModels)
    }

    private suspend fun executeGenerateContentWithRateLimitRetry(
        modelId: String,
        systemInstruction: String,
        contents: List<ChatTurn>,
        apiKey: String,
        maxOutputTokens: Int? = null
    ): String {
        var attempt = 0
        var lastRateLimit: GeminiApiException? = null

        while (attempt <= MAX_RATE_LIMIT_RETRIES) {
            try {
                return executeSingleGenerateContent(
                    modelId = modelId,
                    systemInstruction = systemInstruction,
                    contents = contents,
                    apiKey = apiKey,
                    maxOutputTokens = maxOutputTokens
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: GeminiApiException) {
                if (error.reason != GeminiFailureReason.RATE_LIMITED || attempt >= MAX_RATE_LIMIT_RETRIES) {
                    throw error
                }
                lastRateLimit = error
                val backoffMs = error.retryAfterMillis ?: ((attempt + 1) * INITIAL_RATE_LIMIT_BACKOFF_MS)
                sleeper(backoffMs.coerceIn(1L, MAX_RATE_LIMIT_BACKOFF_MS))
                attempt++
            }
        }
        throw lastRateLimit ?: GeminiApiException(429, "Rate limit exceeded.", GeminiFailureReason.RATE_LIMITED)
    }

    private fun executeSingleGenerateContent(
        modelId: String,
        systemInstruction: String,
        contents: List<ChatTurn>,
        apiKey: String,
        maxOutputTokens: Int?
    ): String {
        val normalizedBase = baseUrl.trimEnd('/')
        val safeModelId = modelId.removePrefix("models/")
        val url = "$normalizedBase/v1beta/models/${safeModelId}:generateContent"

        val payload = JSONObject().apply {
            if (systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
            }
            val contentsArr = JSONArray()
            contents.forEach { turn ->
                contentsArr.put(
                    JSONObject().apply {
                        put("role", turn.role)
                        put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                    }
                )
            }
            put("contents", contentsArr)
            if (maxOutputTokens != null && maxOutputTokens > 0) {
                put("generationConfig", JSONObject().put("maxOutputTokens", maxOutputTokens))
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val retryAfterMs = parseRetryAfterMillis(response.header("Retry-After"))
                throw classifyHttpError(response.code, body, retryAfterMs)
            }
            val extracted = extractGenerateContentText(body)
            if (extracted.isBlank()) {
                throw GeminiApiException(
                    statusCode = response.code,
                    publicMessage = "Gemini returned an empty response.",
                    reason = GeminiFailureReason.SERVER_ERROR
                )
            }
            return extracted
        }
    }

    internal data class ChatTurn(
        val role: String,
        val text: String
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        const val MODELS_ENDPOINT = "$DEFAULT_BASE_URL/v1beta/models"
        private const val DEFAULT_CACHE_TTL_MS = 30L * 60_000L
        private const val MAX_HISTORY_MESSAGES = 20
        private const val MAX_MODEL_PAGES = 10
        private const val MAX_FAILOVER_MODELS = 3
        private const val MAX_RATE_LIMIT_RETRIES = 2
        private const val INITIAL_RATE_LIMIT_BACKOFF_MS = 1_200L
        private const val MAX_RATE_LIMIT_BACKOFF_MS = 5_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Documented Google Gemini Developer API free-tier general text/Flash models.
         * Never assumes newer, pro, ultra, preview, or unknown IDs are free.
         */
        private val DOCUMENTED_FREE_TIER_IDS = setOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.0-flash-001",
            "gemini-2.0-flash-lite",
            "gemini-2.0-flash-lite-001",
            "gemini-1.5-flash",
            "gemini-1.5-flash-001",
            "gemini-1.5-flash-002",
            "gemini-1.5-flash-8b",
            "gemini-1.5-flash-8b-001"
        )

        private val EXCLUDED_ID_KEYWORDS = listOf(
            "embedding", "embed", "aqa", "gecko",
            "tts", "audio", "native-audio", "dialog",
            "image", "imagen", "veo", "robotics", "computer-use",
            "-exp", "experimental", "learnlm", "bison", "gemma",
            "custom", "tuned"
        )

        private val MODEL_VERSION_REGEX = Regex("gemini-(\\d+)(?:\\.(\\d+))?")

        internal fun parseDiscoveredModel(obj: JSONObject): DiscoveredGeminiModel? {
            val rawName = obj.optString("name").trim()
            val id = rawName.removePrefix("models/").trim()
            if (id.isBlank()) return null

            val methodsArr = obj.optJSONArray("supportedGenerationMethods") ?: JSONArray()
            val methods = (0 until methodsArr.length()).mapNotNull { idx ->
                methodsArr.optString(idx).takeIf { it.isNotBlank() }
            }
            val displayName = obj.optString("displayName").trim()
            val description = obj.optString("description").trim()

            if (!isSuitableChatModel(id, displayName, description, methods)) {
                return null
            }

            val lower = id.lowercase(Locale.ROOT)
            val isFlash = lower.contains("flash")
            val isLite = lower.contains("lite") || lower.contains("-8b")
            val isPreview = lower.contains("preview")
            val freeVerified = isVerifiedFreeTierModel(lower)

            return DiscoveredGeminiModel(
                id = id,
                displayName = displayName.ifBlank { id },
                description = description,
                supportedMethods = methods,
                isFlash = isFlash,
                isLite = isLite,
                isPreview = isPreview,
                freeTierVerified = freeVerified
            )
        }

        internal fun isSuitableChatModel(
            id: String,
            displayName: String = "",
            description: String = "",
            methods: List<String>
        ): Boolean {
            if ("generateContent" !in methods) return false
            val lowerId = id.lowercase(Locale.ROOT)
            if (!lowerId.startsWith("gemini-")) return false
            if (lowerId == "gemini-pro" || lowerId.startsWith("gemini-1.0")) return false
            if (EXCLUDED_ID_KEYWORDS.any { lowerId.contains(it) }) return false
            val lowerDesc = "${displayName.lowercase(Locale.ROOT)} ${description.lowercase(Locale.ROOT)}"
            if (lowerDesc.contains("deprecated") || lowerDesc.contains("discontinued")) return false
            return true
        }

        internal fun isVerifiedFreeTierModel(modelId: String): Boolean {
            val lower = modelId.removePrefix("models/").lowercase(Locale.ROOT)
            return lower in DOCUMENTED_FREE_TIER_IDS
        }

        internal fun rankDiscoveredModels(models: List<DiscoveredGeminiModel>): List<DiscoveredGeminiModel> {
            return models
                .distinctBy { it.id }
                .sortedWith(
                    Comparator { a, b ->
                        // 1. Verified free-tier models first
                        if (a.freeTierVerified != b.freeTierVerified) {
                            return@Comparator if (a.freeTierVerified) -1 else 1
                        }
                        // 2. Flash family first (fast + everyday chat balance)
                        if (a.isFlash != b.isFlash) {
                            return@Comparator if (a.isFlash) -1 else 1
                        }
                        // 3. Stable GA releases before preview builds
                        if (a.isPreview != b.isPreview) {
                            return@Comparator if (!a.isPreview) -1 else 1
                        }
                        // 4. Higher Gemini major.minor version first
                        val verCmp = compareModelVersions(b.id, a.id)
                        if (verCmp != 0) return@Comparator verCmp
                        // 5. Standard Flash before -lite / -8b
                        if (a.isLite != b.isLite) {
                            return@Comparator if (!a.isLite) -1 else 1
                        }
                        // 6. Prefer canonical un-suffixed name over -001/-latest pin
                        a.id.length.compareTo(b.id.length)
                    }
                )
        }

        private fun compareModelVersions(idA: String, idB: String): Int {
            val (majA, minA) = parseModelVersion(idA)
            val (majB, minB) = parseModelVersion(idB)
            val majCmp = majA.compareTo(majB)
            return if (majCmp != 0) majCmp else minA.compareTo(minB)
        }

        private fun parseModelVersion(id: String): Pair<Int, Int> {
            val match = MODEL_VERSION_REGEX.find(id.lowercase(Locale.ROOT)) ?: return 0 to 0
            val major = match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
            val minor = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            return major to minor
        }

        internal fun classifyHttpError(
            statusCode: Int,
            responseBody: String,
            retryAfterMillis: Long? = null
        ): GeminiApiException {
            val errorObj = runCatching { JSONObject(responseBody).optJSONObject("error") }.getOrNull()
            val message = errorObj?.optString("message").orEmpty()
                .ifBlank { "Gemini API error ($statusCode)" }
            val statusStr = errorObj?.optString("status").orEmpty()
            val lowerMsg = message.lowercase(Locale.ROOT)
            val lowerStatus = statusStr.lowercase(Locale.ROOT)

            val reason = when {
                statusCode == 401 || statusCode == 403 -> GeminiFailureReason.INVALID_KEY
                lowerMsg.contains("api key not valid") ||
                    lowerMsg.contains("api_key_invalid") ||
                    lowerMsg.contains("invalid api key") -> GeminiFailureReason.INVALID_KEY
                statusCode == 429 || lowerStatus == "resource_exhausted" -> GeminiFailureReason.RATE_LIMITED
                statusCode == 404 -> GeminiFailureReason.MODEL_UNAVAILABLE
                statusCode == 400 && (
                    lowerMsg.contains("model") ||
                        lowerMsg.contains("not found") ||
                        lowerMsg.contains("not supported") ||
                        lowerMsg.contains("deprecated")
                    ) -> GeminiFailureReason.MODEL_UNAVAILABLE
                statusCode >= 500 -> GeminiFailureReason.SERVER_ERROR
                else -> GeminiFailureReason.SERVER_ERROR
            }

            return GeminiApiException(
                statusCode = statusCode,
                publicMessage = message,
                reason = reason,
                retryAfterMillis = retryAfterMillis
            )
        }

        private fun parseRetryAfterMillis(header: String?): Long? {
            val seconds = header?.trim()?.toLongOrNull() ?: return null
            if (seconds <= 0) return null
            return (seconds * 1_000L).coerceAtMost(MAX_RATE_LIMIT_BACKOFF_MS)
        }

        internal fun extractGenerateContentText(responseBody: String): String {
            val root = runCatching { JSONObject(responseBody) }.getOrNull() ?: return ""
            val candidates = root.optJSONArray("candidates")
            if (candidates != null && candidates.length() > 0) {
                val text = StringBuilder()
                val firstCandidate = candidates.optJSONObject(0)
                val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue
                        if (part.optBoolean("thought", false)) continue
                        part.optString("text").takeIf { it.isNotBlank() }?.let {
                            if (text.isNotEmpty()) text.append('\n')
                            text.append(it)
                        }
                    }
                }
                if (text.isNotBlank()) return text.toString().trim()
            }
            return extractOutputText(responseBody)
        }

        internal fun extractOutputText(responseBody: String): String {
            val root = runCatching { JSONObject(responseBody) }.getOrNull() ?: return ""
            root.optString("output_text").takeIf { it.isNotBlank() }?.let { return it.trim() }

            val steps = root.optJSONArray("steps") ?: root.optJSONArray("output") ?: JSONArray()
            val text = StringBuilder()
            for (index in 0 until steps.length()) {
                val step = steps.optJSONObject(index) ?: continue
                val type = step.optString("type")
                if (type.isNotBlank() && type != "model_output") continue

                val content = step.optJSONArray("content") ?: continue
                for (contentIndex in 0 until content.length()) {
                    val part = content.optJSONObject(contentIndex) ?: continue
                    if (part.optString("type") == "text") {
                        part.optString("text").takeIf { it.isNotBlank() }?.let {
                            if (text.isNotEmpty()) text.append('\n')
                            text.append(it)
                        }
                    }
                }
            }
            return text.toString().trim()
        }

        internal fun isNetworkThrowable(error: Throwable): Boolean =
            error is UnknownHostException ||
                error is ConnectException ||
                error is SocketTimeoutException ||
                error is NoRouteToHostException ||
                error is SSLException

        internal fun hashKey(apiKey: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(apiKey.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
    }
}

class GeminiApiException(
    val statusCode: Int,
    val publicMessage: String,
    val reason: GeminiFailureReason = GeminiFailureReason.SERVER_ERROR,
    val retryAfterMillis: Long? = null
) : Exception("Gemini API $statusCode: $publicMessage")
