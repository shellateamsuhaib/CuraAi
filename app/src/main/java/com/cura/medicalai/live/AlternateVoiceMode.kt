package com.cura.medicalai.live

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.cura.medicalai.ai.CuraAiRouter
import com.cura.medicalai.media.Transcriber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * «وضع الصوت البديل» — used when the Gemini Live quota is exhausted:
 *
 *   microphone → silence-gated segments → Groq Whisper (Gemini audio
 *   fallback) → CuraAiRouter LLM → Android TTS reply.
 *
 * Fully local pipeline control; no third-party voice SDK.
 */
class AlternateVoiceMode(
    private val context: Context,
    private val router: CuraAiRouter,
    private val transcriber: Transcriber,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private val speechBuffer = ByteArrayOutputStream()
    private val vad = VoiceActivityDetector()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var micActive = false

    var onUserUtterance: ((String) -> Unit)? = null
    var onAssistantSpeechStart: (() -> Unit)? = null
    var onAssistantSpeechEnd: (() -> Unit)? = null
    var onStatus: ((String) -> Unit)? = null

    private var speaking = false
    private var segmentHasSpeech = false
    private var lastLoudAt = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.US
                tts?.setSpeechRate(1.0f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        speaking = true
                        onAssistantSpeechStart?.invoke()
                    }

                    override fun onDone(utteranceId: String?) {
                        speaking = false
                        onAssistantSpeechEnd?.invoke()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        speaking = false
                        onAssistantSpeechEnd?.invoke()
                    }
                })
            }
        }
    }

    val isActive: Boolean get() = running.get()

    /** Starts microphone capture (segments are cut on silence). */
    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        speechBuffer.reset()
        vad.reset()
        segmentHasSpeech = false
        val audio = LiveAudioIO()
        sharedAudio = audio
        micActive = audio.startRecording { frame ->
            if (!running.get()) return@startRecording
            handleFrame(audio, frame)
        }
        if (!micActive) {
            running.set(false)
            onStatus?.invoke("تعذّر فتح الميكروفون.")
        }
        return micActive
    }

    private var sharedAudio: LiveAudioIO? = null

    private fun handleFrame(audio: LiveAudioIO, frame: LiveAudioIO.MicFrame) {
        val now = System.currentTimeMillis()
        val loud = !vad.isSilent(frame.rms)
        if (vad.onFrame(frame.rms, now)) {
            segmentHasSpeech = true
            lastLoudAt = now
        }
        if (segmentHasSpeech) {
            synchronized(speechBuffer) { speechBuffer.write(frame.pcm) }
            // Silence for 900 ms after speech ⇒ finalize the segment.
            if (loud) lastLoudAt = now
            if (now - lastLoudAt > SILENCE_CUT_MS) {
                finalizeSegment(audio)
            }
        }
    }

    private fun finalizeSegment(audio: LiveAudioIO) {
        if (!segmentHasSpeech) return
        segmentHasSpeech = false
        val pcm = synchronized(speechBuffer) {
            val bytes = speechBuffer.toByteArray()
            speechBuffer.reset()
            bytes
        }
        if (pcm.size < MIN_SEGMENT_BYTES) return

        scope.launch {
            val wav = writeWav(pcm) ?: return@launch
            try {
                val text = transcriber.transcribe(wav, "audio/wav")
                if (!text.isNullOrBlank()) {
                    onUserUtterance?.invoke(text.trim())
                } else {
                    onStatus?.invoke("لم يُتمكّن Whisper من تفريغ المقطع.")
                }
            } finally {
                wav.delete()
            }
        }
    }

    /** Speaks the assistant reply through Android TTS. */
    fun speak(text: String) {
        val engine = tts ?: return
        if (!ttsReady || text.isBlank()) {
            onAssistantSpeechEnd?.invoke()
            return
        }
        engine.speak(text.trim(), TextToSpeech.QUEUE_FLUSH, null, "cura-live-${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
        speaking = false
        onAssistantSpeechEnd?.invoke()
    }

    fun stop() {
        running.set(false)
        sharedAudio?.shutdown()
        sharedAudio = null
        micActive = false
        tts?.stop()
        speaking = false
        synchronized(speechBuffer) { speechBuffer.reset() }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (ignored: Exception) {
            // already released
        }
        tts = null
        ttsReady = false
    }

    /** Wraps raw 16 kHz PCM into a 16-bit mono WAV for Whisper. */
    private fun writeWav(pcm: ByteArray): File? = try {
        val dir = File(context.cacheDir, "cura_cache").apply { mkdirs() }
        val file = File(dir, "alt_${System.currentTimeMillis()}.wav")
        FileOutputStream(file).use { out ->
            val sampleRate = LiveAudioIO.CAPTURE_RATE
            val byteRate = sampleRate * 2
            val header = ByteArray(44)
            fun put(offset: Int, value: Int, bytes: Int) {
                for (i in 0 until bytes) header[offset + i] = ((value shr (8 * i)) and 0xFF).toByte()
            }
            header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
            put(4, 36 + pcm.size, 4)
            header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
            put(16, 16, 4)
            put(20, 1, 2) // PCM
            put(22, 1, 2) // mono
            put(24, sampleRate, 4)
            put(28, byteRate, 4)
            put(32, 2, 2) // block align
            put(34, 16, 2) // bits
            header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
            put(40, pcm.size, 4)
            out.write(header)
            out.write(pcm)
        }
        file
    } catch (e: Exception) {
        null
    }

    companion object {
        const val SILENCE_CUT_MS = 900L
        const val MIN_SEGMENT_BYTES = LiveAudioIO.FRAME_BYTES * 25 // ≥1 s
    }
}
