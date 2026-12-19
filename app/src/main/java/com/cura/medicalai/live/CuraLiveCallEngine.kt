package com.cura.medicalai.live

import com.cura.medicalai.ai.CuraAiRouter
import com.cura.medicalai.ai.LiveCallState
import com.cura.medicalai.ai.SystemPromptFactory
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.core.SecureKeyStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * CuraLiveCallEngine — Gemini Live API over WebSocket
 * (`BidiGenerateContent`, model `gemini-live-duplex-1` with the
 * `gemini-live-1` fallback).
 *
 *  - Microphone frames (16 kHz PCM) stream as `realtimeInput.mediaChunks`.
 *  - Server audio (24 kHz PCM) is decoded and played through [LiveAudioIO].
 *  - TRUE BARGE-IN: an `interrupted: true` server signal OR a locally
 *    detected user speech instantly runs `pause() + flush()` on the AudioTrack
 *    and raises the "تمت المقاطعة — أستمع إليك" badge.
 *  - The same socket carries 1 FPS JPEG camera frames for visual context.
 */
class CuraLiveCallEngine(
    private val keyStore: SecureKeyStore,
    private val systemPromptFactory: SystemPromptFactory,
    private val audio: LiveAudioIO,
) {

    sealed class Event {
        data object Connected : Event()
        data object SetupComplete : Event()
        data class Caption(val text: String, val fromUser: Boolean) : Event()
        data object Interrupted : Event()
        data object TurnComplete : Event()
        data class StateChanged(val state: LiveCallState) : Event()
        data class Error(val message: String) : Event()
        data object Closed : Event()
    }

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 64)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // long-lived duplex
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null

    @Volatile
    private var setupComplete = false

    @Volatile
    private var minimalSetupRetried = false

    /** Incoming assistant audio is dropped while the user is talking. */
    @Volatile
    private var playbackMuted = false

    @Volatile
    private var state: LiveCallState = LiveCallState.IDLE

    val currentState: LiveCallState get() = state

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------
    fun connect(initialContext: String? = null, useFallbackModel: Boolean = false) {
        disconnect()
        val key = keyStore.getGeminiKey()
        if (key.isBlank()) {
            _events.tryEmit(Event.Error("لا يوجد مفتاح Gemini. أضفه من الإعدادات لبدء المكالمة الحية."))
            _events.tryEmit(Event.StateChanged(LiveCallState.ERROR))
            return
        }
        val model = if (useFallbackModel) MODEL_FALLBACK else MODEL_PRIMARY
        val url = "$WS_BASE/$BIDI_SERVICE?key=$key"

        setupComplete = false
        minimalSetupRetried = false
        playbackMuted = false
        setState(LiveCallState.CONNECTING)

        val request = Request.Builder().url(url).build()
        webSocket = http.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _events.tryEmit(Event.Connected)
                    sendSetup(model, initialContext, full = true)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    CuraLog.w("live_ws_failure", t.javaClass.simpleName)
                    setState(LiveCallState.ERROR)
                    _events.tryEmit(
                        Event.Error(
                            when (response?.code) {
                                429 -> "تم بلوغ حصة Gemini Live. جرّب «وضع الصوت البديل»."
                                401, 403 -> "مفتاح Gemini غير صالح لخدمة المكالمة الحية."
                                null -> "انقطع الاتصال بالمحادثة الحية."
                                else -> "تعذّر فتح المكالمة الحية (HTTP ${response.code})."
                            },
                        ),
                    )
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    setState(LiveCallState.ENDED)
                    _events.tryEmit(Event.Closed)
                }
            },
        )
    }

    fun disconnect() {
        try {
            webSocket?.close(1000, "user_ended")
        } catch (ignored: Exception) {
            // already closed
        }
        webSocket = null
        setupComplete = false
        playbackMuted = false
        audio.shutdown()
        setState(LiveCallState.IDLE)
    }

    // ------------------------------------------------------------------
    // Outgoing streams
    // ------------------------------------------------------------------
    /** 40 ms of 16 kHz PCM mono → realtimeInput.mediaChunks. */
    fun sendAudioFrame(pcm: ByteArray) {
        val ws = webSocket ?: return
        if (!setupComplete) return
        val payload = JSONObject().apply {
            put(
                "realtimeInput",
                JSONObject().apply {
                    put(
                        "mediaChunks",
                        org.json.JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("mimeType", "audio/pcm;rate=16000")
                                    put("data", android.util.Base64.encodeToString(pcm, android.util.Base64.NO_WRAP))
                                },
                            )
                        },
                    )
                },
            )
        }
        ws.send(payload.toString())
    }

    /** One JPEG camera frame (≤768 px, 1 FPS) on the same socket. */
    fun sendImageFrame(jpeg: ByteArray) {
        val ws = webSocket ?: return
        if (!setupComplete) return
        val payload = JSONObject().apply {
            put(
                "realtimeInput",
                JSONObject().apply {
                    put(
                        "mediaChunks",
                        org.json.JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("mimeType", "image/jpeg")
                                    put("data", android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP))
                                },
                            )
                        },
                    )
                },
            )
        }
        ws.send(payload.toString())
    }

    /** Injects prepared context (lab summary, selected answer…) as text. */
    fun sendContextText(text: String) {
        val ws = webSocket ?: return
        if (!setupComplete) {
            // Queue it into the setup message instead.
            pendingContext = text
            return
        }
        val payload = JSONObject().apply {
            put(
                "clientContent",
                JSONObject().apply {
                    put(
                        "turns",
                        org.json.JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put(
                                        "parts",
                                        org.json.JSONArray().apply {
                                            put(JSONObject().apply { put("text", text) })
                                        },
                                    )
                                },
                            )
                        },
                    )
                    put("turnComplete", true)
                },
            )
        }
        ws.send(payload.toString())
    }

    private var pendingContext: String? = null

    // ------------------------------------------------------------------
    // True barge-in (local VAD path)
    // ------------------------------------------------------------------
    fun interruptByLocalSpeech() {
        playbackMuted = true
        audio.interruptPlayback()
        setState(LiveCallState.INTERRUPTED)
        _events.tryEmit(Event.Interrupted)
    }

    /** Re-arms playback after the server acknowledges the interruption. */
    fun unmutePlayback() {
        playbackMuted = false
        audio.resumePlayback()
    }

    // ------------------------------------------------------------------
    // Setup & message parsing
    // ------------------------------------------------------------------
    private fun sendSetup(model: String, initialContext: String?, full: Boolean) {
        val setup = JSONObject().apply {
            put("model", "models/$model")
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", org.json.JSONArray().apply { put("AUDIO") })
                },
            )
            put(
                "systemInstruction",
                JSONObject().apply {
                    put(
                        "parts",
                        org.json.JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put(
                                        "text",
                                        systemPromptFactory.buildCuraSystemPrompt(
                                            com.cura.medicalai.ai.CuraMode.LIVE_CALL,
                                        ),
                                    )
                                },
                            )
                        },
                    )
                },
            )
            if (full) {
                put("inputAudioTranscription", JSONObject())
                put("outputAudioTranscription", JSONObject())
            }
        }
        val contextText = initialContext ?: pendingContext
        if (!contextText.isNullOrBlank()) {
            pendingContext = contextText
        }
        webSocket?.send(JSONObject().apply { put("setup", setup) }.toString())
    }

    private fun handleMessage(text: String) {
        try {
            val json = JSONObject(text)

            // Setup lifecycle
            if (json.has("setupComplete")) {
                setupComplete = true
                setState(LiveCallState.LISTENING)
                _events.tryEmit(Event.SetupComplete)
                pendingContext?.let { ctx ->
                    pendingContext = null
                    sendContextText(ctx)
                }
                return
            }

            // Server error (often an unsupported setup field)
            json.optJSONObject("error")?.let { error ->
                if (!setupComplete && !minimalSetupRetried) {
                    // Retry once with the minimal setup payload.
                    minimalSetupRetried = true
                    val model = if (prefsFallbackModel()) MODEL_FALLBACK else MODEL_PRIMARY
                    sendSetup(model, null, full = false)
                    return
                }
                val message = error.optString("message", "خطأ في خدمة المكالمة الحية.")
                CuraLog.w("live_ws_error", message.take(120))
                _events.tryEmit(Event.Error(message))
                setState(LiveCallState.ERROR)
                return
            }

            val serverContent = json.optJSONObject("serverContent") ?: return

            // True barge-in from the server side
            if (serverContent.optBoolean("interrupted", false)) {
                playbackMuted = true
                audio.interruptPlayback()
                setState(LiveCallState.INTERRUPTED)
                _events.tryEmit(Event.Interrupted)
            }

            // User transcription (live captions)
            serverContent.optJSONObject("inputTranscription")?.optString("text")?.let { t ->
                if (t.isNotBlank()) _events.tryEmit(Event.Caption(t, fromUser = true))
            }

            // Assistant transcription (live captions)
            serverContent.optJSONObject("outputTranscription")?.optString("text")?.let { t ->
                if (t.isNotBlank()) _events.tryEmit(Event.Caption(t, fromUser = false))
            }

            // Model turn: audio and/or text parts
            serverContent.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                    val data = inline?.optString("data")
                    if (!data.isNullOrBlank()) {
                        val pcm = android.util.Base64.decode(data, android.util.Base64.DEFAULT)
                        if (!playbackMuted) {
                            audio.play(pcm)
                            if (state != LiveCallState.SPEAKING) setState(LiveCallState.SPEAKING)
                        }
                    }
                    part.optString("text").takeIf { it.isNotBlank() }?.let { t ->
                        _events.tryEmit(Event.Caption(t, fromUser = false))
                    }
                }
            }

            if (serverContent.optBoolean("turnComplete", false)) {
                playbackMuted = false
                audio.resumePlayback()
                setState(LiveCallState.LISTENING)
                _events.tryEmit(Event.TurnComplete)
            }
        } catch (e: Exception) {
            CuraLog.w("live_ws_parse", e.javaClass.simpleName)
        }
    }

    private fun prefsFallbackModel(): Boolean = fallbackModelFlag

    /** Set by the ViewModel from CuraPreferences (kept off the socket thread). */
    @Volatile
    var fallbackModelFlag: Boolean = false

    private fun setState(newState: LiveCallState) {
        if (state == newState) return
        state = newState
        _events.tryEmit(Event.StateChanged(newState))
    }

    companion object {
        const val WS_BASE = "wss://generativelanguage.googleapis.com/ws"
        const val BIDI_SERVICE =
            "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        const val MODEL_PRIMARY = "gemini-live-duplex-1"
        const val MODEL_FALLBACK = "gemini-live-1"

        /** Unused helper kept for symmetry with ByteString imports. */
        fun ByteArray.asByteString(): ByteString = toByteString()
    }
}
