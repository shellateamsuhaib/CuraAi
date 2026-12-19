package com.cura.medicalai.live

import android.annotation.SuppressLint

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build

/**
 * Full-duplex audio pipeline for the live call.
 *
 * Capture : AudioRecord 16 kHz / 16-bit / PCM mono with AcousticEchoCanceler
 *          + NoiseSuppressor attached to the recorder's audioSessionId so the
 *          assistant's own voice never triggers a false interruption.
 * Playback: AudioTrack 24 kHz / 16-bit / PCM mono, streaming mode with the
 *          low-latency performance profile.
 */
class LiveAudioIO {

    data class MicFrame(val pcm: ByteArray, val rms: Float)

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    @Volatile
    private var recording = false

    @Volatile
    private var playing = false

    val isPlaying: Boolean get() = playing

    // ------------------------------------------------------------------
    // Microphone
    // ------------------------------------------------------------------
    // RECORD_AUDIO is requested at runtime before any capture starts.
    @SuppressLint("MissingPermission")
    fun startRecording(onFrame: (MicFrame) -> Unit): Boolean {
        if (recording) return true
        val minBuffer = AudioRecord.getMinBufferSize(
            CAPTURE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer == AudioRecord.ERROR || minBuffer == AudioRecord.ERROR_BAD_VALUE) return false

        val bufferSize = maxOf(minBuffer, FRAME_BYTES * 4)
        val record = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                CAPTURE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } else {
            @Suppress("DEPRECATION")
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                CAPTURE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }

        // AEC + NS on the recorder session (API 16+, guarded by availability).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            val sessionId = record.audioSessionId
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.also { it.enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.also { it.enabled = true }
            }
        }

        audioRecord = record
        recording = true
        record.startRecording()

        Thread(
            {
                val buffer = ByteArray(FRAME_BYTES)
                while (recording) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val frame = buffer.copyOf(read)
                        onFrame(MicFrame(frame, rmsOf(frame)))
                    }
                }
            },
            "cura-mic",
        ).start()
        return true
    }

    fun stopRecording() {
        recording = false
        try {
            audioRecord?.stop()
        } catch (ignored: Exception) {
            // already stopped
        }
        audioRecord?.release()
        audioRecord = null
        echoCanceler?.release()
        echoCanceler = null
        noiseSuppressor?.release()
        noiseSuppressor = null
    }

    // ------------------------------------------------------------------
    // Speaker
    // ------------------------------------------------------------------
    fun ensureTrack(): AudioTrack {
        audioTrack?.let { return it }
        val minBuffer = AudioTrack.getMinBufferSize(
            PLAYBACK_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBuffer, PLAYBACK_RATE) // ≥1s of headroom
        val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioTrack.Builder()
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(PLAYBACK_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferSize)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION,
                PLAYBACK_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
                AudioTrack.MODE_STREAM,
            )
        }
        audioTrack = track
        return track
    }

    /** Queues one decoded PCM chunk (24 kHz mono) for playback. */
    fun play(pcm: ByteArray) {
        val track = ensureTrack()
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
            try {
                track.play()
            } catch (ignored: Exception) {
                // play() can race with a concurrent pause()
            }
        }
        playing = true
        track.write(pcm, 0, pcm.size)
    }

    /**
     * True barge-in primitive: immediately silence the assistant by pausing
     * and flushing the AudioTrack buffer (spec: pause() + flush()).
     */
    fun interruptPlayback() {
        playing = false
        val track = audioTrack ?: return
        try {
            track.pause()
            track.flush()
        } catch (ignored: Exception) {
            // track may already be stopped
        }
    }

    fun resumePlayback() {
        val track = audioTrack ?: return
        try {
            track.play()
        } catch (ignored: Exception) {
            // nothing buffered yet
        }
    }

    fun stopPlayback() {
        playing = false
        val track = audioTrack ?: return
        try {
            track.pause()
            track.flush()
            track.stop()
        } catch (ignored: Exception) {
            // best effort
        }
        track.release()
        audioTrack = null
    }

    fun shutdown() {
        stopRecording()
        stopPlayback()
    }

    /** RMS energy of a 16-bit PCM frame — feeds the local VAD. */
    private fun rmsOf(frame: ByteArray): Float {
        if (frame.size < 2) return 0f
        var sum = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < frame.size) {
            val sample = ((frame[i + 1].toInt() shl 8) or (frame[i].toInt() and 0xFF)).toShort()
            sum += sample.toDouble() * sample.toDouble()
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        return kotlin.math.sqrt(sum / samples).toFloat()
    }

    companion object {
        const val CAPTURE_RATE = 16_000
        const val PLAYBACK_RATE = 24_000
        const val FRAME_MS = 40
        val FRAME_BYTES: Int = CAPTURE_RATE * FRAME_MS / 1000 * 2
    }
}
