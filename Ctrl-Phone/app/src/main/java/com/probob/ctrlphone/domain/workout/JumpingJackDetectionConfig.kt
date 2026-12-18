package com.probob.ctrlphone.domain.workout

/**
 * Scale-invariant biomechanical thresholds for camera-based Jumping Jack rep detection.
 */
data class JumpingJackDetectionConfig(
    val minLandmarkLikelihood: Float = 0.35f,
    val closedWristRaiseMaxRatio: Float = -0.10f,
    val openingWristRaiseMinRatio: Float = -0.02f,
    val openWristRaiseMinRatio: Float = 0.10f,
    val closingWristRaiseMaxRatio: Float = 0.04f,
    val closedAnkleSpreadMaxRatio: Float = 1.18f,
    val openingAnkleSpreadMinRatio: Float = 1.24f,
    val openAnkleSpreadMinRatio: Float = 1.32f,
    val closingAnkleSpreadMaxRatio: Float = 1.22f,
    val emaSmoothingAlpha: Float = 0.50f,
    val minReadyFrames: Int = 1,
    val minPeakFrames: Int = 1,
    val minCycleDurationMs: Long = 320L,
    val minInterRepCooldownMs: Long = 280L,
    val landmarkGracePeriodMs: Long = 500L,
    val landmarkResetTimeoutMs: Long = 1_600L,
    val minFramingSpanRatio: Float = 0.16f,
    val maxFramingWidthRatio: Float = 0.98f,
    val maxFramingHeightRatio: Float = 0.985f,
)
