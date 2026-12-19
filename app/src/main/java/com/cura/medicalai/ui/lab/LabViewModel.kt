package com.cura.medicalai.ui.lab

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cura.medicalai.CuraGraph
import com.cura.medicalai.ai.ChatRequest
import com.cura.medicalai.ai.ChatTurn
import com.cura.medicalai.ai.CuraMode
import com.cura.medicalai.ai.MultimodalPart
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.data.db.InteractionCheckEntity
import com.cura.medicalai.data.db.LabResultEntity
import com.cura.medicalai.rag.model.DrugInteractionOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

// ============================================================================
// Structured report models (Gemini is asked to answer in this JSON shape)
// ============================================================================
data class LabTest(
    val name: String,
    val value: String,
    val unit: String,
    val reference: String,
    val classification: String,
    val interpretation: String,
)

data class RxDrug(
    val name: String,
    val active: String,
    val concentration: String,
    val dose: String,
    val frequency: String,
    val duration: String,
    val safety: String,
)

data class LabReport(
    val reportType: String, // lab | imaging | rx | raw
    val title: String,
    val tests: List<LabTest> = emptyList(),
    val drugs: List<RxDrug> = emptyList(),
    val examType: String = "",
    val findings: String = "",
    val impression: String = "",
    val summary: String = "",
    val rawText: String = "",
)

data class InteractionUi(
    val outcome: DrugInteractionOutcome,
    val id: String,
)

/**
 * مختبر التحاليل والروشتات + فاحص الأدوية (OpenFDA ثنائي الاتجاه).
 */
class LabViewModel(private val graph: CuraGraph) : ViewModel() {

    private val _report = MutableStateFlow<LabReport?>(null)
    val report: StateFlow<LabReport?> = _report.asStateFlow()

    private val _analyzing = MutableStateFlow(false)
    val analyzing: StateFlow<Boolean> = _analyzing.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _history = MutableStateFlow<List<LabResultEntity>>(emptyList())
    val history: StateFlow<List<LabResultEntity>> = _history.asStateFlow()

    private val _interactions = MutableStateFlow<List<InteractionUi>>(emptyList())
    val interactions: StateFlow<List<InteractionUi>> = _interactions.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    /** Text handed to the live call by «ناقش النتيجة صوتيًا». */
    private val _voiceContext = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val voiceContext: SharedFlow<String> = _voiceContext.asSharedFlow()

    init {
        viewModelScope.launch {
            graph.libraryRepository.observeLabResults().collect { _history.value = it }
        }
    }

    // ------------------------------------------------------------------
    // Analysis (image or PDF page → structured JSON → colored cards)
    // ------------------------------------------------------------------
    fun analyze(uri: Uri, kind: String) {
        if (_analyzing.value) return
        viewModelScope.launch {
            _analyzing.value = true
            _status.value = if (kind == "pdf") "قراءة الصفحات بالرؤية (OCR)…" else "تحليل الصورة…"
            try {
                val report = withContext(Dispatchers.IO) { runAnalysis(uri, kind) }
                if (report == null) {
                    _toasts.tryEmit("تعذّر تحليل الملف. جرّب صورة أوضح أو ملف PDF.")
                } else {
                    _report.value = report
                    graph.libraryRepository.saveLabResult(
                        LabResultEntity(
                            id = UUID.randomUUID().toString(),
                            reportType = report.reportType,
                            title = report.title,
                            payloadJson = encodeReport(report),
                            rawText = report.rawText.take(20_000),
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                }
            } catch (e: Exception) {
                CuraLog.e("lab_analyze_failed", e)
                _toasts.tryEmit("فشل التحليل — تحقق من المفاتيح والاتصال.")
            } finally {
                _status.value = null
                _analyzing.value = false
            }
        }
    }

    private suspend fun runAnalysis(uri: Uri, kind: String): LabReport? {
        val parts = mutableListOf<MultimodalPart>()
        var ocrText: String? = null

        if (kind == "pdf") {
            ocrText = graph.pdfVisionOcr.ocrPdf(uri, maxPages = graph.prefs.pdfOcrMaxPages)
            if (ocrText.isNullOrBlank()) return null
        } else {
            val bitmap = graph.attachmentProcessor.loadBitmap(uri, maxDim = 1280) ?: return null
            parts += MultimodalPart("image/jpeg", graph.attachmentProcessor.bitmapToBase64(bitmap, quality = 85))
            bitmap.recycle()
        }

        val userContent = buildString {
            if (!ocrText.isNullOrBlank()) {
                append("النص المستخرج من المستند:\n")
                append(ocrText.take(14_000))
            } else {
                append("حلّل الصورة المرفقة (تحاليل/أشعة/روشتة).")
            }
        }

        val answer = graph.router.complete(
            ChatRequest(
                systemPrompt = graph.systemPromptFactory.buildCuraSystemPrompt(CuraMode.LAB_IMAGING_RX),
                turns = listOf(ChatTurn(ChatTurn.ROLE_USER, userContent)),
                multimodal = parts,
                maxOutputTokens = 4000,
            ),
        )

        return parseReport(answer, ocrText ?: answer)
            ?: LabReport(
                reportType = "raw",
                title = "نتيجة غير منظّمة",
                summary = answer.trim(),
                rawText = answer,
            )
    }

    /**
     * Parses the strict JSON the analyzer mode must return; falls back to the
     * raw answer (still shown, never discarded).
     */
    fun parseReport(answer: String, rawText: String): LabReport? {
        return try {
        val json = JSONObject(extractJson(answer))
        val type = json.optString("report_type", "lab").lowercase()
        val title = json.optString("title").ifBlank { "تقرير مختبر" }
        val summary = json.optString("summary", "")

        val tests = mutableListOf<LabTest>()
        json.optJSONArray("tests")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                tests += LabTest(
                    name = o.optString("name"),
                    value = o.optString("value"),
                    unit = o.optString("unit"),
                    reference = o.optString("reference"),
                    classification = o.optString("classification", "غير قابل للتقييم"),
                    interpretation = o.optString("interpretation"),
                )
            }
        }

        val drugs = mutableListOf<RxDrug>()
        json.optJSONArray("drugs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                drugs += RxDrug(
                    name = o.optString("name"),
                    active = o.optString("active"),
                    concentration = o.optString("concentration"),
                    dose = o.optString("dose"),
                    frequency = o.optString("frequency"),
                    duration = o.optString("duration"),
                    safety = o.optString("safety"),
                )
            }
        }

        val imagingType = json.optString("exam_type", "")
        val findings = json.optString("findings", "")
        val impression = json.optString("impression", "")

        val hasContent = tests.isNotEmpty() || drugs.isNotEmpty() ||
            findings.isNotBlank() || impression.isNotBlank() || summary.isNotBlank()
        if (!hasContent) {
            null
        } else {
            LabReport(
                reportType = if (tests.isNotEmpty()) "lab" else if (drugs.isNotEmpty()) "rx"
                else if (findings.isNotBlank() || impression.isNotBlank()) "imaging" else type,
                title = title,
                tests = tests,
                drugs = drugs,
                examType = imagingType,
                findings = findings,
                impression = impression,
                summary = summary,
                rawText = rawText,
            )
        }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractJson(raw: String): String {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        return if (start >= 0 && end > start) raw.substring(start, end + 1) else raw
    }

    private fun encodeReport(report: LabReport): String = try {
        JSONObject().apply {
            put("report_type", report.reportType)
            put("title", report.title)
            put("summary", report.summary)
            put("exam_type", report.examType)
            put("findings", report.findings)
            put("impression", report.impression)
            put(
                "tests",
                org.json.JSONArray().apply {
                    report.tests.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("name", t.name); put("value", t.value); put("unit", t.unit)
                                put("reference", t.reference); put("classification", t.classification)
                                put("interpretation", t.interpretation)
                            },
                        )
                    }
                },
            )
            put(
                "drugs",
                org.json.JSONArray().apply {
                    report.drugs.forEach { d ->
                        put(
                            JSONObject().apply {
                                put("name", d.name); put("active", d.active); put("concentration", d.concentration)
                                put("dose", d.dose); put("frequency", d.frequency); put("duration", d.duration)
                                put("safety", d.safety)
                            },
                        )
                    }
                },
            )
        }.toString()
    } catch (e: Exception) {
        "{}"
    }

    fun clearReport() {
        _report.value = null
    }

    // ------------------------------------------------------------------
    // OpenFDA bidirectional interaction checker
    // ------------------------------------------------------------------
    fun checkInteractions(drugs: List<String>) {
        val clean = drugs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.size < 2) {
            _toasts.tryEmit("أدخل دواءين على الأقل لفحص التفاعل.")
            return
        }
        viewModelScope.launch {
            _analyzing.value = true
            _status.value = "فحص النشرات الرسمية (OpenFDA)…"
            try {
                val outcomes = graph.openFdaClient.checkInteractionMatrix(clean)
                outcomes.forEach { outcome ->
                    val id = UUID.randomUUID().toString()
                    graph.libraryRepository.saveInteraction(
                        InteractionCheckEntity(
                            id = id,
                            drugsJson = org.json.JSONArray(clean).toString(),
                            outcomeJson = encodeOutcome(outcome),
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                    _interactions.value = _interactions.value + InteractionUi(outcome, id)
                }
                _toasts.tryEmit("اكتمل فحص ${outcomes.size} زوج دوائي.")
            } catch (e: Exception) {
                CuraLog.e("interaction_check_failed", e)
                _toasts.tryEmit("تعذّر الوصول إلى OpenFDA.")
            } finally {
                _status.value = null
                _analyzing.value = false
            }
        }
    }

    private fun encodeOutcome(outcome: DrugInteractionOutcome): String = try {
        JSONObject().apply {
            put("drugA", outcome.drugA)
            put("drugB", outcome.drugB)
            put("forward", outcome.forwardMatches.size)
            put("backward", outcome.backwardMatches.size)
            put("forwardFailed", outcome.forwardFailed)
            put("backwardFailed", outcome.backwardFailed)
            put("noEvidence", outcome.noEvidenceFound)
        }.toString()
    } catch (e: Exception) {
        "{}"
    }

    // ------------------------------------------------------------------
    // Voice discussion hand-off
    // ------------------------------------------------------------------
    fun discussVoice() {
        val current = _report.value ?: return
        val context = buildString {
            append("تحليل مختبر جاهز للنقاش الصوتي — النوع: ${current.reportType}\n")
            append("العنوان: ${current.title}\n")
            if (current.tests.isNotEmpty()) {
                append("الفحوصات:\n")
                current.tests.take(12).forEach {
                    append("- ${it.name}: ${it.value} ${it.unit} (المجال: ${it.reference}) → ${it.classification}\n")
                }
            }
            if (current.drugs.isNotEmpty()) {
                append("الروشتة:\n")
                current.drugs.take(10).forEach {
                    append("- ${it.name} ${it.concentration} | جرعة ${it.dose} | ${it.frequency} | ${it.duration}\n")
                }
            }
            if (current.findings.isNotBlank()) append("Findings: ${current.findings}\n")
            if (current.impression.isNotBlank()) append("Impression: ${current.impression}\n")
            if (current.summary.isNotBlank()) append("ملخص: ${current.summary}")
        }
        _voiceContext.tryEmit(context.take(3000))
    }

    /** Builds a chat message from the current report (send-to-chat). */
    fun toChatPrompt(): String {
        val current = _report.value ?: return ""
        return buildString {
            append("ناقش معي النتيجة التالية:\n")
            append(current.title)
            current.tests.take(8).forEach {
                append("\n- ${it.name}: ${it.value} ${it.unit} (مرجع ${it.reference}) → ${it.classification}")
            }
            current.drugs.take(6).forEach {
                append("\n- دواء: ${it.name} ${it.concentration} — ${it.dose} ${it.frequency} ${it.duration}")
            }
            if (current.impression.isNotBlank()) append("\nImpression: ${current.impression}")
        }
    }

    companion object {
        fun provideFactory(graph: CuraGraph): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    LabViewModel(graph) as T
            }
    }
}
