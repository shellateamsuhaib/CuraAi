package com.cura.medicalai.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cura.medicalai.CuraGraph
import com.cura.medicalai.ai.CuraMode
import com.cura.medicalai.data.db.FlashcardEntity
import com.cura.medicalai.data.db.McqEntity
import com.cura.medicalai.data.repo.Citation
import com.cura.medicalai.rag.OpenFdaClient
import com.cura.medicalai.rag.model.OpenFdaLabel
import com.cura.medicalai.rag.PubmedClient
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Library & tools controller: two-way Qdrant search → citations, PubMed
 * studies, OpenFDA labels, flashcard/MCQ generation from any topic with
 * Leitner grading + exam mode, offline calculators hand-off and the
 * daily streak/performance cards.
 */
class LibraryViewModel(private val graph: CuraGraph) : ViewModel() {

    // ---------------- Tabs ----------------
    val tab = MutableStateFlow(0)
    fun setTab(index: Int) {
        tab.value = index.coerceIn(0, 5)
    }

    // ---------------- Shared status ----------------
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    /** Context handed to the live call screen («ناقش النتيجة صوتيًا»). */
    private val _voiceContext = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val voiceContext: SharedFlow<String> = _voiceContext.asSharedFlow()

    // ---------------- Search tab ----------------
    val searchQuery = MutableStateFlow("")

    private val _citations = MutableStateFlow<List<Citation>>(emptyList())
    val citations: StateFlow<List<Citation>> = _citations.asStateFlow()

    private val _citationsError = MutableStateFlow<String?>(null)
    val citationsError: StateFlow<String?> = _citationsError.asStateFlow()

    // ---------------- Generation topic ----------------
    val topic = MutableStateFlow("")

    private val _flashcardsOn = MutableStateFlow(graph.prefs.examModeFlashcards)
    val flashcardsOn: StateFlow<Boolean> = _flashcardsOn.asStateFlow()

    private val _mcqsOn = MutableStateFlow(graph.prefs.examModeMcqs)
    val mcqsOn: StateFlow<Boolean> = _mcqsOn.asStateFlow()

    // ---------------- Articles (PubMed) ----------------
    private val _articles = MutableStateFlow<List<PubmedClient.Citation>>(emptyList())
    val articles: StateFlow<List<PubmedClient.Citation>> = _articles.asStateFlow()

    // ---------------- Drug labels (OpenFDA) ----------------
    private val _fdaResults = MutableStateFlow<List<OpenFdaLabel>>(emptyList())
    val fdaResults: StateFlow<List<OpenFdaLabel>> = _fdaResults.asStateFlow()

    // ---------------- Flashcards ----------------
    private val _flashcards = MutableStateFlow<List<FlashcardEntity>>(emptyList())
    val flashcards: StateFlow<List<FlashcardEntity>> = _flashcards.asStateFlow()

    private val _currentCard = MutableStateFlow<FlashcardEntity?>(null)
    val currentCard: StateFlow<FlashcardEntity?> = _currentCard.asStateFlow()

    // ---------------- MCQ ----------------
    private val _mcqs = MutableStateFlow<List<McqEntity>>(emptyList())
    val mcqs: StateFlow<List<McqEntity>> = _mcqs.asStateFlow()

    private val _currentMcq = MutableStateFlow<McqEntity?>(null)
    val currentMcq: StateFlow<McqEntity?> = _currentMcq.asStateFlow()

    // ---------------- Stats ----------------
    private val _perfStats = MutableStateFlow("لا توجد بيانات أدائك بعد.")
    val perfStats: StateFlow<String> = _perfStats.asStateFlow()

    private val _streak = MutableStateFlow("🔥 إتقان اليوم: 0 — استمر يوميًا")
    val streak: StateFlow<String> = _streak.asStateFlow()

    init {
        viewModelScope.launch {
            graph.libraryRepository.observeFlashcards().collect { cards ->
                _flashcards.value = cards
                if (_currentCard.value == null || cards.none { it.id == _currentCard.value?.id }) {
                    _currentCard.value = cards.firstOrNull()
                }
                refreshStats()
            }
        }
        viewModelScope.launch {
            graph.libraryRepository.observeMcqs().collect { items ->
                _mcqs.value = items
                if (_currentMcq.value == null || items.none { it.id == _currentMcq.value?.id }) {
                    _currentMcq.value = items.firstOrNull { !it.answered } ?: items.firstOrNull()
                }
                refreshStats()
            }
        }
    }

    // ------------------------------------------------------------------
    // Search (two-way: vector search → citations)
    // ------------------------------------------------------------------
    fun searchReferences() {
        val query = searchQuery.value.trim()
        if (query.isBlank()) {
            _citationsError.value = "اكتب نص السؤال أولًا."
            return
        }
        if (!graph.ragEngine.libraryLinked) {
            _citations.value = emptyList()
            _citationsError.value =
                "مكتبة الـ 200 مرجع غير مربوطة — أضف رابط Qdrant ومفتاح القراءة من الإعدادات. يمكنك المتابعة مع Gemini + PubMed + OpenFDA."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _status.value = "جارٍ البحث في المكتبة…"
            _citationsError.value = null
            try {
                val passages = graph.ragEngine.search(userQuestion = query)
                _citations.value = passages.map { p ->
                    Citation(
                        bookTitle = p.payload.bookTitle,
                        pageNumber = p.payload.pageNumber,
                        verified = true,
                    )
                }
                _citationsError.value =
                    if (passages.isEmpty()) "لا توجد فقرات مطابقة — جرّب صياغة أخرى."
                    else null
            } catch (e: Exception) {
                _citationsError.value = "تعذّر البحث في المكتبة — تحقق من الاتصال."
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    // ------------------------------------------------------------------
    // PubMed
    // ------------------------------------------------------------------
    fun searchArticles() {
        val query = topic.value.trim()
        if (query.isBlank()) {
            _toasts.tryEmit("اكتب موضوع البحث أولًا.")
            return
        }
        if (!graph.prefs.pubmedEnabled) {
            _toasts.tryEmit("PubMed معطَّل من الإعدادات.")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _status.value = "جارٍ البحث في PubMed…"
            try {
                val results = graph.pubmedClient.search(query, limit = 5)
                _articles.value = results
                _toasts.tryEmit(
                    if (results.isEmpty()) "لا توجد دراسات مطابقة."
                    else "تم العثور على ${results.size} دراسات.",
                )
            } catch (e: Exception) {
                _toasts.tryEmit("تعذّر الوصول إلى PubMed.")
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    // ------------------------------------------------------------------
    // OpenFDA drug labels
    // ------------------------------------------------------------------
    fun searchDrugLabels(name: String) {
        val query = name.trim()
        if (query.isBlank()) {
            _toasts.tryEmit("أدخل اسم الدواء أولًا.")
            return
        }
        if (!graph.prefs.openFdaEnabled) {
            _toasts.tryEmit("OpenFDA معطَّل من الإعدادات.")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _status.value = "جارٍ البحث في دليل OpenFDA…"
            try {
                val results = graph.openFdaClient.findDrugLabels(query, limit = 3)
                _fdaResults.value = results
                _toasts.tryEmit(
                    if (results.isEmpty()) OpenFdaClient.NO_EVIDENCE_MESSAGE
                    else "تم العثور على ${results.size} نشرات.",
                )
            } catch (e: Exception) {
                _fdaResults.value = emptyList()
                _toasts.tryEmit("تعذّر الوصول إلى OpenFDA.")
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    // ------------------------------------------------------------------
    // Flashcards generation / grading
    // ------------------------------------------------------------------
    fun setFlashcardsOn(enabled: Boolean) {
        graph.prefs.examModeFlashcards = enabled
        _flashcardsOn.value = enabled
    }

    fun setMcqsOn(enabled: Boolean) {
        graph.prefs.examModeMcqs = enabled
        _mcqsOn.value = enabled
    }

    fun loadFlashcards() {
        viewModelScope.launch {
            _currentCard.value = graph.libraryRepository.allFlashcards().firstOrNull()
            _currentMcq.value = graph.libraryRepository.allMcqs().firstOrNull { !it.answered }
                ?: graph.libraryRepository.allMcqs().firstOrNull()
            refreshStats()
        }
        _toasts.tryEmit("تم تحديث المكتبة.")
    }

    fun generateFlashcards(topicText: String) {
        val topic = topicText.trim()
        if (topic.isBlank()) {
            _toasts.tryEmit("اكتب الموضوع أولًا.")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _status.value = "جارٍ توليد البطاقات…"
            try {
                val count = graph.libraryRepository.generateFlashcards(
                    router = graph.router,
                    systemPrompt = graph.systemPromptFactory.buildCuraSystemPrompt(
                        CuraMode.EXAM,
                        graph.prefs.defaultDialect,
                        graph.prefs.detailLevel,
                    ),
                    sourceText = buildString {
                        appendLine("الموضوع المطلوب: $topic")
                        if (_flashcardsOn.value) {
                            appendLine("أدخل أسئلة من بنك الامتحانات إن وُجد.")
                        }
                        appendLine("ولّد 5 بطاقات سؤال/جواب مكتوبة بـ JSON.")
                    },
                )
                _toasts.tryEmit(
                    if (count > 0) "تم توليد وحفظ $count بطاقة."
                    else "تعذّر التوليد — جرّب صياغة الموضوع بشكل أوضح.",
                )
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    fun gradeCard(cardId: String, grade: Int) {
        val card = _flashcards.value.firstOrNull { it.id == cardId } ?: return
        viewModelScope.launch {
            graph.libraryRepository.gradeCard(card, correct = grade > 0)
        }
    }

    fun nextCard() {
        val cards = _flashcards.value
        if (cards.isEmpty()) {
            _currentCard.value = null
            return
        }
        val currentIndex = cards.indexOfFirst { it.id == _currentCard.value?.id }
        _currentCard.value = cards[(currentIndex + 1).mod(cards.size)]
    }

    fun deleteCard(id: String) {
        viewModelScope.launch {
            graph.libraryRepository.deleteFlashcard(id)
            _toasts.tryEmit("تم حذف البطاقة.")
        }
    }

    // ------------------------------------------------------------------
    // MCQ generation / answering
    // ------------------------------------------------------------------
    fun generateMcqs(topicText: String) {
        val topic = topicText.trim()
        if (topic.isBlank()) {
            _toasts.tryEmit("اكتب الموضوع أولًا.")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _status.value = "جارٍ توليد أسئلة MCQ…"
            try {
                val count = graph.libraryRepository.generateMcqs(
                    router = graph.router,
                    systemPrompt = graph.systemPromptFactory.buildCuraSystemPrompt(
                        CuraMode.EXAM,
                        graph.prefs.defaultDialect,
                        graph.prefs.detailLevel,
                    ),
                    topic = buildString {
                        appendLine(topic)
                        if (_mcqsOn.value) appendLine("وضع امتحان: بدون تلميحات في النص.")
                        appendLine("ولّد 5 أسئلة اختيار من متعدد بـ JSON.")
                    },
                )
                _toasts.tryEmit(
                    if (count > 0) "تم توليد وحفظ $count سؤال."
                    else "تعذّر توليد الأسئلة الآن.",
                )
            } finally {
                _busy.value = false
                _status.value = null
            }
        }
    }

    fun answerMcq(questionId: String, selectedIndex: Int) {
        viewModelScope.launch {
            graph.libraryRepository.answerMcq(questionId, selectedIndex)
            _currentMcq.value = _mcqs.value.firstOrNull { it.id == questionId }
        }
    }

    fun nextMcq() {
        val items = _mcqs.value
        if (items.isEmpty()) {
            _currentMcq.value = null
            return
        }
        val unanswered = items.filter { !it.answered }
        _currentMcq.value = unanswered.firstOrNull()
            ?: items[(items.indexOfFirst { it.id == _currentMcq.value?.id } + 1).mod(items.size)]
    }

    // ------------------------------------------------------------------
    // Live-call hand-off
    // ------------------------------------------------------------------
    fun discussVoice(context: String) {
        _voiceContext.tryEmit(context)
    }

    // ------------------------------------------------------------------
    // Stats (mastered vs needs-review, daily streak)
    // ------------------------------------------------------------------
    private fun refreshStats() {
        val cards = _flashcards.value
        val mastered = cards.count { it.lastGrade > 0 }
        val review = cards.size - mastered
        _perfStats.value = if (cards.isEmpty()) {
            "لا توجد بطاقات بعد — أولّد أول مجموعة."
        } else {
            "إتقان: $mastered بطاقة • يحتاج مراجعة: $review\nالمجموع: ${cards.size} بطاقة (Leitner Boxes)."
        }

        val items = _mcqs.value
        val answered = items.filter { it.answered }
        val correct = answered.count { it.selectedIndex == it.correctIndex }
        val mcqLine = if (items.isEmpty()) {
            "لا توجد أسئلة بعد."
        } else {
            "أجبت عن ${answered.size} من ${items.size} — صحيحة: $correct"
        }

        val todayKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
            .format(java.util.Date())
        val streakCount = if (graph.prefs.streakDay == todayKey && graph.prefs.streakCount > 0) {
            graph.prefs.streakCount
        } else {
            1
        }
        graph.prefs.streakDay = todayKey
        graph.prefs.streakCount = streakCount

        _streak.value = "🔥 سلسلة الأيام: $streakCount — إتقان اليوم: $mastered"
        _perfStats.value = _perfStats.value + "\n$mcqLine"
    }

    companion object {
        fun provideFactory(graph: CuraGraph): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    LibraryViewModel(graph) as T
            }
    }
}
