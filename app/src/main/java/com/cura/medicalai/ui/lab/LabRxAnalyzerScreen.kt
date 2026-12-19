package com.cura.medicalai.ui.lab

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import com.cura.medicalai.rag.OpenFdaClient
import com.cura.medicalai.ui.components.BusyOverlay
import com.cura.medicalai.ui.components.ClassificationCard
import com.cura.medicalai.ui.components.SectionCard
import com.cura.medicalai.ui.theme.CuraColors

/**
 * شاشة مختبر التحاليل والروشتات:
 * camera/PDF upload → colored classification cards + imaging/Rx tables,
 * the OpenFDA bidirectional interaction checker, and the
 * «ناقش النتيجة صوتيًا مع Cura» hand-off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabRxAnalyzerScreen(
    viewModel: LabViewModel,
    onDiscussVoice: (String) -> Unit,
) {
    val context = LocalContext.current
    val report by viewModel.report.collectAsState()
    val analyzing by viewModel.analyzing.collectAsState()
    val status by viewModel.status.collectAsState()
    val history by viewModel.history.collectAsState()
    val interactions by viewModel.interactions.collectAsState()

    var tab by remember { mutableStateOf(0) }
    var drugsInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(Unit) {
        viewModel.voiceContext.collect { onDiscussVoice(it) }
    }

    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.analyze(it, "image") }
    }
    var pendingShotUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingShotUri
        if (ok && uri != null) viewModel.analyze(uri, "image")
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val dir = java.io.File(context.cacheDir, "cura_cache").apply { mkdirs() }
            val file = java.io.File(dir, "lab_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingShotUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "إذن الكاميرا مطلوب.", Toast.LENGTH_SHORT).show()
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.analyze(it, "pdf") }
    }

    Box1 {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Text(
                            "مختبر التحاليل والروشتات",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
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
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("تحليل ملف") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("فاحص التفاعلات") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("السجل") })
                }

                when (tab) {
                    0 -> AnalyzerTab(
                        report = report,
                        analyzing = analyzing,
                        status = status,
                        onCamera = { cameraPermission.launch(android.Manifest.permission.CAMERA) },
                        onGallery = { imageLauncher.launch("image/*") },
                        onPdf = { pdfLauncher.launch("application/pdf") },
                        onDiscuss = { viewModel.discussVoice() },
                        onClear = { viewModel.clearReport() },
                        onSendToChat = { viewModel.toChatPrompt() },
                    )

                    1 -> InteractionTab(
                        drugsInput = drugsInput,
                        onDrugsChange = { drugsInput = it },
                        onCheck = {
                            val drugs = drugsInput.split(",", "،", "+", "و")
                            viewModel.checkInteractions(drugs)
                        },
                        interactions = interactions,
                        analyzing = analyzing,
                    )

                    else -> HistoryTab(history = history, interactions = interactions)
                }
            }
        }

        if (analyzing) {
            BusyOverlay(label = status ?: "جارٍ المعالجة…")
        }
    }
}

/** Tiny wrapper so the overlay can sit above the scaffold. */
@Composable
private fun Box1(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
        content()
    }
}

// ============================================================================
// Analyzer tab
// ============================================================================
@Composable
private fun AnalyzerTab(
    report: LabReport?,
    analyzing: Boolean,
    status: String?,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onPdf: () -> Unit,
    onDiscuss: () -> Unit,
    onClear: () -> Unit,
    onSendToChat: () -> String,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "ارفع تحليل أو أشعة أو روشتة", subtitle = "الكاميرا، المعرض، أو ملف PDF (Vision OCR تلقائي للصفحات المصوّرة)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCamera, enabled = !analyzing) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصوير")
                    }
                    OutlinedButton(onClick = onGallery, enabled = !analyzing) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("معرض")
                    }
                    OutlinedButton(onClick = onPdf, enabled = !analyzing) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF")
                    }
                }
            }
        }

        if (report == null) {
            item {
                Text(
                    text = if (analyzing) status ?: "جارٍ التحليل…" else "لا يوجد تقرير بعد — ارفع ملفًا للبدء.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = report.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (report.reportType != "raw") {
                        IconButton(onClick = onClear) {
                            Icon(Icons.Default.Delete, contentDescription = "مسح")
                        }
                    }
                }
            }

            if (report.tests.isNotEmpty()) {
                items(report.tests) { test ->
                    ClassificationCard(
                        name = test.name,
                        value = test.value,
                        unit = test.unit,
                        reference = test.reference,
                        classification = test.classification,
                        interpretation = test.interpretation,
                    )
                }
            }

            if (report.drugs.isNotEmpty()) {
                item {
                    SectionCard(title = "الروشتة", subtitle = "جدول الأدوية كما ورد في المستند") {
                        report.drugs.forEach { drug ->
                            Text(
                                text = buildString {
                                    append("• ${drug.name}")
                                    if (drug.active.isNotBlank()) append(" — ${drug.active}")
                                    append("\n   التركيز: ${drug.concentration}")
                                    append(" | الجرعة: ${drug.dose}")
                                    append(" | التكرار: ${drug.frequency}")
                                    append(" | المدة: ${drug.duration}")
                                    if (drug.safety.isNotBlank()) append("\n   ملاحظات السلامة: ${drug.safety}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (report.findings.isNotBlank() || report.impression.isNotBlank()) {
                item {
                    SectionCard(title = "أشعة", subtitle = report.examType.ifBlank { "تقرير أشعة" }) {
                        if (report.findings.isNotBlank()) {
                            Text(
                                text = "Findings:\n${report.findings}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (report.impression.isNotBlank()) {
                            Text(
                                text = "Impression:\n${report.impression}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "تنبيه: التقرير لا يُغني عن رأي اختصاصي الأشعة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CuraColors.Elevated,
                        )
                    }
                }
            }

            if (report.summary.isNotBlank()) {
                item {
                    SectionCard(title = "ملخص المُحلِّل") {
                        Text(
                            text = report.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onDiscuss, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.VoiceChat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ناقش النتيجة صوتيًا مع Cura")
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val prompt = onSendToChat()
                        if (prompt.isNotBlank()) {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Cura", prompt))
                            Toast.makeText(context, "تم نسخ ملخص النتيجة — الصقه في المحادثة.", Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("إرسال النتيجة للشات (نسخ الملخص)")
                }
            }
        }
    }
}

// ============================================================================
// Interaction checker tab (OpenFDA, bidirectional, never "safe")
// ============================================================================
@Composable
private fun InteractionTab(
    drugsInput: String,
    onDrugsChange: (String) -> Unit,
    onCheck: () -> Unit,
    interactions: List<InteractionUi>,
    analyzing: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "فاحص الأدوية والتفاعلات (OpenFDA)",
                subtitle = "أدخل اسمين علميين أو تجاريين مفصولين بفاصلة — الفحص يتم في الاتجاهين",
            ) {
                OutlinedTextField(
                    value = drugsInput,
                    onValueChange = onDrugsChange,
                    label = { Text("مثال: warfarin, aspirin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onCheck, enabled = !analyzing, modifier = Modifier.fillMaxWidth()) {
                    Text("فحص التفاعل في الاتجاهين")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "قاعدة الأمان: النشرات الرسمية غير شاملة، ولن تعرض Cura شارة «آمن» بناءً على نتيجة فارغة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CuraColors.Elevated,
                )
            }
        }

        items(interactions) { ui ->
            val outcome = ui.outcome
            val evidence = outcome.hasAnyMatch
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        text = "${outcome.drugA}  ↔  ${outcome.drugB}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))

                    if (outcome.noEvidenceFound) {
                        // mandated copy — never a green "safe" badge
                        Text(
                            text = OpenFdaClient.NO_EVIDENCE_MESSAGE,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CuraColors.Elevated,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = OpenFdaClient.NEVER_SAFE_NOTE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val color = if (evidence) CuraColors.Critical else CuraColors.Unevaluable
                        Text(
                            text = if (evidence) "⚠ وُثّق ت提及 هذا التفاعل في نشرات رسمية" else "لا يوجد إثبات في الاتجاهين",
                            style = MaterialTheme.typography.titleSmall,
                            color = color,
                        )
                        Spacer(Modifier.height(6.dp))
                        if (outcome.forwardMatches.isNotEmpty()) {
                            Text(
                                text = "اتجاه ${outcome.drugA} → ${outcome.drugB}:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            outcome.forwardMatches.take(2).forEach { label ->
                                Text(
                                    text = "• ${OpenFdaClient.labelSummary(label)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (outcome.backwardMatches.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "اتجاه ${outcome.drugB} → ${outcome.drugA}:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            outcome.backwardMatches.take(2).forEach { label ->
                                Text(
                                    text = "• ${OpenFdaClient.labelSummary(label)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = OpenFdaClient.NEVER_SAFE_NOTE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// History tab
// ============================================================================
@Composable
private fun HistoryTab(
    history: List<com.cura.medicalai.data.db.LabResultEntity>,
    interactions: List<InteractionUi>,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (history.isEmpty() && interactions.isEmpty()) {
            item {
                Text(
                    "لا توجد نتائج محفوظة بعد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                )
            }
        }
        items(history) { result ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = result.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${result.reportType} • ${
                            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date(result.createdAt))
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(interactions) { ui ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = "فحص: ${ui.outcome.drugA} ↔ ${ui.outcome.drugB}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (ui.outcome.noEvidenceFound) OpenFdaClient.NO_EVIDENCE_MESSAGE
                        else "وُثّق ت提及 في النشرات — راجع الطبيب/الصيدلي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
