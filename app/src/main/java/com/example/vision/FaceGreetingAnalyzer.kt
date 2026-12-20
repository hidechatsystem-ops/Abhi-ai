package com.example.vision

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "FaceGreetingAnalyzer"
private const val MIN_ANALYSIS_INTERVAL_MS = 450L

/**
 * Privacy-preserving on-device face presence detector using ML Kit.
 * - Never performs biometric identification or recognition.
 * - Never saves face frames to disk or uploads them.
 * - Triggers callbacks strictly for presence state changes.
 */
class FaceGreetingAnalyzer(
    private val onFacePresenceChanged: (Boolean) -> Unit,
    private val onFirstFaceDetected: () -> Unit
) : ImageAnalysis.Analyzer {

    private val detector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.18f)
            .build()
        FaceDetection.getClient(options)
    }

    private val hasGreeted = AtomicBoolean(false)
    private val lastAnalyzedMs = AtomicLong(0L)
    private val isProcessing = AtomicBoolean(false)
    private var lastReportedPresence = false

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        if (isProcessing.get() || now - lastAnalyzedMs.get() < MIN_ANALYSIS_INTERVAL_MS) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        isProcessing.set(true)
        lastAnalyzedMs.set(now)
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val present = faces.isNotEmpty()
                if (present != lastReportedPresence) {
                    lastReportedPresence = present
                    onFacePresenceChanged(present)
                }
                if (present && hasGreeted.compareAndSet(false, true)) {
                    onFirstFaceDetected()
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "ML Kit face detection frame failed: ${e.message}")
            }
            .addOnCompleteListener {
                isProcessing.set(false)
                imageProxy.close()
            }
    }

    fun resetGreetingFlag() {
        hasGreeted.set(false)
    }

    fun close() {
        try {
            detector.close()
        } catch (e: Exception) {
            Log.w(TAG, "Detector close warning: ${e.message}")
        }
    }
}

fun ImageProxy.toRotatedBitmap(mirrorHorizontally: Boolean = false): Bitmap {
    val bitmap = this.toBitmap()
    val matrix = Matrix().apply {
        postRotate(imageInfo.rotationDegrees.toFloat())
        if (mirrorHorizontally) {
            postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
        }
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
