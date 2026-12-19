package com.cura.medicalai.ai

import com.cura.medicalai.core.CuraJson
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.core.CuraPreferences
import com.cura.medicalai.core.SecureKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * CuraAiRouter — the single brain that unifies all providers with instant
 * auto-failover (429 / 5xx → next endpoint, max 3 retries with exponential
 * backoff 1s → 2s → 4s + jitter), a smart context-window trimmer and the
 * live provider / quota pill.
 *
 * Provider plan (in order):
 *   1. Google Gemini  — gemini-3.8-flash (default), gemini-3.5-flash-lite,
 *                       gemma-4-31b-it (fallback)
 *   2. GroqCloud      — openai/gpt-oss-120b, qwen-3.8-27b
 *   3. OpenRouter     — nvidia/nemotron-3.5-super-vl:free,
 *                       nvidia/nemotron-3-ultra-550b-a55b:free
 *
 * No key ever reaches Logcat: only provider ids and HTTP status classes are
 * logged through [CuraLog].
 */
class CuraAiRouter(
    private val keyStore: SecureKeyStore,
    private val prefs: CuraPreferences,
) {

    private val json = CuraJson.json

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    // ------------------------------------------------------------------
    // State: provider pill + toast notices
    // ------------------------------------------------------------------
    private val _quotaPill = MutableStateFlow(QuotaPill())
    val quotaPill: StateFlow<QuotaPill> = _quotaPill.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    fun refreshPill() {
        ensureQuotaDay()
        _quotaPill.value = QuotaPill(
            provider = _quotaPill.value.provider,
            geminiRequests = prefs.geminiRequestsToday,
            groqRequests = prefs.groqRequestsToday,
            openRouterRequests = prefs.openRouterRequestsToday,
        )
    }

    fun setActiveProvider(provider: AiProvider) {
        _quotaPill.value = _quotaPill.value.copy(provider = provider)
    }

    // ------------------------------------------------------------------
    // Endpoint plan
    // ------------------------------------------------------------------
    private data class Endpoint(val provider: AiProvider, val model: String, val label: String)

    private fun buildPlan(): List<Endpoint> {
        val plan = mutableListOf<Endpoint>()
        if (keyStore.hasGeminiKey()) {
            plan += Endpoint(AiProvider.GEMINI, "gemini-3.8-flash", "Gemini 3.8 Flash")
            plan += Endpoint(AiProvider.GEMINI, "gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite")
            plan += Endpoint(AiProvider.GEMINI, "gemma-4-31b-it", "Gemma 4 31B")
        }
        if (keyStore.hasGroqKey()) {
            plan += Endpoint(AiProvider.GROQ, "openai/gpt-oss-120b", "Groq gpt-oss-120b")
            plan += Endpoint(AiProvider.GROQ, "qwen-3.8-27b", "Groq qwen-3.8-27b")
        }
        if (keyStore.hasOpenRouterKey()) {
            plan += Endpoint(AiProvider.OPENROUTER, "nvidia/nemotron-3.5-super-vl:free", "OpenRouter Nemotron VL")
            plan += Endpoint(AiProvider.OPENROUTER, "nvidia/nemotron-3-ultra-550b-a55b:free", "OpenRouter Nemotron Ultra")
        }
        return plan
    }

    fun hasAnyProvider(): Boolean = buildPlan().isNotEmpty()

    // ------------------------------------------------------------------
    // Streaming chat with failover
    // ------------------------------------------------------------------
    fun streamChat(request: ChatRequest): Flow<RouterEvent> = callbackFlow {
        val plan = buildPlan()
        if (plan.isEmpty()) {
            trySend(
                RouterEvent.Failed(
                    "لا يوجد مفتاح API صالح. أضف مفتاح Gemini من شاشة الإعدادات لبدء الاستخدام.",
                ),
            )
            close()
            return@callbackFlow
        }

        var lastError: String = "تعذّر الوصول إلى جميع المزودين."
        var currentProvider: AiProvider? = null

        for (endpoint in plan) {
            if (currentProvider != null && currentProvider != endpoint.provider) {
                // Provider-level switch: notify the user with a light toast.
                _notices.tryEmit("تم التبديل التلقائي إلى ${endpoint.provider.pillLabel}")
            }
            currentProvider = endpoint.provider
            setActiveProvider(endpoint.provider)
            trySend(RouterEvent.ProviderSwitched(endpoint.provider, endpoint.label))

            for (attempt in 0..MAX_RETRIES) {
                if (attempt > 0) {
                    delay(backoffMillis(attempt))
                }
                try {
                    val assembled = StringBuilder()
                    streamOnce(endpoint, request) { piece ->
                        assembled.append(piece)
                        trySend(RouterEvent.Chunk(piece))
                    }

                    incrementQuota(endpoint.provider)
                    trySend(RouterEvent.Completed(assembled.toString(), endpoint.provider))
                    close()
                    return@callbackFlow
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (r: RetryableProviderException) {
                    lastError = describe(r.status)
                    CuraLog.w("router_retry", "provider=${endpoint.provider.id} status=${r.status} attempt=$attempt")
                    continue
                } catch (f: FatalProviderException) {
                    lastError = describe(f.status)
                    CuraLog.w("router_endpoint_rejected", "provider=${endpoint.provider.id} status=${f.status}")
                    break // next endpoint (possibly next provider)
                } catch (e: IOException) {
                    lastError = "تعذّر الاتصال بالشبكة. تحقق من اتصال الإنترنت."
                    CuraLog.w("router_io", e.javaClass.simpleName)
                    break
                } catch (e: Exception) {
                    lastError = "حدث خطأ غير متوقع أثناء توليد الإجابة."
                    CuraLog.e("router_unexpected", e)
                    break
                }
            }
        }

        trySend(RouterEvent.Failed(lastError))
        close()
    }

    /** Non-streaming completion used for structured tasks (JSON, OCR, summaries). */
    suspend fun complete(request: ChatRequest): String = withContext(Dispatchers.IO) {
        val plan = buildPlan()
        if (plan.isEmpty()) throw IllegalStateException("no_provider")
        var lastError: Exception? = null
        for (endpoint in plan) {
            try {
                val sb = StringBuilder()
                streamOnce(endpoint, request) { sb.append(it) }
                if (sb.isNotBlank()) {
                    incrementQuota(endpoint.provider)
                    setActiveProvider(endpoint.provider)
                    return@withContext sb.toString()
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (e: Exception) {
                lastError = e
                CuraLog.w("router_complete_fail", "provider=${endpoint.provider.id}")
            }
        }
        throw lastError ?: IllegalStateException("all_providers_failed")
    }

    /** Lightweight connectivity probe for the settings screen (green/red). */
    suspend fun testConnection(provider: AiProvider): Boolean = withContext(Dispatchers.IO) {
        val endpoint = buildPlan().firstOrNull { it.provider == provider } ?: return@withContext false
        try {
            val probe = ChatRequest(
                systemPrompt = "You are a connectivity probe. Reply with the single word OK.",
                turns = listOf(ChatTurn(ChatTurn.ROLE_USER, "ping")),
                maxOutputTokens = 8,
            )
            val sb = StringBuilder()
            streamOnce(endpoint, probe) { sb.append(it) }
            sb.isNotBlank()
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (e: Exception) {
            CuraLog.w("provider_test", "provider=${provider.id} failed")
            false
        }
    }

    // ------------------------------------------------------------------
    // Smart Context Window Trimmer
    // ------------------------------------------------------------------
    /**
     * Keeps the last [KEEP_LAST] messages and replaces everything before them
     * with a compressed summary so long chats stay under free TPM/TPD limits
     * (e.g. 8K TPM on Groq) all day long.
     */
    suspend fun trimHistory(turns: List<ChatTurn>): TrimmedHistory {
        if (turns.size <= KEEP_LAST) return TrimmedHistory(turns, 0)
        val earlier = turns.dropLast(KEEP_LAST)
        val recent = turns.takeLast(KEEP_LAST)
        val summary = summarizeEarlier(earlier) ?: fallbackSummary(earlier)
        val summaryTurn = ChatTurn(
            ChatTurn.ROLE_USER,
            "[ملخّص مضغوط للمحادثة السابقة — اعتمده كخلفية فقط]\n$summary",
        )
        return TrimmedHistory(listOf(summaryTurn) + recent, earlier.size)
    }

    private suspend fun summarizeEarlier(earlier: List<ChatTurn>): String? = try {
        val transcript = earlier.joinToString("\n") { "${it.role}: ${it.content}" }
            .take(SUMMARY_INPUT_CAP)
        val endpoint = buildPlan().firstOrNull() ?: return null
        val sb = StringBuilder()
        streamOnce(
            endpoint,
            ChatRequest(
                systemPrompt = "أنت ملخّص محاورات طبية. أعد ملخصًا عربيًا مضغوطًا (3-6 أسطر) فقط دون مقدمة.",
                turns = listOf(ChatTurn(ChatTurn.ROLE_USER, transcript)),
                maxOutputTokens = 320,
            ),
        ) { sb.append(it) }
        sb.toString().trim().takeIf { it.isNotBlank() }
    } catch (c: kotlinx.coroutines.CancellationException) {
        throw c
    } catch (e: Exception) {
        CuraLog.w("trim_summary_failed", e.javaClass.simpleName)
        null
    }

    private fun fallbackSummary(earlier: List<ChatTurn>): String {
        val head = earlier.firstOrNull { it.role == ChatTurn.ROLE_USER }?.content.orEmpty()
        val tail = earlier.lastOrNull { it.role == ChatTurn.ROLE_MODEL }?.content.orEmpty()
        return "نقاش سابق (${earlier.size} رسالة): " +
            head.take(400) + if (tail.isNotBlank()) " …\nآخر رد: " + tail.take(400) else ""
    }

    // ------------------------------------------------------------------
    // HTTP plumbing
    // ------------------------------------------------------------------
    private fun streamOnce(
        endpoint: Endpoint,
        request: ChatRequest,
        onPiece: (String) -> Unit,
    ) {
        val req = when (endpoint.provider) {
            AiProvider.GEMINI -> geminiRequest(endpoint, request, stream = true)
            AiProvider.GROQ -> openAiRequest(GROQ_BASE, keyStore.getGroqKey(), endpoint, request, stream = true)
            AiProvider.OPENROUTER -> openAiRequest(
                OPENROUTER_BASE,
                keyStore.getOpenRouterKey(),
                endpoint,
                request,
                stream = true,
            )
        }
        executeSse(req, endpoint.provider) { line ->
            extractPiece(endpoint.provider, line)?.let(onPiece)
        }
    }

    private fun geminiRequest(endpoint: Endpoint, request: ChatRequest, stream: Boolean): Request {
        val url = buildString {
            append(GEMINI_API_BASE)
            append("/models/")
            append(endpoint.model)
            append(":streamGenerateContent?alt=sse")
        }
        val body = buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", request.systemPrompt) })
                        },
                    )
                },
            )
            put("contents", buildContents(request))
            request.maxOutputTokens?.let { tokens ->
                put("generationConfig", buildJsonObject { put("maxOutputTokens", tokens) })
            }
        }
        return Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", keyStore.getGeminiKey())
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
    }

    private fun buildContents(request: ChatRequest): JsonArray = buildJsonArray {
        request.turns.forEachIndexed { index, turn ->
            val isLastUser = index == request.turns.lastIndex && turn.role == ChatTurn.ROLE_USER
            add(
                buildJsonObject {
                    put("role", if (turn.role == ChatTurn.ROLE_MODEL) "model" else "user")
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", turn.content) })
                            if (isLastUser) {
                                request.multimodal.forEach { part ->
                                    add(
                                        buildJsonObject {
                                            put(
                                                "inline_data",
                                                buildJsonObject {
                                                    put("mime_type", part.mimeType)
                                                    put("data", part.base64)
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                        },
                    )
                },
            )
        }
    }

    private fun openAiRequest(
        baseUrl: String,
        apiKey: String,
        endpoint: Endpoint,
        request: ChatRequest,
        stream: Boolean,
    ): Request {
        val messages = buildJsonArray {
            add(
                buildJsonObject {
                    put("role", ChatTurn.ROLE_SYSTEM)
                    put("content", request.systemPrompt)
                },
            )
            request.turns.forEachIndexed { index, turn ->
                val isLastUser = index == request.turns.lastIndex && turn.role == ChatTurn.ROLE_USER
                val role = if (turn.role == ChatTurn.ROLE_MODEL) ChatTurn.ROLE_ASSISTANT else ChatTurn.ROLE_USER
                val content = if (isLastUser && request.multimodal.isNotEmpty()) {
                    multimodalContent(turn.content, request.multimodal, endpoint.provider)
                } else {
                    kotlinx.serialization.json.JsonPrimitive(turn.content)
                }
                add(
                    buildJsonObject {
                        put("role", role)
                        put("content", content)
                    },
                )
            }
        }
        val payload = buildJsonObject {
            put("model", endpoint.model)
            put("messages", messages)
            put("stream", stream)
            put("temperature", 0.4)
            request.maxOutputTokens?.let { put("max_tokens", it) }
        }
        return Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("HTTP-Referer", "https://cura.medicalai.app")
            .addHeader("X-Title", "Cura Medical AI")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
    }

    private fun multimodalContent(
        text: String,
        parts: List<MultimodalPart>,
        provider: AiProvider,
    ): kotlinx.serialization.json.JsonElement = buildJsonArray {
        add(buildJsonObject { put("type", "text"); put("text", text) })
        if (provider == AiProvider.GROQ) {
            // Groq endpoints used by Cura are text-only: surface the attachment
            // as structured text instead of silently dropping it.
            parts.forEach { part ->
                add(
                    buildJsonObject {
                        put("type", "text")
                        put(
                            "text",
                            "[مرفق بصيغة ${part.mimeType} — ${
                                if (part.isImage) "صورة/مستند مرفوع في المحادثة" else "ملف مرفوع"
                            }، راعِ وجوده في إجابتك]",
                        )
                    },
                )
            }
        } else {
            parts.forEach { part ->
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        put(
                            "image_url",
                            buildJsonObject {
                                put("url", "data:${part.mimeType};base64,${part.base64}")
                            },
                        )
                    },
                )
            }
        }
    }

    /** Executes a streaming SSE POST and forwards every `data:` payload. */
    private fun executeSse(request: Request, provider: AiProvider, onData: (String) -> Unit) {
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val code = response.code
                val snippet = try {
                    response.body?.string()?.take(400).orEmpty()
                } catch (e: Exception) {
                    ""
                }
                CuraLog.w("sse_http", "provider=${provider.id} status=$code")
                val message = CuraLog.redactText(snippet)
                if (code == 429 || code in 500..599) throw RetryableProviderException(code, message)
                throw FatalProviderException(code, message)
            }
            val body = response.body ?: throw FatalProviderException(0, "empty_body")
            val source = body.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                val trimmed = line.trim()
                if (!trimmed.startsWith("data:")) continue
                val payload = trimmed.removePrefix("data:").trim()
                if (payload.isEmpty() || payload == "[DONE]") continue
                onData(payload)
            }
        }
    }

    /** Pulls the incremental text out of one SSE payload (provider aware). */
    private fun extractPiece(provider: AiProvider, payload: String): String? = try {
        val element = json.parseToJsonElement(payload)
        when (provider) {
            AiProvider.GEMINI -> element.jsonObject["candidates"]
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("parts")
                ?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.takeIf { it.isNotEmpty() }

            else -> element.jsonObject["choices"]
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("delta")
                ?.jsonObject?.get("content")
                ?.jsonPrimitive?.contentOrNull
                ?: element.jsonObject["choices"]
                    ?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")
                    ?.jsonObject?.get("content")
                    ?.jsonPrimitive?.contentOrNull
        }
    } catch (e: Exception) {
        null
    }

    // ------------------------------------------------------------------
    // Quota accounting (local, per-day)
    // ------------------------------------------------------------------
    private fun incrementQuota(provider: AiProvider) {
        ensureQuotaDay()
        when (provider) {
            AiProvider.GEMINI -> prefs.geminiRequestsToday = prefs.geminiRequestsToday + 1
            AiProvider.GROQ -> prefs.groqRequestsToday = prefs.groqRequestsToday + 1
            AiProvider.OPENROUTER -> prefs.openRouterRequestsToday = prefs.openRouterRequestsToday + 1
        }
        refreshPill()
    }

    private fun ensureQuotaDay() {
        val today = java.time.LocalDate.now().toString()
        if (prefs.quotaDate != today) {
            prefs.quotaDate = today
            prefs.geminiRequestsToday = 0
            prefs.groqRequestsToday = 0
            prefs.openRouterRequestsToday = 0
        }
    }

    private fun backoffMillis(attempt: Int): Long {
        val base = when (attempt) {
            1 -> 1_000L
            2 -> 2_000L
            else -> 4_000L
        }
        return base + Random.nextLong(0, 250L)
    }

    private fun describe(status: Int): String = when {
        status == 429 -> "تم بلوغ حد الكوتا المؤقت — أنتظر قليلًا أو انتقل للمزود التالي."
        status in 500..599 -> "خدمة المزود مؤقتًا غير متاحة."
        status == 401 || status == 403 -> "مفتاح API غير صالح لهذا المزود."
        status == 400 -> "طلب غير مقبول من هذا المزود."
        else -> "خطأ في الاتصال بالمزود."
    }

    companion object {
        const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"
        const val GROQ_BASE = "https://api.groq.com/openai/v1"
        const val OPENROUTER_BASE = "https://openrouter.ai/api/v1"

        /** Smart trimmer window: only the last 8 messages travel in full. */
        const val KEEP_LAST = 8
        const val MAX_RETRIES = 3
        const val SUMMARY_INPUT_CAP = 6_000

        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
