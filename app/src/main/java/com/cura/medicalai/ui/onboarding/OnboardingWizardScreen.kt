package com.cura.medicalai.ui.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cura.medicalai.CuraApp
import com.cura.medicalai.core.CuraPreferences.Companion.DIALECT_EGYPTIAN
import com.cura.medicalai.core.CuraPreferences.Companion.DIALECT_ENGLISH
import com.cura.medicalai.core.CuraPreferences.Companion.DIALECT_FUSHA
import com.cura.medicalai.core.CuraPreferences.Companion.DIALECT_GULF
import com.cura.medicalai.core.CuraPreferences.Companion.DIALECT_LEVANTINE
import com.cura.medicalai.core.CuraPreferences.Companion.LEVEL_CLINICAL
import com.cura.medicalai.core.CuraPreferences.Companion.LEVEL_SIMPLE
import com.cura.medicalai.core.CuraPreferences.Companion.LEVEL_STUDENT
import kotlinx.coroutines.launch

private object OnboardingLinks {
    const val AI_STUDIO = "https://aistudio.google.com/"
    const val QDRANT = "https://cloud.qdrant.io/"
    const val GROQ = "https://console.groq.com/keys"
    const val OPENROUTER = "https://openrouter.ai/keys"
    const val PUBMED = "https://pubmed.ncbi.nlm.nih.gov/"
    const val OPENFDA = "https://open.fda.gov/"
}

/**
 * Interactive first-run setup wizard (شاشة الإعداد التفاعلي لأول تشغيل).
 *
 * 1. What Cura is + clear medical disclaimer.
 * 2. Free Gemini key from Google AI Studio (required).
 * 3. Optional free keys: Qdrant Cloud, Groq, OpenRouter (+ tool links).
 * 4. Language/dialect + detail level, and the
 *    "ابدأ الآن بمفتاح Gemini فقط" fast-start button.
 */
@Composable
fun OnboardingWizardScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val app = remember { CuraApp.from(context) }
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(pageCount = { 4 })

    var geminiKey by remember { mutableStateOf(app.keyStore.getGeminiKey()) }
    var qdrantUrl by remember { mutableStateOf(app.keyStore.getQdrantUrl()) }
    var qdrantKey by remember { mutableStateOf(app.keyStore.getQdrantReadKey()) }
    var groqKey by remember { mutableStateOf(app.keyStore.getGroqKey()) }
    var openRouterKey by remember { mutableStateOf(app.keyStore.getOpenRouterKey()) }
    var geminiReveal by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun persistKeys() {
        app.keyStore.setGeminiKey(geminiKey.trim())
        app.keyStore.setQdrantUrl(qdrantUrl.trim())
        app.keyStore.setQdrantReadKey(qdrantKey.trim())
        app.keyStore.setGroqKey(groqKey.trim())
        app.keyStore.setOpenRouterKey(openRouterKey.trim())
    }

    fun startFast() {
        persistKeys()
        if (geminiKey.isBlank()) {
            errorText = "أدخل مفتاح Gemini أولًا — أو اضغط «ابدأ الآن بمفتاح Gemini فقط» بعد لصقه."
            return
        }
        errorText = null
        onFinished()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))

        // Brand header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Default.MedicalServices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Cura",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = "إعداد أول تشغيل — 4 خطوات سريعة",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { (pagerState.currentPage + 1) / 4f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        )
        Spacer(Modifier.height(8.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            when (page) {
                0 -> IntroStep()
                1 -> GeminiStep(
                    value = geminiKey,
                    reveal = geminiReveal,
                    onValueChange = { geminiKey = it; errorText = null },
                    onToggleReveal = { geminiReveal = !geminiReveal },
                    error = errorText,
                )
                2 -> OptionalKeysStep(
                    qdrantUrl = qdrantUrl,
                    qdrantKey = qdrantKey,
                    groqKey = groqKey,
                    openRouterKey = openRouterKey,
                    onQdrantUrl = { qdrantUrl = it },
                    onQdrantKey = { qdrantKey = it },
                    onGroqKey = { groqKey = it },
                    onOpenRouterKey = { openRouterKey = it },
                )
                else -> ReadyStep(
                    geminiReady = geminiKey.isNotBlank(),
                    qdrantReady = qdrantUrl.isNotBlank() && qdrantKey.isNotBlank(),
                    groqReady = groqKey.isNotBlank(),
                    openRouterReady = openRouterKey.isNotBlank(),
                )
            }
        }

        // Page dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(4) { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(if (index == pagerState.currentPage) 10.dp else 7.dp)
                        .background(
                            color = if (index == pagerState.currentPage) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            shape = CircleShape,
                        ),
                )
            }
        }

        // Navigation row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pagerState.currentPage > 0) {
                OutlinedButton(onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("رجوع")
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            if (pagerState.currentPage < 3) {
                Button(onClick = {
                    if (pagerState.currentPage == 1 && geminiKey.isBlank()) {
                        errorText = "لصق مفتاح Gemini أو اختر البدء لاحقًا من الإعدادات."
                    } else {
                        persistKeys()
                        errorText = null
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                }) {
                    Text("متابعة")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            } else {
                Button(onClick = ::startFast) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ابدأ الآن بمفتاح Gemini فقط")
                }
            }
        }

        TextButton(
            onClick = {
                persistKeys()
                onFinished()
            },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text("حفظ الإعدادات والدخول (بدون مفاتيح اختيارية)")
        }
    }
}

@Composable
private fun StepCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun IntroStep() {
    StepCard(
        title = "أهلًا بك في Cura",
        subtitle = "مساعد ذكاء اصطناعي طبي مرجعي متعدد الوسائط — يعمل بالكامل عبر واجهات سحابية مجانية، بدون سيرفرات شخصية وبدون تحميل أوزان ثقيلة.",
    ) {
        FeatureRow("بحث مرجعي في 200+ كتاب طبي عبر Qdrant مع استشهاد دقيق بالصفحة.")
        FeatureRow("مختبر تحاليل وروشتات وفاحص تفاعلات دوائية عبر OpenFDA.")
        FeatureRow("مكالمة صوتية ومرئية حية بمقاطعة فورية وتحليل صوتي للتحاليل.")
        FeatureRow("بطاقات مذاكرة و MCQ وحاسبات طبية تعمل بدون إنترنت.")
        FeatureRow("كل مفاتيحك مخزنة مشفّرة داخل هاتفك فقط (BYOK).")

        Spacer(Modifier.height(16.dp))
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "إخلاء مسؤولية طبي",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Cura أداة تعليمية ومرجعية للطلاب والممارسين، ولا تُغني عن استشارة الطبيب المختص. " +
                        "لا تقدّم تشخيصًا نهائيًا أو وصفة ملزمة، ولا توصي بإيقاف دواء دون مراجعة طبية. " +
                        "في حالات الطوارئ وعلامات الخطر وجّه للطوارئ فورًا.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun FeatureRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(18.dp)
                .padding(top = 2.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun GeminiStep(
    value: String,
    reveal: Boolean,
    onValueChange: (String) -> Unit,
    onToggleReveal: () -> Unit,
    error: String?,
) {
    val context = LocalContext.current
    StepCard(
        title = "1) مفتاح Gemini المجاني",
        subtitle = "من Google AI Studio — يعمل كمفتاح أساسي للنص والصور والـ OCR وتحليل التحاليل.",
    ) {
        LinkCard(
            title = "Google AI Studio",
            url = OnboardingLinks.AI_STUDIO,
            description = "افتح aistudio.google.com ← Get API key ← Create API key ثم انسخه.",
            context = context,
        )
        Spacer(Modifier.height(14.dp))
        SecretField(
            label = "مفتاح Gemini (AIza…)",
            value = value,
            reveal = reveal,
            onValueChange = onValueChange,
            onToggleReveal = onToggleReveal,
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "يمكنك البدء فورًا بهذا المفتاح فقط — باقي المفاتيح اختيارية ويمكن إضافتها لاحقًا من الإعدادات.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OptionalKeysStep(
    qdrantUrl: String,
    qdrantKey: String,
    groqKey: String,
    openRouterKey: String,
    onQdrantUrl: (String) -> Unit,
    onQdrantKey: (String) -> Unit,
    onGroqKey: (String) -> Unit,
    onOpenRouterKey: (String) -> Unit,
) {
    val context = LocalContext.current
    StepCard(
        title = "2) مفاتيح اختيارية (مجانية)",
        subtitle = "تفعيل مكتبة الـ 200 مرجع والاحتياطي التلقائي للمزودين. يمكنك تخطي هذه الخطوة.",
    ) {
        LinkCard(
            title = "Qdrant Cloud — مكتبة المراجع الطبية",
            url = OnboardingLinks.QDRANT,
            description = "أنشئ Free Cluster ثم انسخ الرابط (QDRANT_URL) ومفتاح القراءة (Read Only API Key).",
            context = context,
        )
        Spacer(Modifier.height(10.dp))
        PlainField(label = "QDRANT_URL (https://…cloud.qdrant.io)", value = qdrantUrl, onChange = onQdrantUrl)
        Spacer(Modifier.height(8.dp))
        SecretField(label = "Qdrant Read API Key", value = qdrantKey, reveal = false, onValueChange = onQdrantKey, onToggleReveal = {})

        Spacer(Modifier.height(16.dp))
        LinkCard(
            title = "GroqCloud — مزود احتياطي سريع + تحويل الصوت",
            url = OnboardingLinks.GROQ,
            description = "console.groq.com ← API Keys ← Create API Key.",
            context = context,
        )
        Spacer(Modifier.height(10.dp))
        SecretField(label = "Groq API Key", value = groqKey, reveal = false, onValueChange = onGroqKey, onToggleReveal = {})

        Spacer(Modifier.height(16.dp))
        LinkCard(
            title = "OpenRouter — مزود احتياطي ثاني (:free)",
            url = OnboardingLinks.OPENROUTER,
            description = "openrouter.ai ← Keys ← Create Key.",
            context = context,
        )
        Spacer(Modifier.height(10.dp))
        SecretField(label = "OpenRouter API Key", value = openRouterKey, reveal = false, onValueChange = onOpenRouterKey, onToggleReveal = {})
    }
}

@Composable
private fun ReadyStep(
    geminiReady: Boolean,
    qdrantReady: Boolean,
    groqReady: Boolean,
    openRouterReady: Boolean,
) {
    val context = LocalContext.current
    StepCard(
        title = "3) جاهز للانطلاق",
        subtitle = "راجع الحالة واختر لهجتك ومستوى التفصيل المفضل.",
    ) {
        StatusLine("مفتاح Gemini (أساسي)", geminiReady)
        StatusLine("Qdrant (مكتبة الـ 200 مرجع)", qdrantReady)
        StatusLine("Groq (احتياطي + Whisper)", groqReady)
        StatusLine("OpenRouter (احتياطي مجاني)", openRouterReady)

        Spacer(Modifier.height(14.dp))
        Text(
            text = "المصادر المجانية المفتوحة:",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { openUrl(context, OnboardingLinks.PUBMED) }) {
                Text("PubMed")
                Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
            }
            TextButton(onClick = { openUrl(context, OnboardingLinks.OPENFDA) }) {
                Text("OpenFDA")
                Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "تذكير: مكتبة المراجع غير مربوطة بعد؟",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "لا مشكلة — سيعمل Cura بشكل سليم بـ Gemini + PubMed + OpenFDA مع تنبيه لطيف بأن " +
                        "«مكتبة الـ 200 مرجع غير مربوطة بعد».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Cloud,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (ok) "جاهز" else "اختياري",
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkCard(title: String, url: String, description: String, context: Context) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { openUrl(context, url) }) {
                Text(url.removePrefix("https://"))
                Icon(Icons.Default.Launch, contentDescription = "فتح الرابط", modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun SecretField(
    label: String,
    value: String,
    reveal: Boolean,
    onValueChange: (String) -> Unit,
    onToggleReveal: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = onToggleReveal) {
                Text(if (reveal) "إخفاء" else "إظهار", style = MaterialTheme.typography.labelMedium)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PlainField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/** Preference labels used by later screens (kept here for a single source of truth). */
object OnboardingLabels {
    fun dialectLabel(code: String): String = when (code) {
        DIALECT_EGYPTIAN -> "مصري"
        DIALECT_GULF -> "خليجي"
        DIALECT_LEVANTINE -> "شامي"
        DIALECT_ENGLISH -> "إنجليزي طبي"
        DIALECT_FUSHA -> "فصحى"
        else -> code
    }

    fun detailLabel(code: String): String = when (code) {
        LEVEL_SIMPLE -> "مبسط"
        LEVEL_CLINICAL -> "إكلينيكي"
        LEVEL_STUDENT -> "طالب طب"
        else -> code
    }
}
