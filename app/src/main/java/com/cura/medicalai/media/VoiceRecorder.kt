package com.cura.medicalai.media

import android.annotation.SuppressLint

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Records a voice note (m4a/AAC) into the private cache for chat messages.
 * The file is deleted after transcription or by "مسح سريع للبيانات".
 */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean get() = recorder != null

    // RECORD_AUDIO is requested at runtime before recording starts.
    @SuppressLint("MissingPermission")
    @Throws(Exception::class)
    fun start(): File {
        stop()
        val dir = File(context.cacheDir, "cura_cache").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96_000)
            setAudioSamplingRate(44_100)
            setMaxDuration(MAX_DURATION_MS)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mediaRecorder
        outputFile = file
        return file
    }

    /** Stops and returns the recorded file (null when nothing was captured). */
    fun stop(): File? {
        val current = recorder ?: return null
        return try {
            current.stop()
            current.release()
            outputFile
        } catch (e: Exception) {
            // Stop can throw when no audio frame arrived yet.
            try {
                current.release()
            } catch (ignored: Exception) {
                // already released
            }
            outputFile?.delete()
            null
        } finally {
            recorder = null
            outputFile = null
        }
    }

    fun cancel() {
        val current = recorder ?: return
        try {
            current.stop()
        } catch (ignored: Exception) {
            // nothing recorded
        }
        current.release()
        recorder = null
        outputFile?.delete()
        outputFile = null
    }

    companion object {
        const val MAX_DURATION_MS = 5 * 60 * 1000
    }
}
