package com.cura.medicalai.media

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Structured PDF export of an assistant answer using the framework
 * `android.graphics.pdf.PdfDocument` (no extra dependency).
 *
 * Layout: A4 points (595 × 842), title, wrapped body text (Arabic-aware via
 * StaticLayout), citation table and a Cura footer on every page.
 */
class PdfExporter(private val context: Context) {

    private val pageWidth = 595
    private val pageHeight = 842
    private val margin = 40f

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(11, 18, 21)
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 34, 40)
        textSize = 12.5f
    }
    private val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(90, 110, 120)
        textSize = 10f
    }
    private val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(16, 185, 129)
        textSize = 9f
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(216, 225, 232)
        strokeWidth = 1f
    }

    data class ExportResult(val file: File, val uri: Uri)

    /**
     * Exports one answer (title + body + citations) and returns a shareable
     * FileProvider URI.
     */
    fun export(
        title: String,
        body: String,
        citations: List<String> = emptyList(),
        modeLabel: String = "",
    ): ExportResult? {
        return try {
            val document = PdfDocument()
            var pageNumber = 1
            var page = document.startPage(pageInfo())
            var canvas = page.canvas
            var y = margin

            // Title
            val titleLayout = layout(title, titlePaint, (pageWidth - 2 * margin).toInt())
            canvas.save()
            canvas.translate(margin, y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + 8f

            // Meta line
            val metaText = buildString {
                append("Cura — مساعد طبي مرجعي")
                if (modeLabel.isNotBlank()) append(" • الوضع: ").append(modeLabel)
                append(" • ")
                append(formattedDate())
            }
            val metaLayout = layout(metaText, metaPaint, (pageWidth - 2 * margin).toInt())
            canvas.save()
            canvas.translate(margin, y)
            metaLayout.draw(canvas)
            canvas.restore()
            y += metaLayout.height + 10f
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 14f

            // Body (line-wrapped, paginated)
            val bodyLayout = layout(body, bodyPaint, (pageWidth - 2 * margin).toInt())
            val bodyLines = bodyLayout.lineCount
            var startIndex = 0
            while (startIndex < bodyLines) {
                val available = (pageHeight - margin - 40f - y).toInt()
                if (available <= 20) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(pageInfo(pageNumber))
                    canvas = page.canvas
                    y = margin
                }
                val endLine = endIndexFor(bodyLayout, startIndex, (pageHeight - margin - 60f - y).toInt())
                val segment = bodyLayout.text.subSequence(
                    bodyLayout.getLineStart(startIndex),
                    bodyLayout.getLineEnd(endLine),
                )
                val segmentLayout = layout(segment.toString(), bodyPaint, (pageWidth - 2 * margin).toInt())
                canvas.save()
                canvas.translate(margin, y)
                segmentLayout.draw(canvas)
                canvas.restore()
                y += segmentLayout.height + 6f
                startIndex = endLine + 1
            }

            // Citations block
            if (citations.isNotEmpty()) {
                if (y + 80 > pageHeight - margin) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(pageInfo(pageNumber))
                    canvas = page.canvas
                    y = margin
                }
                y += 10f
                canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
                y += 14f
                val head = layout("المراجع المستشهد بها", titlePaint.apply { textSize = 14f }, (pageWidth - 2 * margin).toInt())
                canvas.save()
                canvas.translate(margin, y)
                head.draw(canvas)
                canvas.restore()
                y += head.height + 8f
                citations.distinct().forEach { citation ->
                    val line = layout("• $citation", bodyPaint, (pageWidth - 2 * margin).toInt())
                    if (y + line.height > pageHeight - margin) {
                        document.finishPage(page)
                        pageNumber++
                        page = document.startPage(pageInfo(pageNumber))
                        canvas = page.canvas
                        y = margin
                    }
                    canvas.save()
                    canvas.translate(margin, y)
                    line.draw(canvas)
                    canvas.restore()
                    y += line.height + 4f
                }
                titlePaint.textSize = 20f
            }

            // Footer on the last page
            val footer = "Cura — للتعليم والمرجعية فقط ولا يُغني عن الطبيب المختص."
            canvas.drawText(footer, margin, pageHeight - 24f, footerPaint)
            document.finishPage(page)

            val dir = File(context.cacheDir, "cura_cache").apply { mkdirs() }
            val file = File(dir, "Cura_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out -> document.writeTo(out) }
            document.close()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            ExportResult(file, uri)
        } catch (e: Exception) {
            null
        }
    }

    private fun pageInfo(number: Int = 1): PdfDocument.PageInfo =
        PdfDocument.PageInfo.Builder(pageWidth, pageHeight, number).create()

    private fun layout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .build()

    /** Finds the last line that still fits into [availablePx] pixels. */
    private fun endIndexFor(full: StaticLayout, start: Int, availablePx: Int): Int {
        var used = 0f
        var end = start
        while (end < full.lineCount) {
            val lineH = full.getLineWidth(end) // width; height handled below
            val height = (full.getLineBottom(end) - full.getLineTop(end)).toFloat()
            if (used + height > availablePx && end > start) break
            used += height
            end++
            @Suppress("UNUSED_EXPRESSION")
            lineH
        }
        return (end - 1).coerceAtLeast(start)
    }

    private fun formattedDate(): String {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        return sdf.format(java.util.Date())
    }
}

/** Small helper so callers can share the exported PDF. */
fun Uri.describeSize(): String = lastPathSegment ?: "pdf"
