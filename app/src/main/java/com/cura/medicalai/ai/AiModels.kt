package com.cura.medicalai.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

// ============================================================================
// Providers
// ============================================================================
enum class AiProvider(val id: String, val pillLabel: String) {
    GEMINI("gemini", "Gemini 3.8"),
    GROQ("groq", "Groq"),
    OPENROUTER("openrouter", "OpenRouter"),
}

/** One multimodal inline part (base64 payload, already size-capped). */
data class MultimodalPart(val mimeType: String, val base64: String) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

/** Everything the router needs to answer one user turn. */
data class ChatRequest(
    val systemPrompt: String,
    val turns: List<ChatTurn>,
    val multimodal: List<MultimodalPart> = emptyList(),
    val maxOutputTokens: Int? = null,
)

data class ChatTurn(val role: String, val content: String) {
    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"
        const val ROLE_ASSISTANT = "assistant"
        const val ROLE_SYSTEM = "system"
    }
}

// ============================================================================
// Router events & quota pill
// ============================================================================
sealed class RouterEvent {
    /** Toast-level notice when auto-failover moved to another provider. */
    data class ProviderSwitched(val provider: AiProvider, val reason: String) : RouterEvent()

    data class Chunk(val text: String) : RouterEvent()

    data class Completed(val fullText: String, val provider: AiProvider) : RouterEvent()

    data class Failed(val message: String) : RouterEvent()
}

data class QuotaPill(
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiRequests: Int = 0,
    val groqRequests: Int = 0,
    val openRouterRequests: Int = 0,
)

// ============================================================================
// OpenAI-compatible chat completion DTOs (Groq / OpenRouter)
// ============================================================================
@Serializable
data class OpenAiChatRequest(
    val model: String,
    val messages: List<OpenAiMessage>,
    val stream: Boolean = false,
    val temperature: Double = 0.4,
    @SerialName("max_tokens") val maxTokens: Int? = null,
)

@Serializable
data class OpenAiMessage(
    val role: String,
    val content: JsonElement,
)

@Serializable
data class OpenAiChatResponse(
    val choices: List<OpenAiChoice> = emptyList(),
)

@Serializable
data class OpenAiChoice(
    val message: OpenAiDelta? = null,
    val delta: OpenAiDelta? = null,
)

@Serializable
data class OpenAiDelta(val content: String? = null)

// ============================================================================
// Groq Whisper transcription
// ============================================================================
@Serializable
data class WhisperResponse(val text: String = "")

// ============================================================================
// Internal HTTP signalling used by the failover loop
// ============================================================================
/** Retryable transport/HTTP failure (429, 5xx, timeout, socket). */
class RetryableProviderException(val status: Int, message: String) : Exception(message)

/** Non-retryable failure for this endpoint (400/401/403/404…). */
class FatalProviderException(val status: Int, message: String) : Exception(message)

// ============================================================================
// Context window trimming (Smart Context Window Trimmer)
// ============================================================================
data class TrimmedHistory(
    val turns: List<ChatTurn>,
    val compressedEarlierCount: Int,
)

// ============================================================================
// Live call
// ============================================================================
enum class LiveCallState {
    IDLE, CONNECTING, LISTENING, SPEAKING, INTERRUPTED, ALTERNATE_MODE, ERROR, ENDED
}

data class LiveCaption(val text: String, val fromUser: Boolean)

@Serializable
data class LabClassification(val label: String, val key: String)

/** Small helper so UI code can map provider → label without importing enums. */
fun AiProvider.pill(): String = pillLabel

/** Serializes a kotlinx JsonObject into the OpenAI "content" array form. */
fun buildOpenAiTextContent(text: String): JsonElement =
    kotlinx.serialization.json.buildJsonArray {
        add(
            kotlinx.serialization.json.buildJsonObject {
                put("type", "text")
                put("text", text)
            },
        )
    }

@Suppress("unused")
private typealias JsonObjectRef = JsonObject
