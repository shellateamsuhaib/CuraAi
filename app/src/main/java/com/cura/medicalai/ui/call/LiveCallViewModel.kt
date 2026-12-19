package com.cura.medicalai.ui.call

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cura.medicalai.CuraGraph
import com.cura.medicalai.ai.ChatRequest
import com.cura.medicalai.ai.ChatTurn
import com.cura.medicalai.ai.CuraMode
import com.cura.medicalai.ai.LiveCallState
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.live.AlternateVoiceMode
import com.cura.medicalai.live.LiveCameraStreamer
import com.cura.medicalai.live.VoiceActivityDetector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Live call screen controller: WebSocket engine + mic streaming + 1 FPS
 * camera + true barge-in VAD + captions + alternate voice fallback.
 */
class LiveCallViewModel(private val graph: CuraGraph) : ViewModel() {

    private val _state = MutableStateFlow(LiveCallState.IDLE)
    val state: StateFlow<LiveCallState> = _state.asStateFlow()

    private val _captions = MutableStateFlow<List<Pair<String, Boolean>>>(emptyList())
    val captions: StateFlow<List<Pair<String, Boolean>>> = _captions.asStateFlow()

    private val _interrupted = MutableStateFlow(false)
    val interrupted: StateFlow<Boolean> = _interrupted.asStateFlow()

    private val _micOn = MutableStateFlow(true)
    val micOn: StateFlow<Boolean> = _micOn.asStateFlow()

    private val _speakerOn = MutableStateFlow(true)
    val speakerOn: StateFlow<Boolean> = _speakerOn.asStateFlow()

    private val _cameraOn = MutableStateFlow(false)
    val cameraOn: StateFlow<Boolean> = _cameraOn.asStateFlow()

    private val _alternateMode = MutableStateFlow(graph.prefs.liveAlternateVoiceMode)
    val alternateMode: StateFlow<Boolean> = _alternateMode.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private val vad = VoiceActivityDetector()
    private var cameraStreamer: LiveCameraStreamer? = null
    private var alternate: AlternateVoiceMode? = null
    private var initialContext: String? = null
    private var engineJob: kotlinx.coroutines.Job? = null

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------
    fun start(context: String?) {
        if (_state.value == LiveCallState.CONNECTING || _state.value == LiveCallState.LISTENING) return
        initialContext = context
        _captions.value = emptyList()
        _interrupted.value = false

        if (graph.prefs.liveAlternateVoiceMode) {
            startAlternateMode()
            return
        }

        if (!graph.keyStore.hasGeminiKey()) {
            _status.value = "لا يوجد مفتاح Gemini — جرّب وضع الصوت البديل."
            _state.value = LiveCallState.ERROR
            return
        }

        graph.liveEngine.fallbackModelFlag = graph.prefs.liveUseFallbackModel
        engineJob?.cancel()
        engineJob = viewModelScope.launch {
            graph.liveEngine.events.collect { event -> handleEngineEvent(event) }
        }

        _state.value = LiveCallState.CONNECTING
        _status.value = "جارٍ فتح المكالمة الحية…"
        graph.liveEngine.connect(initialContext = initialContext)

        // Microphone streaming + local barge-in detection.
        graph.liveAudio.startRecording { frame ->
            graph.liveEngine.sendAudioFrame(frame.pcm)
            val speaking = _state.value == LiveCallState.SPEAKING && !interrupted.value
            if (speaking && vad.onFrame(frame.rms)) {
                graph.liveEngine.interruptByLocalSpeech()
            }
        }
    }

    fun end() {
        cameraStreamer?.stop()
        cameraStreamer = null
        _cameraOn.value = false
        graph.liveAudio.shutdown()
        alternate?.shutdown()
        alternate = null
        graph.liveEngine.disconnect()
        engineJob?.cancel()
        engineJob = null
        _state.value = LiveCallState.ENDED
        _status.value = null
    }

    override fun onCleared() {
        end()
        super.onCleared()
    }

    // ------------------------------------------------------------------
    // Engine events
    // ------------------------------------------------------------------
    private fun handleEngineEvent(event: com.cura.medicalai.live.CuraLiveCallEngine.Event) {
        when (event) {
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.SetupComplete -> {
                _state.value = LiveCallState.LISTENING
                _status.value = null
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.Caption -> {
                val list = _captions.value.toMutableList()
                val last = list.lastOrNull()
                if (last != null && last.second == event.fromUser) {
                    list[list.lastIndex] = last.copy(first = last.first + event.text)
                } else {
                    list.add(event.text to event.fromUser)
                }
                _captions.value = list.takeLast(40)
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.Interrupted -> {
                _interrupted.value = true
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.TurnComplete -> {
                _interrupted.value = false
                _state.value = LiveCallState.LISTENING
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.StateChanged -> {
                _state.value = event.state
                if (event.state == LiveCallState.SPEAKING) _interrupted.value = false
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.Error -> {
                _status.value = event.message
                _state.value = LiveCallState.ERROR
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.Connected -> {
                _status.value = "تم الاتصال…"
            }
            is com.cura.medicalai.live.CuraLiveCallEngine.Event.Closed -> {
                if (_state.value != LiveCallState.ENDED) _state.value = LiveCallState.ERROR
            }
        }
    }

    // ------------------------------------------------------------------
    // Controls
    // ------------------------------------------------------------------
    fun toggleMic() {
        val next = !_micOn.value
        _micOn.value = next
        if (alternateMode.value) return
        if (next) {
            graph.liveAudio.startRecording { frame ->
                graph.liveEngine.sendAudioFrame(frame.pcm)
                if (_state.value == LiveCallState.SPEAKING && !interrupted.value && vad.onFrame(frame.rms)) {
                    graph.liveEngine.interruptByLocalSpeech()
                }
            }
        } else {
            graph.liveAudio.stopRecording()
        }
    }

    fun toggleSpeaker() {
        _speakerOn.value = !_speakerOn.value
        if (!_speakerOn.value) graph.liveAudio.interruptPlayback()
        else graph.liveAudio.resumePlayback()
    }

    /** Flips the camera intent; the screen mounts the preview, then calls [onPreviewReady]. */
    fun toggleCamera() {
        _cameraOn.value = !_cameraOn.value
        if (!_cameraOn.value) {
            cameraStreamer?.stop()
            cameraStreamer = null
        }
    }

    /** Starts/stops the 1 FPS JPEG streamer to match [view] availability. */
    fun onPreviewReady(view: PreviewView?, owner: LifecycleOwner?) {
        if (!_cameraOn.value || view == null || owner == null) {
            cameraStreamer?.stop()
            cameraStreamer = null
            return
        }
        if (cameraStreamer != null) return
        val streamer = LiveCameraStreamer(
            context = view.context,
            lifecycleOwner = owner,
            onJpegFrame = { jpeg -> graph.liveEngine.sendImageFrame(jpeg) },
        )
        cameraStreamer = streamer
        streamer.start(view)
    }

    /** زر «الانتقال لمناقشة التحليل صوتيًا» payload. */
    fun injectContext(text: String) {
        initialContext = text
        if (_state.value == LiveCallState.LISTENING || _state.value == LiveCallState.SPEAKING) {
            graph.liveEngine.sendContextText(text)
        } else {
            start(text)
        }
    }

    // ------------------------------------------------------------------
    // Alternate voice mode (Groq Whisper + LLM + TTS)
    // ------------------------------------------------------------------
    fun switchToAlternateMode(reason: String? = null) {
        end()
        _alternateMode.value = true
        graph.prefs.liveAlternateVoiceMode = true
        reason?.let { _status.value = it }
        startAlternateMode()
    }

    fun useGeminiLiveAgain() {
        end()
        _alternateMode.value = false
        graph.prefs.liveAlternateVoiceMode = false
        start(initialContext)
    }

    private fun startAlternateMode() {
        _state.value = LiveCallState.ALTERNATE_MODE
        _status.value = "وضع الصوت البديل: Groq Whisper + Cura + TTS"
        val mode = graph.createAlternateVoiceMode()
        alternate = mode
        mode.onUserUtterance = { text ->
            _captions.value = _captions.value + (text to true)
            viewModelScope.launch { answerInAlternateMode(text) }
        }
        mode.onAssistantSpeechStart = { _state.value = LiveCallState.SPEAKING }
        mode.onAssistantSpeechEnd = { _state.value = LiveCallState.LISTENING }
        mode.onStatus = { message -> _status.value = message }
        val started = mode.start()
        if (!started) {
            _state.value = LiveCallState.ERROR
            _status.value = "تعذّر فتح الميكروفون في الوضع البديل."
        }
    }

    private suspend fun answerInAlternateMode(userText: String) {
        try {
            _state.value = LiveCallState.SPEAKING
            val reply = graph.router.complete(
                ChatRequest(
                    systemPrompt = graph.systemPromptFactory.buildCuraSystemPrompt(CuraMode.LIVE_CALL),
                    turns = listOf(ChatTurn(ChatTurn.ROLE_USER, userText)),
                ),
            )
            _captions.value = _captions.value + (reply to false)
            alternate?.speak(reply)
        } catch (e: Exception) {
            CuraLog.e("alt_voice_answer_failed", e)
            _status.value = "تعذّر توليد الرد في الوضع البديل."
            _state.value = LiveCallState.LISTENING
        }
    }

    fun clearStatus() {
        _status.value = null
    }

    companion object {
        fun provideFactory(graph: CuraGraph): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    LiveCallViewModel(graph) as T
            }
    }
}
