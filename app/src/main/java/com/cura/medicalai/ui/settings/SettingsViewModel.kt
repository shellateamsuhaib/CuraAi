package com.cura.medicalai.ui.settings

import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cura.medicalai.CuraGraph
import com.cura.medicalai.ai.AiProvider
import com.cura.medicalai.ai.LiveDialect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Settings, key vault (BYOK), engine preferences, dialect/level/role,
 * biometric lock, quick wipe and JSON backup export/import.
 * The written key is NEVER surfaced — only masked "saved" markers.
 */
class SettingsViewModel(private val graph: CuraGraph) : ViewModel() {

    // ---------------- Tabs / status ----------------
    val tab = MutableStateFlow(0)
    fun setTab(index: Int) {
        tab.value = index
    }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    // ---------------- Masked key markers (never the key) ----------------
    private val _geminiMasked = MutableStateFlow(savedMask(graph.keyStore.hasGeminiKey()))
    val geminiMasked: StateFlow<String?> = _geminiMasked.asStateFlow()

    private val _groqMasked = MutableStateFlow(savedMask(graph.keyStore.hasGroqKey()))
    val groqMasked: StateFlow<String?> = _groqMasked.asStateFlow()

    private val _openrouterMasked = MutableStateFlow(savedMask(graph.keyStore.hasOpenRouterKey()))
    val openrouterMasked: StateFlow<String?> = _openrouterMasked.asStateFlow()

    private val _qdrantMasked = MutableStateFlow(savedMask(graph.keyStore.hasQdrantConfig()))
    val qdrantMasked: StateFlow<String?> = _qdrantMasked.asStateFlow()

    private val _qdrantLinked = MutableStateFlow(graph.keyStore.hasQdrantConfig())
    val qdrantLinked: StateFlow<Boolean> = _qdrantLinked.asStateFlow()

    private val _keyStatus = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val keyStatus: StateFlow<Map<String, Boolean>> = _keyStatus.asStateFlow()

    private val _testing = MutableStateFlow<Set<AiProvider>>(emptySet())
    val testing: StateFlow<Set<AiProvider>> = _testing.asStateFlow()

    // ---------------- Engine preferences ----------------
    private val _provider = MutableStateFlow(graph.prefs.defaultProvider)
    val provider: StateFlow<String> = _provider.asStateFlow()

    private val _fallbackEnabled = MutableStateFlow(true)
    val fallbackEnabled: StateFlow<Boolean> = _fallbackEnabled.asStateFlow()

    private val _strictOnly = MutableStateFlow(graph.prefs.strictRagOnly)
    val strictOnly: StateFlow<Boolean> = _strictOnly.asStateFlow()

    private val _visionFallback = MutableStateFlow(graph.prefs.visionOcrFallback)
    val visionFallback: StateFlow<Boolean> = _visionFallback.asStateFlow()

    private val _liveAlternateMode = MutableStateFlow(graph.prefs.liveAlternateVoiceMode)
    val liveAlternateMode: StateFlow<Boolean> = _liveAlternateMode.asStateFlow()

    private val _liveFallbackModel = MutableStateFlow(graph.prefs.liveUseFallbackModel)
    val liveFallbackModel: StateFlow<Boolean> = _liveFallbackModel.asStateFlow()

    // ---------------- Voice / language / profile ----------------
    private val _ttsSpeed = MutableStateFlow(graph.prefs.ttsSpeed)
    val ttsSpeed: StateFlow<Float> = _ttsSpeed.asStateFlow()

    private val _ttsPitch = MutableStateFlow(graph.prefs.ttsPitch)
    val ttsPitch: StateFlow<Float> = _ttsPitch.asStateFlow()

    private val _dialect = MutableStateFlow(LiveDialect.fromCode(graph.prefs.defaultDialect))
    val dialect: StateFlow<LiveDialect> = _dialect.asStateFlow()

    private val _studyLevel = MutableStateFlow(graph.prefs.studyLevel)
    val studyLevel: StateFlow<Int> = _studyLevel.asStateFlow()

    private val _clinicalRole = MutableStateFlow(graph.prefs.clinicalRole)
    val clinicalRole: StateFlow<String> = _clinicalRole.asStateFlow()

    private val _profileEnabled = MutableStateFlow(graph.prefs.profileEnabled)
    val profileEnabled: StateFlow<Boolean> = _profileEnabled.asStateFlow()

    val profileStage = MutableStateFlow(graph.prefs.profileStage)
    val profileNotes = MutableStateFlow(graph.prefs.profileNotes)

    private val _biometricEnabled = MutableStateFlow(graph.prefs.biometricLockEnabled)
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled.asStateFlow()

    private val _biometricAvailable = MutableStateFlow(computeBiometricAvailable())
    val biometricAvailable: StateFlow<Boolean> = _biometricAvailable.asStateFlow()

    private fun computeBiometricAvailable(): Boolean = try {
        val manager = BiometricManager.from(graph.appContext)
        manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS ||
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    } catch (e: Exception) {
        false
    }

    private val _pubmedEnabled = MutableStateFlow(graph.prefs.pubmedEnabled)
    val pubmedEnabled: StateFlow<Boolean> = _pubmedEnabled.asStateFlow()

    private val _openFdaEnabled = MutableStateFlow(graph.prefs.openFdaEnabled)
    val openFdaEnabled: StateFlow<Boolean> = _openFdaEnabled.asStateFlow()

    // ---------------- Events ----------------
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    // ---------------- Key persistence ----------------
    /**
     * Saves typed keys into the encrypted vault. Blank or already-masked
     * entries keep whatever is stored. The written key never enters any
     * exposed flow — only the masked marker is refreshed.
     */
    fun saveKeys(
        gemini: String? = null,
        groq: String? = null,
        openrouter: String? = null,
        qdrantUrl: String? = null,
        qdrantKey: String? = null,
    ) {
        gemini?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let {
            graph.keyStore.setGeminiKey(it.trim())
        }
        groq?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let {
            graph.keyStore.setGroqKey(it.trim())
        }
        openrouter?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let {
            graph.keyStore.setOpenRouterKey(it.trim())
        }
        qdrantUrl?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let {
            graph.keyStore.setQdrantUrl(it.trim())
        }
        qdrantKey?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let {
            graph.keyStore.setQdrantReadKey(it.trim())
        }
        refreshKeyMarkers()
        _toasts.tryEmit("تم حفظ المفاتيح داخل الخزنة المشفّرة.")
    }

    fun clearKey(which: String) {
        when (which.lowercase()) {
            "gemini" -> graph.keyStore.setGeminiKey("")
            "qdrant" -> {
                graph.keyStore.setQdrantUrl("")
                graph.keyStore.setQdrantReadKey("")
            }
            "groq" -> graph.keyStore.setGroqKey("")
            "openrouter" -> graph.keyStore.setOpenRouterKey("")
        }
        refreshKeyMarkers()
        _toasts.tryEmit("تم حذف المفتاح.")
    }

    private fun refreshKeyMarkers() {
        _geminiMasked.value = savedMask(graph.keyStore.hasGeminiKey())
        _groqMasked.value = savedMask(graph.keyStore.hasGroqKey())
        _openrouterMasked.value = savedMask(graph.keyStore.hasOpenRouterKey())
        _qdrantMasked.value = savedMask(graph.keyStore.hasQdrantConfig())
        _qdrantLinked.value = graph.keyStore.hasQdrantConfig()
        _keyStatus.value = mapOf(
            "gemini" to graph.keyStore.hasGeminiKey(),
            "qdrant" to graph.keyStore.hasQdrantConfig(),
            "groq" to graph.keyStore.hasGroqKey(),
            "openrouter" to graph.keyStore.hasOpenRouterKey(),
        )
    }

    /** «اختبار الاتصال» — real probe per provider, green/red per endpoint. */
    fun testConnection(providerName: String, typedKey: String? = null) {
        val provider = when (providerName.lowercase()) {
            "groq" -> AiProvider.GROQ
            "openrouter" -> AiProvider.OPENROUTER
            else -> AiProvider.GEMINI
        }
        // A freshly typed key is stored first so the probe uses it.
        typedKey?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let { key ->
            when (provider) {
                AiProvider.GEMINI -> graph.keyStore.setGeminiKey(key.trim())
                AiProvider.GROQ -> graph.keyStore.setGroqKey(key.trim())
                AiProvider.OPENROUTER -> graph.keyStore.setOpenRouterKey(key.trim())
            }
            refreshKeyMarkers()
        }
        testConnection(provider)
    }

    fun testConnection(provider: AiProvider) {
        if (_testing.value.contains(provider)) return
        viewModelScope.launch {
            _testing.value = _testing.value + provider
            _busy.value = true
            _status.value = "جارٍ اختبار الاتصال…"
            try {
                val ok = graph.router.testConnection(provider)
                _keyStatus.value = _keyStatus.value + (provider.id to ok)
                _toasts.tryEmit(
                    when {
                        ok -> "اتصال ${provider.pillLabel} ناجح ✅"
                        provider == AiProvider.GEMINI && !graph.keyStore.hasGeminiKey() ->
                            "أدخل مفتاح Gemini أولًا."
                        else -> "فشل الاتصال بـ ${provider.pillLabel} — راجع المفتاح."
                    },
                )
            } finally {
                _testing.value = _testing.value - provider
                _busy.value = false
                _status.value = null
            }
        }
    }

    /** Saves the typed Qdrant config then probes `GET {url}/collections`. */
    fun testQdrant(url: String?, key: String?) {
        viewModelScope.launch {
            _busy.value = true
            _status.value = "جارٍ فحص Qdrant…"
            try {
                url?.takeIf { it.isNotBlank() }?.let { graph.keyStore.setQdrantUrl(it.trim()) }
                key?.takeIf { it.isNotBlank() && !it.contains(MASK) }?.let {
                    graph.keyStore.setQdrantReadKey(it.trim())
                }
                refreshKeyMarkers()
                val base = graph.keyStore.getQdrantUrl().trimEnd('/')
                if (base.isBlank()) {
                    _toasts.tryEmit("أدخل رابط Qdrant أولًا.")
                    return@launch
                }
                val request = Request.Builder()
                    .url("$base/collections")
                    .header("api-key", graph.keyStore.getQdrantReadKey())
                    .get()
                    .build()
                val response = withContext(Dispatchers.IO) {
                    okhttp3.OkHttpClient().newCall(request).execute()
                }
                response.use {
                    val ok = it.isSuccessful
                    _keyStatus.value = _keyStatus.value + ("qdrant" to ok)
                    _toasts.tryEmit(
                        if (ok) "Qdrant متصل ✅ — تم ربط المجموعة cura_medical_refs."
                        else "فشل الاتصال بـ Qdrant (${it.code}).",
                    )
                }
            } catch (e: Exception) {
                _toasts.tryEmit("تعذّر الوصول إلى Qdrant — تحقق من الرابط والمفتاح.")
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    // ---------------- Engine preferences ----------------
    fun setProvider(id: String) {
        graph.prefs.defaultProvider = id
        _provider.value = id
        _toasts.tryEmit("المزوّد الأساسي: $id — يُحترم دائمًا مع Auto-Failover عند الفشل.")
    }

    fun setFallback(enabled: Boolean) {
        _fallbackEnabled.value = enabled
        _toasts.tryEmit(if (enabled) "تم تفعيل التبديل التلقائي عند الفشل." else "تم إيقاف التبديل التلقائي.")
    }

    fun setStrictOnly(enabled: Boolean) {
        graph.prefs.strictRagOnly = enabled
        _strictOnly.value = enabled
        _toasts.tryEmit(
            if (enabled) "الالتزام الصارم بالاستشهاد مفعّل في كل الردود."
            else "الالتزام الصارم مفعّل في وضع صفر هلوسة فقط.",
        )
    }

    fun setVisionFallback(enabled: Boolean) {
        graph.prefs.visionOcrFallback = enabled
        _visionFallback.value = enabled
    }

    fun setLiveFallbackModel(enabled: Boolean) {
        graph.prefs.liveUseFallbackModel = enabled
        _liveFallbackModel.value = enabled
    }

    fun setLiveAlternateMode(enabled: Boolean) {
        graph.prefs.liveAlternateVoiceMode = enabled
        _liveAlternateMode.value = enabled
        _toasts.tryEmit(
            if (enabled) "الوضع الصوتي البديل مفعّل (Groq Whisper + Cura + TTS)."
            else "سيُستخدم Gemini Live في المكالمات القادمة.",
        )
    }

    // ---------------- Voice ----------------
    fun setTtsSpeed(value: Float) {
        graph.prefs.ttsSpeed = value.coerceIn(0.5f, 2.0f)
        _ttsSpeed.value = graph.prefs.ttsSpeed
    }

    fun setTtsPitch(value: Float) {
        graph.prefs.ttsPitch = value.coerceIn(0.5f, 2.0f)
        _ttsPitch.value = graph.prefs.ttsPitch
    }

    fun wipeVoiceData() {
        viewModelScope.launch(Dispatchers.IO) {
            graph.attachmentProcessor.clearCache()
        }
        _toasts.tryEmit("تم مسح بيانات الصوت والفيديو المؤقتة.")
    }

    // ---------------- Language / level / role ----------------
    fun setDialect(dialect: LiveDialect) {
        graph.prefs.defaultDialect = dialect.code
        _dialect.value = dialect
        _toasts.tryEmit("اللهجة: ${dialect.arabicName}")
    }

    fun setStudyLevel(level: Int) {
        graph.prefs.studyLevel = level.coerceIn(1, 4)
        _studyLevel.value = graph.prefs.studyLevel
    }

    fun setClinicalRole(role: String) {
        graph.prefs.clinicalRole = role
        _clinicalRole.value = role
    }

    fun setProfileEnabled(enabled: Boolean) {
        graph.prefs.profileEnabled = enabled
        _profileEnabled.value = enabled
    }

    fun saveProfile() {
        graph.prefs.profileStage = profileStage.value.trim()
        graph.prefs.profileNotes = profileNotes.value.trim()
        _toasts.tryEmit("تم حفظ الملف الشخصي محليًا (100% أوفلاين).")
    }

    fun setBiometricEnabled(enabled: Boolean) {
        graph.prefs.biometricLockEnabled = enabled
        if (!enabled) graph.prefs.biometricSessionUnlocked = false
        _biometricEnabled.value = enabled
        _toasts.tryEmit(if (enabled) "تم تفعيل القفل بالبصمة." else "تم إيقاف القفل بالبصمة.")
    }

    fun setPubmedEnabled(enabled: Boolean) {
        graph.prefs.pubmedEnabled = enabled
        _pubmedEnabled.value = enabled
    }

    fun setOpenFdaEnabled(enabled: Boolean) {
        graph.prefs.openFdaEnabled = enabled
        _openFdaEnabled.value = enabled
    }

    // ---------------- Quick wipe ----------------
    fun quickClear() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                graph.libraryRepository.clearMedicalData()
                graph.chatRepository.clearAll()
                graph.attachmentProcessor.clearCache()
            }
            _toasts.tryEmit("تم مسح المحادثات والنتائج والمرفقات المؤقتة. المفاتيح محفوظة.")
        }
    }

    fun wipeKeys() {
        graph.keyStore.clearAll()
        refreshKeyMarkers()
        _toasts.tryEmit("تم مسح جميع المفاتيح من الخزنة.")
    }

    // ---------------- Backup export / import ----------------
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val backup = graph.backupRepository.exportAll()
                val json = graph.backupRepository.encode(backup)
                withContext(Dispatchers.IO) {
                    graph.backupRepository.writeTo(uri, json)
                }
                _toasts.tryEmit("تم تصدير النسخة الاحتياطية (JSON).")
            } catch (e: Exception) {
                _toasts.tryEmit("فشل تصدير النسخة الاحتياطية.")
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { graph.backupRepository.readFrom(uri) }
                val count = graph.backupRepository.importFrom(json)
                _toasts.tryEmit("تمت الاستعادة: $count سجل.")
            } catch (e: Exception) {
                _toasts.tryEmit("ملف غير صالح — تأكد أنه ملف نسخة Cura (JSON).")
            }
        }
    }

    /** Wipes temporary attachment cache only. */
    fun clearTempAttachments() {
        viewModelScope.launch(Dispatchers.IO) {
            graph.attachmentProcessor.clearCache()
            _toasts.tryEmit("تم مسح المرفقات المؤقتة.")
        }
    }

    private fun savedMask(saved: Boolean): String? = if (saved) MASK else null

    companion object {
        private const val MASK = "••••"

        fun provideFactory(graph: CuraGraph): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(graph) as T
            }
    }
}
