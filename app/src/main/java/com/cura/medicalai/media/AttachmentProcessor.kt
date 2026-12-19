package com.cura.medicalai.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Turns user attachments into base64 payloads the cloud providers accept:
 *  - images are downscaled to <=1024 px and JPEG-compressed
 *  - PDFs are rendered page-by-page (this is what enables Vision OCR for
 *    scanned/image-only PDFs)
 *  - videos and other files are copied with a hard size cap
 */
class AttachmentProcessor(private val context: Context) {

    data class RenderedPdf(val pages: List<Bitmap>, val pageCount: Int)

    fun loadBitmap(uri: Uri, maxDim: Int = MAX_IMAGE_DIM): Bitmap? = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, bounds)
            val sample = sampleSize(maxOf(bounds.outWidth, bounds.outHeight), maxDim)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            scaleToDim(decoded, maxDim)
        }
    } catch (e: Exception) {
        null
    }

    fun bitmapToBase64(bitmap: Bitmap, quality: Int = 80): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
    }

    /**
     * Renders up to [maxPages] PDF pages as JPEG bitmaps (≤768 px wide) so a
     * photographed/scanned prescription can be read with Gemini Vision.
     */
    fun renderPdf(uri: Uri, maxPages: Int = 8): RenderedPdf? {
        var descriptor: ParcelFileDescriptor? = null
        val renderer: PdfRenderer
        return try {
            descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            renderer = PdfRenderer(descriptor)
            val total = renderer.pageCount
            val pages = mutableListOf<Bitmap>()
            val take = minOf(total, maxPages)
            for (i in 0 until take) {
                renderer.openPage(i).use { page ->
                    val scale = computeScale(page.width, page.height)
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pages += bitmap
                }
            }
            RenderedPdf(pages = pages, pageCount = total)
        } catch (e: Exception) {
            null
        } finally {
            try {
                descriptor?.close()
            } catch (e: Exception) {
                // already closed by PdfRenderer
            }
        }
    }

    /** Copies a content URI into the private cache (size-capped). */
    fun cacheAttachment(uri: Uri, maxBytes: Long = MAX_FILE_BYTES): File? = try {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { ins ->
            val file = File(context.cacheDir, "cura_cache").apply { mkdirs() }
            val target = File(file, "att_${System.currentTimeMillis()}_${uri.lastPathSegment?.takeLast(24) ?: "bin"}")
            var total = 0L
            FileOutputStream(target).use { out ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = ins.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        out.close()
                        target.delete()
                        return null
                    }
                    out.write(buffer, 0, read)
                }
            }
            target
        }
    } catch (e: Exception) {
        null
    }

    fun clearCache() {
        try {
            File(context.cacheDir, "cura_cache").listFiles()?.forEach { it.delete() }
        } catch (e: Exception) {
            // best effort
        }
    }

    private fun computeScale(width: Int, height: Int): Float {
        val longest = max(width, height)
        if (longest <= PDF_MAX_DIM) return 1f
        return PDF_MAX_DIM.toFloat() / longest
    }

    private fun sampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) / 2 >= maxDim) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    private fun scaleToDim(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    companion object {
        const val MAX_IMAGE_DIM = 1024
        const val PDF_MAX_DIM = 768
        const val MAX_FILE_BYTES = 20L * 1024 * 1024
        const val MAX_VIDEO_BYTES = 15L * 1024 * 1024
    }
}
