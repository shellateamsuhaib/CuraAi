package com.cura.medicalai.ui.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cura.medicalai.CuraGraph
import com.cura.medicalai.ai.ChatRequest
import com.cura.medicalai.ai.ChatTurn
import com.cura.medicalai.ai.CuraMode
import com.cura.medicalai.ai.MultimodalPart
import com.cura.medicalai.ai.RouterEvent
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.data.repo.AttachmentMeta
import com.cura.medicalai.data.repo.Citation
import com.cura.medicalai.media.MedicalTerm
import com.cura.medicalai.rag.model.RetrievedPassage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================================================================
// UI models
// ============================================================================
data class UiMessage(
    val id: String,
    val role: String,
    val text: String,
    val citations: List<Citation> = emptyList(),
    val attachments: List<AttachmentMeta> = emptyList(),
    val provider: String? = null,
    val createdAt: Long = 0L,
) {
    val isUser: Boolean get() = role == ChatTurn.ROLE_USER
}

data class PendingAttachment(
    val uri: Uri,
    val kind: String, // image | video | pdf | audio
    val name: String,
    val mimeType: String,
)

data class CitationSelection(val citation: Citation, val passageText: String?)

/**
 * Chat screen controller: attachments → RAG (Qdrant + PubMed + OpenFDA) →
 * strict zero-hallucination gate → router streaming → citation verification →
 * Room persistence → quick actions (flashcards / PDF / live discussion).
 */
class ChatViewModel(private val graph: CuraGraph) : ViewModel() {

    // ------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------
    private val _messages = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    private val _mode = MutableStateFlow(CuraMode.GENERAL)
    val mode: StateFlow<CuraMode> = _mode.asStateFlow()

    val inputText = MutableStateFlow("")

    private val _pending = MutableStateFlow<List<PendingAttachment>>(emptyList())
    val pending: StateFlow<List<PendingAttachment>> = _pending.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText.asStateFlow()

    private val _workingLabel = MutableStateFlow<String?>(null)
    val workingLabel: StateFlow<String?> = _workingLabel.asStateFlow()

    private val _citationSheet = MutableStateFlow<CitationSelection?>(null)
    val citationSheet: StateFlow<CitationSelection?> = _citationSheet.asStateFlow()

    private val _termSheet = MutableStateFlow<MedicalTerm?>(null)
    val termSheet: StateFlow<MedicalTerm?> = _termSheet.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private val _sharePdf = MutableSharedFlow<Uri>(extraBufferCapacity = 2)
    val sharePdf: SharedFlow<Uri> = _sharePdf.asSharedFlow()

    val pill: StateFlow<com.cura.medicalai.ai.QuotaPill> = graph.router.quotaPill
    val routerNotices: SharedFlow<String> = graph.router.notices

    private var chatId: String? = null
    private var observeJob: Job? = null
    private var streamJob: Job? = null
    private var libraryNoticeShown = false
    private var lastPassages: List<RetrievedPassage> = emptyList()

    init {
        viewModelScope.launch {
            // Keep a single active thread; create one on first run.
            val chats = graph.chatRepository.observeChats().first()
            val chat = chats.firstOrNull() ?: graph.chatRepository.createChat(CuraMode.GENERAL.assetKey)
            openChat(chat.id)
            graph.router.refreshPill()
        }
        viewModelScope.launch {
            graph.router.notices.collect { _toasts.tryEmit(it) }
        }
    }

    // ------------------------------------------------------------------
    // Chat switching
    // ------------------------------------------------------------------
    fun chatList(): kotlinx.coroutines.flow.Flow<List<com.cura.medicalai.data.db.ChatEntity>> =
        graph.chatRepository.observeChats()

    fun openChat(id: String) {
        chatId = id
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            graph.chatRepository.observeMessages(id).collect { list ->
                _messages.value = list.map { it.toUi() }
            }
        }
    }

    fun startNewChat() {
        viewModelScope.launch {
            val chat = graph.chatRepository.createChat(_mode.value.assetKey)
            openChat(chat.id)
        }
    }

    fun setMode(mode: CuraMode) {
        _mode.value = mode
        chatId?.let { id -> viewModelScope.launch { graph.chatRepository.touchChat(id, mode.assetKey) } }
    }

    fun dismissCitationSheet() {
        _citationSheet.value = null
    }

    fun dismissTermSheet() {
        _termSheet.value = null
    }

    fun openTerm(term: MedicalTerm) {
        _termSheet.value = term
    }

    // ------------------------------------------------------------------
    // Attachments
    // ------------------------------------------------------------------
    fun addAttachment(uri: Uri, kind: String, mimeType: String) {
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: kind
        _pending.value = _pending.value + PendingAttachment(uri, kind, name, mimeType)
    }

    fun removeAttachment(uri: Uri) {
        _pending.value = _pending.value.filterNot { it.uri == uri }
    }

    // ------------------------------------------------------------------
    // Send pipeline
    // ------------------------------------------------------------------
    fun send() {
        val text = inputText.value.trim()
        val attachments = _pending.value
        if (text.isBlank() && attachments.isEmpty()) return
        if (_busy.value) return

        val currentChat = chatId ?: return
        val currentMode = _mode.value
        streamJob?.cancel()

        streamJob = viewModelScope.launch {
            _busy.value = true
            _workingLabel.value = "تجهيز المرفقات…"
            val historySnapshot = _messages.value
            try {
                // 1) Attachments → multimodal parts + provider-agnostic excerpts
                val processed = processAttachments(attachments)
                val userText = buildString {
                    if (text.isNotBlank()) append(text)
                    processed.excerpts.forEach { excerpt ->
                        if (isNotBlank()) append("\n\n")
                        append(excerpt)
                    }
                }.trim()

                graph.chatRepository.saveMessage(
                    chatId = currentChat,
                    role = ChatTurn.ROLE_USER,
                    text = userText.ifBlank { "مرفق" },
                    mode = currentMode.assetKey,
                    attachments = attachments.map { AttachmentMeta(it.kind, it.name, it.mimeType) },
                )
                if (text.isNotBlank()) {
                    graph.chatRepository.titleFromFirstMessage(currentChat, text)
                }
                inputText.value = ""
                _pending.value = emptyList()

                // Everything that existed before this turn (Room may not have
                // emitted the message we just wrote yet).
                val previous = historySnapshot

                // 2) Unified RAG context (Qdrant + PubMed + OpenFDA)
                _workingLabel.value = "البحث في المراجع الطبية…"
                val contextBlocks = buildRagContext(userText)

                // 3) STRICT_RAG_ONLY gate — no LLM call when evidence is missing
                if (currentMode == CuraMode.STRICT_RAG && lastPassages.isEmpty()) {
                    graph.chatRepository.saveMessage(
                        chatId = currentChat,
                        role = ChatTurn.ROLE_MODEL,
                        text = ZERO_HALLUCINATION_MESSAGE,
                        mode = currentMode.assetKey,
                    )
                    return@launch
                }

                // 4) Build turns with smart trimming
                _workingLabel.value = "صياغة الإجابة…"
                val fullUserContent = if (contextBlocks.isBlank()) {
                    userText
                } else {
                    "$userText\n\n$contextBlocks"
                }
                val rawTurns = previous.map {
                    ChatTurn(
                        if (it.isUser) ChatTurn.ROLE_USER else ChatTurn.ROLE_MODEL,
                        it.text,
                    )
                } + ChatTurn(ChatTurn.ROLE_USER, fullUserContent)
                val trimmed = graph.router.trimHistory(rawTurns)

                val request = ChatRequest(
                    systemPrompt = graph.systemPromptFactory.buildCuraSystemPrompt(
                        mode = currentMode,
                        dialect = graph.prefs.defaultDialect,
                        detailLevel = graph.prefs.detailLevel,
                        profileEnabled = graph.prefs.profileEnabled,
                        profileStage = graph.prefs.profileStage,
                        profileNotes = graph.prefs.profileNotes,
                    ),
                    turns = trimmed.turns,
                    multimodal = processed.parts,
                )

                // 5) Stream with auto-failover
                _streamingText.value = ""
                var provider: String? = null
                val answer = StringBuilder()
                graph.router.streamChat(request).collect { event ->
                    when (event) {
                        is RouterEvent.Chunk -> {
                            answer.append(event.text)
                            _streamingText.value = answer.toString()
                        }
                        is RouterEvent.ProviderSwitched -> provider = event.provider.pillLabel
                        is RouterEvent.Completed -> {
                            answer.clear()
                            answer.append(event.fullText)
                            provider = event.provider.pillLabel
                        }
                        is RouterEvent.Failed -> {
                            _streamingText.value = null
                            _toasts.tryEmit(event.message)
                        }
                    }
                }

                val finalText = answer.toString()
                _streamingText.value = null
                if (finalText.isBlank()) return@launch

                // 6) Programmatic citation verification against retrieved passages
                val citations = verifyCitations(finalText, lastPassages)
                val displayText = if (currentMode == CuraMode.STRICT_RAG) {
                    stripUnverifiedCitations(finalText, citations)
                } else {
                    finalText
                }

                graph.chatRepository.saveMessage(
                    chatId = currentChat,
                    role = ChatTurn.ROLE_MODEL,
                    text = displayText,
                    mode = currentMode.assetKey,
                    provider = provider,
                    citations = citations,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                _streamingText.value = null
                throw e
            } catch (e: Exception) {
                CuraLog.e("chat_send_failed", e)
                _streamingText.value = null
                _toasts.tryEmit("تعذّر إكمال الرد. تحقق من المفاتيح والاتصال ثم أعد المحاولة.")
            } finally {
                _workingLabel.value = null
                _busy.value = false
            }
        }
    }

    fun stopStreaming() {
        streamJob?.cancel()
        streamJob = null
        _streamingText.value = null
        _busy.value = false
        _workingLabel.value = null
    }

    // ------------------------------------------------------------------
    // RAG assembly
    // ------------------------------------------------------------------
    private suspend fun buildRagContext(question: String): String = coroutineScope {
        val ragDeferred = async {
            if (graph.ragEngine.libraryLinked) {
                _workingLabel.value = "البحث في مكتبة الـ 200 مرجع…"
                graph.ragEngine.search(question)
            } else {
                emptyList<RetrievedPassage>()
            }
        }
        val pubmedDeferred = async {
            if (graph.prefs.pubmedEnabled) {
                graph.pubmedClient.search(question)
            } else {
                emptyList<com.cura.medicalai.rag.PubmedClient.Citation>()
            }
        }
        val openFdaDeferred = async {
            if (graph.prefs.openFdaEnabled) {
                extractDrugPair(question)?.let { (a, b) ->
                    graph.openFdaClient.checkInteraction(a, b)
                }
            } else {
                null
            }
        }

        val passages = ragDeferred.await()
        val pubmed = pubmedDeferred.await()
        val interaction = openFdaDeferred.await()

        lastPassages = passages

        buildString {
            val retrieval = com.cura.medicalai.rag.CuraRagEngine.buildRetrievalBlock(passages)
            if (retrieval.isNotBlank()) {
                appendLine(retrieval)
                appendLine()
            } else if (!graph.ragEngine.libraryLinked && !libraryNoticeShown) {
                libraryNoticeShown = true
                appendLine(
                    "[تنبيه للمساعد: مكتبة الـ 200 مرجع غير مربوطة بعد — " +
                        "اعتمد على PubMed وOpenFDA ووضّح ذلك للمستخدم بلطف.]",
                )
                appendLine()
            }
            val pubmedBlock = graph.pubmedClient.buildContextBlock(pubmed)
            if (pubmedBlock.isNotBlank()) {
                appendLine(pubmedBlock)
                appendLine()
            }
            interaction?.let { outcome ->
                appendLine("[OpenFDA — فحص تفاعل ثنائي الاتجاه]")
                appendLine("الدواء الأول: ${outcome.drugA} | الدواء الثاني: ${outcome.drugB}")
                if (outcome.hasAnyMatch) {
                    appendLine("اتجاه ${outcome.drugA} → ${outcome.drugB}: ${outcome.forwardMatches.size} نتيجة")
                    outcome.forwardMatches.take(2).forEach { appendLine("• ${com.cura.medicalai.rag.OpenFdaClient.labelSummary(it)}") }
                    appendLine("اتجاه ${outcome.drugB} → ${outcome.drugA}: ${outcome.backwardMatches.size} نتيجة")
                    outcome.backwardMatches.take(2).forEach { appendLine("• ${com.cura.medicalai.rag.OpenFdaClient.labelSummary(it)}") }
                } else {
                    appendLine(com.cura.medicalai.rag.OpenFdaClient.NO_EVIDENCE_MESSAGE)
                }
                appendLine(com.cura.medicalai.rag.OpenFdaClient.NEVER_SAFE_NOTE)
            }
        }.trim()
    }

    /** Detects «تفاعل X و Y» / «between X and Y» style questions. */
    private fun extractDrugPair(question: String): Pair<String, String>? {
        val regex = Regex(
            "(?:تفاعل|بين|between)\\s+([A-Za-z][A-Za-z\\-]{2,})\\s+(?:و|and|with)\\s+([A-Za-z][A-Za-z\\-]{2,})",
            RegexOption.IGNORE_CASE,
        )
        val match = regex.find(question) ?: return null
        val a = match.groupValues[1]
        val b = match.groupValues[2]
        return if (a.equals(b, true)) null else a to b
    }

    // ------------------------------------------------------------------
    // Attachment processing
    // ------------------------------------------------------------------
    private data class ProcessedAttachments(
        val parts: List<MultimodalPart>,
        val excerpts: List<String>,
    )

    private suspend fun processAttachments(items: List<PendingAttachment>): ProcessedAttachments =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext ProcessedAttachments(emptyList(), emptyList())
            val parts = mutableListOf<MultimodalPart>()
            val excerpts = mutableListOf<String>()
            items.forEach { item ->
                try {
                    when (item.kind) {
                        "image" -> {
                            val bitmap = graph.attachmentProcessor.loadBitmap(item.uri) ?: return@forEach
                            parts += MultimodalPart(
                                mimeType = "image/jpeg",
                                base64 = graph.attachmentProcessor.bitmapToBase64(bitmap),
                            )
                            bitmap.recycle()
                            excerpts += "[مرفق صورة: ${item.name}]"
                        }
                        "pdf" -> {
                            _workingLabel.value = "قراءة ملف PDF بالرؤية (OCR)…"
                            val text = graph.pdfVisionOcr.ocrPdf(item.uri, graph.prefs.pdfOcrMaxPages)
                            if (!text.isNullOrBlank()) {
                                excerpts += "[نص مستخرج من PDF «${item.name}» عبر Vision OCR]\n$text"
                            } else {
                                excerpts += "[تعذّرت قراءة محتوى PDF «${item.name}»]"
                            }
                        }
                        "video" -> {
                            val file = graph.attachmentProcessor.cacheAttachment(
                                item.uri,
                                maxBytes = com.cura.medicalai.media.AttachmentProcessor.MAX_VIDEO_BYTES,
                            )
                            if (file != null) {
                                val base64 = android.util.Base64.encodeToString(
                                    file.readBytes(),
                                    android.util.Base64.NO_WRAP,
                                )
                                parts += MultimodalPart("video/mp4", base64)
                                excerpts += "[مرفق فيديو قصير: ${item.name}]"
                            } else {
                                excerpts += "[الفيديو «${item.name}» أكبر من الحجم المسموح (15MB)]"
                            }
                        }
                        "audio" -> {
                            val file = graph.attachmentProcessor.cacheAttachment(item.uri)
                            if (file != null) {
                                _workingLabel.value = "تفريغ الرسالة الصوتية…"
                                val transcript = graph.transcriber.transcribe(file, item.mimeType)
                                excerpts += if (!transcript.isNullOrBlank()) {
                                    "[رسالة صوتية من ${item.name}]\n$transcript"
                                } else {
                                    "[رسالة صوتية «${item.name}» — تعذّر تفريغها نصيًا]"
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    CuraLog.w("attachment_failed", item.kind)
                    excerpts += "[تعذّر معالجة المرفق ${item.name}]"
                }
            }
            ProcessedAttachments(parts, excerpts)
        }

    // ------------------------------------------------------------------
    // Citation verification (STRICT_RAG_ONLY enforcement)
    // ------------------------------------------------------------------
    fun verifyCitations(answer: String, passages: List<RetrievedPassage>): List<Citation> {
        val found = CITATION_REGEX.findAll(answer).map { match ->
            val book = match.groupValues[1].trim()
            val page = match.groupValues[2].toIntOrNull() ?: -1
            book to page
        }.distinct().toList()

        return found.map { (book, page) ->
            val passage = passages.firstOrNull {
                it.payload.bookTitle.trim() == book && it.payload.pageNumber == page
            }
            Citation(
                bookTitle = book,
                pageNumber = page,
                specialty = passage?.payload?.specialty ?: "",
                sourceFile = passage?.payload?.sourceFile ?: "",
                score = passage?.score ?: 0.0,
                verified = passage != null,
            )
        }
    }

    private fun stripUnverifiedCitations(text: String, citations: List<Citation>): String {
        if (citations.none { !it.verified }) return text
        return CITATION_REGEX.replace(text) { match ->
            val book = match.groupValues[1].trim()
            val page = match.groupValues[2].toIntOrNull() ?: -1
            val verified = citations.any { it.bookTitle == book && it.pageNumber == page && it.verified }
            if (verified) match.value else ""
        }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun openCitation(citation: Citation) {
        val passage = lastPassages.firstOrNull {
            it.payload.bookTitle == citation.bookTitle && it.payload.pageNumber == citation.pageNumber
        }
        _citationSheet.value = CitationSelection(citation, passage?.payload?.text)
    }

    // ------------------------------------------------------------------
    // Quick actions under every assistant answer
    // ------------------------------------------------------------------
    fun generateFlashcardsFrom(message: UiMessage) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _workingLabel.value = "توليد بطاقات المذاكرة…"
            try {
                val cards = graph.libraryRepository.generateFlashcards(
                    router = graph.router,
                    systemPrompt = graph.systemPromptFactory.buildCuraSystemPrompt(CuraMode.EXAM),
                    sourceText = message.text.take(6000),
                )
                _toasts.tryEmit(
                    if (cards > 0) "تم حفظ $cards بطاقة مذاكرة في المكتبة."
                    else "تعذّر توليد بطاقات من هذا الرد.",
                )
            } catch (e: Exception) {
                CuraLog.e("flashcard_gen_failed", e)
                _toasts.tryEmit("فشل توليد البطاقات.")
            } finally {
                _workingLabel.value = null
                _busy.value = false
            }
        }
    }

    fun exportAnswerToPdf(message: UiMessage) {
        viewModelScope.launch {
            _workingLabel.value = "تصدير PDF…"
            val result = withContext(Dispatchers.IO) {
                graph.pdfExporter.export(
                    title = "Cura — إجابة مرجعية",
                    body = message.text,
                    citations = message.citations.map {
                        "[${it.bookTitle} | صـ ${it.pageNumber}]"
                    },
                    modeLabel = _mode.value.arabicLabel,
                )
            }
            _workingLabel.value = null
            if (result != null) {
                _sharePdf.tryEmit(result.uri)
            } else {
                _toasts.tryEmit("تعذّر إنشاء ملف PDF.")
            }
        }
    }

    /** Text handed to the live call when pressing «ناقش هذا الرد صوتيًا». */
    fun liveCallContextFor(message: UiMessage): String = buildString {
        append("سياق مُجهّز من المحادثة للنقاش الصوتي:\n")
        append(message.text.take(1600))
        if (message.citations.isNotEmpty()) {
            append("\nالمراجع: ")
            append(message.citations.joinToString("، ") { "[${it.bookTitle} | صـ ${it.pageNumber}]" })
        }
    }

    companion object {
        val CITATION_REGEX = Regex("\\[([^\\]|]+?)\\s*\\|\\s*صـ?\\s*(\\d+)\\s*\\]")
        const val ZERO_HALLUCINATION_MESSAGE =
            "لم أجد في الفقرات المرجعية المسترجعة معلومات كافية للإجابة عن هذا السؤال بدقة."

        fun provideFactory(graph: CuraGraph): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    ChatViewModel(graph) as T
            }
    }
}

private fun com.cura.medicalai.data.db.MessageEntity.toUi(): UiMessage = UiMessage(
    id = id,
    role = role,
    text = text,
    citations = com.cura.medicalai.data.repo.CitationJson.decode(citationsJson),
    attachments = com.cura.medicalai.data.repo.AttachmentJson.decode(attachmentsJson),
    provider = provider,
    createdAt = createdAt,
)
