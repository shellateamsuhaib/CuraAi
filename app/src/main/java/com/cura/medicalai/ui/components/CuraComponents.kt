package com.cura.medicalai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cura.medicalai.ai.AiProvider
import com.cura.medicalai.ai.QuotaPill
import com.cura.medicalai.data.repo.Citation
import com.cura.medicalai.media.MedicalTerm
import com.cura.medicalai.ui.theme.CuraColors

// ============================================================================
// Live provider & quota pill (شريط المزود والعداد الحي)
// ============================================================================
@Composable
fun ProviderPill(
    pill: QuotaPill,
    modifier: Modifier = Modifier,
) {
    val color by animateColorAsState(
        targetValue = when (pill.provider) {
            AiProvider.GEMINI -> CuraColors.Emerald
            AiProvider.GROQ -> CuraColors.Sky
            AiProvider.OPENROUTER -> CuraColors.Elevated
        },
        label = "pillColor",
    )
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = pill.provider.pillLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "اليوم: ${pill.geminiRequests + pill.groqRequests + pill.openRouterRequests}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ============================================================================
// Citation chip → bottom sheet with the exact retrieved Qdrant passage
// ============================================================================
@Composable
fun CitationChip(
    citation: Citation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (citation.verified) CuraColors.Emerald else CuraColors.Critical
    Surface(
        shape = RoundedCornerShape(50),
        color = if (citation.verified) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.errorContainer
        },
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = if (citation.verified) Icons.Default.Bookmark else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = borderColor,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "${citation.bookTitle} | صـ ${citation.pageNumber}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitationBottomSheet(
    citation: Citation?,
    passageText: String?,
    onClose: () -> Unit,
) {
    if (citation == null) return
    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.LibraryBooks,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = citation.bookTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "صفحة ${citation.pageNumber}" +
                    (if (citation.specialty.isNotBlank()) " • التخصص: ${citation.specialty}" else "") +
                    (if (citation.sourceFile.isNotBlank()) " • الملف: ${citation.sourceFile}" else "") +
                    (if (citation.score > 0.0) " • الدرجة: ${"%.3f".format(citation.score)}" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!citation.verified) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "⚠ هذا الاستشهاد لم يُطابَق مع الفقرات المسترجعة فعليًا.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "النص الحرفي المسترجع من مكتبة Cura:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = passageText?.takeIf { it.isNotBlank() }
                    ?: "لم يُخزَّ نص هذا المقطع محليًا — أعد إرسال السؤال لاسترجاعه من Qdrant.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) {
                Text("إغلاق")
            }
        }
    }
}

// ============================================================================
// Tap-to-explain dictionary sheet
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalTermSheet(
    term: MedicalTerm?,
    onClose: () -> Unit,
    onSpeak: (String) -> Unit,
) {
    if (term == null) return
    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = term.term,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = term.arabic,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            DetailRow("النطق", term.pronunciation)
            DetailRow("الأصل", term.origin)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSpeak(term.term) }) {
                    Text("🔊 أنطق المصطلح")
                }
                TextButton(onClick = { onSpeak(term.arabic) }) {
                    Text("🔊 أنطق المعنى")
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("إغلاق") }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ============================================================================
// Loading / status helpers
// ============================================================================
@Composable
fun ThinkingDots(label: String = "يفكّر…", modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "dots")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotProgress",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.width(72.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Animated glowing orb used on the live call screen. */
@Composable
fun GlowingOrb(active: Boolean, speaking: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = if (speaking) 1.15f else 1.0f,
        animationSpec = infiniteRepeatable(tween(if (speaking) 520 else 1400), RepeatMode.Reverse),
        label = "orbPulse",
    )
    val core = if (speaking) CuraColors.OrbInner else CuraColors.Sky
    Box(
        modifier = modifier.size((150 * pulse).dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((150 * pulse).dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            core.copy(alpha = if (active) 0.85f else 0.35f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size((86 * pulse).dp)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(core, CuraColors.OrbOuter),
                    ),
                    shape = CircleShape,
                ),
        )
    }
}

/** Colored classification card (طبيعي/مرتفع/منخفض/حرج/غير قابل للتقييم). */
@Composable
fun ClassificationCard(
    name: String,
    value: String,
    unit: String,
    reference: String,
    classification: String,
    interpretation: String,
    modifier: Modifier = Modifier,
) {
    val color = classificationColor(classification)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(56.dp)
                    .background(color, RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = color.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = classification,
                            style = MaterialTheme.typography.labelMedium,
                            color = color,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append(value)
                        if (unit.isNotBlank()) append(" $unit")
                        if (reference.isNotBlank()) append("  |  المجال المرجعي: $reference")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (interpretation.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = interpretation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

fun classificationColor(classification: String): Color = when {
    classification.contains("حرج") -> CuraColors.Critical
    classification.contains("مرتفع") || classification.contains("منخفض") -> CuraColors.Elevated
    classification.contains("غير قابل") || classification.contains("غير مقروء") -> CuraColors.Unevaluable
    classification.contains("طبيعي") -> CuraColors.Normal
    else -> CuraColors.Unevaluable
}

/** Generic settings/section card with a title. */
@Composable
fun SectionCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** Small status dot used by the settings connection tests. */
@Composable
fun StatusDot(ok: Boolean?, modifier: Modifier = Modifier) {
    val color = when (ok) {
        true -> CuraColors.Normal
        false -> CuraColors.Critical
        null -> CuraColors.Unevaluable
    }
    Box(
        modifier = modifier
            .size(10.dp)
            .background(color, CircleShape),
    )
}

@Composable
fun BusyOverlay(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
        }
    }
}
