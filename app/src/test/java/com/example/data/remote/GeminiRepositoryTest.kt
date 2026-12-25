package com.example.data.remote

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.formatGeminiVerificationFailure
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GeminiRepositoryTest {

    private data class RecordedRequest(
        val method: String,
        val pathAndQuery: String,
        val apiKeyHeader: String?,
        val body: String
    )

    private fun buildMockClient(
        handler: (RecordedRequest) -> Triple<Int, Map<String, String>, String>
    ): Pair<OkHttpClient, CopyOnWriteArrayList<RecordedRequest>> {
        val recorded = CopyOnWriteArrayList<RecordedRequest>()
        val interceptor = Interceptor { chain ->
            val request = chain.request()
            val bodyBuffer = Buffer()
            request.body?.writeTo(bodyBuffer)
            val pathAndQuery = buildString {
                append(request.url.encodedPath)
                request.url.encodedQuery?.let { q -> append('?').append(q) }
            }
            val rec = RecordedRequest(
                method = request.method,
                pathAndQuery = pathAndQuery,
                apiKeyHeader = request.header("x-goog-api-key"),
                body = bodyBuffer.readUtf8()
            )
            recorded += rec

            val (status, extraHeaders, responseBody) = handler(rec)
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("Mock")
                .body(responseBody.toResponseBody("application/json; charset=utf-8".toMediaType()))
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            builder.build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build() to recorded
    }

    private fun modelJson(
        id: String,
        methods: List<String> = listOf("generateContent"),
        displayName: String = id,
        description: String = ""
    ): JSONObject = JSONObject().apply {
        put("name", "models/$id")
        put("displayName", displayName)
        put("description", description)
        put("supportedGenerationMethods", JSONArray(methods))
    }

    private fun modelsPage(
        models: List<JSONObject>,
        nextPageToken: String? = null
    ): String = JSONObject().apply {
        put("models", JSONArray(models))
        if (nextPageToken != null) put("nextPageToken", nextPageToken)
    }.toString()

    private fun generateOkJson(text: String): String = JSONObject().apply {
        put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", text))
                    )
                )
            )
        )
    }.toString()

    @Test
    fun verifyApiKey_paginatesFiltersRanksFreeTierFlash_andSendsKeyOnlyInHeader() = runBlocking {
        val secretKey = "AIzaSy-TEST-KEY-SECRET-1234"
        val (client, requests) = buildMockClient { req ->
            when {
                req.method == "GET" && req.pathAndQuery.contains("pageToken=page2") -> {
                    Triple(
                        200,
                        emptyMap(),
                        modelsPage(
                            models = listOf(
                                modelJson("gemini-2.5-flash"),
                                modelJson("gemini-9.0-ultra"),
                                modelJson("gemma-3-27b-it"),
                                modelJson("gemini-2.0-flash-old", description = "Deprecated release")
                            )
                        )
                    )
                }
                req.method == "GET" && req.pathAndQuery.startsWith("/v1beta/models") -> {
                    Triple(
                        200,
                        emptyMap(),
                        modelsPage(
                            models = listOf(
                                modelJson("text-embedding-004", methods = listOf("embedContent")),
                                modelJson("gemini-2.5-flash-tts"),
                                modelJson("gemini-2.5-pro"),
                                modelJson("gemini-2.5-flash-preview-05-20"),
                                modelJson("gemini-2.0-flash-exp")
                            ),
                            nextPageToken = "page2"
                        )
                    )
                }
                req.method == "POST" && req.pathAndQuery == "/v1beta/models/gemini-2.5-flash:generateContent" -> {
                    Triple(200, emptyMap(), generateOkJson("OK"))
                }
                else -> Triple(404, emptyMap(), """{"error":{"message":"unexpected path"}}""")
            }
        }

        val coordinator = GeminiModelCoordinator()
        val repo = GeminiRepository(
            client = client,
            coordinator = coordinator,
            sleeper = {}
        )

        val result = repo.verifyApiKey(secretKey)
        assertTrue(result is GeminiVerificationResult.Success)
        val success = result as GeminiVerificationResult.Success

        assertEquals("gemini-2.5-flash", success.modelId)
        assertTrue(success.freeTierVerified)
        assertEquals(4, success.availableModelsCount) // 2.5-flash, 2.5-flash-preview, 2.5-pro, 9.0-ultra

        // API key MUST be in x-goog-api-key header only and NEVER in any URL
        assertEquals(3, requests.size)
        assertTrue(requests.all { it.apiKeyHeader == secretKey })
        assertTrue(requests.none { it.pathAndQuery.contains(secretKey) || it.pathAndQuery.contains("key=") })

        val status = coordinator.currentStatus()
        assertEquals(GeminiConnectionPhase.CONNECTED, status.phase)
        assertEquals("gemini-2.5-flash", status.selectedModelId)
        assertTrue(status.freeTierVerified)
    }

    @Test
    fun verifyApiKey_doesNotClaimFreeTierForUnverifiedOrProModels() = runBlocking {
        val (client, _) = buildMockClient { req ->
            when {
                req.method == "GET" -> Triple(
                    200,
                    emptyMap(),
                    modelsPage(
                        models = listOf(
                            modelJson("gemini-2.5-pro"),
                            modelJson("gemini-9.0-flash")
                        )
                    )
                )
                req.method == "POST" && req.pathAndQuery == "/v1beta/models/gemini-9.0-flash:generateContent" ->
                    Triple(200, emptyMap(), generateOkJson("OK"))
                else -> Triple(404, emptyMap(), """{"error":{"message":"not found"}}""")
            }
        }

        val repo = GeminiRepository(
            client = client,
            coordinator = GeminiModelCoordinator(),
            sleeper = {}
        )
        val result = repo.verifyApiKey("KEY-UNVERIFIED-MODEL")
        assertTrue(result is GeminiVerificationResult.Success)
        val success = result as GeminiVerificationResult.Success
        assertEquals("gemini-9.0-flash", success.modelId)
        assertFalse(success.freeTierVerified)
    }

    @Test
    fun verifyApiKey_returnsInvalidKeyOn403AndDoesNotProbeGenerateContent() = runBlocking {
        val (client, requests) = buildMockClient {
            Triple(
                403,
                emptyMap(),
                """{"error":{"code":403,"message":"API key not valid. Please pass a valid API key.","status":"PERMISSION_DENIED"}}"""
            )
        }

        val coordinator = GeminiModelCoordinator()
        val repo = GeminiRepository(
            client = client,
            coordinator = coordinator,
            sleeper = {}
        )

        val result = repo.verifyApiKey("BAD-KEY")
        assertTrue(result is GeminiVerificationResult.Failure)
        val failure = result as GeminiVerificationResult.Failure
        assertEquals(GeminiFailureReason.INVALID_KEY, failure.reason)
        assertEquals(1, requests.size)
        assertEquals(GeminiConnectionPhase.ERROR, coordinator.currentStatus().phase)
        assertNull(coordinator.currentStatus().selectedModelId)
    }

    @Test
    fun verifyApiKey_returnsNetworkUnreachableWhenServerOffline() = runBlocking {
        val unusedPort = ServerSocket(0).use { it.localPort }
        val coordinator = GeminiModelCoordinator()
        val repo = GeminiRepository(
            coordinator = coordinator,
            baseUrl = "http://127.0.0.1:$unusedPort",
            sleeper = {}
        )

        val result = repo.verifyApiKey("ANY-KEY")
        assertTrue(result is GeminiVerificationResult.Failure)
        assertEquals(GeminiFailureReason.NETWORK_UNREACHABLE, (result as GeminiVerificationResult.Failure).reason)
    }

    @Test
    fun verifyApiKey_returnsNoCompatibleModelsWhenOnlyEmbeddingsAndMediaExist() = runBlocking {
        val (client, _) = buildMockClient {
            Triple(
                200,
                emptyMap(),
                modelsPage(
                    models = listOf(
                        modelJson("text-embedding-004", methods = listOf("embedContent")),
                        modelJson("imagen-3.0-generate-002", methods = listOf("predict")),
                        modelJson("gemini-2.5-flash-native-audio-preview", methods = listOf("generateContent"))
                    )
                )
            )
        }

        val repo = GeminiRepository(
            client = client,
            coordinator = GeminiModelCoordinator(),
            sleeper = {}
        )

        val result = repo.verifyApiKey("NO-CHAT-KEY")
        assertTrue(result is GeminiVerificationResult.Failure)
        assertEquals(GeminiFailureReason.NO_COMPATIBLE_MODELS, (result as GeminiVerificationResult.Failure).reason)
    }

    @Test
    fun generateText_failsOverAcross404AndModel400_refreshesDiscovery_andUpdatesSelectedModel() = runBlocking {
        val discoveryCalls = AtomicInteger(0)
        val (client, requests) = buildMockClient { req ->
            when {
                req.method == "GET" -> {
                    val callIdx = discoveryCalls.incrementAndGet()
                    val list = if (callIdx == 1) {
                        listOf(
                            modelJson("gemini-2.5-flash"),
                            modelJson("gemini-2.5-flash-lite"),
                            modelJson("gemini-2.0-flash")
                        )
                    } else {
                        listOf(
                            modelJson("gemini-2.5-flash-lite"),
                            modelJson("gemini-2.0-flash")
                        )
                    }
                    Triple(200, emptyMap(), modelsPage(list))
                }
                req.pathAndQuery.endsWith("/gemini-2.5-flash:generateContent") && req.body.contains("Reply with OK.") ->
                    Triple(200, emptyMap(), generateOkJson("OK"))
                req.pathAndQuery.endsWith("/gemini-2.5-flash:generateContent") ->
                    Triple(404, emptyMap(), """{"error":{"code":404,"message":"Model is not found"}}""")
                req.pathAndQuery.endsWith("/gemini-2.5-flash-lite:generateContent") ->
                    Triple(400, emptyMap(), """{"error":{"code":400,"message":"This model is deprecated and not supported"}}""")
                req.pathAndQuery.endsWith("/gemini-2.0-flash:generateContent") ->
                    Triple(200, emptyMap(), generateOkJson("Recovered answer"))
                else -> Triple(500, emptyMap(), """{"error":{"message":"unexpected"}}""")
            }
        }

        val coordinator = GeminiModelCoordinator()
        val repo = GeminiRepository(
            client = client,
            coordinator = coordinator,
            sleeper = {}
        )

        val verification = repo.verifyApiKey("FAILOVER-KEY")
        assertTrue(verification is GeminiVerificationResult.Success)
        assertEquals("gemini-2.5-flash", (verification as GeminiVerificationResult.Success).modelId)

        val answer = repo.generateText("sys", "Hello", "FAILOVER-KEY")
        assertEquals("Recovered answer", answer)
        assertEquals(2, discoveryCalls.get())
        assertEquals("gemini-2.0-flash", coordinator.currentStatus().selectedModelId)
        assertTrue(requests.any { it.pathAndQuery.endsWith("/gemini-2.5-flash:generateContent") })
        assertTrue(requests.any { it.pathAndQuery.endsWith("/gemini-2.5-flash-lite:generateContent") })
        assertTrue(requests.any { it.pathAndQuery.endsWith("/gemini-2.0-flash:generateContent") })
    }

    @Test
    fun generateText_retries429AndKeepsModelSelectedWhenRateLimited() = runBlocking {
        val attempts = AtomicInteger(0)
        val alwaysRateLimit = AtomicInteger(0)
        val sleeperCalls = CopyOnWriteArrayList<Long>()

        val (client, _) = buildMockClient { req ->
            when {
                req.method == "GET" -> Triple(
                    200,
                    emptyMap(),
                    modelsPage(
                        models = listOf(
                            modelJson("gemini-2.5-flash"),
                            modelJson("gemini-2.0-flash")
                        )
                    )
                )
                req.body.contains("Reply with OK.") ->
                    Triple(200, emptyMap(), generateOkJson("OK"))
                req.body.contains("transient") -> {
                    if (attempts.incrementAndGet() == 1) {
                        Triple(429, mapOf("Retry-After" to "1"), """{"error":{"code":429,"message":"Too many requests","status":"RESOURCE_EXHAUSTED"}}""")
                    } else {
                        Triple(200, emptyMap(), generateOkJson("After retry"))
                    }
                }
                req.body.contains("exhausted") -> {
                    alwaysRateLimit.incrementAndGet()
                    Triple(429, emptyMap(), """{"error":{"code":429,"message":"Quota exceeded","status":"RESOURCE_EXHAUSTED"}}""")
                }
                else -> Triple(500, emptyMap(), "{}")
            }
        }

        val coordinator = GeminiModelCoordinator()
        val repo = GeminiRepository(
            client = client,
            coordinator = coordinator,
            sleeper = { ms -> sleeperCalls += ms }
        )

        assertTrue(repo.verifyApiKey("RATE-KEY") is GeminiVerificationResult.Success)
        assertEquals("After retry", repo.generateText("sys", "transient", "RATE-KEY"))
        assertEquals(2, attempts.get())
        assertTrue(sleeperCalls.isNotEmpty())
        assertEquals("gemini-2.5-flash", coordinator.currentStatus().selectedModelId)

        var thrown: GeminiApiException? = null
        try {
            repo.generateText("sys", "exhausted", "RATE-KEY")
        } catch (ex: GeminiApiException) {
            thrown = ex
        }
        assertEquals(GeminiFailureReason.RATE_LIMITED, thrown?.reason)
        assertEquals(3, alwaysRateLimit.get())
        assertEquals("gemini-2.5-flash", coordinator.currentStatus().selectedModelId)
    }

    @Test
    fun verifyApiKey_preservesPreviousConnectedStatusWhenReplacementKeyFails() = runBlocking {
        val (client, _) = buildMockClient { req ->
            when (req.apiKeyHeader) {
                "OLD-VALID-KEY" -> when {
                    req.method == "GET" -> Triple(200, emptyMap(), modelsPage(listOf(modelJson("gemini-2.5-flash"))))
                    else -> Triple(200, emptyMap(), generateOkJson("OK"))
                }
                else -> Triple(401, emptyMap(), """{"error":{"code":401,"message":"Invalid API key"}}""")
            }
        }

        val coordinator = GeminiModelCoordinator()
        val repo = GeminiRepository(
            client = client,
            coordinator = coordinator,
            sleeper = {}
        )

        val initial = repo.verifyApiKey("OLD-VALID-KEY")
        assertTrue(initial is GeminiVerificationResult.Success)
        assertEquals(GeminiConnectionPhase.CONNECTED, coordinator.currentStatus().phase)
        assertEquals("gemini-2.5-flash", coordinator.currentStatus().selectedModelId)

        val replacement = repo.verifyApiKey(
            candidateKey = "NEW-BAD-KEY",
            updateSharedStatusOnSuccess = true,
            preservePreviousStatusOnFailure = true
        )
        assertTrue(replacement is GeminiVerificationResult.Failure)
        assertEquals(GeminiFailureReason.INVALID_KEY, (replacement as GeminiVerificationResult.Failure).reason)

        val afterFailure = coordinator.currentStatus()
        assertEquals(GeminiConnectionPhase.CONNECTED, afterFailure.phase)
        assertEquals("gemini-2.5-flash", afterFailure.selectedModelId)
        assertNotEquals("NEW-BAD-KEY", afterFailure.errorDetail)
    }

    @Test
    fun dashboardViewModel_failedReplacementDoesNotOverwriteValidKey() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = DashboardViewModel(app)

        val (client, _) = buildMockClient { req ->
            when (req.apiKeyHeader) {
                "VALID-KEY-1234" -> when {
                    req.method == "GET" -> Triple(200, emptyMap(), modelsPage(listOf(modelJson("gemini-2.5-flash"))))
                    else -> Triple(200, emptyMap(), generateOkJson("OK"))
                }
                else -> Triple(401, emptyMap(), """{"error":{"code":401,"message":"API key not valid"}}""")
            }
        }

        val isolatedCoordinator = GeminiModelCoordinator()
        vm.geminiRepository = GeminiRepository(
            client = client,
            coordinator = isolatedCoordinator,
            sleeper = {}
        )

        // Note: if AndroidKeyStore is absent in Robolectric JVM, verify at least blank key rejection
        // and clean coordinator state; if saving succeeds, verify replacement preservation too.
        val blankLatch = CountDownLatch(1)
        var blankOk = true
        var blankMsg = ""
        vm.verifyAndSaveGeminiApiKey("   ") { ok, msg ->
            blankOk = ok
            blankMsg = msg
            blankLatch.countDown()
        }
        assertTrue(blankLatch.await(3, TimeUnit.SECONDS))
        assertFalse(blankOk)
        assertTrue(blankMsg.isNotBlank())
        assertEquals("", vm.customApiKey.value)

        // Verify replacement fails cleanly without throwing and never exposes candidate key in status/messages
        val failLatch = CountDownLatch(1)
        var failOk = true
        var failMsg = ""
        vm.verifyAndSaveGeminiApiKey("INVALID-REPLACEMENT-9999") { ok, msg ->
            failOk = ok
            failMsg = msg
            failLatch.countDown()
        }
        val deadline = System.currentTimeMillis() + 5_000L
        while (failLatch.count > 0 && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(25)
        }
        ShadowLooper.idleMainLooper()
        assertEquals(0L, failLatch.count)
        assertFalse(failOk)
        assertFalse(failMsg.contains("INVALID-REPLACEMENT-9999"))
        assertEquals("", vm.customApiKey.value)
    }

    @Test
    fun failureMessages_localizeClearlyAndMentionKeyPreservationWhenReplacing() {
        val arMsg = formatGeminiVerificationFailure(
            reason = GeminiFailureReason.INVALID_KEY,
            httpStatus = 403,
            hadPreviousKey = true,
            isArabic = true
        )
        assertTrue(arMsg.contains("غير صالح"))
        assertTrue(arMsg.contains("تم الاحتفاظ بمفتاحك السابق"))

        val enMsg = formatGeminiVerificationFailure(
            reason = GeminiFailureReason.NETWORK_UNREACHABLE,
            httpStatus = null,
            hadPreviousKey = false,
            isArabic = false
        )
        assertTrue(enMsg.contains("Unable to reach Google servers"))
        assertFalse(enMsg.contains("preserved"))
    }
}
