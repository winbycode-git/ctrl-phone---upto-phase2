package com.probob.ctrlphone.service.workout

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.probob.ctrlphone.domain.workout.PoseFrame
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Efficient CameraX ImageAnalysis analyzer backed by ML Kit on-device Pose Detection.
 * Skips redundant inference while paused and avoids frame buildup with an atomic busy gate.
 */
class SquatPoseAnalyzer(
    private val isPausedProvider: () -> Boolean,
    private val onPoseFrame: (PoseFrame) -> Unit,
    private val onAnalysisError: (Throwable) -> Unit = {}
) : ImageAnalysis.Analyzer {

    private val detector: PoseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val isProcessing = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    @Volatile
    private var lastSkippedInferenceMs: Long = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isReleased.get()) {
            imageProxy.close()
            return
        }

        // When paused, avoid running ML Kit inference to minimize CPU/battery usage
        if (isPausedProvider()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val nowMs = SystemClock.elapsedRealtime()
        // Mild throttle floor (~25 FPS max) keeps thermals cool without losing squat accuracy
        if (nowMs - lastSkippedInferenceMs < MIN_FRAME_INTERVAL_MS) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }
        lastSkippedInferenceMs = nowMs

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val rawWidth = imageProxy.width
        val rawHeight = imageProxy.height
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

        detector.process(inputImage)
            .addOnSuccessListener { pose ->
                if (!isReleased.get()) {
                    val frame = PoseLandmarkMapper.toPoseFrame(
                        pose = pose,
                        rawWidth = rawWidth,
                        rawHeight = rawHeight,
                        rotationDegrees = rotationDegrees,
                        timestampMs = System.currentTimeMillis()
                    )
                    onPoseFrame(frame)
                }
            }
            .addOnFailureListener { error ->
                if (!isReleased.get()) {
                    onAnalysisError(error)
                }
            }
            .addOnCompleteListener {
                isProcessing.set(false)
                imageProxy.close()
            }
    }

    fun release() {
        if (isReleased.compareAndSet(false, true)) {
            runCatching { detector.close() }
        }
    }

    companion object {
        private const val MIN_FRAME_INTERVAL_MS = 40L
    }
}
