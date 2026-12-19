package com.cura.medicalai.ui.library

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cura.medicalai.ui.components.BusyOverlay
import com.cura.medicalai.ui.components.SectionCard
import com.cura.medicalai.ui.theme.CuraColors
import kotlinx.coroutines.flow.collectLatest

/**
 * المكتبة والأدوات — البحث بالاتجاهين (Qdrant/Google)، مولّدات البطاقات
 * وMCQ من موضوع، السجلات التاريخية (PubMed) وأدلة الأدوية (OpenFDA)،
 * 8 حاسبات سريرية Offline، وسند الأداء اليدوي + شارات الـ streak.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryAndToolsScreen(
    viewModel: LibraryViewModel,
    onDiscussVoice: (String) -> Unit,
) {
    val context = LocalContext.current
    val tab by viewModel.tab.collectAsState()
    val topic by viewModel.topic.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val status by viewModel.status.collectAsState()
    val citations by viewModel.citations.collectAsState()
    val citationsError by viewModel.citationsError.collectAsState()
    val articles by viewModel.articles.collectAsState()
    val fdaResults by viewModel.fdaResults.collectAsState()
    val flashcards by viewModel.flashcards.collectAsState()
    val mcqs by viewModel.mcqs.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val flashcardsOn by viewModel.flashcardsOn.collectAsState()
    val mcqsOn by viewModel.mcqsOn.collectAsState()
    val perfStats by viewModel.perfStats.collectAsState()
    val currentCard by viewModel.currentCard.collectAsState()
    val currentMcq by viewModel.currentMcq.collectAsState()
    val streak by viewModel.streak.collectAsState()

    var calcType by remember { mutableStateOf(CalculatorType.BMI) }
    var calculator by remember { mutableStateOf(CalculatorInput()) }
    var fdaDrug by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(Unit) {
        viewModel.voiceContext.collectLatest { onDiscussVoice(it) }
    }

    Box2 {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Column {
                            Text(
                                "المكتبة والأدوات",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = streak,
                                style = MaterialTheme.typography.bodySmall,
                                color = CuraColors.Gold,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.loadFlashcards() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                    Tab(selected = tab == 0, onClick = { viewModel.setTab(0) }, text = { Text("البحث") })
                    Tab(selected = tab == 1, onClick = { viewModel.setTab(1) }, text = { Text("الدراسات") })
                    Tab(selected = tab == 2, onClick = { viewModel.setTab(2) }, text = { Text("أدلة الأدوية") })
                    Tab(selected = tab == 3, onClick = { viewModel.setTab(3) }, text = { Text("بطاقات") })
                    Tab(selected = tab == 4, onClick = { viewModel.setTab(4) }, text = { Text("MCQ") })
                    Tab(selected = tab == 5, onClick = { viewModel.setTab(5) }, text = { Text("حاسبات") })
                }

                when (tab) {
                    0 -> SearchTab(
                        query = searchQuery,
                        onQueryChange = { viewModel.searchQuery.value = it },
                        onSearch = { viewModel.searchReferences() },
                        citations = citations,
                        error = citationsError,
                        onDiscuss = { text -> viewModel.discussVoice(text) },
                    )

                    1 -> ArticlesTab(
                        topic = topic,
                        onTopicChange = { viewModel.topic.value = it },
                        onSearch = { viewModel.searchArticles() },
                        articles = articles,
                        busy = busy,
                        status = status,
                    )

                    2 -> DrugsTab(
                        drug = fdaDrug,
                        onDrugChange = { fdaDrug = it },
                        onSearch = { viewModel.searchDrugLabels(fdaDrug) },
                        results = fdaResults,
                        busy = busy,
                        status = status,
                        onDiscuss = { viewModel.discussVoice(it) },
                    )

                    3 -> FlashcardsTab(
                        topic = topic,
                        onTopicChange = { viewModel.topic.value = it },
                        onGenerate = { viewModel.generateFlashcards(topic) },
                        flashcardsOn = flashcardsOn,
                        onToggleFlashcardsOn = { viewModel.setFlashcardsOn(it) },
                        cards = flashcards,
                        current = currentCard,
                        onGrade = { card, grade ->
                            viewModel.gradeCard(card.id, grade)
                            viewModel.nextCard()
                        },
                        onDelete = { viewModel.deleteCard(it) },
                        perf = perfStats,
                        busy = busy,
                    )

                    4 -> McqTab(
                        topic = topic,
                        onTopicChange = { viewModel.topic.value = it },
                        onGenerate = { viewModel.generateMcqs(topic) },
                        mcqsOn = mcqsOn,
                        onToggleMcqsOn = { viewModel.setMcqsOn(it) },
                        questions = mcqs,
                        current = currentMcq,
                        onAnswer = { q, i -> viewModel.answerMcq(q.id, i) },
                        onRefresh = { viewModel.nextMcq() },
                        perf = perfStats,
                        busy = busy,
                    )

                    else -> CalculatorsTab(
                        type = calcType,
                        onTypeChange = { calcType = it },
                        input = calculator,
                        onInputChange = { calculator = it },
                        onDiscuss = { line -> viewModel.discussVoice(line) },
                    )
                }
            }
        }

        if (busy) {
            BusyOverlay(label = status ?: "جارٍ التنفيذ…")
        }
    }
}

@Composable
private fun Box2(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
        content()
    }
}

// ============================================================================
// Search tab
// ============================================================================
@Composable
private fun SearchTab(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    citations: List<com.cura.medicalai.data.repo.Citation>,
    error: String?,
    onDiscuss: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "بحث باتجاهين", subtitle = "المحور + استرجاع فقرات Qdrant ثم استخراج المراجع") {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text("مثال: Management of DKA in children") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSearch, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("بحث")
                    }
                }
            }
        }

        if (error != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CuraColors.Critical,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        if (citations.isNotEmpty()) {
            item {
                Text(
                    text = "المراجع المستخرجة (${citations.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            items(citations) { citation ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = citation.bookTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "صفحة ${citation.pageNumber} • ${if (citation.verified) "موثّقة" else "غير موثقة"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (citation.verified) CuraColors.Emerald else CuraColors.Critical,
                            )
                        }
                        TextButton(onClick = { onDiscuss("ناقش مرجع: ${citation.bookTitle} صفحة ${citation.pageNumber}") }) {
                            Icon(Icons.Default.VoiceChat, contentDescription = "ناقش", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// Articles (PubMed) tab
// ============================================================================
@Composable
private fun ArticlesTab(
    topic: String,
    onTopicChange: (String) -> Unit,
    onSearch: () -> Unit,
    articles: List<com.cura.medicalai.rag.PubmedClient.Citation>,
    busy: Boolean,
    status: String?,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "الدراسات الحديثة (PubMed)", subtitle = "esearch + esummary — آخر 5 نتائج بحد أقصى 3 طلبات/ثانية") {
                OutlinedTextField(
                    value = topic,
                    onValueChange = onTopicChange,
                    label = { Text("مثال: SGLT2 inhibitors heart failure") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onSearch, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) (status ?: "جارٍ البحث…") else "ابحث في PubMed")
                }
            }
        }

        if (articles.isEmpty() && !busy) {
            item {
                Text(
                    "لا توجد نتائج بعد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        }

        items(articles) { article ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${article.journal} • ${article.year} • PMID: ${article.pmid}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = article.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

// ============================================================================
// Drug labels (OpenFDA) tab
// ============================================================================
@Composable
private fun DrugsTab(
    drug: String,
    onDrugChange: (String) -> Unit,
    onSearch: () -> Unit,
    results: List<com.cura.medicalai.rag.model.OpenFdaLabel>,
    busy: Boolean,
    status: String?,
    onDiscuss: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "أدلة الأدوية (OpenFDA)", subtitle = "drug/label.json على openfda.generic_name ثم brand_name") {
                OutlinedTextField(
                    value = drug,
                    onValueChange = onDrugChange,
                    label = { Text("مثال: metformin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onSearch, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) (status ?: "جارٍ البحث…") else "ابحث عن الدواء")
                }
            }
        }

        if (results.isEmpty() && !busy) {
            item {
                Text(
                    "لا توجد نتائج — تذكر: النتيجة الفارغة ليست شارة أمان.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CuraColors.Elevated,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        }

        items(results) { label ->
            val generic = label.openfda?.generic_name?.firstOrNull()
                ?: label.openfda?.brand_name?.firstOrNull()
                ?: "دواء"
            val evidence = label.drug_interactions.isNotEmpty() ||
                label.warnings.isNotEmpty() ||
                label.boxed_warning.isNotEmpty()
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = com.cura.medicalai.rag.OpenFdaClient.labelSummary(label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (evidence) CuraColors.Critical else CuraColors.Unevaluable,
                    )
                    Spacer(Modifier.height(6.dp))
                    val sections = listOf(
                        Pair("الاستخدام", label.indications_and_usage.joinToString("\n")),
                        Pair("الجرعة", label.dosage_and_administration.joinToString("\n")),
                        Pair("التحذيرات", (label.warnings + label.boxed_warning).joinToString("\n")),
                        Pair("التفاعلات", label.drug_interactions.joinToString("\n")),
                    )
                    sections.forEach { (title, body) ->
                        if (body.isNotBlank()) {
                            Text(
                                text = "$title: ${body.take(280)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                    }
                    if (!evidence) {
                        Text(
                            text = com.cura.medicalai.rag.OpenFdaClient.NO_EVIDENCE_MESSAGE,
                            style = MaterialTheme.typography.bodySmall,
                            color = CuraColors.Elevated,
                        )
                    }
                    Text(
                        text = com.cura.medicalai.rag.OpenFdaClient.NEVER_SAFE_NOTE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { onDiscuss("ناقش الدواء: $generic") }) {
                        Icon(Icons.Default.VoiceChat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ناقش صوتيًا")
                    }
                }
            }
        }
    }
}

// ============================================================================
// Flashcards tab
// ============================================================================
@Composable
private fun FlashcardsTab(
    topic: String,
    onTopicChange: (String) -> Unit,
    onGenerate: () -> Unit,
    flashcardsOn: Boolean,
    onToggleFlashcardsOn: (Boolean) -> Unit,
    cards: List<com.cura.medicalai.data.db.FlashcardEntity>,
    current: com.cura.medicalai.data.db.FlashcardEntity?,
    onGrade: (com.cura.medicalai.data.db.FlashcardEntity, Int) -> Unit,
    onDelete: (String) -> Unit,
    perf: String,
    busy: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "مولّد البطاقات (Flashcards)", subtitle = "من أي موضوع — توليد ذكي مكتوم") {
                OutlinedTextField(
                    value = topic,
                    onValueChange = onTopicChange,
                    label = { Text("مثال: اضطرابات القلب الكهربائية") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("توليد من أسئلة الامتحان", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = flashcardsOn, onCheckedChange = onToggleFlashcardsOn)
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onGenerate, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) "جارٍ التوليد…" else "توليد من أي موضوع")
                }
            }
        }

        item {
            SectionCard(title = "أدائك", subtitle = "إتقان vs يحتاج مراجعة — يُحفظ في App Storage") {
                Text(perf, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        if (current == null) {
            item {
                Text(
                    text = "لا توجد بطاقة نشطة — أولّد بطاقات أو اسحب من السجل.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                )
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            text = current.question,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onGrade(current, 0) }, modifier = Modifier.weight(1f)) {
                                Text("0 — يحتاج مراجعة")
                            }
                            Button(onClick = { onGrade(current, 1) }, modifier = Modifier.weight(1f)) {
                                Text("1 — إتقان")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { onDelete(current.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حذف البطاقة")
                            }
                        }
                    }
                }
            }
        }

        items(cards) { card ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = card.question.take(70),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (card.lastGrade > 0) "إتقان ✓" else "مراجعة",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (card.lastGrade > 0) CuraColors.Emerald else CuraColors.Gold,
                    )
                }
            }
        }
    }
}

// ============================================================================
// MCQ tab
// ============================================================================
@Composable
private fun McqTab(
    topic: String,
    onTopicChange: (String) -> Unit,
    onGenerate: () -> Unit,
    mcqsOn: Boolean,
    onToggleMcqsOn: (Boolean) -> Unit,
    questions: List<com.cura.medicalai.data.db.McqEntity>,
    current: com.cura.medicalai.data.db.McqEntity?,
    onAnswer: (com.cura.medicalai.data.db.McqEntity, Int) -> Unit,
    onRefresh: () -> Unit,
    perf: String,
    busy: Boolean,
) {
    var selected by remember(current?.id) { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "مولّد الأسئلة (MCQ)", subtitle = "بنك أسئلة من أي موضوع — تصحيح فوري") {
                OutlinedTextField(
                    value = topic,
                    onValueChange = onTopicChange,
                    label = { Text("مثال: فسيولوجية الكلية") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("وضع الامتحان (بدون تلميحات)", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = mcqsOn, onCheckedChange = onToggleMcqsOn)
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onGenerate, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (busy) "جارٍ التوليد…" else "توليد من أي موضوع")
                }
            }
        }

        item {
            SectionCard(title = "أدائك") {
                Text(perf, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        if (current == null) {
            item {
                Text(
                    "لا يوجد سؤال نشط.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                )
            }
        } else {
            item {
                val options = remember(current?.optionsJson) {
                    runCatching {
                        org.json.JSONArray(current.optionsJson).let { arr ->
                            (0 until arr.length()).map { arr.getString(it) }
                        }
                    }.getOrDefault(emptyList())
                }
                val number = (questions.indexOfFirst { it.id == current.id } + 1).coerceAtLeast(1)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "سؤال $number",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = current.question,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(10.dp))
                        options.forEachIndexed { index, option ->
                            val state = when {
                                current.answered && index == current.correctIndex -> "correct"
                                current.answered && index == current.selectedIndex && index != current.correctIndex -> "wrong"
                                !current.answered && selected == index -> "picked"
                                else -> "idle"
                            }
                            val bg = when (state) {
                                "correct" -> CuraColors.Emerald.copy(alpha = 0.18f)
                                "wrong", "picked" -> CuraColors.Critical.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = bg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${'A' + index}. $option",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (state == "correct") Text("✓", color = CuraColors.Emerald)
                                    if (state == "wrong") Text("✗", color = CuraColors.Critical)
                                }
                            }
                            // answer once
                            if (!current.answered) {
                                TextButton(
                                    onClick = {
                                        selected = index
                                        onAnswer(current, index)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("اختيار ${'A' + index}")
                                }
                            }
                        }
                        if (current.answered) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (current.selectedIndex == current.correctIndex) "إجابة صحيحة 🎉"
                                else "الإجابة الصحيحة: ${'A' + current.correctIndex}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (current.selectedIndex == current.correctIndex) CuraColors.Emerald
                                else CuraColors.Critical,
                            )
                            if (current.explanation.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = current.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { selected = null; onRefresh() }) {
                                    Text("السؤال التالي")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// Calculators tab (offline)
// ============================================================================
@Composable
private fun CalculatorsTab(
    type: CalculatorType,
    onTypeChange: (CalculatorType) -> Unit,
    input: CalculatorInput,
    onInputChange: (CalculatorInput) -> Unit,
    onDiscuss: (String) -> Unit,
) {
    val context = LocalContext.current
    val types = CalculatorType.entries

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            ) {
                types.take(4).forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { onTypeChange(t) },
                        label = { Text(t.arabicName, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                types.drop(4).forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { onTypeChange(t) },
                        label = { Text(t.arabicName, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        item {
            SectionCard(title = type.arabicName, subtitle = "تعمل Offline بالكامل — بدون إنترنت") {
                when (type) {
                    CalculatorType.BMI -> {
                        NumberField("الطول (سم)", input.heightCm) { onInputChange(input.copy(heightCm = it)) }
                        NumberField("الوزن (كجم)", input.weightKg) { onInputChange(input.copy(weightKg = it)) }
                    }

                    CalculatorType.EGFR -> {
                        NumberField("العمر (سنة)", input.age) { onInputChange(input.copy(age = it)) }
                        NumberField("الكرياتينين (mg/dL)", input.creatinine) { onInputChange(input.copy(creatinine = it)) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("أنثى", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = input.female,
                                onCheckedChange = { onInputChange(input.copy(female = it)) },
                            )
                        }
                    }

                    CalculatorType.ANION_GAP -> {
                        NumberField("Na", input.sodium) { onInputChange(input.copy(sodium = it)) }
                        NumberField("Cl", input.chloride) { onInputChange(input.copy(chloride = it)) }
                        NumberField("HCO3", input.bicarbonate) { onInputChange(input.copy(bicarbonate = it)) }
                        NumberField("الألبومين (g/dL) — للتصحيح", input.albumin) {
                            onInputChange(input.copy(albumin = it))
                        }
                    }

                    CalculatorType.CORRECTED_CA -> {
                        NumberField("الكالسيوم المقيس (mg/dL)", input.calcium) {
                            onInputChange(input.copy(calcium = it))
                        }
                        NumberField("الألبومين (g/dL)", input.albumin) { onInputChange(input.copy(albumin = it)) }
                    }

                    CalculatorType.MAP -> {
                        NumberField("الضغط الانقباضي", input.systolic) { onInputChange(input.copy(systolic = it)) }
                        NumberField("الضغط الانبساطي", input.diastolic) { onInputChange(input.copy(diastolic = it)) }
                    }

                    CalculatorType.GCS -> {
                        NumberField("الاستجابة البصرية (1-4)", input.gcsEye.toDouble()) {
                            onInputChange(input.copy(gcsEye = it.toInt().coerceIn(1, 4)))
                        }
                        NumberField("الاستجابة اللفظية (1-5)", input.gcsVerbal.toDouble()) {
                            onInputChange(input.copy(gcsVerbal = it.toInt().coerceIn(1, 5)))
                        }
                        NumberField("الاستجابة الحركية (1-6)", input.gcsMotor.toDouble()) {
                            onInputChange(input.copy(gcsMotor = it.toInt().coerceIn(1, 6)))
                        }
                    }

                    CalculatorType.WELLS -> {
                        WellsToggle("أعراض DVT سريرية (3)", input.wellsDvt) {
                            onInputChange(input.copy(wellsDvt = it))
                        }
                        WellsToggle("الخثارة سابقاً (1.5)", input.wellsPe) {
                            onInputChange(input.copy(wellsPe = it))
                        }
                        WellsToggle("نبضات قلب >100 (1.5)", input.wellsHr) {
                            onInputChange(input.copy(wellsHr = it))
                        }
                        WellsToggle("انقطاع تنفس/صدمة (1)", input.wellsHypotension) {
                            onInputChange(input.copy(wellsHypotension = it))
                        }
                        WellsToggle("تجلطات حديثة/سرطان (1)", input.wellsCancer) {
                            onInputChange(input.copy(wellsCancer = it))
                        }
                        WellsToggle("علاج مزمن (1.5)", input.wellsTreatment) {
                            onInputChange(input.copy(wellsTreatment = it))
                        }
                        WellsToggle("تشخيص بديل أقل من 50% (3)", input.wellsAlt) {
                            onInputChange(input.copy(wellsAlt = it))
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                val result = when (type) {
                    CalculatorType.BMI -> Calculators.bmi(input)
                    CalculatorType.EGFR -> Calculators.egfr(input)
                    CalculatorType.ANION_GAP -> Calculators.anionGap(input)
                    CalculatorType.CORRECTED_CA -> Calculators.correctedCalcium(input)
                    CalculatorType.MAP -> Calculators.map(input)
                    CalculatorType.GCS -> Calculators.gcs(input)
                    CalculatorType.WELLS -> Calculators.wells(input)
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = result.text,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText("Cura", result.text),
                            )
                            Toast.makeText(context, "تم النسخ.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("نسخ")
                    }
                    Button(
                        onClick = {
                            val line = Calculators.toChatLine(type, input, result)
                            onDiscuss(line)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.VoiceChat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إرسال للشات")
                    }
                }
            }
        }
    }
}

/** Wells component row — 0/1 flag rendered as a numeric field. */
@Composable
private fun WellsToggle(label: String, flag: Int, onChange: (Int) -> Unit) {
    OutlinedTextField(
        value = if (flag > 0) "1" else "0",
        onValueChange = { text ->
            onChange(if (text.trim().toDoubleOrNull()?.let { it > 0 } == true) 1 else 0)
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun NumberField(label: String, value: Double, onChange: (Double) -> Unit) {
    OutlinedTextField(
        value = if (value == 0.0) "" else value.toString(),
        onValueChange = { text ->
            onChange(text.replace(",", ".").toDoubleOrNull() ?: 0.0)
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}
