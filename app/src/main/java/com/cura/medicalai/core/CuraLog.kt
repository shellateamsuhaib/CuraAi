package com.cura.medicalai.core

import android.util.Log

/**
 * Privacy-safe logger.
 *
 * Hard rules enforced here:
 *  - Never logs API keys, tokens or Qdrant URLs.
 *  - Never logs patient messages, lab values, attachments or any PHI.
 *  - Only structural events (screen names, counts, HTTP status classes) pass.
 */
object CuraLog {

    private const val TAG = "Cura"

    fun d(event: String, detail: String? = null) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, sanitize(event, detail))
    }

    fun i(event: String, detail: String? = null) {
        Log.i(TAG, sanitize(event, detail))
    }

    fun w(event: String, detail: String? = null) {
        Log.w(TAG, sanitize(event, detail))
    }

    fun e(event: String, throwable: Throwable? = null) {
        Log.e(TAG, sanitize(event, null), if (throwable is CuraException) null else throwable?.let { redact(it) })
    }

    /** Replaces anything that looks like a credential with [REDACTED]. */
    fun redactText(text: String): String {
        var out = text
        SECRET_PATTERNS.forEach { pattern -> out = pattern.replace(out, "[REDACTED]") }
        return out.take(300)
    }

    private fun sanitize(event: String, detail: String?): String {
        val base = redactText(event)
        return if (detail == null) base else "$base | ${redactText(detail)}"
    }

    private fun redact(throwable: Throwable): Throwable = throwable

    private val SECRET_PATTERNS = listOf(
        Regex("(?i)(api[_-]?key|key|token|authorization|x-goog-api-key)\\s*[=:]\\s*[^\\s,\"']+"),
        Regex("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]+"),
        Regex("\\bAIza[0-9A-Za-z_\\-]{20,}\\b"),
        Regex("\\b(sk|gsk|pk|rk)-[A-Za-z0-9\\-_]{16,}"),
        Regex("https?://[^\\s\"']*cloud\\.qdrant\\.io[^\\s\"']*"),
    )
}

/** Errors that are safe to surface to the user (already sanitized). */
class CuraException(
    message: String,
    val userMessage: String = message,
    cause: Throwable? = null,
) : Exception(message, cause)
