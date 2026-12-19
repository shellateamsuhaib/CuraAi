package com.cura.medicalai.live

import android.annotation.SuppressLint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Live 1 FPS camera streaming for the call screen.
 *
 * CameraX ImageAnalysis keeps only the latest frame, downscales it to ≤768 px,
 * compresses it to JPEG and hands it to the engine exactly once per second —
 * enough to show lab results, drug boxes or an X-ray to Cura while talking.
 */
class LiveCameraStreamer(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onJpegFrame: (ByteArray) -> Unit,
) {

    private var camera: Camera? = null
    private var analysisExecutor: java.util.concurrent.ExecutorService? = null
    private var provider: ProcessCameraProvider? = null

    @Volatile
    private var lastSentAt = 0L

    @Volatile
    private var active = false

    // CAMERA permission is requested at runtime before the stream starts.
    @SuppressLint("MissingPermission")
    fun start(previewView: PreviewView) {
        if (active) return
        active = true
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val cameraProvider = future.get()
                    provider = cameraProvider
                    cameraProvider.unbindAll()

                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setResolutionSelector(
                            androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    androidx.camera.core.resolutionselector.ResolutionStrategy(
                                        android.util.Size(768, 768),
                                        androidx.camera.core.resolutionselector.ResolutionStrategy
                                            .FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                                    ),
                                )
                                .build(),
                        )
                        .build()

                    val executor = Executors.newSingleThreadExecutor()
                    analysisExecutor = executor
                    analysis.setAnalyzer(executor, ::analyze)

                    camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (e: Exception) {
                    active = false
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun stop() {
        active = false
        try {
            provider?.unbindAll()
        } catch (ignored: Exception) {
            // provider may not be ready yet
        }
        camera = null
        analysisExecutor?.shutdown()
        analysisExecutor = null
    }

    private fun analyze(imageProxy: ImageProxy) {
        imageProxy.use { proxy ->
            if (!active) return
            val now = System.currentTimeMillis()
            if (now - lastSentAt < FRAME_INTERVAL_MS) return
            val bitmap = proxy.toBitmap() ?: return
            val rotated = rotate(bitmap, proxy.imageInfo.rotationDegrees)
            val scaled = scale(rotated, MAX_DIM)
            if (scaled !== rotated) rotated.recycle()
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            scaled.recycle()
            lastSentAt = System.currentTimeMillis()
            onJpegFrame(out.toByteArray())
        }
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scale(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    companion object {
        const val FRAME_INTERVAL_MS = 1_000L // 1 FPS
        const val MAX_DIM = 768
        const val JPEG_QUALITY = 70
    }
}
