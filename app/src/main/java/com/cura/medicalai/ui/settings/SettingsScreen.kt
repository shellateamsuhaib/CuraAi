package com.cura.medicalai.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cura.medicalai.ai.LiveDialect
import com.cura.medicalai.ui.components.BusyOverlay
import com.cura.medicalai.ui.components.SectionCard
import com.cura.medicalai.ui.components.StatusDot
import com.cura.medicalai.ui.theme.CuraColors

/**
 * شاشة الإعدادات: خزنة المفاتيح (لا تظهر المفاتيح المكتوبة أبدًا)،
 * مزودو LLM + اختبار الاتصال، إعدادات الجودة، اللغة/اللهجة/المستوى/
 * نبرة الكول، القفل البيومتري، ونسخ JSON مع الاستيراد/التصدير.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val tab by viewModel.tab.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val status by viewModel.status.collectAsState()
    val geminiMasked by viewModel.geminiMasked.collectAsState()
    val groqMasked by viewModel.groqMasked.collectAsState()
    val openrouterMasked by viewModel.openrouterMasked.collectAsState()
    val qdrantMasked by viewModel.qdrantMasked.collectAsState()
    val provider by viewModel.provider.collectAsState()
    val qdrantLinked by viewModel.qdrantLinked.collectAsState()
    val fallbackEnabled by viewModel.fallbackEnabled.collectAsState()
    val strictOnly by viewModel.strictOnly.collectAsState()
    val visionFallback by viewModel.visionFallback.collectAsState()
    val liveAlternateMode by viewModel.liveAlternateMode.collectAsState()
    val liveFallbackModel by viewModel.liveFallbackModel.collectAsState()
    val ttsSpeed by viewModel.ttsSpeed.collectAsState()
    val ttsPitch by viewModel.ttsPitch.collectAsState()
    val dialect by viewModel.dialect.collectAsState()
    val studyLevel by viewModel.studyLevel.collectAsState()
    val clinicalRole by viewModel.clinicalRole.collectAsState()
    val biometricEnabled by viewModel.biometricEnabled.collectAsState()
    val biometricAvailable by viewModel.biometricAvailable.collectAsState()

    var geminiKey by remember { mutableStateOf("") }
    var groqKey by remember { mutableStateOf("") }
    var openrouterKey by remember { mutableStateOf("") }
    var qdrantUrl by remember { mutableStateOf("") }
    var qdrantKey by remember { mutableStateOf("") }
    var showGemini by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { viewModel.exportBackup(it) } }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.importBackup(it) } }

    Box3 {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Text(
                            "الإعدادات",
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
                    Tab(selected = tab == 0, onClick = { viewModel.setTab(0) }, text = { Text("المفاتيح") })
                    Tab(selected = tab == 1, onClick = { viewModel.setTab(1) }, text = { Text("المحرك") })
                    Tab(selected = tab == 2, onClick = { viewModel.setTab(2) }, text = { Text("الصوت") })
                    Tab(selected = tab == 3, onClick = { viewModel.setTab(3) }, text = { Text("اللغة") })
                    Tab(selected = tab == 4, onClick = { viewModel.setTab(4) }, text = { Text("الأمان") })
                    Tab(selected = tab == 5, onClick = { viewModel.setTab(5) }, text = { Text("النسخ") })
                }

                when (tab) {
                    0 -> KeysTab(
                        geminiKey = geminiKey, onGeminiKey = { geminiKey = it },
                        groqKey = groqKey, onGroqKey = { groqKey = it },
                        openrouterKey = openrouterKey, onOpenrouterKey = { openrouterKey = it },
                        qdrantUrl = qdrantUrl, onQdrantUrl = { qdrantUrl = it },
                        qdrantKey = qdrantKey, onQdrantKey = { qdrantKey = it },
                        showGemini = showGemini, onToggleShow = { showGemini = !showGemini },
                        geminiMasked = geminiMasked,
                        groqMasked = groqMasked,
                        openrouterMasked = openrouterMasked,
                        qdrantMasked = qdrantMasked,
                        onTestGemini = { viewModel.testConnection("Gemini", geminiKey.ifBlank { null }) },
                        onTestGroq = { viewModel.testConnection("Groq", groqKey.ifBlank { null }) },
                        onTestOpenrouter = { viewModel.testConnection("OpenRouter", openrouterKey.ifBlank { null }) },
                        onTestQdrant = { viewModel.testQdrant(qdrantUrl.ifBlank { null }, qdrantKey.ifBlank { null }) },
                        onSave = {
                            viewModel.saveKeys(
                                gemini = geminiKey.ifBlank { null },
                                groq = groqKey.ifBlank { null },
                                openrouter = openrouterKey.ifBlank { null },
                                qdrantUrl = qdrantUrl.ifBlank { null },
                                qdrantKey = qdrantKey.ifBlank { null },
                            )
                            geminiKey = ""; groqKey = ""; openrouterKey = ""; qdrantUrl = ""; qdrantKey = ""
                        },
                        onClearKey = { viewModel.clearKey(it) },
                        busy = busy,
                        status = status,
                    )

                    1 -> EngineTab(
                        provider = provider,
                        onProvider = { viewModel.setProvider(it) },
                        qdrantLinked = qdrantLinked,
                        fallbackEnabled = fallbackEnabled,
                        onFallback = { viewModel.setFallback(it) },
                        strictOnly = strictOnly,
                        onStrictOnly = { viewModel.setStrictOnly(it) },
                        visionFallback = visionFallback,
                        onVisionFallback = { viewModel.setVisionFallback(it) },
                        liveFallbackModel = liveFallbackModel,
                        onLiveFallbackModel = { viewModel.setLiveFallbackModel(it) },
                        onWipe = { viewModel.quickClear() },
                    )

                    2 -> VoiceTab(
                        liveAlternateMode = liveAlternateMode,
                        onLiveAlternateMode = { viewModel.setLiveAlternateMode(it) },
                        ttsSpeed = ttsSpeed,
                        onTtsSpeed = { viewModel.setTtsSpeed(it) },
                        ttsPitch = ttsPitch,
                        onTtsPitch = { viewModel.setTtsPitch(it) },
                        onWipeVoice = { viewModel.wipeVoiceData() },
                    )

                    3 -> LanguageTab(
                        dialect = dialect,
                        onDialect = { viewModel.setDialect(it) },
                        studyLevel = studyLevel,
                        onStudyLevel = { viewModel.setStudyLevel(it) },
                        clinicalRole = clinicalRole,
                        onClinicalRole = { viewModel.setClinicalRole(it) },
                    )

                    4 -> SecurityTab(
                        biometricAvailable = biometricAvailable,
                        biometricEnabled = biometricEnabled,
                        onBiometric = { viewModel.setBiometricEnabled(it) },
                        onWipeKeys = { viewModel.wipeKeys() },
                    )

                    else -> BackupTab(
                        onExport = { exportLauncher.launch("cura_backup.json") },
                        onImport = { importLauncher.launch("application/json") },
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
private fun Box3(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
        content()
    }
}

// ============================================================================
// Keys tab — masked, never rendered in clear text
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeysTab(
    geminiKey: String, onGeminiKey: (String) -> Unit,
    groqKey: String, onGroqKey: (String) -> Unit,
    openrouterKey: String, onOpenrouterKey: (String) -> Unit,
    qdrantUrl: String, onQdrantUrl: (String) -> Unit,
    qdrantKey: String, onQdrantKey: (String) -> Unit,
    showGemini: Boolean, onToggleShow: () -> Unit,
    geminiMasked: String?,
    groqMasked: String?,
    openrouterMasked: String?,
    qdrantMasked: String?,
    onTestGemini: () -> Unit,
    onTestGroq: () -> Unit,
    onTestOpenrouter: () -> Unit,
    onTestQdrant: () -> Unit,
    onSave: () -> Unit,
    onClearKey: (String) -> Unit,
    busy: Boolean,
    status: String?,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "المفاتيح",
                subtitle = "اختياري: ابدأ بمفتاح Gemini فقط — الباقي يُضاف لاحقًا. المفاتيح مخزّنة مشفّرة في EncryptedSharedPreferences ولا تُعرض كنص صريح أبدًا.",
            ) {
                KeyRow(
                    label = "Gemini (اختياري للبداية)",
                    value = geminiKey,
                    onValueChange = onGeminiKey,
                    masked = geminiMasked,
                    reveal = showGemini,
                    onToggleReveal = onToggleShow,
                    onTest = onTestGemini,
                    onClear = { onClearKey("Gemini") },
                )
                Spacer(Modifier.height(8.dp))
                KeyRow(
                    label = "Groq (الصوت وGemma)",
                    value = groqKey,
                    onValueChange = onGroqKey,
                    masked = groqMasked,
                    reveal = false,
                    onToggleReveal = {},
                    onTest = onTestGroq,
                    onClear = { onClearKey("Groq") },
                )
                Spacer(Modifier.height(8.dp))
                KeyRow(
                    label = "OpenRouter (النماذج الضخمة)",
                    value = openrouterKey,
                    onValueChange = onOpenrouterKey,
                    masked = openrouterMasked,
                    reveal = false,
                    onToggleReveal = {},
                    onTest = onTestOpenrouter,
                    onClear = { onClearKey("OpenRouter") },
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = qdrantUrl,
                    onValueChange = onQdrantUrl,
                    label = { Text("Qdrant URL (اختياري)") },
                    placeholder = { Text("https://...cloud.qdrant.io") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                KeyRow(
                    label = "Qdrant API Key",
                    value = qdrantKey,
                    onValueChange = onQdrantKey,
                    masked = qdrantMasked,
                    reveal = false,
                    onToggleReveal = {},
                    onTest = onTestQdrant,
                    onClear = { onClearKey("Qdrant") },
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onSave, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("حفظ المفاتيح في الخزنة")
                }
                if (status != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = CuraColors.Elevated,
                    )
                }
            }
        }

        item {
            Text(
                text = "لا يعرض التطبيق مفتاحًا مكتوبًا أبدًا — الحالة تُعرض كقناع فقط (آخر 4 أحرف).",
                style = MaterialTheme.typography.bodySmall,
                color = CuraColors.Elevated,
            )
        }
    }
}

@Composable
private fun KeyRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    masked: String?,
    reveal: Boolean,
    onToggleReveal: () -> Unit,
    onTest: () -> Unit,
    onClear: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (masked != null) {
                Text(
                    text = "محفوظ: ••••$masked",
                    style = MaterialTheme.typography.labelMedium,
                    color = CuraColors.Emerald,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(if (masked != null) "•••••••• (اتركه فارغًا للإبقاء)" else "أدخل المفتاح") },
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            if (masked != null) {
                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "إظهار/إخفاء",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Row {
            TextButton(onClick = onTest) {
                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("اختبار")
            }
            if (masked != null) {
                TextButton(onClick = onClear) { Text("حذف المفتاح") }
            }
        }
    }
}

// ============================================================================
// Engine tab
// ============================================================================
@Composable
private fun EngineTab(
    provider: String,
    onProvider: (String) -> Unit,
    qdrantLinked: Boolean,
    fallbackEnabled: Boolean,
    onFallback: (Boolean) -> Unit,
    strictOnly: Boolean,
    onStrictOnly: (Boolean) -> Unit,
    visionFallback: Boolean,
    onVisionFallback: (Boolean) -> Unit,
    liveFallbackModel: Boolean,
    onLiveFallbackModel: (Boolean) -> Unit,
    onWipe: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "المزوّد الأساسي (يُحترم دائمًا)") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Gemini", "Groq", "OpenRouter").forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = { onProvider(p) },
                            label = { Text(p) },
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = "حالة محرك البحث الدلالي") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(ok = qdrantLinked, modifier = Modifier.size(10.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (qdrantLinked) "Qdrant مرتبط ✅ — وضع الصفر هلوسة يعمل"
                        else "⚠️ لم يُربط Qdrant — سيتم العمل في الوضع الموسّع: Gemini + PubMed + OpenFDA + فحص الصفر هلوسة المحلي + إشعار ناعم",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (qdrantLinked) MaterialTheme.colorScheme.onSurface else CuraColors.Gold,
                    )
                }
            }
        }

        item {
            SectionCard(title = "خيارات المحرك") {
                ToggleRow("السماح بتبديل تلقائي للمزوّد (Auto-Failover)", fallbackEnabled, onFallback)
                ToggleRow("الالتزام الصارم بالاستشهاد (strict-only في كل الردود)", strictOnly, onStrictOnly)
                ToggleRow("السماح بـ Vision كحل بديل لقراءة PDFات الفواتير", visionFallback, onVisionFallback)
                ToggleRow("استخدام موديل الحي البديل (الوضع الصوتي الاحتياطي)", liveFallbackModel, onLiveFallbackModel)
            }
        }

        item {
            SectionCard(
                title = "تنظيف البيانات",
                subtitle = "مسح ذاكرة المحادثات، السجلات، الفلاش كاردز، MCQ والنتائج المحفوظة.",
            ) {
                OutlinedButton(onClick = onWipe, modifier = Modifier.fillMaxWidth()) {
                    Text("مسح ذاكرة المحادثات والسجلات…", color = CuraColors.Critical)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ============================================================================
// Voice tab
// ============================================================================
@Composable
private fun VoiceTab(
    liveAlternateMode: Boolean,
    onLiveAlternateMode: (Boolean) -> Unit,
    ttsSpeed: Float,
    onTtsSpeed: (Float) -> Unit,
    ttsPitch: Float,
    onTtsPitch: (Float) -> Unit,
    onWipeVoice: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "الوضع الصوتي",
                subtitle = "الوضع الأساسي: Gemini Live مع Barge-in و1 إطار كاميرا/ثانية. الوضع البديل: Groq Whisper + Cura + Android TTS (بلا Gemini).",
            ) {
                ToggleRow("تفعيل الوضع الصوتي البديل الدائم", liveAlternateMode, onLiveAlternateMode)
            }
        }

        item {
            SectionCard(title = "صوت النطق (TTS)") {
                Text(
                    text = "السرعة: ${"%.1f".format(ttsSpeed)}x",
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.Slider(
                    value = ttsSpeed,
                    onValueChange = onTtsSpeed,
                    valueRange = 0.5f..2.0f,
                )
                Text(
                    text = "حدّة الصوت: ${"%.1f".format(ttsPitch)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.Slider(
                    value = ttsPitch,
                    onValueChange = onTtsPitch,
                    valueRange = 0.5f..2.0f,
                )
            }
        }

        item {
            SectionCard(
                title = "الصوت والكاميرا",
                subtitle = "لا يُرفع أي صوت أو صورة إلا داخل المكالمة الحية أثناء الضغط.",
            ) {
                OutlinedButton(onClick = onWipeVoice, modifier = Modifier.fillMaxWidth()) {
                    Text("مسح بيانات الصوت والفيديو", color = CuraColors.Critical)
                }
            }
        }
    }
}

// ============================================================================
// Language tab
// ============================================================================
@Composable
private fun LanguageTab(
    dialect: LiveDialect,
    onDialect: (LiveDialect) -> Unit,
    studyLevel: Int,
    onStudyLevel: (Int) -> Unit,
    clinicalRole: String,
    onClinicalRole: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(title = "اللهجة / الأسلوب الطبي") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveDialect.entries.forEach { d ->
                        FilterChip(
                            selected = dialect == d,
                            onClick = { onDialect(d) },
                            label = { Text(d.arabicName) },
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = "المستوى الدراسي") {
                val levels = mapOf(1 to "طالب", 2 to "مقيم", 3 to "اختصاصي", 4 to "أستاذ")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEach { (level, label) ->
                        FilterChip(
                            selected = studyLevel == level,
                            onClick = { onStudyLevel(level) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = "دورك في الفريق الطبي") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("طبيب", "صيدلي", "ممرض", "معاون").forEach { role ->
                        FilterChip(
                            selected = clinicalRole == role,
                            onClick = { onClinicalRole(role) },
                            label = { Text(role) },
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// Security tab
// ============================================================================
@Composable
private fun SecurityTab(
    biometricAvailable: Boolean,
    biometricEnabled: Boolean,
    onBiometric: (Boolean) -> Unit,
    onWipeKeys: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "القفل البيومتري",
                subtitle = "BiometricPrompt يطلب البصمة/الوجه لفتح قسم المفاتيح عند كل دخول.",
            ) {
                if (!biometricAvailable) {
                    Text(
                        text = "هذا الجهاز لا يدعم المصادقة البيومترية.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    ToggleRow("تفعيل القفل البيومتري لقسم المفاتيح", biometricEnabled, onBiometric)
                }
            }
        }

        item {
            SectionCard(
                title = "حذف كل المفاتيح",
                subtitle = "إزالة فورية لجميع المفاتيح من الخزنة المشفرة.",
            ) {
                OutlinedButton(onClick = onWipeKeys, modifier = Modifier.fillMaxWidth()) {
                    Text("حذف كل المفاتيح الآن", color = CuraColors.Critical)
                }
            }
        }
    }
}

// ============================================================================
// Backup tab
// ============================================================================
@Composable
private fun BackupTab(
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "تصدير نسخة احتياطية (JSON)",
                subtitle = "محادثات + بطاقات + أسئلة + نتائج معمل — بدون أي مفتاح API.",
            ) {
                Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                    Text("تصدير نسخة JSON")
                }
            }
        }

        item {
            SectionCard(
                title = "استيراد نسخة احتياطية",
                subtitle = "استبدال البيانات الحالية بمحتوى الملف المستورد.",
            ) {
                OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
                    Text("استيراد ملف JSON")
                }
            }
        }

        item {
            Text(
                text = "نسخ المفاتيح غير متاح — المفاتيح مقصورة على الجهاز ولا تدخل النسخة الاحتياطية.",
                style = MaterialTheme.typography.bodySmall,
                color = CuraColors.Elevated,
            )
        }
    }
}
