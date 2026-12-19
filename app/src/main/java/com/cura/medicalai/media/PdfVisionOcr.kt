package com.cura.medicalai.media

import android.net.Uri
import com.cura.medicalai.ai.ChatRequest
import com.cura.medicalai.ai.ChatTurn
import com.cura.medicalai.ai.CuraAiRouter
import com.cura.medicalai.ai.MultimodalPart

/**
 * Automatic Vision OCR for photographed/scanned PDFs.
 *
 * The PDF is rendered page-by-page (≤768 px) and handed to Gemini Vision so
 * image-only reports — lab printouts, discharge summaries, prescriptions —
 * become searchable text without any on-device OCR model.
 */
class PdfVisionOcr(
    private val router: CuraAiRouter,
    private val processor: AttachmentProcessor,
) {

    suspend fun ocrPdf(uri: Uri, maxPages: Int = 8): String? {
        val rendered = processor.renderPdf(uri, maxPages) ?: return null
        if (rendered.pages.isEmpty()) return null
        return try {
            val parts = rendered.pages.map { page ->
                MultimodalPart(mimeType = "image/jpeg", base64 = processor.bitmapToBase64(page, quality = 75))
            }
            val request = ChatRequest(
                systemPrompt = OCR_SYSTEM_PROMPT,
                turns = listOf(
                    ChatTurn(
                        ChatTurn.ROLE_USER,
                        "استخرج كل النصوص من هذه الصفحات (${"${rendered.pageCount}"} صفحة كحد أقصى) " +
                            "حرفيًا: قيم التحاليل والوحدات وأسماء الأدوية والجرعات والتواريخ، مع الحفاظ على " +
                            "ترتيب الجداول والصفوف. لا تترجم القيم ولا تخمن النصوص غير الواضحة — اكتب " +
                            "[غير مقروء] بدل التخمين.",
                    ),
                ),
                multimodal = parts,
                maxOutputTokens = 6000,
            )
            val text = router.complete(request).trim()
            text.takeIf { it.isNotBlank() }
        } finally {
            rendered.pages.forEach { page -> page.recycle() }
        }
    }

    companion object {
        const val OCR_SYSTEM_PROMPT =
            "أنت محرك OCR طبي عالي الدقة. استخرج النصوص كما تظهر في الصور دون تأويل أو تفسير. " +
                "القيم والأرقام والمصطلحات الإنجليزية تُنقل كما هي حرفيًا. أعد النص المستخرج فقط."
    }
}
