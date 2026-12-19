package com.cura.medicalai.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VoiceChat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cura.medicalai.ai.CuraMode
import com.cura.medicalai.data.repo.Citation
import com.cura.medicalai.media.MedicalDictionary
import com.cura.medicalai.ui.components.CitationBottomSheet
import com.cura.medicalai.ui.components.CitationChip
import com.cura.medicalai.ui.components.MedicalTermSheet
import com.cura.medicalai.ui.components.ProviderPill
import com.cura.medicalai.ui.components.ThinkingDots
import com.cura.medicalai.ui.theme.CuraColors
import kotlinx.coroutines.launch

/**
 * الشاشة الرئيسية — المحادثة الطبية الذكية:
 * 5 modes, clickable citation chips, tap-to-explain dictionary, full
 * attachments (camera/gallery/video/PDF with Vision OCR/voice), live-call
 * shortcut and per-answer quick actions.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onStartLiveCall: (String) -> Unit,
) {
    val context = LocalContext.current
    val messages by viewModel.messages.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val streamingText by viewModel.streamingText.collectAsState()
    val workingLabel by viewModel.workingLabel.collectAsState()
    val pending by viewModel.pending.collectAsState()
    val pill by viewModel.pill.collectAsState()
    val citationSheet by viewModel.citationSheet.collectAsState()
    val termSheet by viewModel.termSheet.collectAsState()
    val input by viewModel.inputText.collectAsState()

    var menuOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var voiceRecording by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val recorder = remember { com.cura.medicalai.media.VoiceRecorder(context) }

    // ---- launchers -------------------------------------------------
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            viewModel.addAttachment(uri = uri, kind = "image", mimeType = "image/jpeg")
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.addAttachment(it, "image", "image/*") } }

    val videoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.addAttachment(it, "video", "video/*") } }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.addAttachment(it, "pdf", "application/pdf") } }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) Toast.makeText(context, "إذن الميكروفون مطلوب للرسائل الصوتية.", Toast.LENGTH_SHORT).show()
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val uri = createCameraUri(context)
            pendingCameraUri = uri
            if (uri != null) cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "إذن الكاميرا مطلوب للتصوير.", Toast.LENGTH_SHORT).show()
        }
    }

    // ---- one-shot effects ------------------------------------------
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(Unit) {
        viewModel.routerNotices.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(Unit) {
        viewModel.sharePdf.collect { uri ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "مشاركة إجابة Cura"))
        }
    }
    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty() || streamingText != null) {
            listState.animateScrollToItem(
                (messages.size + (if (streamingText != null) 1 else 0)).coerceAtLeast(0),
            )
        }
    }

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
                            text = "Cura — المحادثة الطبية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        ProviderPill(pill = pill)
                    }
                },
                actions = {
                    IconButton(onClick = { historyOpen = true }) {
                        Icon(Icons.Default.History, contentDescription = "سجل المحادثات")
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "خيارات")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("محادثة جديدة") },
                            onClick = {
                                menuOpen = false
                                viewModel.startNewChat()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("بدء مكالمة حية") },
                            onClick = {
                                menuOpen = false
                                onStartLiveCall("")
                            },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            // ----- Mode bar (5 modes) -----
            ScrollableTabRow(
                selectedTabIndex = CuraMode.chatModes.indexOf(mode).coerceAtLeast(0),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 8.dp,
                divider = {},
            ) {
                CuraMode.chatModes.forEach { m ->
                    Tab(
                        selected = mode == m,
                        onClick = { viewModel.setMode(m) },
                        text = { Text(m.arabicLabel, style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }

            if (mode == CuraMode.STRICT_RAG) {
                Text(
                    text = "وضع صفر هلوسة: الإجابة مقيدة بالفقرات المرجعية المسترجعة من Qdrant فقط.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CuraColors.Elevated,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            // ----- Messages -----
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty() && streamingText == null) {
                    item { EmptyChatState(onStartLiveCall = onStartLiveCall) }
                }
                items(messages, key = { it.id }) { message ->
                    MessageBubble(
                        message = message,
                        onCitationClick = { citation -> viewModel.openCitation(citation) },
                        onTermClick = { term -> viewModel.openTerm(term) },
                        onGenerateCards = { viewModel.generateFlashcardsFrom(message) },
                        onExportPdf = { viewModel.exportAnswerToPdf(message) },
                        onDiscussVoice = { onStartLiveCall(viewModel.liveCallContextFor(message)) },
                        onCopy = {
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Cura", message.text))
                            Toast.makeText(context, "تم النسخ.", Toast.LENGTH_SHORT).show()
                        },
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, message.text)
                            }
                            context.startActivity(Intent.createChooser(send, "مشاركة"))
                        },
                    )
                }
                if (streamingText != null) {
                    item {
                        StreamingBubble(text = streamingText.orEmpty())
                    }
                }
            }

            // ----- Working indicator -----
            workingLabel?.let { label ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    ThinkingDots(label = label, modifier = Modifier.padding(12.dp))
                }
            }

            // ----- Pending attachments -----
            if (pending.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pending.forEach { item ->
                        AssistChip(
                            onClick = { viewModel.removeAttachment(item.uri) },
                            label = { Text(item.name.take(24), maxLines = 1) },
                            trailingIcon = {
                                Icon(Icons.Default.Close, contentDescription = "إزالة", modifier = Modifier.size(14.dp))
                            },
                        )
                    }
                }
            }

            // ----- Input bar -----
            InputBar(
                input = input,
                onInputChange = { viewModel.inputText.value = it },
                onSend = { viewModel.send() },
                busy = busy,
                onStop = { viewModel.stopStreaming() },
                onCamera = {
                    cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
                },
                onGallery = { galleryLauncher.launch("image/*") },
                onVideo = { videoLauncher.launch("video/*") },
                onPdf = { pdfLauncher.launch("application/pdf") },
                onVoiceStart = {
                    audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    try {
                        recorder.start()
                        voiceRecording = true
                    } catch (e: Exception) {
                        Toast.makeText(context, "تعذّر بدء التسجيل.", Toast.LENGTH_SHORT).show()
                        voiceRecording = false
                    }
                },
                onVoiceStop = {
                    val file = recorder.stop()
                    voiceRecording = false
                    if (file != null) {
                        viewModel.addAttachment(
                            uri = android.net.Uri.fromFile(file),
                            kind = "audio",
                            mimeType = "audio/mp4",
                        )
                    }
                },
                voiceRecording = voiceRecording,
                onLiveCall = { onStartLiveCall("") },
            )
        }
    }

    // ----- Bottom sheets -----
    CitationBottomSheet(
        citation = citationSheet?.citation,
        passageText = citationSheet?.passageText,
        onClose = { viewModel.dismissCitationSheet() },
    )
    MedicalTermSheet(
        term = termSheet,
        onClose = { viewModel.dismissTermSheet() },
        onSpeak = { text ->
            val tts = android.speech.tts.TextToSpeech(context) { status ->
                if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                    // speak after init
                }
            }
            tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    tts.shutdown()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    tts.shutdown()
                }
            })
            tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "cura-term")
        },
    )

    // ----- History dialog -----
    if (historyOpen) {
        HistoryDialog(viewModel = viewModel, onClose = { historyOpen = false })
    }
}

// ============================================================================
// Empty state
// ============================================================================
@Composable
private fun EmptyChatState(onStartLiveCall: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp, start = 8.dp, end = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(54.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "اسأل أي سؤال طبي أو المرّق تحاليلك وروشتتك",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "استشهادات موثّقة بالصفحة • قاموس طبي باللمس • مكالمة صوتية حية",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        TextButton(onClick = { onStartLiveCall("") }) {
            Icon(Icons.Default.VoiceChat, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("ابدأ مكالمة حية مع Cura")
        }
    }
}

// ============================================================================
// Message bubble (citations + tap-to-explain + quick actions)
// ============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    message: UiMessage,
    onCitationClick: (Citation) -> Unit,
    onTermClick: (com.cura.medicalai.media.MedicalTerm) -> Unit,
    onGenerateCards: () -> Unit,
    onExportPdf: () -> Unit,
    onDiscussVoice: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isUser = message.isUser
    val bubbleColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val horizontal = if (isUser) Arrangement.End else Arrangement.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Row(horizontalArrangement = horizontal, modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = bubbleColor,
                modifier = Modifier.widthIn(max = 340.dp),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    if (message.attachments.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            message.attachments.forEach { meta ->
                                Text(
                                    text = "📎 ${meta.name.take(28)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 6.dp, bottom = 4.dp),
                                )
                            }
                        }
                    }
                    MessageBody(
                        text = message.text,
                        citations = message.citations,
                        onCitationClick = onCitationClick,
                        onTermClick = onTermClick,
                    )

                    if (!isUser) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            message.citations.forEach { citation ->
                                CitationChip(
                                    citation = citation,
                                    onClick = { onCitationClick(citation) },
                                    modifier = Modifier.padding(end = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick actions under every assistant answer
        if (!isUser) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
            ) {
                QuickAction(Icons.Default.School, "بطاقات") { onGenerateCards() }
                QuickAction(Icons.Default.PictureAsPdf, "PDF") { onExportPdf() }
                QuickAction(Icons.Default.VoiceChat, "صوتيًا") { onDiscussVoice() }
                QuickAction(Icons.Default.ContentCopy, "نسخ") { onCopy() }
                QuickAction(Icons.Default.Share, "مشاركة") { onShare() }
                Box {
                    QuickAction(Icons.Default.MoreVert, "المزيد") { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("عرض المراجع فقط") },
                            onClick = {
                                menuOpen = false
                                message.citations.firstOrNull()?.let(onCitationClick)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(end = 10.dp)
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Renders the answer with two interactive layers:
 *  1. citation chips `[book | صـ n]` → Qdrant passage sheet
 *  2. known medical English terms → tap-to-explain dictionary sheet
 */
@Composable
private fun MessageBody(
    text: String,
    citations: List<Citation>,
    onCitationClick: (Citation) -> Unit,
    onTermClick: (com.cura.medicalai.media.MedicalTerm) -> Unit,
) {
    val annotated = remember(text, citations) {
        buildAnnotatedString {
            var cursor = 0
            com.cura.medicalai.ui.chat.ChatViewModel.CITATION_REGEX.findAll(text).forEach { match ->
                val segment = text.substring(cursor, match.range.first)
                appendWithTerms(segment)
                val book = match.groupValues[1].trim()
                val page = match.groupValues[2].toIntOrNull() ?: -1
                val citation = citations.firstOrNull { it.bookTitle == book && it.pageNumber == page }
                    ?: Citation(bookTitle = book, pageNumber = page, verified = false)
                pushStringAnnotation("citation", "${citations.indexOf(citation)}|$book|$page")
                withStyle(
                    SpanStyle(
                        color = if (citation.verified) CuraColors.Emerald else CuraColors.Critical,
                        fontWeight = FontWeight.SemiBold,
                        background = Color(0x3310B981),
                    ),
                ) {
                    append(match.value)
                }
                pop()
                cursor = match.range.last + 1
            }
            appendWithTerms(text.substring(cursor))
        }
    }

    ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(
            textDirection = TextDirection.ContentOrLtr,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 26.sp,
        ),
        onClick = { offset ->
            annotated.getStringAnnotations("citation", offset, offset).firstOrNull()?.let { ann ->
                val parts = ann.item.split("|")
                val book = parts.getOrNull(1).orEmpty()
                val page = parts.getOrNull(2)?.toIntOrNull() ?: -1
                val citation = citations.firstOrNull { it.bookTitle == book && it.pageNumber == page }
                    ?: Citation(bookTitle = book, pageNumber = page, verified = false)
                onCitationClick(citation)
                return@ClickableText
            }
            annotated.getStringAnnotations("term", offset, offset).firstOrNull()?.let { ann ->
                MedicalDictionary.lookup(ann.item)?.let(onTermClick)
            }
        },
    )
}

/** Appends [segment] annotating every known medical term it contains. */
private fun androidx.compose.ui.text.AnnotatedString.Builder.appendWithTerms(segment: String) {
    var cursor = 0
    val regex = Regex("[A-Za-z][A-Za-z\\-]{2,}")
    regex.findAll(segment).forEach { match ->
        val word = match.value
        if (MedicalDictionary.isMedicalTerm(word)) {
            if (match.range.first > cursor) {
                append(segment.substring(cursor, match.range.first))
            }
            pushStringAnnotation("term", word)
            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(word) }
            pop()
            cursor = match.range.last + 1
        }
    }
    if (cursor < segment.length) append(segment.substring(cursor))
}

// ============================================================================
// Streaming bubble
// ============================================================================
@Composable
private fun StreamingBubble(text: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.widthIn(max = 340.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (text.isBlank()) {
                ThinkingDots(label = "يكتب…")
            } else {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDirection = TextDirection.ContentOrLtr,
                        lineHeight = 26.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

// ============================================================================
// Input bar
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun InputBar(
    input: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    busy: Boolean,
    onStop: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onVideo: () -> Unit,
    onPdf: () -> Unit,
    onVoiceStart: () -> Unit,
    onVoiceStop: () -> Unit,
    voiceRecording: Boolean,
    onLiveCall: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            // Attachment quick row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCamera, enabled = !busy) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "كاميرا", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onGallery, enabled = !busy) {
                    Icon(Icons.Default.Add, contentDescription = "معرض", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onVideo, enabled = !busy) {
                    Icon(Icons.Default.Videocam, contentDescription = "فيديو قصير", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onPdf, enabled = !busy) {
                    Icon(Icons.Default.Description, contentDescription = "PDF مع OCR", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.weight(1f))
                FilledTonalIconButton(
                    onClick = onLiveCall,
                    enabled = !busy,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "مكالمة حية", tint = MaterialTheme.colorScheme.primary)
                }
            }

            Row(verticalAlignment = Alignment.Bottom) {
                // Voice message (hold-style toggle)
                IconButton(
                    onClick = { if (voiceRecording) onVoiceStop() else onVoiceStart() },
                    enabled = !busy,
                ) {
                    Icon(
                        imageVector = if (voiceRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (voiceRecording) "إيقاف التسجيل" else "رسالة صوتية",
                        tint = if (voiceRecording) CuraColors.Critical else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            if (voiceRecording) "يسجّل… اضغط للإيقاف" else "اكتب سؤالك الطبي…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    minLines = 1,
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                if (busy) {
                    FilledTonalIconButton(onClick = onStop) {
                        Icon(Icons.Default.Stop, contentDescription = "إيقاف")
                    }
                } else {
                    IconButton(
                        onClick = onSend,
                        enabled = input.isNotBlank(),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .size(46.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال")
                    }
                }
            }
        }
    }
}

// ============================================================================
// History dialog
// ============================================================================
@Composable
private fun HistoryDialog(viewModel: ChatViewModel, onClose: () -> Unit) {
    val chats by viewModel.chatList().collectAsState(initial = emptyList())
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("سجل المحادثات") },
        text = {
            LazyColumn {
                items(chats) { chat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.openChat(chat.id)
                                onClose()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(chat.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = chat.mode,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("إغلاق") }
        },
        dismissButton = {
            TextButton(onClick = {
                viewModel.startNewChat()
                onClose()
            }) { Text("محادثة جديدة") }
        },
    )
}


/** Creates a private JPEG target for the camera capture contract. */
private fun createCameraUri(context: Context): android.net.Uri? = try {
    val dir = java.io.File(context.cacheDir, "cura_cache").apply { mkdirs() }
    val file = java.io.File(dir, "shot_${System.currentTimeMillis()}.jpg")
    androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
} catch (e: Exception) {
    null
}
