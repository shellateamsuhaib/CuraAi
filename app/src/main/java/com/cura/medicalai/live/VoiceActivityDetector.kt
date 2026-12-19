package com.cura.medicalai.live

/**
 * Energy-based voice activity detector used for TRUE BARGE-IN.
 *
 * While Cura is speaking, a sustained rise of the microphone RMS above the
 * adaptive threshold (with a short hang-over) is treated as the user talking
 * and immediately silences playback.
 */
class VoiceActivityDetector(
    private val startThreshold: Float = 750f,
    private val hangOverMs: Long = 450L,
    private val minSpeechMs: Long = 180L,
) {

    private var speechStartedAt = 0L
    private var lastLoudAt = 0L
    private var baseline = 120f

    /**
     * Feeds one frame; returns true the moment user speech is confirmed
     * (used to fire the barge-in).
     */
    fun onFrame(rms: Float, now: Long = System.currentTimeMillis()): Boolean {
        // Slow adaptive baseline follows quiet rooms; loud frames push it up.
        baseline = if (rms > baseline) baseline + (rms - baseline) * 0.05f
        else baseline - (baseline - rms) * 0.02f
        val dynamicThreshold = maxOf(startThreshold, baseline * 2.2f)

        return if (rms >= dynamicThreshold) {
            lastLoudAt = now
            if (speechStartedAt == 0L) speechStartedAt = now
            now - speechStartedAt >= minSpeechMs
        } else {
            if (now - lastLoudAt > hangOverMs) {
                speechStartedAt = 0L
                lastLoudAt = 0L
            }
            false
        }
    }

    fun reset() {
        speechStartedAt = 0L
        lastLoudAt = 0L
        baseline = 120f
    }

    /** Simple silence detector used by the alternate voice mode. */
    fun isSilent(rms: Float): Boolean = rms < maxOf(220f, baseline * 1.4f)
}
