package com.cura.medicalai.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

/**
 * Non-sensitive application settings.
 *
 * API keys and Qdrant credentials are NEVER stored here — they live inside
 * [SecureKeyStore] (EncryptedSharedPreferences / Android Keystore).
 * Nothing in this class writes medical content or secrets to Logcat.
 */
class CuraPreferences(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---------- Onboarding ----------
    private val _onboardingCompleted = boolState(KEY_ONBOARDING_DONE, false)
    var onboardingCompleted: Boolean
        get() = _onboardingCompleted.value
        set(value) = _onboardingCompleted.put(value)

    // ---------- Tool toggles ----------
    private val _pubmedEnabled = boolState(KEY_PUBMED_ENABLED, true)
    var pubmedEnabled: Boolean
        get() = _pubmedEnabled.value
        set(value) = _pubmedEnabled.put(value)

    private val _openFdaEnabled = boolState(KEY_OPENFDA_ENABLED, true)
    var openFdaEnabled: Boolean
        get() = _openFdaEnabled.value
        set(value) = _openFdaEnabled.put(value)

    // ---------- Language & detail ----------
    private val _defaultDialect = strState(KEY_DIALECT, DIALECT_FUSHA)
    var defaultDialect: String
        get() = _defaultDialect.value
        set(value) = _defaultDialect.put(value)

    private val _detailLevel = strState(KEY_DETAIL_LEVEL, LEVEL_STUDENT)
    var detailLevel: String
        get() = _detailLevel.value
        set(value) = _detailLevel.put(value)

    // ---------- Optional local profile ----------
    private val _profileEnabled = boolState(KEY_PROFILE_ENABLED, false)
    var profileEnabled: Boolean
        get() = _profileEnabled.value
        set(value) = _profileEnabled.put(value)

    private val _profileStage = strState(KEY_PROFILE_STAGE, "")
    var profileStage: String
        get() = _profileStage.value
        set(value) = _profileStage.put(value)

    private val _profileNotes = strState(KEY_PROFILE_NOTES, "")
    var profileNotes: String
        get() = _profileNotes.value
        set(value) = _profileNotes.put(value)

    // ---------- Security ----------
    private val _biometricLockEnabled = boolState(KEY_BIOMETRIC, false)
    var biometricLockEnabled: Boolean
        get() = _biometricLockEnabled.value
        set(value) = _biometricLockEnabled.put(value)

    private val _biometricUnlocked = boolState(KEY_BIOMETRIC_UNLOCKED, false)
    var biometricSessionUnlocked: Boolean
        get() = _biometricUnlocked.value
        set(value) = _biometricUnlocked.put(value)

    // ---------- Live call ----------
    private val _liveUseFallbackModel = boolState(KEY_LIVE_FALLBACK_MODEL, false)
    var liveUseFallbackModel: Boolean
        get() = _liveUseFallbackModel.value
        set(value) = _liveUseFallbackModel.put(value)

    private val _liveAlternateVoiceMode = boolState(KEY_LIVE_ALT_VOICE, false)
    var liveAlternateVoiceMode: Boolean
        get() = _liveAlternateVoiceMode.value
        set(value) = _liveAlternateVoiceMode.put(value)

    // ---------- Smart quota counters (local, daily) ----------
    private val _quotaDate = strState(KEY_QUOTA_DATE, "")
    var quotaDate: String
        get() = _quotaDate.value
        set(value) = _quotaDate.put(value)

    private val _geminiToday = intState(KEY_QUOTA_GEMINI, 0)
    var geminiRequestsToday: Int
        get() = _geminiToday.value
        set(value) = _geminiToday.put(value)

    private val _groqToday = intState(KEY_QUOTA_GROQ, 0)
    var groqRequestsToday: Int
        get() = _groqToday.value
        set(value) = _groqToday.put(value)

    private val _openRouterToday = intState(KEY_QUOTA_OPENROUTER, 0)
    var openRouterRequestsToday: Int
        get() = _openRouterToday.value
        set(value) = _openRouterToday.put(value)

    // ---------- Attachments ----------
    private val _pdfOcrMaxPages = intState(KEY_PDF_OCR_MAX_PAGES, 8)
    var pdfOcrMaxPages: Int
        get() = _pdfOcrMaxPages.value
        set(value) = _pdfOcrMaxPages.put(value)

    // ---------- Engine preferences ----------
    private val _defaultProvider = strState(KEY_DEFAULT_PROVIDER, "gemini")
    var defaultProvider: String
        get() = _defaultProvider.value
        set(value) = _defaultProvider.put(value)

    private val _strictRagOnly = boolState(KEY_STRICT_RAG_ONLY, false)
    var strictRagOnly: Boolean
        get() = _strictRagOnly.value
        set(value) = _strictRagOnly.put(value)

    private val _visionOcrFallback = boolState(KEY_VISION_OCR_FALLBACK, true)
    var visionOcrFallback: Boolean
        get() = _visionOcrFallback.value
        set(value) = _visionOcrFallback.put(value)

    private val _studyLevel = intState(KEY_STUDY_LEVEL, 2)
    var studyLevel: Int
        get() = _studyLevel.value
        set(value) = _studyLevel.put(value)

    private val _clinicalRole = strState(KEY_CLINICAL_ROLE, "طبيب")
    var clinicalRole: String
        get() = _clinicalRole.value
        set(value) = _clinicalRole.put(value)

    private val _ttsSpeed = floatState(KEY_TTS_SPEED, 1.0f)
    var ttsSpeed: Float
        get() = _ttsSpeed.value
        set(value) = _ttsSpeed.put(value)

    private val _ttsPitch = floatState(KEY_TTS_PITCH, 1.0f)
    var ttsPitch: Float
        get() = _ttsPitch.value
        set(value) = _ttsPitch.put(value)

    // ---------- Study tools ----------
    private val _examModeFlashcards = boolState(KEY_EXAM_FLASHCARDS, false)
    var examModeFlashcards: Boolean
        get() = _examModeFlashcards.value
        set(value) = _examModeFlashcards.put(value)

    private val _examModeMcqs = boolState(KEY_EXAM_MCQS, false)
    var examModeMcqs: Boolean
        get() = _examModeMcqs.value
        set(value) = _examModeMcqs.put(value)

    private val _streakDay = strState(KEY_STREAK_DAY, "")
    var streakDay: String
        get() = _streakDay.value
        set(value) = _streakDay.put(value)

    private val _streakCount = intState(KEY_STREAK_COUNT, 0)
    var streakCount: Int
        get() = _streakCount.value
        set(value) = _streakCount.put(value)

    private fun boolState(key: String, default: Boolean): BooleanState =
        BooleanState(sp, key, default)

    private fun strState(key: String, default: String): StringState =
        StringState(sp, key, default)

    private fun intState(key: String, default: Int): IntState =
        IntState(sp, key, default)

    private fun floatState(key: String, default: Float): FloatState =
        FloatState(sp, key, default)

    /** Removes every non-sensitive preference (used by "مسح سريع للبيانات"). */
    fun clearAll() {
        sp.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "cura_prefs"

        const val DIALECT_FUSHA = "fusha"
        const val DIALECT_EGYPTIAN = "egyptian"
        const val DIALECT_GULF = "gulf"
        const val DIALECT_LEVANTINE = "levantine"
        const val DIALECT_ENGLISH = "english_medical"

        const val LEVEL_SIMPLE = "simple"
        const val LEVEL_STUDENT = "student"
        const val LEVEL_CLINICAL = "clinical"

        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_PUBMED_ENABLED = "pubmed_enabled"
        private const val KEY_OPENFDA_ENABLED = "openfda_enabled"
        private const val KEY_DIALECT = "default_dialect"
        private const val KEY_DETAIL_LEVEL = "detail_level"
        private const val KEY_PROFILE_ENABLED = "profile_enabled"
        private const val KEY_PROFILE_STAGE = "profile_stage"
        private const val KEY_PROFILE_NOTES = "profile_notes"
        private const val KEY_BIOMETRIC = "biometric_lock_enabled"
        private const val KEY_BIOMETRIC_UNLOCKED = "biometric_session_unlocked"
        private const val KEY_LIVE_FALLBACK_MODEL = "live_use_fallback_model"
        private const val KEY_LIVE_ALT_VOICE = "live_alternate_voice_mode"
        private const val KEY_QUOTA_DATE = "quota_date"
        private const val KEY_QUOTA_GEMINI = "quota_gemini_today"
        private const val KEY_QUOTA_GROQ = "quota_groq_today"
        private const val KEY_QUOTA_OPENROUTER = "quota_openrouter_today"
        private const val KEY_PDF_OCR_MAX_PAGES = "pdf_ocr_max_pages"
        private const val KEY_DEFAULT_PROVIDER = "default_provider"
        private const val KEY_STRICT_RAG_ONLY = "strict_rag_only"
        private const val KEY_VISION_OCR_FALLBACK = "vision_ocr_fallback"
        private const val KEY_STUDY_LEVEL = "study_level"
        private const val KEY_CLINICAL_ROLE = "clinical_role"
        private const val KEY_TTS_SPEED = "tts_speed"
        private const val KEY_TTS_PITCH = "tts_pitch"
        private const val KEY_EXAM_FLASHCARDS = "exam_mode_flashcards"
        private const val KEY_EXAM_MCQS = "exam_mode_mcqs"
        private const val KEY_STREAK_DAY = "streak_day"
        private const val KEY_STREAK_COUNT = "streak_count"
    }
}

/** Compose-observable SharedPreferences helpers (no secrets stored here). */
internal class BooleanState(private val sp: SharedPreferences, private val key: String, def: Boolean) {
    private val state: MutableState<Boolean> = mutableStateOf(sp.getBoolean(key, def))
    val value: Boolean get() = state.value
    fun put(v: Boolean) {
        state.value = v
        sp.edit().putBoolean(key, v).apply()
    }
}

internal class StringState(private val sp: SharedPreferences, private val key: String, def: String) {
    private val state: MutableState<String> = mutableStateOf(sp.getString(key, def) ?: def)
    val value: String get() = state.value
    fun put(v: String) {
        state.value = v
        sp.edit().putString(key, v).apply()
    }
}

internal class IntState(private val sp: SharedPreferences, private val key: String, def: Int) {
    private val state: MutableState<Int> = mutableStateOf(sp.getInt(key, def))
    val value: Int get() = state.value
    fun put(v: Int) {
        state.value = v
        sp.edit().putInt(key, v).apply()
    }
}

internal class FloatState(private val sp: SharedPreferences, private val key: String, def: Float) {
    private val state: MutableState<Float> = mutableStateOf(sp.getFloat(key, def))
    val value: Float get() = state.value
    fun put(v: Float) {
        state.value = v
        sp.edit().putFloat(key, v).apply()
    }
}
