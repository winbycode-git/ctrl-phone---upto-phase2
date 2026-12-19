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
import java.util.concurrent.atomic.AtomicLong

/**
 * Efficient CameraX ImageAnalysis analyzer backed by ML Kit on-device Pose Detection.
 *
 * Phase 6 hardening:
 * - Uses monotonic [SystemClock.elapsedRealtime] timestamps so device clock changes cannot
 *   distort hold timers, cooldowns, or frame order.
 * - Deduplicates repeated camera frames by hardware timestamp (`imageInfo.timestamp`) and
 *   attaches a strictly increasing [frameSequence] ID to every emitted [PoseFrame].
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
    private val lastHardwareTimestampNs = AtomicLong(Long.MIN_VALUE)
    private val frameSequence = AtomicLong(0L)

    @Volatile
    private var lastAcceptedElapsedMs: Long = 0L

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

        // Deduplicate repeated hardware camera frames (same sensor timestamp)
        val hardwareTsNs = imageProxy.imageInfo.timestamp
        if (hardwareTsNs > 0L) {
            val prevHardwareTs = lastHardwareTimestampNs.get()
            if (hardwareTsNs <= prevHardwareTs) {
                isProcessing.set(false)
                imageProxy.close()
                return
            }
        }

        val nowElapsedMs = SystemClock.elapsedRealtime()
        // Mild throttle floor (~25 FPS max) keeps thermals cool without losing accuracy
        if (nowElapsedMs <= lastAcceptedElapsedMs ||
            nowElapsedMs - lastAcceptedElapsedMs < MIN_FRAME_INTERVAL_MS
        ) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }
        lastAcceptedElapsedMs = nowElapsedMs
        if (hardwareTsNs > 0L) {
            lastHardwareTimestampNs.set(hardwareTsNs)
        }
        val frameId = frameSequence.incrementAndGet()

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
                        timestampMs = nowElapsedMs,
                        frameId = frameId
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
