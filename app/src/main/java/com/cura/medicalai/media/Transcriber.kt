package com.cura.medicalai.media

import com.cura.medicalai.ai.CuraAiRouter
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.core.SecureKeyStore
import com.cura.medicalai.network.RetrofitFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Voice-note → text.
 *  1. Groq Whisper (`whisper-large-v3-turbo`) — the spec'd transcription path.
 *  2. Gemini inline audio (`audio/mp4`) as a fallback.
 * Returns null when neither path is available; the caller then keeps the
 * audio attachment without a transcript (no silent data loss).
 */
class Transcriber(
    private val keyStore: SecureKeyStore,
    private val router: CuraAiRouter,
) {

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun transcribe(file: File, mimeType: String): String? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null

        groqWhisper(file, mimeType)?.let { return@withContext it }
        geminiAudio(file, mimeType)?.let { return@withContext it }
        CuraLog.w("transcribe_unavailable")
        null
    }

    private suspend fun groqWhisper(file: File, mimeType: String): String? {
        val key = keyStore.getGroqKey()
        if (key.isBlank()) return null
        return try {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, file.asRequestBody(mimeType.toMediaType()))
                .addFormDataPart("model", WHISPER_MODEL)
                .addFormDataPart("response_format", "json")
                .build()
            val request = Request.Builder()
                .url("${CuraAiRouter.GROQ_BASE}/audio/transcriptions")
                .addHeader("Authorization", "Bearer $key")
                .post(body)
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    CuraLog.w("whisper_http", "status=${response.code}")
                    return null
                }
                val payload = response.body?.string().orEmpty()
                val match = Regex("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(payload)
                match?.groupValues?.get(1)
                    ?.replace("\\n", "\n")
                    ?.replace("\\\"", "\"")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            CuraLog.w("whisper_error", e.javaClass.simpleName)
            null
        }
    }

    private suspend fun geminiAudio(file: File, mimeType: String): String? {
        val key = keyStore.getGeminiKey()
        if (key.isBlank()) return null
        return try {
            val base64 = android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
            val payload = buildString {
                append("{\"contents\":[{\"role\":\"user\",\"parts\":[")
                append("{\"inline_data\":{\"mime_type\":\"$mimeType\",\"data\":\"$base64\"}},")
                append("{\"text\":\"حوّل هذا التسجيل الصوتي إلى نص حرفي بالعربية أو الإنجليزي كما سُجّل. " +
                    "أعد النص فقط دون أي تعليق.\"}")
                append("]}]}")
            }
            val request = Request.Builder()
                .url("${CuraAiRouter.GEMINI_API_BASE}/models/gemini-3.8-flash:generateContent")
                .addHeader("x-goog-api-key", key)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    CuraLog.w("gemini_audio_http", "status=${response.code}")
                    return null
                }
                val text = response.body?.string().orEmpty()
                Regex("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
                    .find(text)
                    ?.groupValues?.get(1)
                    ?.replace("\\n", "\n")
                    ?.replace("\\\"", "\"")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            CuraLog.w("gemini_audio_error", e.javaClass.simpleName)
            null
        }
    }

    companion object {
        const val WHISPER_MODEL = "whisper-large-v3-turbo"
    }
}
